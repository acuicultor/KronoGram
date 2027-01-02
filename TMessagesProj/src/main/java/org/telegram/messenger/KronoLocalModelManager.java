package org.telegram.messenger;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages downloadable and user-imported on-device GGUF AI models stored strictly in app-internal
 * storage ({@code getFilesDir()/krono_llm_models}), adding zero bytes to the APK size.
 */
public final class KronoLocalModelManager {

    private static final String MODELS_DIR_NAME = "krono_llm_models";
    private static final long MAX_DOWNLOAD_BYTES = 2L * 1024L * 1024L * 1024L; // 2 GB safety cap
    private static final int MAX_REDIRECTS = 8;

    private static final ExecutorService DOWNLOAD_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "KronoLocalModelDownload");
        t.setDaemon(true);
        return t;
    });

    private static final ExecutorService IO_EXECUTOR = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "KronoLocalModelIO");
        t.setDaemon(true);
        return t;
    });

    public static final class LocalModelSpec {
        public final String id;
        public final String title;
        public final String approxSize;
        public final String fileName;
        public final String downloadUrl;
        public final boolean recommended;

        LocalModelSpec(String id, String title, String approxSize, String fileName, String downloadUrl, boolean recommended) {
            this.id = id;
            this.title = title;
            this.approxSize = approxSize;
            this.fileName = fileName;
            this.downloadUrl = downloadUrl;
            this.recommended = recommended;
        }
    }

    public interface DownloadListener {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onComplete(boolean success, @Nullable String modelId, @Nullable String message);
    }

    public interface DownloadHandle {
        void cancel();
        boolean isCancelled();
    }

    private static final List<LocalModelSpec> CATALOG;

    static {
        ArrayList<LocalModelSpec> list = new ArrayList<>();
        list.add(new LocalModelSpec(
                "smollm2-135m-q8",
                "SmolLM2 135M Instruct (Q8_0)",
                "~145 MB",
                "smollm2-135m-instruct-q8_0.gguf",
                "https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF/resolve/main/SmolLM2-135M-Instruct-Q8_0.gguf",
                true
        ));
        list.add(new LocalModelSpec(
                "smollm2-360m-q4km",
                "SmolLM2 360M Instruct (Q4_K_M)",
                "~271 MB",
                "smollm2-360m-instruct-q4_k_m.gguf",
                "https://huggingface.co/tensorblock/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf",
                false
        ));
        list.add(new LocalModelSpec(
                "qwen2.5-0.5b-q4km",
                "Qwen 2.5 0.5B Instruct (Q4_K_M)",
                "~398 MB",
                "qwen2.5-0.5b-instruct-q4_k_m.gguf",
                "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
                false
        ));
        CATALOG = Collections.unmodifiableList(list);
    }

    private KronoLocalModelManager() {
    }

    public static List<LocalModelSpec> getCatalog() {
        return CATALOG;
    }

    @Nullable
    public static LocalModelSpec findCatalogSpec(@Nullable String modelId) {
        if (TextUtils.isEmpty(modelId)) {
            return null;
        }
        for (int i = 0; i < CATALOG.size(); i++) {
            LocalModelSpec spec = CATALOG.get(i);
            if (spec.id.equalsIgnoreCase(modelId) || spec.fileName.equalsIgnoreCase(modelId)) {
                return spec;
            }
        }
        return null;
    }

    @Nullable
    public static File getModelsDir() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) {
            return null;
        }
        File dir = new File(ctx.getFilesDir(), MODELS_DIR_NAME);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    @Nullable
    public static File getModelFile(@Nullable String modelIdOrFileName) {
        if (TextUtils.isEmpty(modelIdOrFileName)) {
            return null;
        }
        File dir = getModelsDir();
        if (dir == null) {
            return null;
        }
        LocalModelSpec spec = findCatalogSpec(modelIdOrFileName);
        if (spec != null) {
            return new File(dir, spec.fileName);
        }
        String sanitized = sanitizeFileName(modelIdOrFileName);
        if (TextUtils.isEmpty(sanitized)) {
            return null;
        }
        if (!sanitized.toLowerCase(Locale.US).endsWith(".gguf")) {
            sanitized += ".gguf";
        }
        return new File(dir, sanitized);
    }

    public static boolean isValidGgufFile(@Nullable File file) {
        if (file == null || !file.isFile() || file.length() < 256) {
            return false;
        }
        byte[] magic = new byte[4];
        try (FileInputStream fis = new FileInputStream(file)) {
            if (fis.read(magic) != 4) {
                return false;
            }
            return magic[0] == 'G' && magic[1] == 'G' && magic[2] == 'U' && magic[3] == 'F';
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static boolean isModelDownloaded(@Nullable String modelIdOrFileName) {
        File f = getModelFile(modelIdOrFileName);
        return isValidGgufFile(f);
    }

    public static ArrayList<String> getDownloadedModelIds() {
        ArrayList<String> out = new ArrayList<>();
        File dir = getModelsDir();
        if (dir == null || !dir.isDirectory()) {
            return out;
        }
        for (LocalModelSpec spec : CATALOG) {
            File f = new File(dir, spec.fileName);
            if (isValidGgufFile(f)) {
                out.add(spec.id);
            }
        }
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.isFile()) continue;
                String name = f.getName();
                if (!name.toLowerCase(Locale.US).endsWith(".gguf")) continue;
                if (findCatalogSpec(name) != null) continue;
                if (isValidGgufFile(f)) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    @Nullable
    public static File resolveActiveModelFile() {
        KronoConfig.loadConfig();
        String configured = KronoConfig.getEffectiveAiModel();
        File f = getModelFile(configured);
        if (isValidGgufFile(f)) {
            return f;
        }
        ArrayList<String> downloaded = getDownloadedModelIds();
        if (!downloaded.isEmpty()) {
            return getModelFile(downloaded.get(0));
        }
        return null;
    }

    public static long getTotalDownloadedSizeBytes() {
        File dir = getModelsDir();
        if (dir == null || !dir.isDirectory()) {
            return 0L;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return 0L;
        }
        long total = 0L;
        for (File f : files) {
            if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".gguf")) {
                total += f.length();
            }
        }
        return total;
    }

    public static String getModelDisplayLabel(@Nullable String modelId) {
        if (TextUtils.isEmpty(modelId)) {
            return LocaleController.getString(R.string.KronoNotDownloaded);
        }
        LocalModelSpec spec = findCatalogSpec(modelId);
        if (spec != null) {
            return spec.title;
        }
        return modelId;
    }

    public static void deleteModelAsync(@Nullable String modelIdOrFileName, @Nullable Runnable onDone) {
        IO_EXECUTOR.execute(() -> {
            KronoLocalLlmEngine.unloadIfMatches(getModelFile(modelIdOrFileName));
            File f = getModelFile(modelIdOrFileName);
            if (f != null && f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    public static void deleteAllModelsAsync(@Nullable Runnable onDone) {
        IO_EXECUTOR.execute(() -> {
            KronoLocalLlmEngine.unload();
            File dir = getModelsDir();
            if (dir != null && dir.isDirectory()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile()) {
                            //noinspection ResultOfMethodCallIgnored
                            f.delete();
                        }
                    }
                }
            }
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }

    public static DownloadHandle downloadModelAsync(@NonNull String modelId, @Nullable DownloadListener listener) {
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicReference<HttpURLConnection> activeConn = new java.util.concurrent.atomic.AtomicReference<>();
        final DownloadHandle handle = new DownloadHandle() {
            @Override
            public void cancel() {
                cancelled.set(true);
                final HttpURLConnection c = activeConn.getAndSet(null);
                if (c != null) {
                    Utilities.globalQueue.postRunnable(() -> {
                        try {
                            c.disconnect();
                        } catch (Throwable ignore) {
                        }
                    });
                }
            }

            @Override
            public boolean isCancelled() {
                return cancelled.get();
            }
        };

        DOWNLOAD_EXECUTOR.execute(() -> {
            LocalModelSpec spec = findCatalogSpec(modelId);
            if (spec == null) {
                postDownloadResult(listener, false, modelId, LocaleController.getString(R.string.KronoAiErrNoModel));
                return;
            }
            File dir = getModelsDir();
            if (dir == null) {
                postDownloadResult(listener, false, spec.id, LocaleController.getString(R.string.KronoVoiceErrStorage));
                return;
            }
            File finalFile = new File(dir, spec.fileName);
            if (isValidGgufFile(finalFile)) {
                postDownloadResult(listener, true, spec.id, LocaleController.formatString(R.string.KronoAiLocalModelReadyToast, spec.title));
                return;
            }

            File partFile = new File(dir, spec.fileName + ".part");
            if (partFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                partFile.delete();
            }

            HttpURLConnection conn = null;
            try {
                String currentUrl = spec.downloadUrl;
                for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                    if (cancelled.get()) {
                        throw new IOException(LocaleController.getString(R.string.KronoAiCancelled));
                    }
                    URL url = new URL(currentUrl);
                    if (!"https".equalsIgnoreCase(url.getProtocol())) {
                        throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrHttpsRequired));
                    }
                    if (hop == 0 && !isTrustedInitialHost(url.getHost())) {
                        throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrUntrustedHost));
                    }
                    conn = KronoTranslateManager.openProxiedConnection(currentUrl);
                    activeConn.set(conn);
                    if (cancelled.get()) {
                        throw new IOException(LocaleController.getString(R.string.KronoAiCancelled));
                    }
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(60000);
                    conn.setInstanceFollowRedirects(false);
                    conn.setRequestProperty("User-Agent", "KronoGram-Android");
                    int code = conn.getResponseCode();
                    if (code == HttpURLConnection.HTTP_MOVED_PERM
                            || code == HttpURLConnection.HTTP_MOVED_TEMP
                            || code == HttpURLConnection.HTTP_SEE_OTHER
                            || code == 307 || code == 308) {
                        String location = conn.getHeaderField("Location");
                        activeConn.compareAndSet(conn, null);
                        conn.disconnect();
                        conn = null;
                        if (TextUtils.isEmpty(location)) {
                            throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrInvalidRedirect));
                        }
                        URL nextUrl = new URL(url, location);
                        if (!"https".equalsIgnoreCase(nextUrl.getProtocol()) || !isTrustedRedirectUrl(nextUrl)) {
                            throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrUntrustedRedirect));
                        }
                        currentUrl = nextUrl.toString();
                        if (hop == MAX_REDIRECTS) {
                            throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrTooManyRedirects));
                        }
                        continue;
                    }
                    if (code != HttpURLConnection.HTTP_OK) {
                        throw new IOException(LocaleController.formatString(R.string.KronoAiLocalErrHttp, code));
                    }
                    break;
                }
                if (conn == null) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrConnectionFailed));
                }
                long totalBytes = conn.getContentLengthLong();
                if (totalBytes > MAX_DOWNLOAD_BYTES) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrSizeLimit));
                }

                long downloaded = 0L;
                long lastProgressUi = 0L;
                int lastPct = -1;
                try (InputStream in = new BufferedInputStream(conn.getInputStream(), 65536);
                     FileOutputStream out = new FileOutputStream(partFile)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (cancelled.get()) {
                            throw new IOException(LocaleController.getString(R.string.KronoAiCancelled));
                        }
                        downloaded += n;
                        if (downloaded > MAX_DOWNLOAD_BYTES) {
                            throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrSizeLimit));
                        }
                        out.write(buf, 0, n);
                        long now = System.currentTimeMillis();
                        int pct = totalBytes > 0 ? (int) Math.min(100, (downloaded * 100L) / totalBytes) : -1;
                        if (listener != null && (now - lastProgressUi >= 150 || pct != lastPct)) {
                            lastProgressUi = now;
                            lastPct = pct;
                            final int fp = pct;
                            final long fd = downloaded;
                            final long ft = totalBytes;
                            AndroidUtilities.runOnUIThread(() -> listener.onProgress(fp, fd, ft));
                        }
                    }
                    out.flush();
                }

                if (!isValidGgufFile(partFile)) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                }
                if (finalFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    finalFile.delete();
                }
                if (!partFile.renameTo(finalFile)) {
                    throw new IOException(LocaleController.getString(R.string.KronoVoiceErrStorage));
                }
                postDownloadResult(listener, true, spec.id, LocaleController.formatString(R.string.KronoAiLocalModelReadyToast, spec.title));
            } catch (Throwable t) {
                if (partFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    partFile.delete();
                }
                if (!cancelled.get()) {
                    FileLog.e(t);
                }
                String msg = !TextUtils.isEmpty(t.getMessage()) ? t.getMessage() : LocaleController.getString(R.string.KronoAiLocalErrDownloadFailed);
                postDownloadResult(listener, false, spec.id, msg);
            } finally {
                activeConn.set(null);
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Throwable ignore) {
                    }
                }
            }
        });
        return handle;
    }

    public static void importGgufFromUriAsync(@NonNull Context context, @NonNull Uri uri, @Nullable DownloadListener listener) {
        final Context appContext = context.getApplicationContext();
        IO_EXECUTOR.execute(() -> {
            File dir = getModelsDir();
            if (dir == null) {
                postDownloadResult(listener, false, null, LocaleController.getString(R.string.KronoVoiceErrStorage));
                return;
            }
            ContentResolver cr = appContext.getContentResolver();
            String displayName = resolveUriDisplayName(cr, uri);
            String cleanName = sanitizeFileName(displayName);
            if (TextUtils.isEmpty(cleanName)) {
                cleanName = "imported_" + System.currentTimeMillis() + ".gguf";
            }
            if (!cleanName.toLowerCase(Locale.US).endsWith(".gguf")) {
                cleanName += ".gguf";
            }
            File target = new File(dir, cleanName);
            File part = new File(dir, cleanName + ".part");
            try {
                String baseCanonical = dir.getCanonicalPath();
                String prefix = baseCanonical.endsWith(File.separator) ? baseCanonical : (baseCanonical + File.separator);
                if (!target.getCanonicalPath().startsWith(prefix) || !part.getCanonicalPath().startsWith(prefix)) {
                    postDownloadResult(listener, false, null, LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                    return;
                }
            } catch (IOException e) {
                postDownloadResult(listener, false, null, LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                return;
            }
            if (part.exists()) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
            }
            try (InputStream is = cr.openInputStream(uri)) {
                if (is == null) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                }
                long copied = 0L;
                long lastUi = 0L;
                try (FileOutputStream os = new FileOutputStream(part)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        copied += n;
                        if (copied > MAX_DOWNLOAD_BYTES) {
                            throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrSizeLimit));
                        }
                        os.write(buf, 0, n);
                        long now = System.currentTimeMillis();
                        if (listener != null && now - lastUi >= 150) {
                            lastUi = now;
                            final long fc = copied;
                            AndroidUtilities.runOnUIThread(() -> listener.onProgress(-1, fc, -1));
                        }
                    }
                    os.flush();
                }
                if (!isValidGgufFile(part)) {
                    throw new IOException(LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                }
                // Unload any active memory-mapped model pointing to target before replacing it (avoids SIGBUS).
                KronoLocalLlmEngine.unloadIfMatches(target);
                if (target.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                }
                if (!part.renameTo(target)) {
                    throw new IOException(LocaleController.getString(R.string.KronoVoiceErrStorage));
                }
                postDownloadResult(listener, true, cleanName, LocaleController.formatString(R.string.KronoAiLocalModelReadyToast, cleanName));
            } catch (Throwable t) {
                if (part.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    part.delete();
                }
                FileLog.e(t);
                String msg = !TextUtils.isEmpty(t.getMessage()) ? t.getMessage() : LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf);
                postDownloadResult(listener, false, null, msg);
            }
        });
    }

    private static String resolveUriDisplayName(@NonNull ContentResolver cr, @NonNull Uri uri) {
        try (Cursor cursor = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = cursor.getString(idx);
                    if (!TextUtils.isEmpty(n)) {
                        return n;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        String last = uri.getLastPathSegment();
        return !TextUtils.isEmpty(last) ? last : "custom_model.gguf";
    }

    private static String sanitizeFileName(@Nullable String name) {
        if (TextUtils.isEmpty(name)) {
            return "";
        }
        String base = new File(name).getName();
        String cleaned = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        while (cleaned.contains("..")) {
            cleaned = cleaned.replace("..", "_");
        }
        while (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1);
        }
        if (cleaned.length() > 120) {
            cleaned = cleaned.substring(0, 120);
        }
        return cleaned;
    }

    private static boolean isTrustedInitialHost(@Nullable String host) {
        if (TextUtils.isEmpty(host)) return false;
        String h = host.toLowerCase(Locale.US);
        return "huggingface.co".equals(h) || h.endsWith(".huggingface.co")
                || "github.com".equals(h) || h.endsWith(".githubusercontent.com");
    }

    private static boolean isTrustedRedirectUrl(@Nullable URL url) {
        if (url == null) return false;
        String host = url.getHost();
        if (TextUtils.isEmpty(host)) return false;
        String h = host.toLowerCase(Locale.US);
        if (isTrustedInitialHost(h)
                || "hf.co".equals(h) || h.endsWith(".hf.co")
                || "cdn-lfs.huggingface.co".equals(h)
                || "cdn-lfs-us-1.huggingface.co".equals(h)
                || "cdn-lfs-eu-1.huggingface.co".equals(h)
                || "objects.githubusercontent.com".equals(h)
                || "release-assets.githubusercontent.com".equals(h)) {
            return true;
        }
        // Only allow HuggingFace/GitHub-scoped S3/CloudFront redirects rather than arbitrary buckets
        if (h.endsWith(".amazonaws.com")) {
            String path = url.getPath();
            return (h.contains("huggingface") || h.contains("hf-") || h.contains("xethub"))
                    || (!TextUtils.isEmpty(path) && (path.contains("huggingface") || path.contains("lfs-")));
        }
        return false;
    }

    private static void postDownloadResult(@Nullable DownloadListener listener, boolean ok, @Nullable String modelId, @Nullable String message) {
        if (listener == null) return;
        AndroidUtilities.runOnUIThread(() -> listener.onComplete(ok, modelId, message));
    }
}
