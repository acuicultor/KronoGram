package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Privacy-respecting GitHub Releases updater for KronoGram.
 * Sends zero device identifiers, respects Zero Telemetry for automatic checks,
 * picks the right ABI (arm64-v8a / armeabi-v7a / universal), and downloads APKs
 * strictly on explicit user confirmation with cancellable progress UI.
 */
public final class KronoUpdater {

    private static final String LATEST_RELEASE_API = "https://api.github.com/repos/acuicultor/KronoGram/releases/latest";
    private static final String RELEASES_PAGE_URL = "https://github.com/acuicultor/KronoGram/releases";
    private static final long AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final int MAX_REDIRECTS = 5;

    private static final AtomicBoolean checking = new AtomicBoolean(false);
    private static final AtomicBoolean downloading = new AtomicBoolean(false);
    private static volatile long lastAutoCheckMs = 0L;

    private KronoUpdater() {
    }

    public static final class ReleaseInfo {
        public final String tagName;
        public final String title;
        public final String body;
        public final String htmlUrl;
        public final String apkDownloadUrl;
        public final String apkFileName;

        public ReleaseInfo(String tagName, String title, String body, String htmlUrl, String apkDownloadUrl, String apkFileName) {
            this.tagName = tagName;
            this.title = title;
            this.body = body;
            this.htmlUrl = htmlUrl;
            this.apkDownloadUrl = apkDownloadUrl;
            this.apkFileName = apkFileName;
        }
    }

    public static void maybeAutoCheck(BaseFragment fragment) {
        if (!KronoConfig.autoCheckUpdates || KronoConfig.areAllTelemetryBlockersEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastAutoCheckMs < AUTO_CHECK_INTERVAL_MS) {
            return;
        }
        lastAutoCheckMs = now;
        checkForUpdates(fragment, false);
    }

    public static void checkForUpdates(BaseFragment fragment, boolean manual) {
        if (fragment == null || isActivityInvalid(fragment.getParentActivity())) {
            return;
        }
        if (!checking.compareAndSet(false, true)) {
            if (manual) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoUpdaterChecking)).show();
            }
            return;
        }
        if (manual) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoUpdaterChecking)).show();
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                ReleaseInfo info = fetchLatestRelease();
                AndroidUtilities.runOnUIThread(() -> {
                    checking.set(false);
                    if (isActivityInvalid(fragment.getParentActivity())) {
                        return;
                    }
                    if (info == null) {
                        if (manual) {
                            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.KronoUpdaterCheckFailed)).show();
                        }
                        return;
                    }
                    String currentVersion = BuildConfig.BUILD_VERSION_STRING_KRONO;
                    if (compareVersions(info.tagName, currentVersion) > 0) {
                        showUpdateAvailableDialog(fragment, info, currentVersion);
                    } else if (manual) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, LocaleController.formatString(R.string.KronoUpdaterUpToDate, currentVersion)).show();
                    }
                });
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> {
                    checking.set(false);
                    if (manual && !isActivityInvalid(fragment.getParentActivity())) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.KronoUpdaterCheckFailed)).show();
                    }
                });
            }
        });
    }

    private static boolean isActivityInvalid(Activity activity) {
        return activity == null || activity.isFinishing() || activity.isDestroyed();
    }

    private static ReleaseInfo fetchLatestRelease() throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = openWithRedirects(LATEST_RELEASE_API, 10000, 10000, "application/vnd.github+json");
            int code = conn.getResponseCode();
            if (code != 200) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
            }
            JSONObject obj = new JSONObject(sb.toString());
            String tag = obj.optString("tag_name", "").trim();
            if (TextUtils.isEmpty(tag)) {
                return null;
            }
            String name = obj.optString("name", tag).trim();
            String body = obj.optString("body", "").trim();
            String htmlUrl = obj.optString("html_url", RELEASES_PAGE_URL).trim();

            String[] bestApk = selectBestApkAsset(obj.optJSONArray("assets"));
            return new ReleaseInfo(tag, name, body, htmlUrl, bestApk[0], bestApk[1]);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String[] selectBestApkAsset(JSONArray assets) {
        String arm64Url = "", arm64Name = "";
        String arm32Url = "", arm32Name = "";
        String universalUrl = "", universalName = "";
        String genericUrl = "", genericName = "";

        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null) continue;
                String assetName = asset.optString("name", "").trim();
                String dlUrl = asset.optString("browser_download_url", "").trim();
                String lower = assetName.toLowerCase(Locale.US);
                if (!lower.endsWith(".apk") || TextUtils.isEmpty(dlUrl)) {
                    continue;
                }
                if (lower.contains("arm64-v8a") || lower.contains("arm64")) {
                    arm64Url = dlUrl;
                    arm64Name = assetName;
                } else if (lower.contains("armeabi-v7a") || lower.contains("armeabi")) {
                    arm32Url = dlUrl;
                    arm32Name = assetName;
                } else if (lower.contains("universal")) {
                    universalUrl = dlUrl;
                    universalName = assetName;
                } else if (!lower.contains("x86") && !lower.contains("mips") && !lower.contains("riscv")) {
                    if (TextUtils.isEmpty(genericUrl)) {
                        genericUrl = dlUrl;
                        genericName = assetName;
                    }
                }
            }
        }

        boolean supportsArm64 = false;
        boolean supportsArm32 = false;
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis != null) {
            for (String abi : abis) {
                if ("arm64-v8a".equalsIgnoreCase(abi)) {
                    supportsArm64 = true;
                } else if ("armeabi-v7a".equalsIgnoreCase(abi)) {
                    supportsArm32 = true;
                }
            }
        }

        if (supportsArm64) {
            if (!TextUtils.isEmpty(arm64Url)) return new String[]{arm64Url, arm64Name};
            if (!TextUtils.isEmpty(universalUrl)) return new String[]{universalUrl, universalName};
            if (supportsArm32 && !TextUtils.isEmpty(arm32Url)) return new String[]{arm32Url, arm32Name};
            if (!TextUtils.isEmpty(genericUrl)) return new String[]{genericUrl, genericName};
        } else if (supportsArm32) {
            if (!TextUtils.isEmpty(arm32Url)) return new String[]{arm32Url, arm32Name};
            if (!TextUtils.isEmpty(universalUrl)) return new String[]{universalUrl, universalName};
            if (!TextUtils.isEmpty(genericUrl)) return new String[]{genericUrl, genericName};
        } else {
            if (!TextUtils.isEmpty(universalUrl)) return new String[]{universalUrl, universalName};
            if (!TextUtils.isEmpty(genericUrl)) return new String[]{genericUrl, genericName};
        }
        return new String[]{"", ""};
    }

    private static HttpURLConnection openWithRedirects(String initialUrl, int connectTimeoutMs, int readTimeoutMs, String acceptHeader) throws Exception {
        String currentUrl = initialUrl;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(currentUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("User-Agent", "KronoGram");
            if (!TextUtils.isEmpty(acceptHeader)) {
                conn.setRequestProperty("Accept", acceptHeader);
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (TextUtils.isEmpty(location)) {
                    throw new RuntimeException("HTTP redirect without Location header");
                }
                currentUrl = new URL(new URL(currentUrl), location).toString();
                continue;
            }
            return conn;
        }
        throw new RuntimeException("Too many HTTP redirects");
    }

    public static int compareVersions(String remote, String current) {
        int[] r = parseSemver(remote);
        int[] c = parseSemver(current);
        for (int i = 0; i < 3; i++) {
            if (r[i] != c[i]) {
                return Integer.compare(r[i], c[i]);
            }
        }
        return 0;
    }

    private static int[] parseSemver(String raw) {
        int[] out = new int[]{0, 0, 0};
        if (TextUtils.isEmpty(raw)) {
            return out;
        }
        String cleaned = raw.trim();
        if (cleaned.startsWith("v") || cleaned.startsWith("V")) {
            cleaned = cleaned.substring(1);
        }
        int dashIdx = cleaned.indexOf('-');
        if (dashIdx > 0) {
            cleaned = cleaned.substring(0, dashIdx);
        }
        String[] parts = cleaned.split("\\.");
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            try {
                out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (Throwable ignore) {
            }
        }
        return out;
    }

    private static void showUpdateAvailableDialog(BaseFragment fragment, ReleaseInfo info, String currentVersion) {
        Activity activity = fragment.getParentActivity();
        if (isActivityInvalid(activity)) {
            return;
        }
        StringBuilder message = new StringBuilder();
        message.append(LocaleController.formatString(R.string.KronoUpdaterNewVersionMsg, info.tagName, currentVersion));
        if (!TextUtils.isEmpty(info.body)) {
            String notes = info.body.length() > 1400 ? (info.body.substring(0, 1400) + "…") : info.body;
            message.append("\n\n").append(notes);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoUpdaterNewVersionTitle));
        builder.setMessage(message.toString());
        if (!TextUtils.isEmpty(info.apkDownloadUrl)) {
            builder.setPositiveButton(LocaleController.getString(R.string.KronoUpdaterDownloadInstall), (d, w) -> downloadAndInstallApk(fragment, info));
            builder.setNeutralButton("GitHub", (d, w) -> Browser.openUrl(activity, info.htmlUrl));
        } else {
            builder.setPositiveButton("GitHub", (d, w) -> Browser.openUrl(activity, info.htmlUrl));
        }
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    private static void downloadAndInstallApk(BaseFragment fragment, ReleaseInfo info) {
        Activity activity = fragment.getParentActivity();
        if (isActivityInvalid(activity) || TextUtils.isEmpty(info.apkDownloadUrl)) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            try {
                Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(permIntent);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoUpdaterAllowInstallPermission)).show();
            return;
        }
        if (!downloading.compareAndSet(false, true)) {
            return;
        }

        final Context appContext = activity.getApplicationContext();
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AlertDialog progressDialog = new AlertDialog(activity, AlertDialog.ALERT_TYPE_LOADING);
        progressDialog.setCanCancel(true);
        progressDialog.setOnCancelListener(d -> cancelled.set(true));
        progressDialog.setProgress(0);
        fragment.showDialog(progressDialog);

        Utilities.globalQueue.postRunnable(() -> {
            HttpURLConnection conn = null;
            File outFile = null;
            try {
                File dir = new File(appContext.getCacheDir(), "krono_updates");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                File[] existing = dir.listFiles();
                if (existing != null) {
                    for (File f : existing) {
                        f.delete();
                    }
                }
                String safeName = !TextUtils.isEmpty(info.apkFileName)
                        ? info.apkFileName.replaceAll("[^A-Za-z0-9._-]", "_")
                        : "KronoGram-update.apk";
                if (!safeName.endsWith(".apk")) {
                    safeName += ".apk";
                }
                outFile = new File(dir, safeName);

                conn = openWithRedirects(info.apkDownloadUrl, 15000, 30000, null);
                int code = conn.getResponseCode();
                if (code != 200) {
                    throw new RuntimeException("HTTP " + code);
                }
                long totalBytes = conn.getContentLengthLong();
                long downloadedBytes = 0L;
                int lastPercent = -1;
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (cancelled.get()) {
                            break;
                        }
                        out.write(buf, 0, n);
                        downloadedBytes += n;
                        if (totalBytes > 0) {
                            int percent = (int) Math.min(100, (downloadedBytes * 100L) / totalBytes);
                            if (percent != lastPercent) {
                                lastPercent = percent;
                                final int p = percent;
                                AndroidUtilities.runOnUIThread(() -> {
                                    if (!cancelled.get()) {
                                        try {
                                            progressDialog.setProgress(p);
                                        } catch (Throwable ignore) {
                                        }
                                    }
                                });
                            }
                        }
                    }
                }
                if (cancelled.get()) {
                    if (outFile.exists()) {
                        outFile.delete();
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        downloading.set(false);
                        try {
                            progressDialog.dismiss();
                        } catch (Throwable ignore) {
                        }
                    });
                    return;
                }
                if (outFile.length() <= 0) {
                    throw new RuntimeException("Empty APK file");
                }
                final File finalApk = outFile;
                AndroidUtilities.runOnUIThread(() -> {
                    downloading.set(false);
                    try {
                        progressDialog.dismiss();
                    } catch (Throwable ignore) {
                    }
                    Activity act = fragment.getParentActivity();
                    if (isActivityInvalid(act)) {
                        return;
                    }
                    try {
                        Uri uri = FileProvider.getUriForFile(act, ApplicationLoader.getApplicationId() + ".provider", finalApk);
                        Intent installIntent = new Intent(Intent.ACTION_VIEW);
                        installIntent.setDataAndType(uri, "application/vnd.android.package-archive");
                        installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        act.startActivity(installIntent);
                    } catch (Throwable e) {
                        FileLog.e(e);
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.KronoUpdaterDownloadFailed)).show();
                    }
                });
            } catch (Throwable e) {
                FileLog.e(e);
                if (outFile != null && outFile.exists()) {
                    outFile.delete();
                }
                AndroidUtilities.runOnUIThread(() -> {
                    downloading.set(false);
                    try {
                        progressDialog.dismiss();
                    } catch (Throwable ignore) {
                    }
                    if (!cancelled.get() && !isActivityInvalid(fragment.getParentActivity())) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.KronoUpdaterDownloadFailed)).show();
                    }
                });
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }
}
