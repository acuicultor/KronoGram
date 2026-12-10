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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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

    private static void ensureSocksAuthenticatorInstalled() {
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
                            if ((TextUtils.isEmpty(host) || host.equalsIgnoreCase(proxyInfo.settings.getAddress()))
                                    && (port <= 0 || port == proxyInfo.settings.getPort())) {
                                String user = proxyInfo.settings.getUser();
                                String pass = proxyInfo.settings.getPassword();
                                if (!TextUtils.isEmpty(user) || !TextUtils.isEmpty(pass)) {
                                    return new PasswordAuthentication(user, pass.toCharArray());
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

    public static String translateTextSync(String text, String toLang) {
        return translateTextSync(text, "auto", toLang);
    }

    public static String translateTextSync(String text, String fromLang, String toLang) {
        if (TextUtils.isEmpty(text)) {
            return text;
        }
        String sl = (TextUtils.isEmpty(fromLang) || "und".equalsIgnoreCase(fromLang)) ? "auto" : fromLang;
        String tl = TextUtils.isEmpty(toLang) ? "es" : toLang;
        int provider = KronoConfig.translationProvider;
        String cacheKey = text.length() <= MAX_CACHEABLE_TEXT_LENGTH
                ? (provider + "|" + sl + "|" + tl + "|" + text)
                : null;
        if (cacheKey != null) {
            String cached = TRANSLATION_CACHE.get(cacheKey);
            if (!TextUtils.isEmpty(cached)) {
                return cached;
            }
        }
        try {
            String result = null;
            if (provider == KronoConfig.TRANSLATE_PROVIDER_LINGVA) {
                result = translateWithLingvaChunked(text, sl, tl);
            } else if (provider == KronoConfig.TRANSLATE_PROVIDER_YANDEX) {
                result = translateWithYandex(text, sl, tl);
            }
            if (TextUtils.isEmpty(result)) {
                result = translateWithGoogleGtx(text, sl, tl);
            }
            if (!TextUtils.isEmpty(result) && cacheKey != null) {
                TRANSLATION_CACHE.put(cacheKey, result);
            }
            return result;
        } catch (Exception e) {
            FileLog.e(e);
        }
        return null;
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
            String result = translateTextSync(rawText, fromLng, toLng);
            AndroidUtilities.runOnUIThread(() -> done.run(result, false));
        });
    }

    private static String translateWithLingvaChunked(String text, String sl, String tl) {
        final int maxChunk = 900;
        StringBuilder combined = new StringBuilder();
        int pos = 0;
        while (pos < text.length()) {
            int end = Math.min(text.length(), pos + maxChunk);
            if (end < text.length()) {
                int split = text.lastIndexOf('\n', end);
                if (split <= pos) split = text.lastIndexOf(' ', end);
                if (split > pos) end = split + 1;
            }
            String chunk = text.substring(pos, end);
            pos = end;
            String urlStr = "https://lingva.ml/api/v1/" + Uri.encode(sl) + "/" + Uri.encode(tl) + "/" + Uri.encode(chunk);
            HttpURLConnection conn = null;
            try {
                conn = openProxiedConnection(urlStr);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                if (conn.getResponseCode() == 200) {
                    String bodyStr = readBoundedUtf8Response(conn.getInputStream());
                    JSONObject obj = new JSONObject(bodyStr);
                    if (obj.has("translation")) {
                        combined.append(obj.getString("translation"));
                        continue;
                    }
                }
                return null;
            } catch (Exception e) {
                FileLog.e(e);
                return null;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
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
                if (split > pos) end = split + 1;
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
