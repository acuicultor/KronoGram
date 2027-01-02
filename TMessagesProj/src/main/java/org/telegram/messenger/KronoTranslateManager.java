package org.telegram.messenger;

import android.net.Uri;
import android.text.TextUtils;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.utils.proxy.ProxySettings;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

public final class KronoTranslateManager {

    private static final int MAX_TRANSLATE_RESPONSE_CHARS = 256 * 1024;
    private static final int MAX_CACHE_ENTRIES = 256;
    private static final int MAX_CACHEABLE_TEXT_LENGTH = 4096;

    private static final LruCache<String, String> TRANSLATION_CACHE = new LruCache<>(MAX_CACHE_ENTRIES);

    private static final ExecutorService TRANSLATION_EXECUTOR =
            Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "KronoTranslate");
                t.setDaemon(true);
                return t;
            });

    private static volatile boolean socksAuthenticatorInstalled = false;

    private KronoTranslateManager() {
    }

    public static void clearCache() {
        TRANSLATION_CACHE.evictAll();
    }

    /**
     * Opens an HttpURLConnection honoring Telegram's active SOCKS5 proxy when configured.
     * MTProto / Web proxies are Telegram-protocol-specific and fall back safely to direct HTTPS.
     */
    public static HttpURLConnection openProxiedConnection(String urlStr) throws IOException {
        URL url = new URL(urlStr);
        try {
            if (SharedConfig.isProxyEnabled()) {
                SharedConfig.ProxyInfo proxyInfo = SharedConfig.currentProxy;
                if (proxyInfo != null && proxyInfo.settings != null) {
                    ProxySettings settings = proxyInfo.settings;
                    if (settings.getType() == ProxySettings.Type.SOCKS5 && settings.isValid()) {
                        if (!TextUtils.isEmpty(settings.getUser()) || !TextUtils.isEmpty(settings.getPassword())) {
                            ensureSocksAuthenticatorInstalled();
                        }
                        Proxy socksProxy = new Proxy(
                                Proxy.Type.SOCKS,
                                InetSocketAddress.createUnresolved(settings.getAddress(), settings.getPort())
                        );
                        return (HttpURLConnection) url.openConnection(socksProxy);
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return (HttpURLConnection) url.openConnection();
    }

    public static void ensureSocksAuthenticatorInstalled() {
        if (socksAuthenticatorInstalled) {
            return;
        }
        synchronized (KronoTranslateManager.class) {
            if (socksAuthenticatorInstalled) {
                return;
            }
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    if (getRequestorType() == RequestorType.PROXY && SharedConfig.isProxyEnabled()) {
                        SharedConfig.ProxyInfo proxyInfo = SharedConfig.currentProxy;
                        if (proxyInfo != null && proxyInfo.settings != null
                                && proxyInfo.settings.getType() == ProxySettings.Type.SOCKS5) {
                            String host = getRequestingHost();
                            int port = getRequestingPort();
                            String expectedHost = proxyInfo.settings.getAddress();
                            int expectedPort = proxyInfo.settings.getPort();
                            if (!TextUtils.isEmpty(host)
                                    && !TextUtils.isEmpty(expectedHost)
                                    && host.equalsIgnoreCase(expectedHost)
                                    && port > 0
                                    && port == expectedPort) {
                                String user = proxyInfo.settings.getUser();
                                String pass = proxyInfo.settings.getPassword();
                                if (!TextUtils.isEmpty(user) || !TextUtils.isEmpty(pass)) {
                                    return new PasswordAuthentication(
                                            user != null ? user : "",
                                            pass != null ? pass.toCharArray() : new char[0]
                                    );
                                }
                            }
                        }
                    }
                    return null;
                }
            });
            socksAuthenticatorInstalled = true;
        }
    }

    public static final String[] OUTGOING_LANG_CODES = new String[]{
            "en", "es", "fr", "de", "it", "pt", "ru", "ja", "ko", "zh-CN", "ar", "uk", "pl", "tr", "hi", "nl", "ca"
    };

    public static String getOutgoingLanguageDisplayName(String code) {
        if (TextUtils.isEmpty(code)) {
            code = "en";
        }
        try {
            Locale appLocale = LocaleController.getInstance().getCurrentLocale();
            if (appLocale == null) {
                appLocale = Locale.getDefault();
            }
            Locale target = Locale.forLanguageTag(code);
            String name = target.getDisplayName(appLocale);
            if (!TextUtils.isEmpty(name) && !name.equalsIgnoreCase(code)) {
                return name.substring(0, 1).toUpperCase(appLocale) + name.substring(1);
            }
        } catch (Throwable ignore) {
        }
        return code.toUpperCase(Locale.US);
    }

    public static String translateTextSync(String text, String toLang) {
        return translateTextSync(text, "auto", toLang, true);
    }

    public static String translateTextSync(String text, String fromLang, String toLang) {
        return translateTextSync(text, fromLang, toLang, true);
    }

    public static String translateTextSync(String text, String fromLang, String toLang, boolean allowDual) {
        if (TextUtils.isEmpty(text)) {
            return text;
        }
        KronoConfig.loadConfig();
        String sl = (TextUtils.isEmpty(fromLang) || "und".equalsIgnoreCase(fromLang)) ? "auto" : fromLang;
        String tl = TextUtils.isEmpty(toLang) ? "es" : toLang;
        int provider = KronoConfig.translationProvider;
        boolean useDual = allowDual && KronoConfig.translationDualMode;
        String glossary = KronoConfig.translationGlossaryTerms != null ? KronoConfig.translationGlossaryTerms : "";
        String cacheKey = text.length() <= MAX_CACHEABLE_TEXT_LENGTH
                ? (provider + "|" + sl + "|" + tl + "|" + (useDual ? "1" : "0") + "|" + hashGlossary(glossary) + "|" + text)
                : null;
        if (cacheKey != null) {
            String cached = TRANSLATION_CACHE.get(cacheKey);
            if (!TextUtils.isEmpty(cached)) {
                return cached;
            }
        }
        try {
            List<String> protectedTokens = new ArrayList<>();
            String prepared = protectGlossaryTerms(text, glossary, protectedTokens);

            String result = null;
            if (provider == KronoConfig.TRANSLATE_PROVIDER_LINGVA) {
                result = translateWithLingvaChunked(prepared, sl, tl);
            } else if (provider == KronoConfig.TRANSLATE_PROVIDER_YANDEX) {
                result = translateWithYandex(prepared, sl, tl);
            } else {
                result = translateWithGoogleGtx(prepared, sl, tl);
            }
            if (!TextUtils.isEmpty(result)) {
                result = restoreGlossaryTerms(result, protectedTokens);
                if (useDual && !result.trim().equalsIgnoreCase(text.trim())) {
                    result = result + "\n───\n" + text;
                }
                if (cacheKey != null) {
                    TRANSLATION_CACHE.put(cacheKey, result);
                }
            }
            return result;
        } catch (Exception e) {
            FileLog.e(e);
        }
        return null;
    }

    private static final class CompiledGlossary {
        final String raw;
        final String hash;
        final List<Pattern> patterns;

        CompiledGlossary(String raw, String hash, List<Pattern> patterns) {
            this.raw = raw;
            this.hash = hash;
            this.patterns = patterns;
        }
    }

    private static volatile CompiledGlossary cachedGlossary;
    private static final Pattern GLOSSARY_RESTORE_PATTERN = Pattern.compile("(?i)KGT\\s*(\\d+)\\s*Z");

    private static CompiledGlossary getCompiledGlossary(String glossaryRaw) {
        if (TextUtils.isEmpty(glossaryRaw)) {
            return null;
        }
        CompiledGlossary cur = cachedGlossary;
        if (cur != null && glossaryRaw.equals(cur.raw)) {
            return cur;
        }
        String hash;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(glossaryRaw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8 && i < digest.length; i++) {
                sb.append(String.format(Locale.US, "%02x", digest[i] & 0xFF));
            }
            hash = sb.toString();
        } catch (Throwable t) {
            hash = String.valueOf(glossaryRaw.hashCode());
        }
        String[] parts = glossaryRaw.split("[,;\\n\\r]+");
        List<String> terms = new ArrayList<>();
        for (String p : parts) {
            String t = p.trim();
            if (t.length() >= 2 && terms.size() < 40) {
                terms.add(t);
            }
        }
        Collections.sort(terms, (a, b) -> Integer.compare(b.length(), a.length()));
        List<Pattern> patterns = new ArrayList<>(terms.size());
        for (String term : terms) {
            try {
                patterns.add(Pattern.compile("(?iu)(?<!\\p{L})" + Pattern.quote(term) + "(?!\\p{L})"));
            } catch (Throwable ignore) {
            }
        }
        CompiledGlossary built = new CompiledGlossary(glossaryRaw, hash, patterns);
        cachedGlossary = built;
        return built;
    }

    private static String hashGlossary(String glossary) {
        CompiledGlossary compiled = getCompiledGlossary(glossary);
        return compiled != null ? compiled.hash : "0";
    }

    private static String protectGlossaryTerms(String input, String glossaryRaw, List<String> outOriginals) {
        if (TextUtils.isEmpty(input) || TextUtils.isEmpty(glossaryRaw)) {
            return input;
        }
        CompiledGlossary compiled = getCompiledGlossary(glossaryRaw);
        if (compiled == null || compiled.patterns.isEmpty()) {
            return input;
        }
        String current = input;
        for (int i = 0; i < compiled.patterns.size(); i++) {
            try {
                Matcher matcher = compiled.patterns.get(i).matcher(current);
                StringBuffer sb = new StringBuffer();
                boolean found = false;
                while (matcher.find()) {
                    int idx = outOriginals.size();
                    outOriginals.add(matcher.group());
                    matcher.appendReplacement(sb, Matcher.quoteReplacement("KGT" + idx + "Z"));
                    found = true;
                }
                if (found) {
                    matcher.appendTail(sb);
                    current = sb.toString();
                }
            } catch (Throwable ignore) {
            }
        }
        return current;
    }

    private static String restoreGlossaryTerms(String translated, List<String> originals) {
        if (TextUtils.isEmpty(translated) || originals == null || originals.isEmpty()) {
            return translated;
        }
        Matcher matcher = GLOSSARY_RESTORE_PATTERN.matcher(translated);
        StringBuffer sb = new StringBuffer(translated.length());
        boolean found = false;
        while (matcher.find()) {
            try {
                int idx = Integer.parseInt(matcher.group(1));
                if (idx >= 0 && idx < originals.size()) {
                    matcher.appendReplacement(sb, Matcher.quoteReplacement(originals.get(idx)));
                    found = true;
                    continue;
                }
            } catch (Throwable ignore) {
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group(0)));
        }
        if (!found) {
            return translated;
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    public static void translateWithSelectedEngine(String text, boolean isUrlEncoded, String fromLng, String toLng, Utilities.Callback2<String, Boolean> done) {
        if (done == null) {
            return;
        }
        TRANSLATION_EXECUTOR.execute(() -> {
            String rawText = text;
            if (isUrlEncoded && rawText != null) {
                try {
                    rawText = Uri.decode(rawText);
                } catch (Exception ignored) {
                }
            }
            String result = translateTextSync(rawText, fromLng, toLng, true);
            AndroidUtilities.runOnUIThread(() -> done.run(result, false));
        });
    }

    public static void showOutgoingTranslateDialog(
            BaseFragment fragment,
            int account,
            long dialogId,
            String originalText,
            Utilities.Callback<String> onApply
    ) {
        if (fragment == null || fragment.getParentActivity() == null || TextUtils.isEmpty(originalText) || onApply == null) {
            return;
        }
        final String currentLang = KronoConfig.getChatOutgoingTranslateLang(account, dialogId);
        final String langLabel = getOutgoingLanguageDisplayName(currentLang);
        CharSequence[] items = new CharSequence[]{
                LocaleController.formatString(R.string.KronoTranslateOutgoingQuick, langLabel),
                LocaleController.formatString(R.string.KronoTranslateOutgoingDual, langLabel),
                LocaleController.getString(R.string.KronoTranslateOutgoingPickLang)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoTranslateOutgoingTitle));
        builder.setItems(items, (dialog, which) -> {
            dialog.dismiss();
            if (which == 0) {
                runOutgoingTranslate(fragment, originalText, currentLang, false, onApply);
            } else if (which == 1) {
                runOutgoingTranslate(fragment, originalText, currentLang, true, onApply);
            } else {
                showOutgoingLanguagePicker(fragment, account, dialogId, originalText, onApply);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    public static void showOutgoingLanguagePicker(
            BaseFragment fragment,
            int account,
            long dialogId,
            String originalText,
            Utilities.Callback<String> onApply
    ) {
        if (fragment == null || fragment.getParentActivity() == null || TextUtils.isEmpty(originalText) || onApply == null) {
            return;
        }
        final String currentLang = KronoConfig.getChatOutgoingTranslateLang(account, dialogId);
        final CharSequence[] labels = new CharSequence[OUTGOING_LANG_CODES.length];
        for (int i = 0; i < OUTGOING_LANG_CODES.length; i++) {
            String code = OUTGOING_LANG_CODES[i];
            labels[i] = (code.equalsIgnoreCase(currentLang) ? "✓ " : "") + getOutgoingLanguageDisplayName(code);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoTranslateOutgoingPickLang));
        builder.setItems(labels, (dialog, which) -> {
            dialog.dismiss();
            String picked = OUTGOING_LANG_CODES[which];
            KronoConfig.setChatOutgoingTranslateLang(account, dialogId, picked);
            runOutgoingTranslate(fragment, originalText, picked, false, onApply);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    public static void runOutgoingTranslate(
            BaseFragment fragment,
            String originalText,
            String targetLang,
            boolean dualMode,
            Utilities.Callback<String> onApply
    ) {
        if (TextUtils.isEmpty(originalText) || onApply == null) {
            return;
        }
        if (fragment != null && BulletinFactory.canShowBulletin(fragment)) {
            BulletinFactory.of(fragment).createSimpleBulletin(
                    R.drawable.msg_translate,
                    LocaleController.formatString(R.string.KronoTranslateOutgoingWorking, getOutgoingLanguageDisplayName(targetLang))
            ).show();
        }
        TRANSLATION_EXECUTOR.execute(() -> {
            String translated = translateTextSync(originalText, "auto", targetLang, false);
            AndroidUtilities.runOnUIThread(() -> {
                if (fragment != null) {
                    android.app.Activity parent = fragment.getParentActivity();
                    if (parent == null || parent.isFinishing() || parent.isDestroyed()) {
                        return;
                    }
                }
                if (TextUtils.isEmpty(translated)) {
                    if (fragment != null && BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createSimpleBulletin(
                                R.drawable.msg_info,
                                LocaleController.getString(R.string.KronoTranslateOutgoingError)
                        ).show();
                    }
                    return;
                }
                String finalOut = dualMode && !translated.trim().equalsIgnoreCase(originalText.trim())
                        ? (originalText.trim() + "\n───\n" + translated.trim())
                        : translated.trim();
                onApply.run(finalOut);
            });
        });
    }

    private static String translateWithLingvaChunked(String text, String sl, String tl) {
        final int maxChunk = 450;
        StringBuilder combined = new StringBuilder();
        int pos = 0;
        while (pos < text.length()) {
            int end = Math.min(text.length(), pos + maxChunk);
            if (end < text.length()) {
                int split = text.lastIndexOf('\n', end);
                if (split <= pos) split = text.lastIndexOf(' ', end);
                if (split > pos) {
                    end = split + 1;
                } else if (end > pos + 1 && Character.isHighSurrogate(text.charAt(end - 1))) {
                    end--;
                }
            }
            String chunk = text.substring(pos, end);
            pos = end;
            String currentUrl = "https://lingva.ml/api/v1/" + Uri.encode(sl) + "/" + Uri.encode(tl) + "/" + Uri.encode(chunk);
            boolean chunkOk = false;
            for (int hop = 0; hop < 3; hop++) {
                HttpURLConnection conn = null;
                try {
                    conn = openProxiedConnection(currentUrl);
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                    int code = conn.getResponseCode();
                    if (code == 200) {
                        String bodyStr = readBoundedUtf8Response(conn.getInputStream());
                        JSONObject obj = new JSONObject(bodyStr);
                        if (obj.has("translation")) {
                            combined.append(obj.getString("translation"));
                            chunkOk = true;
                        }
                        break;
                    }
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = conn.getHeaderField("Location");
                        if (TextUtils.isEmpty(loc)) {
                            break;
                        }
                        URL resolved = new URL(new URL(currentUrl), loc);
                        if (!"https".equalsIgnoreCase(resolved.getProtocol())
                                || KronoAiManager.isLocalHost(resolved.getHost())) {
                            break;
                        }
                        currentUrl = resolved.toString();
                        continue;
                    }
                    break;
                } catch (Exception e) {
                    FileLog.e(e);
                    break;
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
            if (!chunkOk) {
                return null;
            }
        }
        return combined.length() > 0 ? combined.toString() : null;
    }

    private static String translateWithYandex(String text, String sl, String tl) {
        HttpURLConnection conn = null;
        try {
            String langPair = "auto".equalsIgnoreCase(sl) ? tl : (sl + "-" + tl);
            String urlStr = "https://translate.yandex.net/api/v1/tr.json/translate?srv=android&lang=" + URLEncoder.encode(langPair, "UTF-8");
            conn = openProxiedConnection(urlStr);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            byte[] body = ("text=" + URLEncoder.encode(text, "UTF-8")).getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }
            if (conn.getResponseCode() == 200) {
                String bodyStr = readBoundedUtf8Response(conn.getInputStream());
                JSONObject obj = new JSONObject(bodyStr);
                JSONArray texts = obj.optJSONArray("text");
                if (texts != null && texts.length() > 0) {
                    StringBuilder out = new StringBuilder();
                    for (int i = 0; i < texts.length(); i++) {
                        out.append(texts.optString(i, ""));
                    }
                    if (out.length() > 0) {
                        return out.toString();
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }

    private static String translateWithGoogleGtx(String text, String sl, String tl) throws Exception {
        final int maxChunk = 1200;
        StringBuilder combined = new StringBuilder();
        int pos = 0;
        while (pos < text.length()) {
            int end = Math.min(text.length(), pos + maxChunk);
            if (end < text.length()) {
                int split = text.lastIndexOf('\n', end);
                if (split <= pos) split = text.lastIndexOf(' ', end);
                if (split > pos) {
                    end = split + 1;
                } else if (end > pos + 1 && Character.isHighSurrogate(text.charAt(end - 1))) {
                    end--;
                }
            }
            String chunk = text.substring(pos, end);
            pos = end;
            String chunkResult = translateSingleChunkWithGoogleGtx(chunk, sl, tl);
            if (chunkResult == null) {
                return null;
            }
            combined.append(chunkResult);
        }
        return combined.length() > 0 ? combined.toString() : null;
    }

    private static String translateSingleChunkWithGoogleGtx(String chunk, String sl, String tl) throws Exception {
        String urlStr = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                + URLEncoder.encode(sl, "UTF-8")
                + "&tl=" + URLEncoder.encode(tl, "UTF-8")
                + "&dt=t&q=" + URLEncoder.encode(chunk, "UTF-8");
        HttpURLConnection conn = null;
        try {
            conn = openProxiedConnection(urlStr);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() == 200) {
                String bodyStr = readBoundedUtf8Response(conn.getInputStream());
                JSONArray root = new JSONArray(bodyStr);
                JSONArray sentences = root.getJSONArray(0);
                StringBuilder translated = new StringBuilder();
                for (int i = 0; i < sentences.length(); i++) {
                    JSONArray part = sentences.getJSONArray(i);
                    if (part.length() > 0 && !part.isNull(0)) {
                        translated.append(part.getString(0));
                    }
                }
                if (translated.length() > 0) {
                    return translated.toString();
                }
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }

    private static String readBoundedUtf8Response(InputStream is) throws Exception {
        if (is == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int n;
            while ((n = reader.read(buf)) != -1) {
                int remaining = MAX_TRANSLATE_RESPONSE_CHARS - sb.length();
                if (remaining <= 0) {
                    break;
                }
                sb.append(buf, 0, Math.min(n, remaining));
            }
        }
        return sb.toString();
    }
}
