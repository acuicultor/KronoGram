package org.telegram.messenger;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LineProgressView;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Privacy-respecting GitHub Releases updater for KronoGram.
 * Sends zero device identifiers, periodically checks at the configured interval (default 6h)
 * via JobScheduler (periodic + catch-up), inexact AlarmManager wakeup, and foreground/service hooks,
 * picks the right ABI (arm64-v8a / armeabi-v7a / universal),
 * and downloads APKs strictly on explicit user confirmation with cancellable progress UI.
 */
public final class KronoUpdater {

    private static final String LOG_TAG = "KronoUpdater";

    public static final String ACTION_OPEN_UPDATE = "org.telegram.messenger.ACTION_KRONO_UPDATE_AVAILABLE";
    public static final String ACTION_ALARM_CHECK = "org.telegram.messenger.ACTION_KRONO_UPDATE_ALARM";
    public static final int UPDATE_JOB_ID = 49102;
    public static final int UPDATE_CATCHUP_JOB_ID = 49103;
    public static final int UPDATE_ALARM_REQUEST_CODE = 49104;
    public static final int UPDATE_NOTIFICATION_ID = 49102;

    private static final String UPDATE_CHANNEL_ID = "kronogram_updates";
    private static final String PREFS_NAME = "krono_updater_prefs";
    private static final String PREF_LAST_AUTO_CHECK_MS = "last_auto_check_ms";
    private static final String PREF_LAST_NOTIFIED_TAG = "last_notified_tag";
    private static final String PREF_LAST_CHECKED_APP_VERSION = "last_checked_app_version";
    private static final String PREF_LAST_CHECK_STATUS = "last_check_status";
    private static final String PREF_CACHED_TAG = "cached_tag";
    private static final String PREF_CACHED_TITLE = "cached_title";
    private static final String PREF_CACHED_BODY = "cached_body";
    private static final String PREF_CACHED_HTML_URL = "cached_html_url";
    private static final String PREF_CACHED_APK_URL = "cached_apk_url";
    private static final String PREF_CACHED_APK_NAME = "cached_apk_name";

    private static final String LATEST_RELEASE_API = "https://api.github.com/repos/acuicultor/KronoGram/releases/latest";
    private static final String RELEASE_TAG_API_PREFIX = "https://api.github.com/repos/acuicultor/KronoGram/releases/tags/";
    private static final String RELEASES_PAGE_URL = "https://github.com/acuicultor/KronoGram/releases";
    private static final long RETRY_COOLDOWN_MS = 15L * 60L * 1000L;
    private static final int MAX_REDIRECTS = 5;
    private static final long MAX_APK_BYTES = 250L * 1024L * 1024L;
    private static final int MAX_RELEASE_JSON_CHARS = 512 * 1024;
    private static final int MAX_CHANGELOG_CHARS = 2500;
    private static final int MAX_NOTIF_NOTES_CHARS = 360;
    private static final Pattern MARKDOWN_LINK_PATTERN = Pattern.compile("\\[([^\\]]+)]\\(([^)]+)\\)");

    private static final AtomicBoolean checking = new AtomicBoolean(false);
    private static final AtomicBoolean downloading = new AtomicBoolean(false);
    private static volatile long lastForegroundAttemptElapsedMs = 0L;
    private static volatile long lastServiceAttemptElapsedMs = 0L;
    private static volatile String lastDialogShownInSessionTag = "";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final ExecutorService CHECK_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "KronoUpdaterCheck");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService DOWNLOAD_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "KronoUpdaterDownload");
        t.setDaemon(true);
        return t;
    });

    public interface BackgroundCheckCallback {
        void onComplete(boolean needsReschedule);
    }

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

    public static boolean isAutoCheckEnabled() {
        KronoConfig.loadConfig();
        return !KronoConfig.isPlayBuild() && KronoConfig.autoCheckUpdates;
    }

    public static int getAutoCheckIntervalHours() {
        return KronoConfig.getAutoCheckUpdateIntervalHours();
    }

    public static long getAutoCheckIntervalMs() {
        return getAutoCheckIntervalHours() * 60L * 60L * 1000L;
    }

    private static long computeFlexMs(long intervalMs) {
        return Math.max(15L * 60L * 1000L, Math.min(60L * 60L * 1000L, intervalMs / 4L));
    }

    private static Context resolveAppContext(Context context) {
        if (context != null) {
            Context app = context.getApplicationContext();
            return app != null ? app : context;
        }
        return ApplicationLoader.applicationContext;
    }

    private static SharedPreferences getPrefs(Context context) {
        Context app = resolveAppContext(context);
        if (app == null) {
            return null;
        }
        return app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static long getLastCheckMs(Context context) {
        return getLastAutoCheckMs(resolveAppContext(context));
    }

    private static long getLastAutoCheckMs(Context context) {
        SharedPreferences prefs = getPrefs(context);
        return prefs != null ? prefs.getLong(PREF_LAST_AUTO_CHECK_MS, 0L) : 0L;
    }

    private static void setLastAutoCheckMs(Context context, long timestampMs) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putLong(PREF_LAST_AUTO_CHECK_MS, timestampMs).apply();
        }
    }

    private static void setLastCheckStatus(Context context, String status) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(PREF_LAST_CHECK_STATUS, status != null ? status : "").apply();
        }
    }

    private static String getLastNotifiedTag(Context context) {
        SharedPreferences prefs = getPrefs(context);
        return prefs != null ? prefs.getString(PREF_LAST_NOTIFIED_TAG, "") : "";
    }

    private static void setLastNotifiedTag(Context context, String tag) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs != null) {
            prefs.edit().putString(PREF_LAST_NOTIFIED_TAG, tag != null ? tag : "").apply();
        }
    }

    private static void syncInstalledVersionState(Context appContext) {
        if (appContext == null) {
            return;
        }
        SharedPreferences prefs = getPrefs(appContext);
        if (prefs == null) {
            return;
        }
        String currentVersion = BuildConfig.BUILD_VERSION_STRING_KRONO;
        String lastKnownVersion = prefs.getString(PREF_LAST_CHECKED_APP_VERSION, "");
        if (!currentVersion.equals(lastKnownVersion)) {
            SharedPreferences.Editor editor = prefs.edit();
            editor.putString(PREF_LAST_CHECKED_APP_VERSION, currentVersion);
            if (!TextUtils.isEmpty(lastKnownVersion) || prefs.getLong(PREF_LAST_AUTO_CHECK_MS, 0L) > 0L) {
                editor.putLong(PREF_LAST_AUTO_CHECK_MS, 0L);
            }
            String cachedTag = prefs.getString(PREF_CACHED_TAG, "");
            if (!TextUtils.isEmpty(cachedTag) && compareVersions(cachedTag, currentVersion) <= 0) {
                editor.remove(PREF_CACHED_TAG)
                        .remove(PREF_CACHED_TITLE)
                        .remove(PREF_CACHED_BODY)
                        .remove(PREF_CACHED_HTML_URL)
                        .remove(PREF_CACHED_APK_URL)
                        .remove(PREF_CACHED_APK_NAME);
            }
            String lastNotified = prefs.getString(PREF_LAST_NOTIFIED_TAG, "");
            if (!TextUtils.isEmpty(lastNotified) && compareVersions(lastNotified, currentVersion) <= 0) {
                editor.remove(PREF_LAST_NOTIFIED_TAG);
                cancelUpdateNotification(appContext);
            }
            editor.apply();
            lastDialogShownInSessionTag = "";
            lastForegroundAttemptElapsedMs = 0L;
            lastServiceAttemptElapsedMs = 0L;
            Log.i(LOG_TAG, "Installed version changed (" + lastKnownVersion + " -> " + currentVersion + "), reset check cooldown");
        }
    }

    public static ReleaseInfo getCachedAvailableRelease(Context context) {
        Context appContext = resolveAppContext(context);
        if (appContext == null || KronoConfig.isPlayBuild()) {
            return null;
        }
        syncInstalledVersionState(appContext);
        ReleaseInfo cached = loadCachedRelease(appContext);
        if (cached != null && compareVersions(cached.tagName, BuildConfig.BUILD_VERSION_STRING_KRONO) > 0) {
            return cached;
        }
        return null;
    }

    public static boolean hasUpdateNotificationPermission(Context context) {
        Context appContext = resolveAppContext(context);
        if (appContext == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        try {
            if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    NotificationChannel channel = nm.getNotificationChannel(UPDATE_CHANNEL_ID);
                    if (channel != null && channel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                        return false;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return true;
    }

    private static void saveCachedRelease(Context context, ReleaseInfo info) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs == null || info == null) {
            return;
        }
        prefs.edit()
                .putString(PREF_CACHED_TAG, info.tagName != null ? info.tagName : "")
                .putString(PREF_CACHED_TITLE, info.title != null ? info.title : "")
                .putString(PREF_CACHED_BODY, info.body != null ? info.body : "")
                .putString(PREF_CACHED_HTML_URL, info.htmlUrl != null ? info.htmlUrl : RELEASES_PAGE_URL)
                .putString(PREF_CACHED_APK_URL, info.apkDownloadUrl != null ? info.apkDownloadUrl : "")
                .putString(PREF_CACHED_APK_NAME, info.apkFileName != null ? info.apkFileName : "")
                .apply();
    }

    private static ReleaseInfo loadCachedRelease(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs == null) {
            return null;
        }
        String tag = prefs.getString(PREF_CACHED_TAG, "");
        if (TextUtils.isEmpty(tag)) {
            return null;
        }
        String title = prefs.getString(PREF_CACHED_TITLE, tag);
        String body = prefs.getString(PREF_CACHED_BODY, "");
        String htmlUrl = prefs.getString(PREF_CACHED_HTML_URL, RELEASES_PAGE_URL);
        if (!isAllowedGithubHttpsUrl(htmlUrl, false)) {
            htmlUrl = RELEASES_PAGE_URL;
        }
        String apkUrl = prefs.getString(PREF_CACHED_APK_URL, "");
        if (!TextUtils.isEmpty(apkUrl) && !isAllowedGithubHttpsUrl(apkUrl, true)) {
            apkUrl = "";
        }
        String apkName = prefs.getString(PREF_CACHED_APK_NAME, "");
        return new ReleaseInfo(tag, title, body, htmlUrl, apkUrl, apkName);
    }

    private static void clearCachedRelease(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs == null) {
            return;
        }
        prefs.edit()
                .remove(PREF_CACHED_TAG)
                .remove(PREF_CACHED_TITLE)
                .remove(PREF_CACHED_BODY)
                .remove(PREF_CACHED_HTML_URL)
                .remove(PREF_CACHED_APK_URL)
                .remove(PREF_CACHED_APK_NAME)
                .apply();
    }

    private static PendingIntent buildAlarmPendingIntent(Context appContext) {
        Intent intent = new Intent(appContext, KronoUpdateAlarmReceiver.class);
        intent.setAction(ACTION_ALARM_CHECK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(appContext, UPDATE_ALARM_REQUEST_CODE, intent, flags);
    }

    private static void cancelBackgroundAlarm(Context appContext) {
        try {
            AlarmManager am = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.cancel(buildAlarmPendingIntent(appContext));
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void syncBackgroundCheckSchedule(Context context) {
        Context appContext = resolveAppContext(context);
        if (appContext == null) {
            return;
        }
        try {
            syncInstalledVersionState(appContext);
            JobScheduler scheduler = (JobScheduler) appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (!isAutoCheckEnabled()) {
                if (scheduler != null) {
                    scheduler.cancel(UPDATE_JOB_ID);
                    scheduler.cancel(UPDATE_CATCHUP_JOB_ID);
                }
                cancelBackgroundAlarm(appContext);
                cancelUpdateNotification(appContext);
                Log.i(LOG_TAG, "syncSchedule: auto-check disabled, cancelled jobs & alarm");
                return;
            }

            long intervalMs = getAutoCheckIntervalMs();
            long flexMs = computeFlexMs(intervalMs);
            long now = System.currentTimeMillis();
            long lastCheckMs = getLastAutoCheckMs(appContext);
            long elapsedSinceCheckMs = lastCheckMs > 0L ? Math.max(0L, now - lastCheckMs) : intervalMs;
            long remainingMs = lastCheckMs > 0L ? Math.max(0L, intervalMs - elapsedSinceCheckMs) : 0L;

            if (scheduler != null) {
                ComponentName component = new ComponentName(appContext, KronoUpdateCheckJobService.class);
                boolean needsPeriodicSchedule = true;
                if (Build.VERSION.SDK_INT >= 24) {
                    JobInfo existing = scheduler.getPendingJob(UPDATE_JOB_ID);
                    if (existing != null && existing.isPeriodic() && existing.getIntervalMillis() == intervalMs) {
                        needsPeriodicSchedule = false;
                    }
                }
                if (needsPeriodicSchedule) {
                    JobInfo.Builder builder = new JobInfo.Builder(UPDATE_JOB_ID, component)
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                            .setPersisted(true);
                    if (Build.VERSION.SDK_INT >= 24) {
                        builder.setPeriodic(intervalMs, flexMs);
                    } else {
                        builder.setPeriodic(intervalMs);
                    }
                    try {
                        scheduler.schedule(builder.build());
                    } catch (SecurityException e) {
                        JobInfo.Builder fallback = new JobInfo.Builder(UPDATE_JOB_ID, component)
                                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                                .setPersisted(false);
                        if (Build.VERSION.SDK_INT >= 24) {
                            fallback.setPeriodic(intervalMs, flexMs);
                        } else {
                            fallback.setPeriodic(intervalMs);
                        }
                        scheduler.schedule(fallback.build());
                    }
                }

                // Schedule a one-shot catch-up job when overdue or due before the periodic window fires
                long firstPeriodicWindowStart = Math.max(0L, intervalMs - flexMs);
                if (lastCheckMs <= 0L || remainingMs < firstPeriodicWindowStart) {
                    boolean scheduleCatchup = true;
                    if (Build.VERSION.SDK_INT >= 24) {
                        JobInfo existingCatchup = scheduler.getPendingJob(UPDATE_CATCHUP_JOB_ID);
                        if (existingCatchup != null && !existingCatchup.isPeriodic()) {
                            if (remainingMs == 0L && existingCatchup.getMinLatencyMillis() > 60_000L) {
                                scheduleCatchup = true;
                            } else {
                                scheduleCatchup = false;
                            }
                        }
                    }
                    if (scheduleCatchup) {
                        long minLatency = remainingMs == 0L ? 3_000L : remainingMs;
                        long maxDeadline = remainingMs + 30L * 60L * 1000L;
                        JobInfo.Builder catchup = new JobInfo.Builder(UPDATE_CATCHUP_JOB_ID, component)
                                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                                .setMinimumLatency(minLatency)
                                .setOverrideDeadline(maxDeadline)
                                .setPersisted(true);
                        try {
                            scheduler.schedule(catchup.build());
                        } catch (SecurityException e) {
                            catchup.setPersisted(false);
                            scheduler.schedule(catchup.build());
                        }
                    }
                } else {
                    scheduler.cancel(UPDATE_CATCHUP_JOB_ID);
                }
            }

            // Avoid waking the CPU out of Doze via AlarmManager when JobScheduler is available;
            // JobScheduler already batches network-aware periodic and catch-up update checks efficiently.
            if (scheduler != null) {
                cancelBackgroundAlarm(appContext);
            } else {
                try {
                    AlarmManager am = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
                    if (am != null) {
                        long alarmDelayMs = Math.max(15_000L, remainingMs);
                        long triggerAtElapsed = SystemClock.elapsedRealtime() + alarmDelayMs;
                        PendingIntent pi = buildAlarmPendingIntent(appContext);
                        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, triggerAtElapsed, intervalMs, pi);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }

            Log.i(LOG_TAG, "syncSchedule: interval=" + getAutoCheckIntervalHours() + "h remainingMin=" + (remainingMs / 60_000L) + " notifPerm=" + hasUpdateNotificationPermission(appContext));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void onAlarmWakeup(Context context, BroadcastReceiver.PendingResult pendingResult) {
        final Context appContext = resolveAppContext(context);
        final AtomicBoolean finished = new AtomicBoolean(false);
        Runnable finishSafe = () -> {
            if (pendingResult != null && finished.compareAndSet(false, true)) {
                try {
                    pendingResult.finish();
                } catch (Throwable ignore) {
                }
            }
        };
        if (appContext == null || !isAutoCheckEnabled()) {
            if (appContext != null) {
                syncBackgroundCheckSchedule(appContext);
            }
            finishSafe.run();
            return;
        }
        syncInstalledVersionState(appContext);
        long now = System.currentTimeMillis();
        long lastCheckMs = getLastAutoCheckMs(appContext);
        long intervalMs = getAutoCheckIntervalMs();
        if (lastCheckMs > 0L && (now - lastCheckMs) < (intervalMs - 60_000L)) {
            Log.i(LOG_TAG, "alarmWakeup: not due yet, rescheduling remaining=" + ((intervalMs - (now - lastCheckMs)) / 60_000L) + "m");
            syncBackgroundCheckSchedule(appContext);
            finishSafe.run();
            return;
        }
        MAIN_HANDLER.postDelayed(finishSafe, 9_000L);
        runBackgroundUpdateCheck(appContext, "alarm", null, needsReschedule -> {
            MAIN_HANDLER.removeCallbacks(finishSafe);
            syncBackgroundCheckSchedule(appContext);
            finishSafe.run();
        });
    }

    public static void maybeBackgroundCheckFromService(Context context) {
        final Context appContext = resolveAppContext(context);
        if (appContext == null || !isAutoCheckEnabled()) {
            return;
        }
        syncInstalledVersionState(appContext);
        long now = System.currentTimeMillis();
        long lastCheckMs = getLastAutoCheckMs(appContext);
        long intervalMs = getAutoCheckIntervalMs();
        if (lastCheckMs > 0L && (now - lastCheckMs) < intervalMs) {
            return;
        }
        long elapsed = SystemClock.elapsedRealtime();
        if (lastServiceAttemptElapsedMs > 0L && (elapsed - lastServiceAttemptElapsedMs) < RETRY_COOLDOWN_MS) {
            return;
        }
        lastServiceAttemptElapsedMs = elapsed;
        runBackgroundUpdateCheck(appContext, "service", null, needsReschedule -> syncBackgroundCheckSchedule(appContext));
    }

    public static void runBackgroundUpdateCheck(Context context, AtomicBoolean cancelled, BackgroundCheckCallback callback) {
        runBackgroundUpdateCheck(context, "job", cancelled, callback);
    }

    public static void runBackgroundUpdateCheck(Context context, String source, AtomicBoolean cancelled, BackgroundCheckCallback callback) {
        final Context appContext = resolveAppContext(context);
        if (appContext == null || !isAutoCheckEnabled()) {
            if (appContext != null) {
                syncBackgroundCheckSchedule(appContext);
            }
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        syncInstalledVersionState(appContext);
        if (!checking.compareAndSet(false, true)) {
            Log.i(LOG_TAG, "bgCheck(" + source + "): skipped, check already running");
            if (callback != null) {
                callback.onComplete(false);
            }
            return;
        }
        Log.i(LOG_TAG, "bgCheck(" + source + "): starting");
        CHECK_EXECUTOR.execute(() -> {
            boolean needsReschedule = false;
            try {
                if (cancelled != null && cancelled.get()) {
                    return;
                }
                ReleaseInfo info = fetchLatestRelease();
                if (cancelled != null && cancelled.get()) {
                    return;
                }
                if (info == null) {
                    setLastCheckStatus(appContext, "failed");
                    needsReschedule = true;
                    Log.i(LOG_TAG, "bgCheck(" + source + "): failed to fetch release metadata");
                    return;
                }
                setLastAutoCheckMs(appContext, System.currentTimeMillis());
                setLastCheckStatus(appContext, "ok");
                String currentVersion = BuildConfig.BUILD_VERSION_STRING_KRONO;
                int cmp = compareVersions(info.tagName, currentVersion);
                Log.i(LOG_TAG, "bgCheck(" + source + "): remote=" + info.tagName + " current=" + currentVersion + " cmp=" + cmp);
                if (cmp > 0) {
                    saveCachedRelease(appContext, info);
                    String lastNotified = getLastNotifiedTag(appContext);
                    if (!info.tagName.equalsIgnoreCase(lastNotified)) {
                        if (showUpdateNotification(appContext, info, currentVersion)) {
                            setLastNotifiedTag(appContext, info.tagName);
                        }
                    } else {
                        Log.i(LOG_TAG, "bgCheck(" + source + "): already notified for " + info.tagName);
                    }
                } else {
                    clearCachedRelease(appContext);
                    cancelUpdateNotification(appContext);
                }
            } catch (Throwable e) {
                FileLog.e(e);
                setLastCheckStatus(appContext, "error");
                needsReschedule = true;
                Log.i(LOG_TAG, "bgCheck(" + source + "): exception=" + e.getClass().getSimpleName());
            } finally {
                checking.set(false);
                syncBackgroundCheckSchedule(appContext);
                if (callback != null) {
                    callback.onComplete(needsReschedule);
                }
            }
        });
    }

    public static void handleUpdateNotificationTap(BaseFragment fragment) {
        if (fragment == null || isActivityInvalid(fragment.getParentActivity())) {
            return;
        }
        Context appContext = resolveAppContext(fragment.getParentActivity());
        cancelUpdateNotification(appContext);
        if (KronoConfig.isPlayBuild()) {
            Browser.openUrl(fragment.getParentActivity(), BuildVars.PLAYSTORE_APP_URL);
            return;
        }
        String currentVersion = BuildConfig.BUILD_VERSION_STRING_KRONO;
        ReleaseInfo cached = loadCachedRelease(appContext);
        if (cached != null && compareVersions(cached.tagName, currentVersion) > 0) {
            showUpdateAvailableDialog(fragment, cached, currentVersion);
        } else {
            checkForUpdates(fragment, true);
        }
    }

    public static void cancelUpdateNotification(Context context) {
        Context appContext = resolveAppContext(context);
        if (appContext == null) {
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(UPDATE_NOTIFICATION_ID);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void ensureUpdateNotificationChannel(Context appContext, NotificationManager nm) {
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            try {
                NotificationChannel channel = new NotificationChannel(
                        UPDATE_CHANNEL_ID,
                        getLocalizedString(appContext, R.string.KronoUpdaterChannelName),
                        NotificationManager.IMPORTANCE_DEFAULT
                );
                channel.setDescription(getLocalizedString(appContext, R.string.KronoUpdaterChannelDesc));
                channel.setShowBadge(true);
                nm.createNotificationChannel(channel);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    private static String getLocalizedString(Context appContext, int resId) {
        try {
            String value = LocaleController.getString(resId);
            if (!TextUtils.isEmpty(value) && !value.startsWith("LOC_ERR")) {
                return value;
            }
        } catch (Throwable ignore) {
        }
        try {
            return appContext.getString(resId);
        } catch (Throwable ignore) {
            return "";
        }
    }

    private static String formatLocalizedString(Context appContext, int resId, Object... args) {
        try {
            String value = LocaleController.formatString(resId, args);
            if (!TextUtils.isEmpty(value) && !value.startsWith("LOC_ERR")) {
                return value;
            }
        } catch (Throwable ignore) {
        }
        try {
            return appContext.getString(resId, args);
        } catch (Throwable ignore) {
            return "";
        }
    }

    private static boolean showUpdateNotification(Context appContext, ReleaseInfo info, String currentVersion) {
        if (appContext == null || info == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                Log.i(LOG_TAG, "notify: skipped (POST_NOTIFICATIONS not granted)");
                return false;
            }
        }
        try {
            if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
                Log.i(LOG_TAG, "notify: skipped (app notifications disabled by user)");
                return false;
            }
            NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return false;
            }
            ensureUpdateNotificationChannel(appContext, nm);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = nm.getNotificationChannel(UPDATE_CHANNEL_ID);
                if (channel != null && channel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                    Log.i(LOG_TAG, "notify: skipped (channel kronogram_updates disabled)");
                    return false;
                }
            }

            Intent launchIntent = new Intent(appContext, LaunchActivity.class);
            launchIntent.setAction(ACTION_OPEN_UPDATE);
            launchIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent contentIntent = PendingIntent.getActivity(appContext, UPDATE_NOTIFICATION_ID, launchIntent, pendingFlags);

            String title = getLocalizedString(appContext, R.string.KronoUpdaterNewVersionTitle) + " · " + info.tagName;
            String shortText = formatLocalizedString(appContext, R.string.KronoUpdaterNewVersionMsg, info.tagName, currentVersion);
            StringBuilder expanded = new StringBuilder(shortText);
            if (!TextUtils.isEmpty(info.body)) {
                CharSequence formatted = formatReleaseNotesForDialog(info.body);
                if (!TextUtils.isEmpty(formatted)) {
                    String notes = formatted.toString().trim();
                    if (notes.length() > MAX_NOTIF_NOTES_CHARS) {
                        int cut = notes.lastIndexOf('\n', MAX_NOTIF_NOTES_CHARS);
                        if (cut < MAX_NOTIF_NOTES_CHARS / 2) {
                            cut = notes.lastIndexOf(' ', MAX_NOTIF_NOTES_CHARS);
                        }
                        if (cut <= 0) {
                            cut = MAX_NOTIF_NOTES_CHARS;
                        }
                        notes = notes.substring(0, cut).trim() + "…";
                    }
                    if (!TextUtils.isEmpty(notes)) {
                        expanded.append("\n\n").append(notes);
                    }
                }
            }

            NotificationCompat.Builder builder = new NotificationCompat.Builder(appContext, UPDATE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.notification)
                    .setContentTitle(title)
                    .setContentText(shortText)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(expanded.toString()))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(contentIntent);

            nm.notify(UPDATE_NOTIFICATION_ID, builder.build());
            Log.i(LOG_TAG, "notify: posted for " + info.tagName);
            return true;
        } catch (Throwable e) {
            FileLog.e(e);
            Log.i(LOG_TAG, "notify: failed (" + e.getClass().getSimpleName() + ")");
            return false;
        }
    }

    public static void maybeAutoCheck(BaseFragment fragment) {
        if (fragment == null || isActivityInvalid(fragment.getParentActivity())) {
            return;
        }
        Context appContext = resolveAppContext(fragment.getParentActivity());
        syncBackgroundCheckSchedule(appContext);

        // If a newer cached update was already detected (e.g. from background notification),
        // present it on app open once per process session unless the user already dismissed it here.
        ReleaseInfo cached = getCachedAvailableRelease(appContext);
        String currentVersion = BuildConfig.BUILD_VERSION_STRING_KRONO;
        if (cached != null && !cached.tagName.equalsIgnoreCase(lastDialogShownInSessionTag)) {
            lastDialogShownInSessionTag = cached.tagName;
            cancelUpdateNotification(appContext);
            Log.i(LOG_TAG, "maybeAutoCheck: showing cached update dialog for " + cached.tagName);
            showUpdateAvailableDialog(fragment, cached, currentVersion);
        }

        if (!isAutoCheckEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        long lastCheckMs = getLastAutoCheckMs(appContext);
        long intervalMs = getAutoCheckIntervalMs();
        long ageMs = lastCheckMs > 0L ? Math.max(0L, now - lastCheckMs) : intervalMs;
        if (lastCheckMs > 0L && ageMs < intervalMs) {
            Log.i(LOG_TAG, "maybeAutoCheck: cooldown active, remaining=" + ((intervalMs - ageMs) / 60_000L) + "m");
            return;
        }
        long elapsed = SystemClock.elapsedRealtime();
        if (lastForegroundAttemptElapsedMs > 0L && elapsed - lastForegroundAttemptElapsedMs < RETRY_COOLDOWN_MS) {
            Log.i(LOG_TAG, "maybeAutoCheck: retry cooldown active");
            return;
        }
        lastForegroundAttemptElapsedMs = elapsed;
        checkForUpdates(fragment, false);
    }

    public static void checkForUpdates(BaseFragment fragment, boolean manual) {
        checkForUpdates(fragment, manual, null);
    }

    public static void checkForUpdates(BaseFragment fragment, boolean manual, Runnable onFinished) {
        if (fragment == null || isActivityInvalid(fragment.getParentActivity())) {
            if (onFinished != null) {
                onFinished.run();
            }
            return;
        }
        if (KronoConfig.isPlayBuild()) {
            if (manual) {
                Browser.openUrl(fragment.getParentActivity(), BuildVars.PLAYSTORE_APP_URL);
            }
            if (onFinished != null) {
                onFinished.run();
            }
            return;
        }
        final Context appContext = resolveAppContext(fragment.getParentActivity());
        syncInstalledVersionState(appContext);
        if (!checking.compareAndSet(false, true)) {
            if (manual) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoUpdaterChecking)).show();
            }
            if (onFinished != null) {
                onFinished.run();
            }
            return;
        }
        if (manual) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoUpdaterChecking)).show();
        }
        Log.i(LOG_TAG, "checkForUpdates(manual=" + manual + "): starting");
        CHECK_EXECUTOR.execute(() -> {
            try {
                final ReleaseInfo info = fetchLatestRelease();
                final String currentVersion = BuildConfig.BUILD_VERSION_STRING_KRONO;
                ReleaseInfo currentRelease = null;
                if (manual && info != null) {
                    int bgCmp = compareVersions(info.tagName, currentVersion);
                    if (bgCmp == 0) {
                        currentRelease = info;
                    } else if (bgCmp < 0) {
                        currentRelease = fetchReleaseForVersion(currentVersion);
                    }
                }
                final ReleaseInfo resolvedCurrentRelease = currentRelease;
                AndroidUtilities.runOnUIThread(() -> {
                    checking.set(false);
                    if (info != null) {
                        setLastAutoCheckMs(appContext, System.currentTimeMillis());
                        setLastCheckStatus(appContext, "ok");
                    } else {
                        setLastCheckStatus(appContext, "failed");
                    }
                    syncBackgroundCheckSchedule(appContext);
                    if (isActivityInvalid(fragment.getParentActivity())) {
                        if (info != null) {
                            int cmp = compareVersions(info.tagName, currentVersion);
                            Log.i(LOG_TAG, "checkForUpdates(detached): remote=" + info.tagName + " current=" + currentVersion + " cmp=" + cmp);
                            if (cmp > 0) {
                                saveCachedRelease(appContext, info);
                                if (!info.tagName.equalsIgnoreCase(getLastNotifiedTag(appContext))) {
                                    if (showUpdateNotification(appContext, info, currentVersion)) {
                                        setLastNotifiedTag(appContext, info.tagName);
                                    }
                                }
                            } else {
                                clearCachedRelease(appContext);
                                cancelUpdateNotification(appContext);
                            }
                        }
                        if (onFinished != null) {
                            onFinished.run();
                        }
                        return;
                    }
                    if (info == null) {
                        Log.i(LOG_TAG, "checkForUpdates(manual=" + manual + "): fetch failed");
                        if (manual) {
                            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.KronoUpdaterCheckFailed)).show();
                        }
                        if (onFinished != null) {
                            onFinished.run();
                        }
                        return;
                    }
                    int cmp = compareVersions(info.tagName, currentVersion);
                    Log.i(LOG_TAG, "checkForUpdates(manual=" + manual + "): remote=" + info.tagName + " current=" + currentVersion + " cmp=" + cmp);
                    if (cmp > 0) {
                        saveCachedRelease(appContext, info);
                        setLastNotifiedTag(appContext, info.tagName);
                        cancelUpdateNotification(appContext);
                        if (manual || !info.tagName.equalsIgnoreCase(lastDialogShownInSessionTag)) {
                            lastDialogShownInSessionTag = info.tagName;
                            showUpdateAvailableDialog(fragment, info, currentVersion);
                        }
                    } else {
                        clearCachedRelease(appContext);
                        cancelUpdateNotification(appContext);
                        if (manual) {
                            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, LocaleController.formatString(R.string.KronoUpdaterUpToDate, currentVersion)).show();
                            showCurrentVersionChangelogDialog(fragment, currentVersion, resolvedCurrentRelease, info);
                        }
                    }
                    if (onFinished != null) {
                        onFinished.run();
                    }
                });
            } catch (Throwable e) {
                FileLog.e(e);
                setLastCheckStatus(appContext, "error");
                Log.i(LOG_TAG, "checkForUpdates(manual=" + manual + "): exception=" + e.getClass().getSimpleName());
                AndroidUtilities.runOnUIThread(() -> {
                    checking.set(false);
                    if (manual && !isActivityInvalid(fragment.getParentActivity())) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.KronoUpdaterCheckFailed)).show();
                    }
                    if (onFinished != null) {
                        onFinished.run();
                    }
                });
            }
        });
    }

    private static boolean isActivityInvalid(Activity activity) {
        return activity == null || activity.isFinishing() || activity.isDestroyed();
    }

    private static ReleaseInfo fetchLatestRelease() throws Exception {
        return fetchReleaseByUrl(LATEST_RELEASE_API);
    }

    private static ReleaseInfo fetchReleaseForVersion(String currentVersion) {
        if (TextUtils.isEmpty(currentVersion)) {
            return null;
        }
        String trimmed = currentVersion.trim();
        if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            trimmed = trimmed.substring(1);
        }
        String[] candidateTags = new String[]{"v" + trimmed, trimmed};
        for (String tag : candidateTags) {
            try {
                ReleaseInfo info = fetchReleaseByUrl(RELEASE_TAG_API_PREFIX + Uri.encode(tag));
                if (info != null) {
                    return info;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return null;
    }

    private static ReleaseInfo fetchReleaseByUrl(String apiUrl) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = openWithRedirects(apiUrl, 10000, 10000, "application/vnd.github+json", false);
            int code = conn.getResponseCode();
            if (code != 200) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                int read;
                while ((read = reader.read(buf)) != -1) {
                    if (read > 0) {
                        if (sb.length() + read > MAX_RELEASE_JSON_CHARS) {
                            throw new java.io.IOException("Release metadata response too large");
                        }
                        sb.append(buf, 0, read);
                    }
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
            if (!isAllowedGithubHttpsUrl(htmlUrl, false)) {
                htmlUrl = RELEASES_PAGE_URL;
            }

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
                if (!lower.endsWith(".apk") || !isAllowedGithubHttpsUrl(dlUrl, true)) {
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

    private static boolean isAllowedGithubHttpsUrl(String rawUrl, boolean allowReleaseAssets) {
        if (TextUtils.isEmpty(rawUrl)) {
            return false;
        }
        try {
            URL url = new URL(rawUrl.trim());
            if (!"https".equalsIgnoreCase(url.getProtocol())) {
                return false;
            }
            String host = url.getHost();
            if (TextUtils.isEmpty(host)) {
                return false;
            }
            String h = host.toLowerCase(Locale.US);
            if ("api.github.com".equals(h) || "github.com".equals(h)) {
                return true;
            }
            if (allowReleaseAssets) {
                return "objects.githubusercontent.com".equals(h)
                        || "release-assets.githubusercontent.com".equals(h)
                        || "github-releases.githubusercontent.com".equals(h)
                        || "uploads.github.com".equals(h);
            }
            return false;
        } catch (Throwable ignore) {
            return false;
        }
    }

    private static HttpURLConnection openWithRedirects(String initialUrl, int connectTimeoutMs, int readTimeoutMs, String acceptHeader, boolean allowReleaseAssets) throws Exception {
        String currentUrl = initialUrl;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            if (!isAllowedGithubHttpsUrl(currentUrl, allowReleaseAssets)) {
                throw new SecurityException("Blocked untrusted update URL");
            }
            HttpURLConnection conn = KronoTranslateManager.openProxiedConnection(currentUrl);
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
                if (!isAllowedGithubHttpsUrl(currentUrl, allowReleaseAssets)) {
                    throw new SecurityException("Blocked untrusted redirect URL");
                }
                continue;
            }
            return conn;
        }
        throw new RuntimeException("Too many HTTP redirects");
    }

    private static Set<String> extractSigningDigests(PackageInfo info, boolean includeHistory) {
        Set<String> digests = new HashSet<>();
        if (info == null) {
            return digests;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.signingInfo != null) {
                SigningInfo si = info.signingInfo;
                Signature[] signers = si.getApkContentsSigners();
                if (signers != null) {
                    for (Signature sig : signers) {
                        if (sig != null) {
                            digests.add(Utilities.bytesToHex(md.digest(sig.toByteArray())));
                        }
                    }
                }
                if (includeHistory) {
                    Signature[] history = si.getSigningCertificateHistory();
                    if (history != null) {
                        for (Signature sig : history) {
                            if (sig != null) {
                                digests.add(Utilities.bytesToHex(md.digest(sig.toByteArray())));
                            }
                        }
                    }
                }
            } else if (info.signatures != null) {
                for (Signature sig : info.signatures) {
                    if (sig != null) {
                        digests.add(Utilities.bytesToHex(md.digest(sig.toByteArray())));
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return digests;
    }

    @SuppressWarnings("deprecation")
    private static boolean verifyDownloadedApkMatchesInstalled(Context appContext, File apkFile) {
        if (appContext == null || apkFile == null || !apkFile.exists()) {
            return false;
        }
        try {
            PackageManager pm = appContext.getPackageManager();
            int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? PackageManager.GET_SIGNING_CERTIFICATES
                    : PackageManager.GET_SIGNATURES;
            PackageInfo installedInfo = pm.getPackageInfo(appContext.getPackageName(), flags);
            PackageInfo archiveInfo = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), flags);
            if (installedInfo == null || archiveInfo == null) {
                return false;
            }
            if (!appContext.getPackageName().equals(archiveInfo.packageName)) {
                return false;
            }
            long installedVersionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? installedInfo.getLongVersionCode()
                    : installedInfo.versionCode;
            long archiveVersionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? archiveInfo.getLongVersionCode()
                    : archiveInfo.versionCode;
            if (archiveVersionCode < installedVersionCode) {
                return false;
            }
            Set<String> installedDigests = extractSigningDigests(installedInfo, true);
            Set<String> archiveDigests = extractSigningDigests(archiveInfo, false);
            return !installedDigests.isEmpty() && !archiveDigests.isEmpty() && installedDigests.containsAll(archiveDigests);
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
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
        SpannableStringBuilder message = new SpannableStringBuilder();
        message.append(LocaleController.formatString(R.string.KronoUpdaterNewVersionMsg, info.tagName, currentVersion));
        if (!TextUtils.isEmpty(info.body)) {
            CharSequence formattedNotes = formatReleaseNotesForDialog(info.body);
            if (!TextUtils.isEmpty(formattedNotes)) {
                message.append("\n\n").append(formattedNotes);
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoUpdaterNewVersionTitle));
        builder.setMessage(message);
        if (!TextUtils.isEmpty(info.apkDownloadUrl)) {
            builder.setPositiveButton(LocaleController.getString(R.string.KronoUpdaterDownloadInstall), (d, w) -> downloadAndInstallApk(fragment, info));
            builder.setNeutralButton(LocaleController.getString(R.string.KronoGitHub), (d, w) -> Browser.openUrl(activity, info.htmlUrl));
        } else {
            builder.setPositiveButton(LocaleController.getString(R.string.KronoGitHub), (d, w) -> Browser.openUrl(activity, info.htmlUrl));
        }
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    private static void showCurrentVersionChangelogDialog(BaseFragment fragment, String currentVersion, ReleaseInfo currentRelease, ReleaseInfo latestRelease) {
        Activity activity = fragment.getParentActivity();
        if (isActivityInvalid(activity)) {
            return;
        }
        SpannableStringBuilder message = new SpannableStringBuilder();
        String targetUrl = RELEASES_PAGE_URL;

        if (currentRelease != null) {
            if (!TextUtils.isEmpty(currentRelease.htmlUrl)) {
                targetUrl = currentRelease.htmlUrl;
            }
            CharSequence formattedNotes = !TextUtils.isEmpty(currentRelease.body) ? formatReleaseNotesForDialog(currentRelease.body) : "";
            if (!TextUtils.isEmpty(formattedNotes)) {
                message.append(formattedNotes);
            } else {
                message.append(LocaleController.getString(R.string.KronoUpdaterNoChangelog));
            }
        } else {
            String latestTag = latestRelease != null && !TextUtils.isEmpty(latestRelease.tagName) ? latestRelease.tagName : "-";
            if (latestRelease != null && !TextUtils.isEmpty(latestRelease.htmlUrl)) {
                targetUrl = latestRelease.htmlUrl;
            }
            message.append(LocaleController.formatString(R.string.KronoUpdaterUnreleasedBuild, currentVersion, latestTag));
            if (latestRelease != null && !TextUtils.isEmpty(latestRelease.body)) {
                CharSequence formattedLatest = formatReleaseNotesForDialog(latestRelease.body);
                if (!TextUtils.isEmpty(formattedLatest)) {
                    message.append("\n\n");
                    int headerStart = message.length();
                    message.append(latestTag);
                    message.setSpan(new StyleSpan(Typeface.BOLD), headerStart, message.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    message.append("\n").append(formattedLatest);
                }
            }
        }

        final String githubUrl = targetUrl;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.formatString(R.string.KronoUpdaterCurrentChangelogTitle, currentVersion));
        builder.setMessage(message);
        builder.setPositiveButton(LocaleController.getString(R.string.OK), null);
        builder.setNeutralButton(LocaleController.getString(R.string.KronoGitHub), (d, w) -> Browser.openUrl(activity, githubUrl));
        fragment.showDialog(builder.create());
    }

    private static boolean isAppLanguageSpanish() {
        try {
            LocaleController lc = LocaleController.getInstance();
            LocaleController.LocaleInfo info = lc.getCurrentLocaleInfo();
            if (info != null) {
                boolean hasExplicitCode = !TextUtils.isEmpty(info.shortName) || !TextUtils.isEmpty(info.baseLangCode);
                if (hasExplicitCode) {
                    return isSpanishLangCode(info.shortName) || isSpanishLangCode(info.baseLangCode);
                }
            }
            Locale current = lc.getCurrentLocale();
            if (current != null) {
                return isSpanishLangCode(current.getLanguage());
            }
        } catch (Throwable ignore) {
        }
        return isSpanishLangCode(Locale.getDefault().getLanguage());
    }

    private static boolean isSpanishLangCode(String code) {
        if (TextUtils.isEmpty(code)) {
            return false;
        }
        String normalized = code.trim().toLowerCase(Locale.US);
        return normalized.equals("es") || normalized.startsWith("es_") || normalized.startsWith("es-");
    }

    private static boolean isHorizontalRule(String trimmed) {
        return trimmed.equals("---") || trimmed.equals("***") || trimmed.equals("___")
                || trimmed.matches("^[-*_]{3,}$");
    }

    private static boolean isLanguageSwitcherLine(String trimmed) {
        return trimmed.contains("🇪🇸") && (trimmed.contains("🇬🇧") || trimmed.contains("🇺🇸"));
    }

    private static boolean isSpanishSectionHeader(String headingText) {
        String lower = headingText.toLowerCase(Locale.US);
        return headingText.contains("🇪🇸")
                || lower.contains("notas de lanzamiento")
                || lower.contains("español");
    }

    private static boolean isEnglishSectionHeader(String headingText) {
        String lower = headingText.toLowerCase(Locale.US);
        return headingText.contains("🇬🇧")
                || headingText.contains("🇺🇸")
                || lower.contains("release notes")
                || lower.contains("english")
                || lower.contains("what's new");
    }

    private static boolean isDownloadsSectionHeader(String headingText) {
        String lower = headingText.toLowerCase(Locale.US);
        return lower.contains("descargas") || lower.contains("downloads");
    }

    private static String stripMarkdownHeadingPrefix(String trimmed) {
        int i = 0;
        while (i < trimmed.length() && trimmed.charAt(i) == '#') {
            i++;
        }
        return trimmed.substring(i).trim();
    }

    private static List<String> extractLocalizedReleaseLines(String rawBody, boolean preferSpanish) {
        String normalized = rawBody.replace("\r\n", "\n").replace('\r', '\n');
        String[] allLines = normalized.split("\n", -1);

        int spanishIdx = -1;
        int englishIdx = -1;
        for (int i = 0; i < allLines.length; i++) {
            String trimmed = allLines[i].trim();
            if (trimmed.startsWith("## ") && !trimmed.startsWith("### ")) {
                String heading = stripMarkdownHeadingPrefix(trimmed);
                if (spanishIdx < 0 && isSpanishSectionHeader(heading)) {
                    spanishIdx = i;
                } else if (englishIdx < 0 && isEnglishSectionHeader(heading)) {
                    englishIdx = i;
                }
            }
        }

        List<String> selected = new ArrayList<>();
        int targetIdx = preferSpanish
                ? (spanishIdx >= 0 ? spanishIdx : englishIdx)
                : (englishIdx >= 0 ? englishIdx : spanishIdx);

        if (targetIdx >= 0) {
            for (int i = targetIdx + 1; i < allLines.length; i++) {
                String trimmed = allLines[i].trim();
                if (trimmed.startsWith("## ") && !trimmed.startsWith("### ")) {
                    break;
                }
                selected.add(allLines[i]);
            }
        } else {
            boolean skippedTopTitle = false;
            for (String line : allLines) {
                String trimmed = line.trim();
                if (!skippedTopTitle && trimmed.startsWith("# ") && !trimmed.startsWith("## ")) {
                    skippedTopTitle = true;
                    continue;
                }
                if (isLanguageSwitcherLine(trimmed)) {
                    continue;
                }
                selected.add(line);
            }
        }

        // Strip redundant Downloads (APK) subsection (dialog already has direct Download & install button)
        List<String> filtered = new ArrayList<>();
        boolean skippingDownloads = false;
        for (String line : selected) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#")) {
                String heading = stripMarkdownHeadingPrefix(trimmed);
                if (isDownloadsSectionHeader(heading)) {
                    skippingDownloads = true;
                    continue;
                } else if (skippingDownloads) {
                    skippingDownloads = false;
                }
            }
            if (!skippingDownloads) {
                filtered.add(line);
            }
        }

        // Trim leading and trailing blank lines / horizontal rules
        while (!filtered.isEmpty()) {
            String first = filtered.get(0).trim();
            if (first.isEmpty() || isHorizontalRule(first) || isLanguageSwitcherLine(first)) {
                filtered.remove(0);
            } else {
                break;
            }
        }
        while (!filtered.isEmpty()) {
            String last = filtered.get(filtered.size() - 1).trim();
            if (last.isEmpty() || isHorizontalRule(last)) {
                filtered.remove(filtered.size() - 1);
            } else {
                break;
            }
        }
        return filtered;
    }

    private static CharSequence formatReleaseNotesForDialog(String rawBody) {
        if (TextUtils.isEmpty(rawBody)) {
            return "";
        }
        List<String> lines = extractLocalizedReleaseLines(rawBody, isAppLanguageSpanish());
        SpannableStringBuilder out = new SpannableStringBuilder();
        boolean lastWasBlank = true;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || isHorizontalRule(trimmed) || isLanguageSwitcherLine(trimmed)) {
                if (!lastWasBlank && out.length() > 0) {
                    out.append('\n');
                    lastWasBlank = true;
                }
                continue;
            }

            if (out.length() > 0) {
                out.append('\n');
            }

            if (trimmed.startsWith("#")) {
                String heading = stripMarkdownHeadingPrefix(trimmed).replace("`", "");
                int start = out.length();
                appendInlineMarkdown(out, heading);
                if (out.length() > start) {
                    out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            } else if (trimmed.startsWith("* ") || trimmed.startsWith("- ")) {
                out.append("• ");
                appendInlineMarkdown(out, trimmed.substring(2).trim());
            } else {
                appendInlineMarkdown(out, trimmed);
            }
            lastWasBlank = false;
        }

        // Trim trailing whitespace/newlines
        while (out.length() > 0 && Character.isWhitespace(out.charAt(out.length() - 1))) {
            out.delete(out.length() - 1, out.length());
        }

        if (out.length() > MAX_CHANGELOG_CHARS) {
            int cut = MAX_CHANGELOG_CHARS;
            int lastNewline = out.toString().lastIndexOf('\n', MAX_CHANGELOG_CHARS);
            if (lastNewline > MAX_CHANGELOG_CHARS - 200) {
                cut = lastNewline;
            } else {
                int lastSpace = out.toString().lastIndexOf(' ', MAX_CHANGELOG_CHARS);
                if (lastSpace > MAX_CHANGELOG_CHARS - 80) {
                    cut = lastSpace;
                }
            }
            out.delete(cut, out.length());
            while (out.length() > 0 && Character.isWhitespace(out.charAt(out.length() - 1))) {
                out.delete(out.length() - 1, out.length());
            }
            out.append("…");
        }
        return out;
    }

    private static void appendInlineMarkdown(SpannableStringBuilder out, String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        // Convert Markdown links [label](url) -> label
        Matcher linkMatcher = MARKDOWN_LINK_PATTERN.matcher(text);
        String cleaned = linkMatcher.replaceAll("$1");
        // Strip inline code backticks cleanly
        cleaned = cleaned.replace("`", "");

        int len = cleaned.length();
        int i = 0;
        while (i < len) {
            if (i + 1 < len && cleaned.charAt(i) == '*' && cleaned.charAt(i + 1) == '*') {
                int end = cleaned.indexOf("**", i + 2);
                if (end > i + 2) {
                    int spanStart = out.length();
                    out.append(cleaned, i + 2, end);
                    out.setSpan(new StyleSpan(Typeface.BOLD), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            if (cleaned.charAt(i) == '*' && i + 1 < len && cleaned.charAt(i + 1) != ' ' && cleaned.charAt(i + 1) != '*') {
                int end = cleaned.indexOf('*', i + 1);
                if (end > i + 1 && cleaned.charAt(end - 1) != ' ') {
                    int spanStart = out.length();
                    out.append(cleaned, i + 1, end);
                    out.setSpan(new StyleSpan(Typeface.ITALIC), spanStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            out.append(cleaned.charAt(i));
            i++;
        }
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
        final Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(6), AndroidUtilities.dp(24), AndroidUtilities.dp(12));

        TextView subtitleView = new TextView(activity);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        subtitleView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider));
        subtitleView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        String releaseLabel = !TextUtils.isEmpty(info.tagName) ? "KronoGram " + info.tagName : "KronoGram";
        subtitleView.setText(releaseLabel);
        content.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        final LineProgressView progressBar = new LineProgressView(activity);
        progressBar.setProgress(0f, false);
        progressBar.setProgressColor(Theme.getColor(Theme.key_dialogLineProgress, resourcesProvider));
        progressBar.setBackColor(Theme.getColor(Theme.key_dialogLineProgressBackground, resourcesProvider));
        content.addView(progressBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 6, Gravity.CENTER_VERTICAL, 0, 0, 0, 10));

        LinearLayout statusRow = new LinearLayout(activity);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(statusRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView sizeView = new TextView(activity);
        sizeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        sizeView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, resourcesProvider));
        sizeView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        sizeView.setSingleLine(true);
        sizeView.setText(LocaleController.getString(R.string.KronoUpdaterConnecting));

        final TextView percentView = new TextView(activity);
        percentView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        percentView.setTypeface(AndroidUtilities.bold());
        percentView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        percentView.setGravity((LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
        percentView.setSingleLine(true);
        percentView.setText("0%");

        if (LocaleController.isRTL) {
            statusRow.addView(percentView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 12, 0));
            statusRow.addView(sizeView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        } else {
            statusRow.addView(sizeView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 12, 0));
            statusRow.addView(percentView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, resourcesProvider);
        builder.setTitle(LocaleController.getString(R.string.KronoUpdaterDownloadingTitle));
        builder.setView(content);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), (d, w) -> cancelled.set(true));
        final AlertDialog progressDialog = builder.create();
        progressDialog.setCancelable(true);
        progressDialog.setCanceledOnTouchOutside(false);
        progressDialog.setOnCancelListener(d -> cancelled.set(true));
        fragment.showDialog(progressDialog);

        DOWNLOAD_EXECUTOR.execute(() -> {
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

                conn = openWithRedirects(info.apkDownloadUrl, 15000, 30000, null, true);
                int code = conn.getResponseCode();
                if (code != 200) {
                    throw new RuntimeException("HTTP " + code);
                }
                long totalBytes = conn.getContentLengthLong();
                if (totalBytes > MAX_APK_BYTES) {
                    throw new SecurityException("APK exceeds maximum allowed size");
                }
                long downloadedBytes = 0L;
                int lastPercent = -1;
                long lastUiUpdateMs = 0L;
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (cancelled.get()) {
                            break;
                        }
                        downloadedBytes += n;
                        if (downloadedBytes > MAX_APK_BYTES) {
                            throw new SecurityException("APK exceeds maximum allowed size");
                        }
                        out.write(buf, 0, n);
                        long nowMs = SystemClock.elapsedRealtime();
                        if (totalBytes > 0) {
                            int percent = (int) Math.min(100, (downloadedBytes * 100L) / totalBytes);
                            if (percent != lastPercent || nowMs - lastUiUpdateMs >= 150L) {
                                lastPercent = percent;
                                lastUiUpdateMs = nowMs;
                                final int p = percent;
                                final long dl = downloadedBytes;
                                final long tot = totalBytes;
                                AndroidUtilities.runOnUIThread(() -> {
                                    if (!cancelled.get()) {
                                        try {
                                            progressBar.setProgress(p / 100.0f, true);
                                            percentView.setText(String.format(Locale.US, "%d%%", p));
                                            sizeView.setText(AndroidUtilities.formatFileSize(dl) + " / " + AndroidUtilities.formatFileSize(tot));
                                        } catch (Throwable ignore) {
                                        }
                                    }
                                });
                            }
                        } else if (nowMs - lastUiUpdateMs >= 150L) {
                            lastUiUpdateMs = nowMs;
                            final long dl = downloadedBytes;
                            AndroidUtilities.runOnUIThread(() -> {
                                if (!cancelled.get()) {
                                    try {
                                        percentView.setText("...");
                                        sizeView.setText(AndroidUtilities.formatFileSize(dl));
                                    } catch (Throwable ignore) {
                                    }
                                }
                            });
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
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get()) {
                        try {
                            progressBar.setProgress(1f, true);
                            percentView.setText("100%");
                            sizeView.setText(LocaleController.getString(R.string.KronoUpdaterVerifying));
                        } catch (Throwable ignore) {
                        }
                    }
                });
                if (!verifyDownloadedApkMatchesInstalled(appContext, outFile)) {
                    throw new SecurityException("Downloaded APK signature or package mismatch");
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
