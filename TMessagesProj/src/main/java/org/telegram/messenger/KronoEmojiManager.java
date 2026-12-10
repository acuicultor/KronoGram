package org.telegram.messenger;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages interchangeable emoji styles and downloadable color emoji TTF packs for KronoGram.
 */
public final class KronoEmojiManager {

    public static final int PACK_DEFAULT = 0;
    public static final int PACK_SYSTEM = 1;
    public static final int PACK_NOTO = 2;
    public static final int PACK_TWEMOJI = 3;
    public static final int PACK_OPENMOJI = 4;

    private static final String DIR_NAME = "krono_emoji_packs";
    private static final long MAX_FONT_BYTES = 35L * 1024L * 1024L;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;

    private static final ConcurrentHashMap<Integer, Typeface> typefaceCache = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Boolean> loadingPacks = new ConcurrentHashMap<>();
    private static final AtomicBoolean downloading = new AtomicBoolean(false);
    private static volatile int downloadingPackId = -1;

    public interface DownloadCallback {
        void onProgress(int percent);
        void onComplete(boolean success, String errorMessage);
    }

    private KronoEmojiManager() {
    }

    public static void preloadActiveTypefaceAsync() {
        final int style = KronoConfig.emojiPackStyle;
        if (!isDownloadablePack(style) || typefaceCache.containsKey(style)) {
            return;
        }
        if (loadingPacks.putIfAbsent(style, Boolean.TRUE) != null) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                File file = getPackFile(style);
                if (file == null || !file.isFile() || file.length() < 1024) {
                    return;
                }
                Typeface tf = Typeface.createFromFile(file);
                if (tf != null) {
                    typefaceCache.put(style, tf);
                    if (KronoConfig.emojiPackStyle == style) {
                        notifyEmojiStyleChanged();
                    }
                }
            } catch (Throwable e) {
                FileLog.e("KronoEmojiManager failed async load for pack " + style, e);
            } finally {
                loadingPacks.remove(style);
            }
        });
    }

    public static boolean isCustomRenderingActive() {
        int style = KronoConfig.emojiPackStyle;
        if (style == PACK_DEFAULT) {
            return false;
        }
        if (style == PACK_SYSTEM) {
            return true;
        }
        return getActiveTypeface() != null;
    }

    public static Typeface getActiveTypeface() {
        int style = KronoConfig.emojiPackStyle;
        if (style == PACK_DEFAULT) {
            return null;
        }
        if (style == PACK_SYSTEM) {
            return Typeface.DEFAULT;
        }
        Typeface cached = typefaceCache.get(style);
        if (cached != null) {
            return cached;
        }
        // Never block the main UI thread loading a 10–25 MB TTF font synchronously from disk.
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            preloadActiveTypefaceAsync();
            return null;
        }
        File file = getPackFile(style);
        if (file == null || !file.isFile() || file.length() < 1024) {
            return null;
        }
        try {
            Typeface tf = Typeface.createFromFile(file);
            if (tf != null) {
                typefaceCache.put(style, tf);
                return tf;
            }
        } catch (Throwable e) {
            FileLog.e("KronoEmojiManager failed to load typeface for pack " + style, e);
        }
        return null;
    }

    public static boolean isDownloadablePack(int packId) {
        return packId == PACK_NOTO || packId == PACK_TWEMOJI || packId == PACK_OPENMOJI;
    }

    public static boolean isPackInstalled(int packId) {
        if (packId == PACK_DEFAULT || packId == PACK_SYSTEM) {
            return true;
        }
        File file = getPackFile(packId);
        return file != null && file.isFile() && file.length() > 1024;
    }

    public static long getPackFileSize(int packId) {
        File file = getPackFile(packId);
        if (file != null && file.isFile()) {
            return file.length();
        }
        return 0L;
    }

    public static boolean isDownloading() {
        return downloading.get();
    }

    public static int getDownloadingPackId() {
        return downloadingPackId;
    }

    public static String getPackDisplayName(int packId) {
        switch (packId) {
            case PACK_SYSTEM:
                return LocaleController.getString(R.string.KronoEmojiPackSystem);
            case PACK_NOTO:
                return LocaleController.getString(R.string.KronoEmojiPackNoto);
            case PACK_TWEMOJI:
                return LocaleController.getString(R.string.KronoEmojiPackTwemoji);
            case PACK_OPENMOJI:
                return LocaleController.getString(R.string.KronoEmojiPackOpenMoji);
            case PACK_DEFAULT:
            default:
                return LocaleController.getString(R.string.KronoEmojiPackDefault);
        }
    }

    private static String getPackFileName(int packId) {
        switch (packId) {
            case PACK_NOTO:
                return "noto_color_emoji.ttf";
            case PACK_TWEMOJI:
                return "twemoji_colr.ttf";
            case PACK_OPENMOJI:
                return "openmoji_color.ttf";
            default:
                return null;
        }
    }

    private static String[] getPackDownloadUrls(int packId) {
        switch (packId) {
            case PACK_NOTO:
                return new String[] {
                        "https://raw.githubusercontent.com/googlefonts/noto-emoji/main/fonts/NotoColorEmoji.ttf",
                        "https://cdn.jsdelivr.net/gh/googlefonts/noto-emoji@main/fonts/NotoColorEmoji.ttf"
                };
            case PACK_TWEMOJI:
                return new String[] {
                        "https://raw.githubusercontent.com/mozilla/twemoji-colr/master/dist/TwemojiMozilla.ttf",
                        "https://cdn.jsdelivr.net/gh/mozilla/twemoji-colr@master/dist/TwemojiMozilla.ttf"
                };
            case PACK_OPENMOJI:
                return new String[] {
                        "https://raw.githubusercontent.com/hfg-gmuend/openmoji/master/font/OpenMoji-color-cbdt/OpenMoji-color-cbdt.ttf",
                        "https://cdn.jsdelivr.net/gh/hfg-gmuend/openmoji@master/font/OpenMoji-color-cbdt/OpenMoji-color-cbdt.ttf"
                };
            default:
                return new String[0];
        }
    }

    private static boolean isAllowedHost(String urlStr) {
        if (TextUtils.isEmpty(urlStr)) {
            return false;
        }
        try {
            URL url = new URL(urlStr);
            if (!"https".equalsIgnoreCase(url.getProtocol())) {
                return false;
            }
            String host = url.getHost();
            if (host == null) {
                return false;
            }
            host = host.toLowerCase(Locale.US);
            return "raw.githubusercontent.com".equals(host)
                    || "cdn.jsdelivr.net".equals(host)
                    || "objects.githubusercontent.com".equals(host)
                    || "github.com".equals(host);
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static File getPacksDir() {
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return null;
        }
        File dir = new File(context.getFilesDir(), DIR_NAME);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File getPackFile(int packId) {
        String name = getPackFileName(packId);
        if (TextUtils.isEmpty(name)) {
            return null;
        }
        File dir = getPacksDir();
        if (dir == null) {
            return null;
        }
        return new File(dir, name);
    }

    public static boolean deletePack(int packId) {
        if (!isDownloadablePack(packId)) {
            return false;
        }
        typefaceCache.remove(packId);
        File file = getPackFile(packId);
        boolean deleted = file != null && (!file.exists() || file.delete());
        if (KronoConfig.emojiPackStyle == packId) {
            KronoConfig.setEmojiPackStyle(PACK_DEFAULT);
            notifyEmojiStyleChanged();
        }
        return deleted;
    }

    public static void selectPack(int packId) {
        if (packId == PACK_DEFAULT || packId == PACK_SYSTEM || isPackInstalled(packId)) {
            KronoConfig.setEmojiPackStyle(packId);
            if (isDownloadablePack(packId)) {
                preloadActiveTypefaceAsync();
            }
            notifyEmojiStyleChanged();
        }
    }

    public static void clearTypefaceCache() {
        typefaceCache.clear();
    }

    public static void notifyEmojiStyleChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.emojiLoaded);
            for (int acc = 0; acc < UserConfig.MAX_ACCOUNT_COUNT; acc++) {
                if (UserConfig.getInstance(acc).isClientActivated()) {
                    NotificationCenter.getInstance(acc).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                }
            }
        });
    }

    public static void downloadPack(int packId, DownloadCallback callback) {
        if (!isDownloadablePack(packId)) {
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.onComplete(false, "Invalid pack"));
            }
            return;
        }
        if (!downloading.compareAndSet(false, true)) {
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.onComplete(false, LocaleController.getString(R.string.KronoEmojiDownloadInProgress)));
            }
            return;
        }
        downloadingPackId = packId;
        Utilities.globalQueue.postRunnable(() -> {
            String lastError = null;
            boolean ok = false;
            try {
                File target = getPackFile(packId);
                if (target == null) {
                    throw new IllegalStateException("Storage unavailable");
                }
                File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
                String[] urls = getPackDownloadUrls(packId);
                for (String rawUrl : urls) {
                    if (!isAllowedHost(rawUrl)) {
                        continue;
                    }
                    try {
                        downloadFileFromUrl(rawUrl, tmp, callback);
                        if (!isValidFontHeader(tmp)) {
                            tmp.delete();
                            lastError = "Invalid font file format";
                            continue;
                        }
                        Typeface probe = Typeface.createFromFile(tmp);
                        if (probe == null) {
                            tmp.delete();
                            lastError = "Unable to decode font";
                            continue;
                        }
                        if (target.exists()) {
                            target.delete();
                        }
                        if (!tmp.renameTo(target)) {
                            throw new IllegalStateException("Failed to finalize font file");
                        }
                        typefaceCache.put(packId, Typeface.createFromFile(target));
                        ok = true;
                        break;
                    } catch (Throwable e) {
                        tmp.delete();
                        lastError = e.getMessage();
                        FileLog.e("KronoEmojiManager mirror failed: " + rawUrl, e);
                    }
                }
            } catch (Throwable e) {
                lastError = e.getMessage();
                FileLog.e("KronoEmojiManager download failed", e);
            } finally {
                downloadingPackId = -1;
                downloading.set(false);
            }

            final boolean finalOk = ok;
            final String finalErr = lastError;
            AndroidUtilities.runOnUIThread(() -> {
                if (finalOk) {
                    KronoConfig.setEmojiPackStyle(packId);
                    notifyEmojiStyleChanged();
                }
                if (callback != null) {
                    callback.onComplete(finalOk, finalErr);
                }
            });
        });
    }

    private static void downloadFileFromUrl(String initialUrl, File outFile, DownloadCallback callback) throws Exception {
        String currentUrl = initialUrl;
        HttpURLConnection conn = null;
        try {
            for (int redirect = 0; redirect < 4; redirect++) {
                if (!isAllowedHost(currentUrl)) {
                    throw new SecurityException("Blocked untrusted redirect host");
                }
                URL url = new URL(currentUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "KronoGram-Android");
                int code = conn.getResponseCode();
                if (code == HttpURLConnection.HTTP_MOVED_PERM
                        || code == HttpURLConnection.HTTP_MOVED_TEMP
                        || code == HttpURLConnection.HTTP_SEE_OTHER
                        || code == 307 || code == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    conn = null;
                    if (TextUtils.isEmpty(location)) {
                        throw new IllegalStateException("Empty redirect");
                    }
                    currentUrl = new URL(url, location).toString();
                    continue;
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new IllegalStateException("HTTP " + code);
                }
                break;
            }
            if (conn == null) {
                throw new IllegalStateException("Too many redirects");
            }
            long totalLen = conn.getContentLengthLong();
            if (totalLen > MAX_FONT_BYTES) {
                throw new IllegalStateException("Font exceeds size limit");
            }
            if (outFile.exists()) {
                outFile.delete();
            }
            long downloaded = 0L;
            int lastPercent = -1;
            try (InputStream in = new BufferedInputStream(conn.getInputStream(), 16384);
                 FileOutputStream out = new FileOutputStream(outFile)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    downloaded += n;
                    if (downloaded > MAX_FONT_BYTES) {
                        throw new IllegalStateException("Font exceeds size limit");
                    }
                    out.write(buf, 0, n);
                    if (callback != null && totalLen > 0) {
                        int pct = (int) Math.min(100, (downloaded * 100L) / totalLen);
                        if (pct != lastPercent && (pct - lastPercent >= 2 || pct == 100)) {
                            lastPercent = pct;
                            final int report = pct;
                            AndroidUtilities.runOnUIThread(() -> callback.onProgress(report));
                        }
                    }
                }
                out.flush();
            }
            if (downloaded < 4096) {
                throw new IllegalStateException("Downloaded file too small");
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static boolean isValidFontHeader(File file) {
        if (file == null || !file.isFile() || file.length() < 12) {
            return false;
        }
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] hdr = new byte[4];
            if (fis.read(hdr) != 4) {
                return false;
            }
            int tag = ((hdr[0] & 0xFF) << 24)
                    | ((hdr[1] & 0xFF) << 16)
                    | ((hdr[2] & 0xFF) << 8)
                    | (hdr[3] & 0xFF);
            return tag == 0x00010000
                    || tag == 0x4F54544F
                    || tag == 0x74727565
                    || tag == 0x74797031
                    || tag == 0x74746366;
        } catch (Throwable ignore) {
            return false;
        }
    }
}
