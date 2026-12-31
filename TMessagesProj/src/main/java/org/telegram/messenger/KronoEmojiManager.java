package org.telegram.messenger;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;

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
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages interchangeable emoji styles, downloadable color emoji TTF packs,
 * and bounded bitmap rasterization cache for KronoGram.
 */
public final class KronoEmojiManager {

    public static final int PACK_DEFAULT = 0;
    public static final int PACK_SYSTEM = 1;
    public static final int PACK_BLOBMOJI = 2;
    public static final int PACK_TWEMOJI = 3;
    public static final int PACK_OPENMOJI = 4;

    private static final String DIR_NAME = "krono_emoji_packs";
    private static final String LEGACY_NOTO_FILE = "noto_color_emoji.ttf";
    private static final long MAX_FONT_BYTES = 45L * 1024L * 1024L;
    private static final long MIN_VALID_FONT_BYTES = 65536L;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;
    private static final int MAX_REDIRECTS = 6;
    private static final int BITMAP_CACHE_MAX_BYTES = 4 * 1024 * 1024;

    private static final ConcurrentHashMap<Integer, Typeface> typefaceCache = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Boolean> loadingPacks = new ConcurrentHashMap<>();
    private static final AtomicBoolean downloading = new AtomicBoolean(false);
    private static final AtomicBoolean legacyCleanupDone = new AtomicBoolean(false);
    private static final AtomicInteger styleGeneration = new AtomicInteger(1);
    private static volatile int downloadingPackId = -1;

    private static final Object renderLock = new Object();
    private static TextPaint sharedRenderPaint;
    private static Canvas sharedRenderCanvas;

    private static final LruCache<String, Bitmap> emojiBitmapCache = new LruCache<String, Bitmap>(BITMAP_CACHE_MAX_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getAllocationByteCount();
        }
    };

    public interface DownloadCallback {
        void onProgress(int percent);
        void onComplete(boolean success, String errorMessage);
    }

    private KronoEmojiManager() {
    }

    public static int getStyleGeneration() {
        return styleGeneration.get();
    }

    public static void preloadActiveTypefaceAsync() {
        cleanupLegacyFilesAsync();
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
                if (file == null || !file.isFile() || file.length() < MIN_VALID_FONT_BYTES) {
                    return;
                }
                if (!isValidColorEmojiFont(file)) {
                    file.delete();
                    return;
                }
                Typeface tf = loadTypefaceFromFile(file);
                if (tf != null) {
                    typefaceCache.put(style, tf);
                    if (KronoConfig.emojiPackStyle == style) {
                        emojiBitmapCache.evictAll();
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

    private static void cleanupLegacyFilesAsync() {
        if (!legacyCleanupDone.compareAndSet(false, true)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                File dir = getPacksDir();
                if (dir != null) {
                    File legacy = new File(dir, LEGACY_NOTO_FILE);
                    if (legacy.exists()) {
                        legacy.delete();
                    }
                    File legacyTmp = new File(dir, LEGACY_NOTO_FILE + ".tmp");
                    if (legacyTmp.exists()) {
                        legacyTmp.delete();
                    }
                }
            } catch (Throwable ignore) {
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
        // Never block the main UI thread loading a multi-megabyte TTF font synchronously from disk.
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            preloadActiveTypefaceAsync();
            return null;
        }
        File file = getPackFile(style);
        if (file == null || !file.isFile() || file.length() < MIN_VALID_FONT_BYTES) {
            return null;
        }
        try {
            Typeface tf = loadTypefaceFromFile(file);
            if (tf != null) {
                typefaceCache.put(style, tf);
                return tf;
            }
        } catch (Throwable e) {
            FileLog.e("KronoEmojiManager failed to load typeface for pack " + style, e);
        }
        return null;
    }

    private static Typeface loadTypefaceFromFile(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                android.graphics.fonts.Font font = new android.graphics.fonts.Font.Builder(file).build();
                android.graphics.fonts.FontFamily family = new android.graphics.fonts.FontFamily.Builder(font).build();
                return new Typeface.CustomFallbackBuilder(family)
                        .setSystemFallback("sans-serif")
                        .build();
            } catch (Throwable e) {
                FileLog.e("KronoEmojiManager CustomFallbackBuilder failed, falling back to createFromFile", e);
            }
        }
        return Typeface.createFromFile(file);
    }

    /**
     * Normalizes an emoji sequence so VS-16 (\uFE0F) is restored on characters that require
     * emoji presentation (which Telegram's Emoji.parseEmojis strips for its Apple sprite map).
     */
    public static String normalizeEmojiForRendering(String emoji) {
        if (TextUtils.isEmpty(emoji)) {
            return emoji;
        }
        String stripped = emoji.indexOf('\uFE0F') >= 0 ? emoji.replace("\uFE0F", "") : emoji;
        String fixed = Emoji.fixEmoji(stripped);
        if (fixed.indexOf('\u20E3') > 0) {
            StringBuilder sb = new StringBuilder(fixed.length() + 2);
            for (int i = 0; i < fixed.length(); i++) {
                char c = fixed.charAt(i);
                if (c == '\u20E3' && (sb.length() == 0 || sb.charAt(sb.length() - 1) != '\uFE0F')) {
                    sb.append('\uFE0F');
                }
                sb.append(c);
            }
            fixed = sb.toString();
        }
        return fixed;
    }

    public static int quantizeRenderSize(int requestedPx) {
        if (requestedPx <= 48) {
            return 48;
        } else if (requestedPx <= 72) {
            return 72;
        } else if (requestedPx <= 112) {
            return 112;
        }
        return 160;
    }

    /**
     * Returns a cached, software-rasterized color emoji bitmap for the currently active pack.
     * Uses StaticLayout onto an ARGB_8888 bitmap so CBDT/COLR/system color fonts render
     * consistently with proper fallback and zero per-frame text shaping overhead.
     */
    public static Bitmap getEmojiBitmap(String rawEmoji, int targetSizePx) {
        if (TextUtils.isEmpty(rawEmoji) || targetSizePx <= 0) {
            return null;
        }
        final int style = KronoConfig.emojiPackStyle;
        if (style == PACK_DEFAULT) {
            return null;
        }
        final Typeface tf = getActiveTypeface();
        if (tf == null) {
            return null;
        }
        final int renderSize = quantizeRenderSize(targetSizePx);
        final String normalized = normalizeEmojiForRendering(rawEmoji);
        final String cacheKey = style + "|" + renderSize + "|" + normalized;

        Bitmap cached = emojiBitmapCache.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }

        Bitmap bmp;
        synchronized (renderLock) {
            cached = emojiBitmapCache.get(cacheKey);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            if (sharedRenderPaint == null) {
                sharedRenderPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.FILTER_BITMAP_FLAG);
                sharedRenderPaint.setColor(0xFF000000);
            }
            if (sharedRenderCanvas == null) {
                sharedRenderCanvas = new Canvas();
            }

            sharedRenderPaint.setTypeface(tf);
            sharedRenderPaint.setAlpha(255);
            sharedRenderPaint.setTextSize(renderSize * 0.80f);

            final int layoutWidth = renderSize * 2;
            StaticLayout layout;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                layout = StaticLayout.Builder.obtain(normalized, 0, normalized.length(), sharedRenderPaint, layoutWidth)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setIncludePad(false)
                        .setMaxLines(1)
                        .build();
            } else {
                //noinspection deprecation
                layout = new StaticLayout(normalized, sharedRenderPaint, layoutWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
            }

            bmp = Bitmap.createBitmap(renderSize, renderSize, Bitmap.Config.ARGB_8888);
            sharedRenderCanvas.setBitmap(bmp);
            sharedRenderCanvas.save();

            float lineLeft = layout.getLineCount() > 0 ? layout.getLineLeft(0) : 0f;
            float lineWidth = layout.getLineCount() > 0 ? layout.getLineWidth(0) : 0f;
            float layoutHeight = layout.getHeight();
            float maxExtent = renderSize * 0.92f;
            float scale = 1.0f;
            if (lineWidth > maxExtent && lineWidth > 0f) {
                scale = Math.min(scale, maxExtent / lineWidth);
            }
            if (layoutHeight > maxExtent && layoutHeight > 0f) {
                scale = Math.min(scale, maxExtent / layoutHeight);
            }

            float drawW = lineWidth * scale;
            float drawH = layoutHeight * scale;
            float dx = (renderSize - drawW) * 0.5f - lineLeft * scale;
            float dy = (renderSize - drawH) * 0.5f;

            sharedRenderCanvas.translate(dx, dy);
            if (scale < 1.0f) {
                sharedRenderCanvas.scale(scale, scale);
            }
            layout.draw(sharedRenderCanvas);
            sharedRenderCanvas.restore();
            sharedRenderCanvas.setBitmap(null);
        }

        if (bmp != null) {
            emojiBitmapCache.put(cacheKey, bmp);
        }
        return bmp;
    }

    public static void trimMemory(boolean clearAll) {
        if (clearAll) {
            emojiBitmapCache.evictAll();
        } else {
            emojiBitmapCache.trimToSize(BITMAP_CACHE_MAX_BYTES / 3);
        }
    }

    public static boolean isDownloadablePack(int packId) {
        return packId == PACK_BLOBMOJI || packId == PACK_TWEMOJI || packId == PACK_OPENMOJI;
    }

    public static boolean isPackInstalled(int packId) {
        if (packId == PACK_DEFAULT || packId == PACK_SYSTEM) {
            return true;
        }
        File file = getPackFile(packId);
        return file != null && file.isFile() && file.length() >= MIN_VALID_FONT_BYTES;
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
            case PACK_BLOBMOJI:
                return LocaleController.getString(R.string.KronoEmojiPackBlobmoji);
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
            case PACK_BLOBMOJI:
                return "blobmoji.ttf";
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
            case PACK_BLOBMOJI:
                return new String[] {
                        "https://github.com/C1710/blobmoji/releases/download/v15.1/Blobmoji.ttf",
                        "https://cdn.jsdelivr.net/gh/C1710/blobmoji@v15.1/fonts/Blobmoji.ttf",
                        "https://raw.githubusercontent.com/C1710/blobmoji/v15.1/fonts/Blobmoji.ttf"
                };
            case PACK_TWEMOJI:
                return new String[] {
                        "https://github.com/mozilla/twemoji-colr/releases/download/v0.7.0/Twemoji.Mozilla.ttf",
                        "https://github.com/mozilla/twemoji-colr/releases/download/v0.6.0/Twemoji.Mozilla.ttf"
                };
            case PACK_OPENMOJI:
                return new String[] {
                        "https://cdn.jsdelivr.net/gh/hfg-gmuend/openmoji@15.1.0/font/OpenMoji-color-glyf_colr_0/OpenMoji-color-glyf_colr_0.ttf",
                        "https://raw.githubusercontent.com/hfg-gmuend/openmoji/15.1.0/font/OpenMoji-color-glyf_colr_0/OpenMoji-color-glyf_colr_0.ttf"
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
                    || "media.githubusercontent.com".equals(host)
                    || "objects.githubusercontent.com".equals(host)
                    || "release-assets.githubusercontent.com".equals(host)
                    || "cdn.jsdelivr.net".equals(host)
                    || "github.com".equals(host)
                    || "codeload.github.com".equals(host);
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
        emojiBitmapCache.evictAll();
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
            emojiBitmapCache.evictAll();
            if (isDownloadablePack(packId)) {
                preloadActiveTypefaceAsync();
            }
            notifyEmojiStyleChanged();
        }
    }

    public static void clearTypefaceCache() {
        typefaceCache.clear();
        emojiBitmapCache.evictAll();
    }

    public static void notifyEmojiStyleChanged() {
        styleGeneration.incrementAndGet();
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
                AndroidUtilities.runOnUIThread(() -> callback.onComplete(false, LocaleController.getString(R.string.KronoEmojiErrInvalidPack)));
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
                    throw new IllegalStateException(LocaleController.getString(R.string.KronoVoiceErrStorage));
                }
                File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
                String[] urls = getPackDownloadUrls(packId);
                for (String rawUrl : urls) {
                    if (!isAllowedHost(rawUrl)) {
                        continue;
                    }
                    try {
                        downloadFileFromUrl(rawUrl, tmp, callback);
                        if (!isValidColorEmojiFont(tmp)) {
                            tmp.delete();
                            lastError = LocaleController.getString(R.string.KronoEmojiErrInvalidFont);
                            continue;
                        }
                        if (target.exists()) {
                            target.delete();
                        }
                        if (!tmp.renameTo(target)) {
                            throw new IllegalStateException(LocaleController.getString(R.string.KronoEmojiErrSaveFont));
                        }
                        Typeface loaded = loadTypefaceFromFile(target);
                        if (loaded == null) {
                            target.delete();
                            lastError = LocaleController.getString(R.string.KronoEmojiErrDecodeFont);
                            continue;
                        }
                        typefaceCache.put(packId, loaded);
                        emojiBitmapCache.evictAll();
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
            for (int redirect = 0; redirect < MAX_REDIRECTS; redirect++) {
                if (!isAllowedHost(currentUrl)) {
                    throw new SecurityException(LocaleController.getString(R.string.KronoAiLocalErrUntrustedRedirect));
                }
                URL url = new URL(currentUrl);
                conn = KronoTranslateManager.openProxiedConnection(currentUrl);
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
                        throw new IllegalStateException(LocaleController.getString(R.string.KronoAiLocalErrInvalidRedirect));
                    }
                    currentUrl = new URL(url, location).toString();
                    continue;
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new IllegalStateException(LocaleController.formatString(R.string.KronoAiLocalErrHttp, code));
                }
                break;
            }
            if (conn == null) {
                throw new IllegalStateException(LocaleController.getString(R.string.KronoAiLocalErrTooManyRedirects));
            }
            long totalLen = conn.getContentLengthLong();
            if (totalLen > MAX_FONT_BYTES) {
                throw new IllegalStateException(LocaleController.getString(R.string.KronoEmojiErrTooLarge));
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
                        throw new IllegalStateException(LocaleController.getString(R.string.KronoEmojiErrTooLarge));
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
            if (downloaded < MIN_VALID_FONT_BYTES) {
                throw new IllegalStateException(LocaleController.getString(R.string.KronoEmojiErrTooSmall));
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /**
     * Validates that the file is an SFNT/OpenType font containing at least one color emoji table
     * (CBDT, COLR, sbix, or SVG ), preventing Git LFS pointers, HTML error pages, or monochrome fonts.
     */
    private static boolean isValidColorEmojiFont(File file) {
        if (file == null || !file.isFile() || file.length() < MIN_VALID_FONT_BYTES) {
            return false;
        }
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r")) {
            long fileLen = raf.length();
            byte[] hdr = new byte[12];
            if (fileLen < 12) {
                return false;
            }
            raf.readFully(hdr);
            int tag = readInt32BE(hdr, 0);
            if (tag == 0x74746366) { // ttcf (TrueType Collection)
                int numFonts = readInt32BE(hdr, 8);
                if (numFonts <= 0 || numFonts > 64 || fileLen < 12L + numFonts * 4L) {
                    return false;
                }
                int fontsToCheck = Math.min(numFonts, 16);
                int[] offsets = new int[fontsToCheck];
                byte[] offBuf = new byte[4];
                for (int i = 0; i < fontsToCheck; i++) {
                    raf.readFully(offBuf);
                    offsets[i] = readInt32BE(offBuf, 0);
                }
                for (int off : offsets) {
                    if (off > 0 && off + 12L <= fileLen && hasColorTableAtOffset(raf, off, fileLen)) {
                        return true;
                    }
                }
                return false;
            }
            return hasColorTableAtOffset(raf, 0L, fileLen);
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static boolean hasColorTableAtOffset(java.io.RandomAccessFile raf, long offset, long fileLen) throws Exception {
        if (offset < 0 || offset + 12L > fileLen) {
            return false;
        }
        raf.seek(offset);
        byte[] hdr = new byte[12];
        raf.readFully(hdr);
        int tag = readInt32BE(hdr, 0);
        if (tag != 0x00010000 && tag != 0x4F54544F && tag != 0x74727565 && tag != 0x74797031) {
            return false;
        }
        int numTables = ((hdr[4] & 0xFF) << 8) | (hdr[5] & 0xFF);
        if (numTables <= 0 || numTables > 512 || offset + 12L + numTables * 16L > fileLen) {
            return false;
        }
        byte[] entry = new byte[16];
        for (int i = 0; i < numTables; i++) {
            raf.readFully(entry);
            int tableTag = readInt32BE(entry, 0);
            // CBDT, COLR, sbix, SVG
            if (tableTag == 0x43424454 || tableTag == 0x434F4C52 || tableTag == 0x73626978 || tableTag == 0x53564720) {
                return true;
            }
        }
        return false;
    }

    private static boolean readFully(InputStream in, byte[] buf, int len) throws Exception {
        int off = 0;
        while (off < len) {
            int n = in.read(buf, off, len - off);
            if (n < 0) {
                return false;
            }
            off += n;
        }
        return true;
    }

    private static int readInt32BE(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24)
                | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8)
                | (b[off + 3] & 0xFF);
    }
}
