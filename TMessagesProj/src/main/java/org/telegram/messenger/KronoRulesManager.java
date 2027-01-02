package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Lightweight, 100% local automation rules engine for incoming messages &amp; notifications.
 * Evaluates user-defined keyword/regex rules strictly on device, always skipping Secret Chats
 * and Hidden Vault chats.
 */
public final class KronoRulesManager {

    public static final int SCOPE_ALL = 0;
    public static final int SCOPE_GROUPS = 1;
    public static final int SCOPE_CHANNELS = 2;
    public static final int SCOPE_PRIVATE = 3;

    public static final int ACTION_MUTE_NOTIFICATION = 0;
    public static final int ACTION_MARK_READ = 1;
    public static final int ACTION_LOG_HIGHLIGHT = 2;

    private static final int MAX_RULES = 40;
    private static final int MAX_MATCH_LOG = 60;
    private static final int MAX_DEDUP_CACHE = 512;
    private static final int MAX_PATTERN_LENGTH = 256;
    private static final int MAX_SCAN_TEXT_LENGTH = 4096;
    private static final Pattern DANGEROUS_NESTED_QUANTIFIER = Pattern.compile("\\([^)]*[+*?][^)]*\\)[+*?]|\\([^)]*\\{[^}]*\\}[^)]*\\)[+*?]");
    private static final Pattern DANGEROUS_BACKREF_QUANTIFIER = Pattern.compile("\\\\[1-9]\\s*(?:[+*?]|\\{)");
    private static final Pattern DANGEROUS_ADJACENT_WILDCARDS = Pattern.compile("(?:\\.[+*]|\\\\[wWsSdD][+*]|\\[[^\\]]+\\][+*])\\s*(?:\\.[+*]|\\\\[wWsSdD][+*]|\\[[^\\]]+\\][+*])");
    private static final long STATS_FLUSH_DEBOUNCE_MS = 2500L;

    private static boolean isUnsafeRegex(String expr) {
        if (TextUtils.isEmpty(expr)) {
            return false;
        }
        if (expr.length() > MAX_PATTERN_LENGTH) {
            return true;
        }
        if (DANGEROUS_NESTED_QUANTIFIER.matcher(expr).find()
                || DANGEROUS_BACKREF_QUANTIFIER.matcher(expr).find()
                || DANGEROUS_ADJACENT_WILDCARDS.matcher(expr).find()) {
            return true;
        }
        // Detect nested quantifiers across arbitrary nested groups like ((a+))+, quantified alternations like (a|aa)+,
        // excessive unbounded quantifiers/wildcards (polynomial ReDoS), and huge bounded repetitions like a{10000}.
        int maxDepth = 16;
        boolean[] groupHasQuantifierOrAlt = new boolean[maxDepth];
        int depth = 0;
        int unboundedQuantifiers = 0;
        int unboundedWildcards = 0;
        boolean inCharClass = false;
        boolean escaped = false;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (escaped) {
                escaped = false;
                if (!inCharClass && (c == 'w' || c == 'W' || c == 's' || c == 'S' || c == 'd' || c == 'D')) {
                    char next = (i + 1 < expr.length()) ? expr.charAt(i + 1) : 0;
                    if (next == '+' || next == '*') {
                        unboundedWildcards++;
                        if (unboundedWildcards >= 3) {
                            return true;
                        }
                    }
                }
                continue;
            }
            if (c == '\\') {
                escaped = true;
                continue;
            }
            if (inCharClass) {
                if (c == ']') {
                    inCharClass = false;
                }
                continue;
            }
            if (c == '[') {
                inCharClass = true;
                continue;
            }
            if (c == '.') {
                char next = (i + 1 < expr.length()) ? expr.charAt(i + 1) : 0;
                if (next == '+' || next == '*') {
                    unboundedWildcards++;
                    if (unboundedWildcards >= 3) {
                        return true;
                    }
                }
                continue;
            }
            if (c == '(') {
                if (depth >= maxDepth) {
                    return true;
                }
                groupHasQuantifierOrAlt[depth] = false;
                depth++;
                continue;
            }
            if (c == ')' && depth > 0) {
                depth--;
                boolean riskyInner = groupHasQuantifierOrAlt[depth];
                char next = (i + 1 < expr.length()) ? expr.charAt(i + 1) : 0;
                boolean groupQuantified = (next == '+' || next == '*' || next == '{');
                if (riskyInner && groupQuantified) {
                    return true;
                }
                if (depth > 0 && (riskyInner || groupQuantified)) {
                    groupHasQuantifierOrAlt[depth - 1] = true;
                }
                continue;
            }
            if (c == '+' || c == '*') {
                unboundedQuantifiers++;
                if (unboundedQuantifiers > 4) {
                    return true;
                }
                if (depth > 0) {
                    groupHasQuantifierOrAlt[depth - 1] = true;
                }
            } else if (c == '{') {
                int close = expr.indexOf('}', i + 1);
                if (close > i + 1) {
                    String body = expr.substring(i + 1, close);
                    int comma = body.indexOf(',');
                    try {
                        if (comma < 0) {
                            int n = Integer.parseInt(body.trim());
                            if (n > 64) {
                                return true;
                            }
                        } else {
                            String minStr = body.substring(0, comma).trim();
                            String maxStr = body.substring(comma + 1).trim();
                            int min = minStr.isEmpty() ? 0 : Integer.parseInt(minStr);
                            if (min > 64) {
                                return true;
                            }
                            if (maxStr.isEmpty()) {
                                unboundedQuantifiers++;
                                if (unboundedQuantifiers > 4) {
                                    return true;
                                }
                            } else if (Integer.parseInt(maxStr) > 64) {
                                return true;
                            }
                        }
                    } catch (NumberFormatException ignore) {
                    }
                }
                if (depth > 0) {
                    groupHasQuantifierOrAlt[depth - 1] = true;
                }
            } else if (c == '|' && depth > 0) {
                groupHasQuantifierOrAlt[depth - 1] = true;
            }
        }
        return false;
    }

    private static void scheduleStatsFlushLocked() {
        if (pendingStatsFlush) {
            return;
        }
        pendingStatsFlush = true;
        Utilities.globalQueue.postRunnable(FLUSH_STATS_RUNNABLE, STATS_FLUSH_DEBOUNCE_MS);
    }

    public static final class KronoRule {
        public String id;
        public String name;
        public boolean enabled;
        public int scope;
        public String pattern;
        public int action;
        public int matchCount;

        transient Pattern compiledPattern;

        public KronoRule(String id, String name, boolean enabled, int scope, String pattern, int action, int matchCount) {
            this.id = !TextUtils.isEmpty(id) ? id : UUID.randomUUID().toString();
            this.name = name != null ? name.trim() : "";
            this.enabled = enabled;
            this.scope = scope;
            this.pattern = pattern != null ? pattern.trim() : "";
            this.action = action;
            this.matchCount = Math.max(0, matchCount);
        }

        Pattern getCompiledPattern() {
            if (compiledPattern != null) {
                return compiledPattern;
            }
            compiledPattern = compileRulePattern(pattern);
            return compiledPattern;
        }
    }

    public static final class MatchLogEntry {
        public final long timestampMs;
        public final String ruleId;
        public final String ruleName;
        public final String chatTitle;
        public final String snippet;
        public final int action;

        public MatchLogEntry(long timestampMs, String ruleId, String ruleName, String chatTitle, String snippet, int action) {
            this.timestampMs = timestampMs;
            this.ruleId = ruleId != null ? ruleId : "";
            this.ruleName = ruleName != null ? ruleName : "";
            this.chatTitle = chatTitle != null ? chatTitle : "";
            this.snippet = snippet != null ? snippet : "";
            this.action = action;
        }
    }

    public static final class EvaluationResult {
        public final boolean suppressNotification;
        public final boolean markRead;
        public final String matchedRuleName;

        public EvaluationResult(boolean suppressNotification, boolean markRead, String matchedRuleName) {
            this.suppressNotification = suppressNotification;
            this.markRead = markRead;
            this.matchedRuleName = matchedRuleName;
        }
    }

    private static final EvaluationResult NO_MATCH_SENTINEL = new EvaluationResult(false, false, "");

    private static final Object LOCK = new Object();
    private static boolean pendingStatsFlush = false;
    private static final Runnable FLUSH_STATS_RUNNABLE = () -> {
        synchronized (LOCK) {
            if (!pendingStatsFlush) {
                return;
            }
            pendingStatsFlush = false;
            saveMatchLogLocked();
            saveMatchCountsLocked();
        }
    };
    private static ArrayList<KronoRule> cachedRules;
    private static String cachedRawJson;
    private static final HashMap<String, Integer> matchCountsMap = new HashMap<>();
    private static boolean matchCountsLoaded = false;
    private static final LinkedList<MatchLogEntry> recentMatches = new LinkedList<>();
    private static boolean matchLogLoaded = false;
    private static final LinkedHashMap<String, EvaluationResult> recentEvaluated = new LinkedHashMap<String, EvaluationResult>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, EvaluationResult> eldest) {
            return size() > MAX_DEDUP_CACHE;
        }
    };

    private KronoRulesManager() {
    }

    public static void invalidateCaches() {
        synchronized (LOCK) {
            if (pendingStatsFlush) {
                pendingStatsFlush = false;
                try {
                    Utilities.globalQueue.cancelRunnable(FLUSH_STATS_RUNNABLE);
                } catch (Throwable ignore) {
                }
            }
            cachedRules = null;
            cachedRawJson = null;
            matchCountsMap.clear();
            matchCountsLoaded = false;
            recentMatches.clear();
            matchLogLoaded = false;
            recentEvaluated.clear();
        }
    }

    private static boolean isExplicitRegex(String trimmed) {
        if (TextUtils.isEmpty(trimmed)) {
            return false;
        }
        if (trimmed.startsWith("/") && trimmed.endsWith("/") && trimmed.length() > 2) {
            return true;
        }
        return trimmed.contains("|") || trimmed.contains(".*") || trimmed.contains("\\");
    }

    public static String validatePattern(String rawPattern) {
        if (TextUtils.isEmpty(rawPattern) || TextUtils.isEmpty(rawPattern.trim())) {
            return LocaleController.getString(R.string.KronoRulesErrPatternEmpty);
        }
        String trimmed = rawPattern.trim();
        if (trimmed.length() > MAX_PATTERN_LENGTH) {
            return LocaleController.formatString(R.string.KronoRulesErrPatternTooLong, MAX_PATTERN_LENGTH);
        }
        if (isExplicitRegex(trimmed)) {
            String expr = (trimmed.startsWith("/") && trimmed.endsWith("/") && trimmed.length() > 2)
                    ? trimmed.substring(1, trimmed.length() - 1)
                    : trimmed;
            if (TextUtils.isEmpty(expr.trim())) {
                return LocaleController.getString(R.string.KronoRulesErrPatternEmpty);
            }
            if (isUnsafeRegex(expr)) {
                return LocaleController.getString(R.string.KronoRulesErrUnsafeRegex);
            }
            try {
                Pattern.compile(expr, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            } catch (PatternSyntaxException e) {
                String desc = !TextUtils.isEmpty(e.getDescription()) ? e.getDescription() : e.getMessage();
                return LocaleController.formatString(R.string.KronoRulesErrInvalidRegex, desc != null ? desc : "");
            }
        }
        return null;
    }

    private static Pattern compileRulePattern(String rawPattern) {
        if (TextUtils.isEmpty(rawPattern)) {
            return null;
        }
        String trimmed = rawPattern.trim();
        if (TextUtils.isEmpty(trimmed) || trimmed.length() > MAX_PATTERN_LENGTH) {
            return null;
        }
        try {
            boolean explicitRegex = isExplicitRegex(trimmed);
            String expr = trimmed;
            if (trimmed.startsWith("/") && trimmed.endsWith("/") && trimmed.length() > 2) {
                expr = trimmed.substring(1, trimmed.length() - 1);
            } else if (!explicitRegex) {
                expr = Pattern.quote(trimmed);
            }
            if (explicitRegex && isUnsafeRegex(expr)) {
                return null;
            }
            return Pattern.compile(expr, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        } catch (Throwable t) {
            if (isExplicitRegex(trimmed)) {
                return null;
            }
            try {
                return Pattern.compile(Pattern.quote(trimmed), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            } catch (Throwable ignore) {
                return null;
            }
        }
    }

    public static boolean testPattern(String patternText, String sampleText) {
        if (TextUtils.isEmpty(patternText) || TextUtils.isEmpty(sampleText)) {
            return false;
        }
        Pattern p = compileRulePattern(patternText);
        if (p == null) {
            return false;
        }
        try {
            CharSequence bounded = sampleText.length() > MAX_SCAN_TEXT_LENGTH
                    ? sampleText.subSequence(0, MAX_SCAN_TEXT_LENGTH)
                    : sampleText;
            return p.matcher(bounded).find();
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static void ensureMatchCountsLoadedLocked() {
        if (matchCountsLoaded) {
            return;
        }
        matchCountsLoaded = true;
        matchCountsMap.clear();
        String raw = KronoConfig.getKronoRulesMatchCountsJson();
        if (TextUtils.isEmpty(raw)) {
            return;
        }
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                int count = obj.optInt(k, 0);
                if (!TextUtils.isEmpty(k) && count > 0) {
                    matchCountsMap.put(k, count);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void saveMatchCountsLocked() {
        try {
            if (matchCountsMap.isEmpty()) {
                KronoConfig.setKronoRulesMatchCountsJson("");
                return;
            }
            JSONObject obj = new JSONObject();
            for (Map.Entry<String, Integer> entry : matchCountsMap.entrySet()) {
                if (!TextUtils.isEmpty(entry.getKey()) && entry.getValue() != null && entry.getValue() > 0) {
                    obj.put(entry.getKey(), entry.getValue());
                }
            }
            KronoConfig.setKronoRulesMatchCountsJson(obj.length() > 0 ? obj.toString() : "");
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static ArrayList<KronoRule> getRules() {
        KronoConfig.loadConfig();
        synchronized (LOCK) {
            ensureMatchCountsLoadedLocked();
            String raw = KronoConfig.kronoRulesJson != null ? KronoConfig.kronoRulesJson : "";
            if (cachedRules != null && raw.equals(cachedRawJson)) {
                return new ArrayList<>(cachedRules);
            }
            ArrayList<KronoRule> parsed = parseJson(raw);
            boolean countsDirty = false;
            for (int i = 0; i < parsed.size(); i++) {
                KronoRule r = parsed.get(i);
                Integer stored = matchCountsMap.get(r.id);
                if (stored != null && stored > 0) {
                    r.matchCount = Math.max(r.matchCount, stored);
                } else if (r.matchCount > 0) {
                    matchCountsMap.put(r.id, r.matchCount);
                    countsDirty = true;
                }
            }
            if (countsDirty) {
                saveMatchCountsLocked();
            }
            cachedRules = parsed;
            cachedRawJson = raw;
            return new ArrayList<>(parsed);
        }
    }

    public static int getActiveRuleCount() {
        ArrayList<KronoRule> rules = getRules();
        int active = 0;
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).enabled) {
                active++;
            }
        }
        return active;
    }

    public static void saveRules(List<KronoRule> rules) {
        saveRulesInternal(rules, true);
    }

    private static void saveRulesInternal(List<KronoRule> rules, boolean clearDedupCache) {
        synchronized (LOCK) {
            ensureMatchCountsLoadedLocked();
            ArrayList<KronoRule> copy = new ArrayList<>();
            HashMap<String, Integer> nextCounts = new HashMap<>();
            if (rules != null) {
                for (int i = 0; i < rules.size() && copy.size() < MAX_RULES; i++) {
                    KronoRule r = rules.get(i);
                    if (r != null && !TextUtils.isEmpty(r.pattern)) {
                        Integer existingCount = matchCountsMap.get(r.id);
                        int count = Math.max(r.matchCount, existingCount != null ? existingCount : 0);
                        r.matchCount = count;
                        if (count > 0) {
                            nextCounts.put(r.id, count);
                        }
                        copy.add(r);
                    }
                }
            }
            matchCountsMap.clear();
            matchCountsMap.putAll(nextCounts);
            saveMatchCountsLocked();

            String json = serializeJson(copy);
            cachedRules = copy;
            cachedRawJson = json;
            if (clearDedupCache) {
                recentEvaluated.clear();
            }
            KronoConfig.setKronoRulesJson(json);
        }
        notifyRulesUpdated();
    }

    public static void addOrUpdateRule(KronoRule rule) {
        if (rule == null || TextUtils.isEmpty(rule.pattern) || validatePattern(rule.pattern) != null) {
            return;
        }
        ArrayList<KronoRule> list = getRules();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (TextUtils.equals(list.get(i).id, rule.id)) {
                list.set(i, rule);
                replaced = true;
                break;
            }
        }
        if (!replaced && list.size() < MAX_RULES) {
            list.add(rule);
        }
        saveRules(list);
    }

    public static void deleteRule(String id) {
        if (TextUtils.isEmpty(id)) {
            return;
        }
        ArrayList<KronoRule> list = getRules();
        boolean removed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (TextUtils.equals(list.get(i).id, id)) {
                list.remove(i);
                removed = true;
            }
        }
        if (removed) {
            saveRules(list);
        }
    }

    public static void deleteAllRules() {
        saveRules(new ArrayList<>());
    }

    public static void addTemplateRule(int templateIndex) {
        if (templateIndex == 0) {
            addOrUpdateRule(new KronoRule(
                    null,
                    LocaleController.getString(R.string.KronoRulesTemplatePromoName),
                    true,
                    SCOPE_CHANNELS,
                    "promo|giveaway|discount|sorteo|#ad|sponsored",
                    ACTION_MUTE_NOTIFICATION,
                    0
            ));
        } else if (templateIndex == 1) {
            addOrUpdateRule(new KronoRule(
                    null,
                    LocaleController.getString(R.string.KronoRulesTemplateUrgentName),
                    true,
                    SCOPE_ALL,
                    "urgent|asap|emergency|urgente|importante",
                    ACTION_LOG_HIGHLIGHT,
                    0
            ));
        } else {
            addOrUpdateRule(new KronoRule(
                    null,
                    LocaleController.getString(R.string.KronoRulesTemplateDigestName),
                    true,
                    SCOPE_CHANNELS,
                    "newsletter|daily digest|boletín|resumen diario",
                    ACTION_MARK_READ,
                    0
            ));
        }
    }

    private static void ensureLogLoadedLocked() {
        if (matchLogLoaded) {
            return;
        }
        matchLogLoaded = true;
        recentMatches.clear();
        String raw = KronoConfig.getKronoRulesMatchLogJson();
        if (TextUtils.isEmpty(raw)) {
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length() && recentMatches.size() < MAX_MATCH_LOG; i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                recentMatches.addLast(new MatchLogEntry(
                        obj.optLong("ts", System.currentTimeMillis()),
                        obj.optString("ruleId", ""),
                        obj.optString("ruleName", ""),
                        obj.optString("chatTitle", ""),
                        obj.optString("snippet", ""),
                        obj.optInt("action", ACTION_MUTE_NOTIFICATION)
                ));
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void saveMatchLogLocked() {
        try {
            JSONArray arr = new JSONArray();
            for (MatchLogEntry e : recentMatches) {
                JSONObject obj = new JSONObject();
                obj.put("ts", e.timestampMs);
                obj.put("ruleId", e.ruleId);
                obj.put("ruleName", e.ruleName);
                obj.put("chatTitle", e.chatTitle);
                obj.put("snippet", e.snippet);
                obj.put("action", e.action);
                arr.put(obj);
            }
            KronoConfig.setKronoRulesMatchLogJson(arr.toString());
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static ArrayList<MatchLogEntry> getRecentMatches() {
        KronoConfig.loadConfig();
        synchronized (LOCK) {
            ensureLogLoadedLocked();
            return new ArrayList<>(recentMatches);
        }
    }

    public static void clearRecentMatches() {
        synchronized (LOCK) {
            matchLogLoaded = true;
            recentMatches.clear();
            KronoConfig.setKronoRulesMatchLogJson("");
        }
        notifyRulesUpdated();
    }

    public static void clearMatchLog() {
        synchronized (LOCK) {
            matchLogLoaded = true;
            recentMatches.clear();
            KronoConfig.setKronoRulesMatchLogJson("");
            matchCountsLoaded = true;
            matchCountsMap.clear();
            KronoConfig.setKronoRulesMatchCountsJson("");
            if (cachedRules != null) {
                for (int i = 0; i < cachedRules.size(); i++) {
                    cachedRules.get(i).matchCount = 0;
                }
            }
            recentEvaluated.clear();
        }
        notifyRulesUpdated();
    }

    public static EvaluationResult evaluateIncomingMessage(int account, MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null || messageObject.isOut() || messageObject.isOutOwner() || messageObject.isSending() || messageObject.isSponsored()) {
            return null;
        }
        long dialogId = messageObject.getDialogId();
        if (dialogId == 0
                || DialogObject.isEncryptedDialog(dialogId)
                || KronoConfig.isDialogOrFolderHidden(account, dialogId)
                || KronoConfig.isDialogLocked(account, dialogId)) {
            return null;
        }
        String text = "";
        if (!TextUtils.isEmpty(messageObject.messageOwner.message)) {
            text = messageObject.messageOwner.message;
        } else if (messageObject.caption != null) {
            text = messageObject.caption.toString();
        }
        if (TextUtils.isEmpty(text)) {
            return null;
        }

        int msgId = messageObject.getId();
        String dedupKey = msgId > 0 ? (account + ":" + dialogId + ":" + msgId) : null;
        if (dedupKey != null) {
            synchronized (LOCK) {
                EvaluationResult cached = recentEvaluated.get(dedupKey);
                if (cached != null) {
                    return cached == NO_MATCH_SENTINEL ? null : cached;
                }
            }
        }

        ArrayList<KronoRule> rules = getRules();
        if (rules.isEmpty()) {
            return null;
        }

        boolean isChannel = false;
        boolean isGroup = false;
        boolean isPrivate = dialogId > 0;
        if (dialogId < 0) {
            TLGen_Chat chat = MessagesController.getInstance(account).getChat(-dialogId);
            if (chat != null) {
                isChannel = ChatObject.isChannel(chat) && !chat.megagroup;
                isGroup = !isChannel;
            } else {
                isGroup = true;
            }
        }

        boolean suppress = false;
        boolean markRead = false;
        String firstMatchedName = null;
        ArrayList<String> matchedRuleIds = null;
        CharSequence boundedText = text.length() > MAX_SCAN_TEXT_LENGTH
                ? text.subSequence(0, MAX_SCAN_TEXT_LENGTH)
                : text;

        for (int i = 0; i < rules.size(); i++) {
            KronoRule rule = rules.get(i);
            if (!rule.enabled) {
                continue;
            }
            if (rule.scope == SCOPE_GROUPS && !isGroup) continue;
            if (rule.scope == SCOPE_CHANNELS && !isChannel) continue;
            if (rule.scope == SCOPE_PRIVATE && !isPrivate) continue;

            Pattern p = rule.getCompiledPattern();
            if (p == null) {
                continue;
            }
            try {
                if (p.matcher(boundedText).find()) {
                    if (matchedRuleIds == null) {
                        matchedRuleIds = new ArrayList<>(2);
                    }
                    matchedRuleIds.add(rule.id);
                    if (firstMatchedName == null) {
                        firstMatchedName = rule.name;
                    }
                    if (rule.action == ACTION_MUTE_NOTIFICATION) {
                        suppress = true;
                    } else if (rule.action == ACTION_MARK_READ) {
                        suppress = true;
                        markRead = true;
                    }
                    String chatTitle = KronoAntiDeleteStore.resolveDialogTitle(account, dialogId);
                    String snippet = text.length() > 140 ? text.substring(0, 140) + "…" : text;
                    synchronized (LOCK) {
                        ensureLogLoadedLocked();
                        recentMatches.addFirst(new MatchLogEntry(System.currentTimeMillis(), rule.id, rule.name, chatTitle, snippet, rule.action));
                        while (recentMatches.size() > MAX_MATCH_LOG) {
                            recentMatches.removeLast();
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        EvaluationResult result = firstMatchedName == null ? null : new EvaluationResult(suppress, markRead, firstMatchedName);
        synchronized (LOCK) {
            if (dedupKey != null) {
                recentEvaluated.put(dedupKey, result != null ? result : NO_MATCH_SENTINEL);
            }
            if (matchedRuleIds != null) {
                ensureMatchCountsLoadedLocked();
                for (int i = 0; i < matchedRuleIds.size(); i++) {
                    String matchedId = matchedRuleIds.get(i);
                    int next = (matchCountsMap.get(matchedId) != null ? matchCountsMap.get(matchedId) : 0) + 1;
                    matchCountsMap.put(matchedId, next);
                    if (cachedRules != null) {
                        for (int j = 0; j < cachedRules.size(); j++) {
                            if (TextUtils.equals(cachedRules.get(j).id, matchedId)) {
                                cachedRules.get(j).matchCount = next;
                                break;
                            }
                        }
                    }
                }
                scheduleStatsFlushLocked();
            }
        }
        if (matchedRuleIds != null) {
            notifyRulesUpdated();
        }
        return result;
    }

    private static void notifyRulesUpdated() {
        AndroidUtilities.runOnUIThread(() -> {
            for (int acc = 0; acc < UserConfig.MAX_ACCOUNT_COUNT; acc++) {
                if (UserConfig.getInstance(acc).isClientActivated()) {
                    NotificationCenter.getInstance(acc).postNotificationName(NotificationCenter.kronoRulesUpdated);
                }
            }
        });
    }

    public static String getScopeLabel(int scope) {
        switch (scope) {
            case SCOPE_GROUPS:
                return LocaleController.getString(R.string.KronoRulesScopeGroups);
            case SCOPE_CHANNELS:
                return LocaleController.getString(R.string.KronoRulesScopeChannels);
            case SCOPE_PRIVATE:
                return LocaleController.getString(R.string.KronoRulesScopePrivate);
            case SCOPE_ALL:
            default:
                return LocaleController.getString(R.string.KronoRulesScopeAll);
        }
    }

    public static String getActionLabel(int action) {
        switch (action) {
            case ACTION_MARK_READ:
                return LocaleController.getString(R.string.KronoRulesActionMarkRead);
            case ACTION_LOG_HIGHLIGHT:
                return LocaleController.getString(R.string.KronoRulesActionHighlight);
            case ACTION_MUTE_NOTIFICATION:
            default:
                return LocaleController.getString(R.string.KronoRulesActionMute);
        }
    }

    private static ArrayList<KronoRule> parseJson(String raw) {
        ArrayList<KronoRule> out = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length() && out.size() < MAX_RULES; i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                String pattern = obj.optString("pattern", "").trim();
                if (TextUtils.isEmpty(pattern)) continue;
                out.add(new KronoRule(
                        obj.optString("id", ""),
                        obj.optString("name", pattern),
                        obj.optBoolean("enabled", true),
                        obj.optInt("scope", SCOPE_ALL),
                        pattern,
                        obj.optInt("action", ACTION_MUTE_NOTIFICATION),
                        obj.optInt("matchCount", 0)
                ));
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return out;
    }

    private static String serializeJson(List<KronoRule> rules) {
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < rules.size(); i++) {
                KronoRule r = rules.get(i);
                JSONObject obj = new JSONObject();
                obj.put("id", r.id);
                obj.put("name", r.name);
                obj.put("enabled", r.enabled);
                obj.put("scope", r.scope);
                obj.put("pattern", r.pattern);
                obj.put("action", r.action);
                arr.put(obj);
            }
            return arr.toString();
        } catch (Throwable e) {
            FileLog.e(e);
            return "";
        }
    }
}
