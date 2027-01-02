package org.telegram.messenger;

import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.TextStyleSpan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Advanced content & Regex filter manager for KronoGram.
 * Supports plain keywords, /regex/ (or regex:...) rules, optional @chatId: scoping,
 * and three actions: Spoiler, Collapse (tap to reveal), or Hide.
 */
public final class KronoContentFilterManager {

    public static final int MODE_SPOILER = 0;
    public static final int MODE_COLLAPSE = 1;
    public static final int MODE_HIDE = 2;

    public static final int SCOPE_ALL = 0;
    public static final int SCOPE_CHANNELS = 1;

    private static final int MAX_RULES = 64;
    private static final int MAX_PATTERN_LENGTH = 256;
    private static final int MAX_SCAN_TEXT_LENGTH = 4096;

    // Heuristic guard against catastrophic backtracking (nested quantifiers, quantified alternations, backreferences, overlapping wildcards)
    private static final Pattern DANGEROUS_NESTED_QUANTIFIER = Pattern.compile("\\([^)]*[+*?][^)]*\\)[+*?]|\\([^)]*\\{[^}]*\\}[^)]*\\)[+*?]");
    private static final Pattern DANGEROUS_BACKREF_QUANTIFIER = Pattern.compile("\\\\[1-9]\\s*(?:[+*?]|\\{)");
    private static final Pattern DANGEROUS_ADJACENT_WILDCARDS = Pattern.compile("(?:\\.[+*]|\\\\[wWsSdD][+*]|\\[[^\\]]+\\][+*])\\s*(?:\\.[+*]|\\\\[wWsSdD][+*]|\\[[^\\]]+\\][+*])");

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

    public static final class Rule {
        public final String rawLine;
        public final long scopedDialogId; // 0 = global
        public final boolean isRegex;
        public final Pattern pattern;

        Rule(String rawLine, long scopedDialogId, boolean isRegex, Pattern pattern) {
            this.rawLine = rawLine;
            this.scopedDialogId = scopedDialogId;
            this.isRegex = isRegex;
            this.pattern = pattern;
        }

        boolean appliesTo(long dialogId) {
            if (scopedDialogId == 0) {
                return true;
            }
            return dialogId != 0 && (dialogId == scopedDialogId || Math.abs(dialogId) == Math.abs(scopedDialogId));
        }
    }

    public static final class ValidationResult {
        public final int validCount;
        public final ArrayList<String> errors;

        ValidationResult(int validCount, ArrayList<String> errors) {
            this.validCount = validCount;
            this.errors = errors;
        }
    }

    private static final class FilterSnapshot {
        final String rawSource;
        final List<Rule> rules;

        FilterSnapshot(String rawSource, List<Rule> rules) {
            this.rawSource = rawSource;
            this.rules = rules;
        }
    }

    private static final int MAX_REVEALED_CACHE = 512;
    private static volatile FilterSnapshot cachedSnapshot = new FilterSnapshot(null, Collections.emptyList());
    private static final java.util.concurrent.atomic.AtomicInteger sessionMatchCounter = new java.util.concurrent.atomic.AtomicInteger(0);
    private static final java.util.LinkedHashMap<String, Boolean> revealedCollapsedMessages =
            new java.util.LinkedHashMap<String, Boolean>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Boolean> eldest) {
                    return size() > MAX_REVEALED_CACHE;
                }
            };

    public static final String PRESET_CRYPTO_SPAM = "/(airdrop|giveaway|free\\s+crypto|usdt\\s+bonus|100x|pump\\s+signal|t\\.me\\/\\+[a-z0-9_-]+)/i";
    public static final String PRESET_PROMO_LINKS = "/(https?:\\/\\/\\S+|t\\.me\\/\\S+|#\\s*(ad|promo|sponsored|publi))/i";
    public static final String PRESET_PHONE_INVITES = "/(\\+?\\d[\\d\\s\\-()]{8,}|t\\.me\\/joinchat|wa\\.me\\/)/";
    public static final String PRESET_ALL_CAPS = "/^[A-ZÁÉÍÓÚÑ0-9\\s!?.,]{18,}$/c";

    private KronoContentFilterManager() {
    }

    public static int getSessionMatchCount() {
        return sessionMatchCounter.get();
    }

    public static String appendRuleLine(String existingRaw, String newRule) {
        if (TextUtils.isEmpty(newRule)) {
            return existingRaw != null ? existingRaw : "";
        }
        String candidate = newRule.trim();
        if (candidate.isEmpty()) {
            return existingRaw != null ? existingRaw : "";
        }
        String base = existingRaw != null ? existingRaw.trim() : "";
        if (base.isEmpty()) {
            return candidate;
        }
        String[] existingLines = base.split("\\r?\\n");
        for (String existingLine : existingLines) {
            if (existingLine != null && existingLine.trim().equals(candidate)) {
                return base;
            }
        }
        return base + "\n" + candidate;
    }

    public static String mergeImportedRules(String existingRaw, String importedRaw) {
        if (TextUtils.isEmpty(importedRaw)) {
            return existingRaw != null ? existingRaw : "";
        }
        String current = existingRaw != null ? existingRaw.trim() : "";
        String[] lines = importedRaw.split("\\r?\\n");
        for (String line : lines) {
            if (line == null) continue;
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            current = appendRuleLine(current, trimmed);
        }
        return current;
    }

    public static void invalidateCache() {
        cachedSnapshot = new FilterSnapshot(null, Collections.emptyList());
    }

    public static void clearRevealedMessages() {
        synchronized (revealedCollapsedMessages) {
            revealedCollapsedMessages.clear();
        }
    }

    private static String makeMessageKey(long dialogId, int messageId) {
        return dialogId + "_" + messageId;
    }

    public static boolean isMessageRevealed(long dialogId, int messageId) {
        synchronized (revealedCollapsedMessages) {
            return Boolean.TRUE.equals(revealedCollapsedMessages.get(makeMessageKey(dialogId, messageId)));
        }
    }

    public static void setMessageRevealed(long dialogId, int messageId, boolean revealed) {
        String key = makeMessageKey(dialogId, messageId);
        synchronized (revealedCollapsedMessages) {
            if (revealed) {
                revealedCollapsedMessages.put(key, Boolean.TRUE);
            } else {
                revealedCollapsedMessages.remove(key);
            }
        }
    }

    public static List<Rule> getCompiledRules() {
        KronoConfig.loadConfig();
        String raw = KronoConfig.spoilerWordsRaw;
        if (TextUtils.isEmpty(raw)) {
            FilterSnapshot empty = new FilterSnapshot("", Collections.emptyList());
            cachedSnapshot = empty;
            return empty.rules;
        }
        FilterSnapshot snapshot = cachedSnapshot;
        if (snapshot != null && raw.equals(snapshot.rawSource)) {
            return snapshot.rules;
        }
        ArrayList<Rule> parsed = parseRulesInternal(raw, null);
        List<Rule> unmodifiable = Collections.unmodifiableList(parsed);
        cachedSnapshot = new FilterSnapshot(raw, unmodifiable);
        return unmodifiable;
    }

    public static int getActiveRuleCount() {
        return getCompiledRules().size();
    }

    public static ValidationResult validateRules(String raw) {
        ArrayList<String> errors = new ArrayList<>();
        ArrayList<Rule> rules = parseRulesInternal(raw, errors);
        return new ValidationResult(rules.size(), errors);
    }

    public static boolean testSampleText(String raw, String sampleText) {
        if (TextUtils.isEmpty(raw) || TextUtils.isEmpty(sampleText)) {
            return false;
        }
        ArrayList<Rule> rules = parseRulesInternal(raw, null);
        CharSequence bounded = sampleText.length() > MAX_SCAN_TEXT_LENGTH
                ? sampleText.subSequence(0, MAX_SCAN_TEXT_LENGTH)
                : sampleText;
        for (int i = 0; i < rules.size(); i++) {
            try {
                if (rules.get(i).pattern.matcher(bounded).find()) {
                    return true;
                }
            } catch (Throwable ignore) {
            }
        }
        return false;
    }

    private static ArrayList<Rule> parseRulesInternal(String raw, ArrayList<String> errorsOut) {
        ArrayList<Rule> result = new ArrayList<>();
        if (TextUtils.isEmpty(raw)) {
            return result;
        }
        // Support both newline-separated rules (preferred for regex) and comma-separated legacy words
        // Only split on commas when the line doesn't look like a regex (/.../ or regex:...)
        String[] lines = raw.split("\\r?\\n");
        for (String lineRaw : lines) {
            if (result.size() >= MAX_RULES) {
                break;
            }
            if (lineRaw == null) {
                continue;
            }
            String trimmedLine = lineRaw.trim();
            if (trimmedLine.isEmpty() || trimmedLine.startsWith("#")) {
                continue;
            }
            boolean looksLikeRegexOrScoped = trimmedLine.startsWith("/") || trimmedLine.startsWith("regex:") || trimmedLine.startsWith("@");
            if (!looksLikeRegexOrScoped && trimmedLine.contains(",")) {
                String[] parts = trimmedLine.split(",");
                for (String part : parts) {
                    if (result.size() >= MAX_RULES) {
                        break;
                    }
                    parseSingleToken(part.trim(), result, errorsOut);
                }
            } else {
                parseSingleToken(trimmedLine, result, errorsOut);
            }
        }
        return result;
    }

    private static void parseSingleToken(String token, ArrayList<Rule> out, ArrayList<String> errorsOut) {
        if (TextUtils.isEmpty(token)) {
            return;
        }
        String work = token;
        long scopedDialogId = 0;
        if (work.startsWith("@")) {
            int colonIdx = work.indexOf(':');
            if (colonIdx > 1) {
                String idPart = work.substring(1, colonIdx).trim();
                try {
                    scopedDialogId = Long.parseLong(idPart);
                    work = work.substring(colonIdx + 1).trim();
                } catch (NumberFormatException ignore) {
                    // Not a numeric @chatId prefix; treat entire token as normal word/pattern
                }
            }
        }
        if (TextUtils.isEmpty(work)) {
            return;
        }
        boolean isRegex = false;
        String patternBody = work;
        int flags = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        if (work.startsWith("regex:")) {
            isRegex = true;
            patternBody = work.substring("regex:".length()).trim();
        } else if (work.startsWith("/") && work.length() >= 3) {
            int lastSlash = work.lastIndexOf('/');
            if (lastSlash > 0) {
                isRegex = true;
                patternBody = work.substring(1, lastSlash);
                String flagStr = work.substring(lastSlash + 1);
                if (flagStr.contains("s")) {
                    flags |= Pattern.DOTALL;
                }
                if (flagStr.contains("m")) {
                    flags |= Pattern.MULTILINE;
                }
                if (flagStr.contains("c")) {
                    flags &= ~Pattern.CASE_INSENSITIVE;
                }
            }
        }
        if (TextUtils.isEmpty(patternBody)) {
            return;
        }
        if (patternBody.length() > MAX_PATTERN_LENGTH) {
            if (errorsOut != null) {
                errorsOut.add(token + " (max " + MAX_PATTERN_LENGTH + " chars)");
            }
            return;
        }
        if (isRegex && isUnsafeRegex(patternBody)) {
            if (errorsOut != null) {
                errorsOut.add(token + " (unsafe nested quantifier)");
            }
            return;
        }
        try {
            Pattern compiled = isRegex
                    ? Pattern.compile(patternBody, flags)
                    : Pattern.compile(Pattern.quote(patternBody), flags);
            out.add(new Rule(token, scopedDialogId, isRegex, compiled));
        } catch (PatternSyntaxException e) {
            if (errorsOut != null) {
                errorsOut.add(token + ": " + e.getDescription());
            }
        }
    }

    private static boolean isScopeAllowed(boolean isChannel, long dialogId) {
        if (KronoConfig.contentFilterScope == SCOPE_CHANNELS) {
            return isChannel;
        }
        return true;
    }

    public static boolean matchesText(CharSequence text, long dialogId, boolean isChannel) {
        KronoConfig.loadConfig();
        if (!KronoConfig.spoilerWordsEnabled || TextUtils.isEmpty(text)) {
            return false;
        }
        if (!isScopeAllowed(isChannel, dialogId)) {
            return false;
        }
        List<Rule> rules = getCompiledRules();
        if (rules.isEmpty()) {
            return false;
        }
        CharSequence bounded = text.length() > MAX_SCAN_TEXT_LENGTH
                ? text.subSequence(0, MAX_SCAN_TEXT_LENGTH)
                : text;
        for (int i = 0, n = rules.size(); i < n; i++) {
            Rule r = rules.get(i);
            if (!r.appliesTo(dialogId)) {
                continue;
            }
            try {
                if (r.pattern.matcher(bounded).find()) {
                    sessionMatchCounter.incrementAndGet();
                    return true;
                }
            } catch (Throwable ignore) {
            }
        }
        return false;
    }

    public static boolean shouldHideMessage(MessageObject msg, boolean isChannel) {
        KronoConfig.loadConfig();
        if (!KronoConfig.spoilerWordsEnabled || KronoConfig.contentFilterMode != MODE_HIDE) {
            return false;
        }
        if (msg == null || msg.messageOwner == null || msg.isOutOwner()) {
            return false;
        }
        if (msg.messageOwner instanceof TLRPC.TL_messageService) {
            return false;
        }
        String rawText = msg.messageOwner.message;
        if (TextUtils.isEmpty(rawText)) {
            return false;
        }
        return matchesText(rawText, msg.getDialogId(), isChannel);
    }

    public static boolean shouldCollapseMessage(MessageObject msg, boolean isChannel) {
        KronoConfig.loadConfig();
        if (!KronoConfig.spoilerWordsEnabled || KronoConfig.contentFilterMode != MODE_COLLAPSE) {
            return false;
        }
        if (msg == null || msg.messageOwner == null || msg.isOutOwner()) {
            return false;
        }
        if (msg.messageOwner instanceof TLRPC.TL_messageService) {
            return false;
        }
        long did = msg.getDialogId();
        if (isMessageRevealed(did, msg.getId())) {
            return false;
        }
        String rawText = msg.messageOwner.message;
        if (TextUtils.isEmpty(rawText)) {
            return false;
        }
        return matchesText(rawText, did, isChannel);
    }

    public static CharSequence createCollapsedPlaceholder() {
        SpannableStringBuilder ssb = new SpannableStringBuilder(LocaleController.getString(R.string.KronoFilterCollapsedPlaceholder));
        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
        run.flags |= TextStyleSpan.FLAG_STYLE_ITALIC;
        ssb.setSpan(new TextStyleSpan(run), 0, ssb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return ssb;
    }

    public static void applySpoilerFilterIfNeeded(CharSequence text, ArrayList<TLRPC.MessageEntity> entities, long dialogId, boolean isChannel) {
        KronoConfig.loadConfig();
        if (!KronoConfig.spoilerWordsEnabled || KronoConfig.contentFilterMode != MODE_SPOILER || TextUtils.isEmpty(text)) {
            return;
        }
        if (!isScopeAllowed(isChannel, dialogId)) {
            return;
        }
        List<Rule> rules = getCompiledRules();
        if (rules.isEmpty()) {
            return;
        }
        CharSequence bounded = text.length() > MAX_SCAN_TEXT_LENGTH
                ? text.subSequence(0, MAX_SCAN_TEXT_LENGTH)
                : text;
        for (int rIdx = 0, n = rules.size(); rIdx < n; rIdx++) {
            Rule rule = rules.get(rIdx);
            if (!rule.appliesTo(dialogId)) {
                continue;
            }
            Matcher matcher;
            try {
                matcher = rule.pattern.matcher(bounded);
            } catch (Throwable ignore) {
                continue;
            }
            int matchCount = 0;
            while (matcher.find() && matchCount < 64) {
                matchCount++;
                int index = matcher.start();
                int len = matcher.end() - index;
                if (len <= 0) {
                    continue;
                }
                if (entities != null) {
                    boolean alreadyEntity = false;
                    for (int i = 0; i < entities.size(); i++) {
                        TLRPC.MessageEntity existing = entities.get(i);
                        if (existing instanceof TLRPC.TL_messageEntitySpoiler
                                && existing.offset <= index
                                && existing.offset + existing.length >= index + len) {
                            alreadyEntity = true;
                            break;
                        }
                    }
                    if (!alreadyEntity) {
                        TLRPC.TL_messageEntitySpoiler spoiler = new TLRPC.TL_messageEntitySpoiler();
                        spoiler.offset = index;
                        spoiler.length = len;
                        entities.add(spoiler);
                    }
                }
                if (text instanceof Spannable) {
                    Spannable spannable = (Spannable) text;
                    TextStyleSpan[] existingSpans = spannable.getSpans(index, index + len, TextStyleSpan.class);
                    boolean alreadySpanned = false;
                    if (existingSpans != null) {
                        for (TextStyleSpan span : existingSpans) {
                            if (span != null && span.isSpoiler()
                                    && spannable.getSpanStart(span) <= index
                                    && spannable.getSpanEnd(span) >= index + len) {
                                alreadySpanned = true;
                                break;
                            }
                        }
                    }
                    if (!alreadySpanned) {
                        TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
                        run.flags |= TextStyleSpan.FLAG_STYLE_SPOILER;
                        spannable.setSpan(new TextStyleSpan(run), index, index + len, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            }
        }
    }
}
