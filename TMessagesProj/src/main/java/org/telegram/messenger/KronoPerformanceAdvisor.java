package org.telegram.messenger;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.text.TextUtils;

import org.telegram.utils.glass.GlassEngine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

/**
 * Local, zero-permission Battery & Performance Advisor for KronoGram.
 * Inspects real device hardware/battery/thermal state alongside Glass, media autoplay/animations,
 * speed boosts, and Smart Battery settings to provide guided tuning presets, per-item 1-tap fixes,
 * 1-tap undo snapshots, and optional subtle high-drain alerts.
 */
public final class KronoPerformanceAdvisor {

    public static final int PROFILE_CUSTOM = -1;
    public static final int PROFILE_MAX_BATTERY = 0;
    public static final int PROFILE_BALANCED = 1;
    public static final int PROFILE_VISUAL_QUALITY = 2;

    public static final int SEVERITY_LOW = 0;
    public static final int SEVERITY_MEDIUM = 1;
    public static final int SEVERITY_HIGH = 2;

    public static final int SCORE_HIGH_DRAIN = 0;
    public static final int SCORE_HEAVY = 1;
    public static final int SCORE_BALANCED = 2;
    public static final int SCORE_OPTIMAL = 3;

    public static final int FINDING_LIQUID_GLASS_HEAVY = 1;
    public static final int FINDING_GLASS_ALL_BARS = 2;
    public static final int FINDING_SMART_BATTERY_OFF = 3;
    public static final int FINDING_DOWNLOAD_BOOST = 4;
    public static final int FINDING_UPLOAD_BOOST = 5;
    public static final int FINDING_AUTOPLAY_VIDEOS = 6;
    public static final int FINDING_AUTOPLAY_GIFS = 7;
    public static final int FINDING_HEAVY_ANIMATIONS = 8;
    public static final int FINDING_PERF_CLASS_FORCED_HIGH = 9;
    public static final int FINDING_POWER_SAVER_THRESHOLD_OFF = 10;
    public static final int FINDING_AUTO_TRANSCRIBE_SHORT = 11;
    public static final int FINDING_PERSISTENT_SERVICE = 12;

    private static final String PREFS_NAME = "kronoconfig";
    private static final String KEY_UNDO_HAS = "perfAdvisorUndo_hasSnapshot";
    private static final String KEY_UNDO_GLASS_MODE = "perfAdvisorUndo_glassMode";
    private static final String KEY_UNDO_GLASS_SETTINGS = "perfAdvisorUndo_glassSettings";
    private static final String KEY_UNDO_GLASS_SEARCH = "perfAdvisorUndo_glassSearch";
    private static final String KEY_UNDO_GLASS_BOTTOM = "perfAdvisorUndo_glassBottom";
    private static final String KEY_UNDO_GLASS_CHAT = "perfAdvisorUndo_glassChat";
    private static final String KEY_UNDO_SMART_BATTERY = "perfAdvisorUndo_smartBattery";
    private static final String KEY_UNDO_DOWNLOAD_BOOST = "perfAdvisorUndo_downloadBoost";
    private static final String KEY_UNDO_UPLOAD_BOOST = "perfAdvisorUndo_uploadBoost";
    private static final String KEY_UNDO_PERF_OVERRIDE = "perfAdvisorUndo_perfOverride";
    private static final String KEY_UNDO_AUTO_TRANSCRIBE = "perfAdvisorUndo_autoTranscribe";
    private static final String KEY_UNDO_PERSISTENT_SVC = "perfAdvisorUndo_persistentSvc";
    private static final String KEY_UNDO_LITE_FLAGS = "perfAdvisorUndo_liteFlags";
    private static final String KEY_UNDO_POWER_LEVEL = "perfAdvisorUndo_powerLevel";
    private static final String KEY_UNDO_LABEL = "perfAdvisorUndo_label";
    private static final String KEY_ALERT_DISMISSED_UNTIL = "perfAdvisorAlertDismissedUntilMs";

    private static final long ALERT_SNOOZE_DURATION_MS = 12L * 60L * 60L * 1000L;

    private KronoPerformanceAdvisor() {
    }

    public static final class DeviceSnapshot {
        public long totalRamMb;
        public long availableRamMb;
        public boolean lowMemory;
        public int hardwarePerfClass;
        public int effectivePerfClass;
        public int overridePerfClass;
        public int batteryLevel; // -1 if unknown
        public boolean isCharging;
        public float batteryTempC; // <= 0 if unknown
        public boolean systemPowerSave;
        public int thermalStatus; // PowerManager.THERMAL_STATUS_* or -1 on API < 29
        public boolean isThermalElevated;
        public boolean isLiquidGlassAutoDowngraded;
    }

    public static final class AdvisorFinding {
        public final int id;
        public final int severity;
        public final int estimatedGain;
        public final String title;
        public final String description;

        public AdvisorFinding(int id, int severity, int estimatedGain, String title, String description) {
            this.id = id;
            this.severity = severity;
            this.estimatedGain = estimatedGain;
            this.title = title;
            this.description = description;
        }
    }

    public static final class AdvisorReport {
        public final DeviceSnapshot device;
        public final int score;
        public final int scoreLevel;
        public final int recommendedProfileId;
        public final int activeProfileId;
        public final String recommendationReason;
        public final ArrayList<AdvisorFinding> findings;
        public final boolean highDrainCondition;

        public AdvisorReport(
                DeviceSnapshot device,
                int score,
                int scoreLevel,
                int recommendedProfileId,
                int activeProfileId,
                String recommendationReason,
                ArrayList<AdvisorFinding> findings,
                boolean highDrainCondition
        ) {
            this.device = device;
            this.score = score;
            this.scoreLevel = scoreLevel;
            this.recommendedProfileId = recommendedProfileId;
            this.activeProfileId = activeProfileId;
            this.recommendationReason = recommendationReason;
            this.findings = findings;
            this.highDrainCondition = highDrainCondition;
        }
    }

    private static Context resolveContext(Context context) {
        return context != null ? context.getApplicationContext() : ApplicationLoader.applicationContext;
    }

    private static Locale getAppLocale() {
        Locale loc = LocaleController.getInstance().getCurrentLocale();
        return loc != null ? loc : Locale.getDefault();
    }

    public static DeviceSnapshot captureDeviceSnapshot(Context context) {
        Context appCtx = resolveContext(context);
        KronoConfig.loadConfig();

        DeviceSnapshot snap = new DeviceSnapshot();
        snap.batteryLevel = LiteMode.getBatteryLevel();
        snap.thermalStatus = -1;
        snap.batteryTempC = -1f;

        try {
            snap.hardwarePerfClass = SharedConfig.measureDevicePerformanceClass();
        } catch (Throwable ignore) {
            snap.hardwarePerfClass = SharedConfig.PERFORMANCE_CLASS_AVERAGE;
        }
        try {
            snap.effectivePerfClass = SharedConfig.getDevicePerformanceClass();
        } catch (Throwable ignore) {
            snap.effectivePerfClass = snap.hardwarePerfClass;
        }
        snap.overridePerfClass = KronoConfig.getDevicePerformanceClassOverride();
        snap.systemPowerSave = LiteMode.isSystemPowerSaveMode();
        snap.isLiquidGlassAutoDowngraded = LiteMode.shouldDowngradeLiquidGlassForPowerOrThermal();

        if (appCtx != null) {
            try {
                ActivityManager am = (ActivityManager) appCtx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    snap.totalRamMb = Math.max(0L, mi.totalMem / (1024L * 1024L));
                    snap.availableRamMb = Math.max(0L, mi.availMem / (1024L * 1024L));
                    snap.lowMemory = mi.lowMemory;
                }
            } catch (Throwable ignore) {
            }

            try {
                Intent batteryIntent = appCtx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (batteryIntent != null) {
                    int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                    if (level >= 0 && scale > 0) {
                        snap.batteryLevel = Math.max(0, Math.min(100, Math.round(level * 100f / scale)));
                    }
                    int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    int plugged = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                    snap.isCharging = plugged != 0
                            || status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL;
                    int tempTenths = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
                    if (tempTenths > 0) {
                        snap.batteryTempC = tempTenths / 10f;
                    }
                }
            } catch (Throwable ignore) {
            }

            try {
                PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        snap.systemPowerSave = pm.isPowerSaveMode();
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        snap.thermalStatus = pm.getCurrentThermalStatus();
                    }
                }
            } catch (Throwable ignore) {
            }
        }

        boolean thermalApiElevated = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && snap.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE;
        boolean tempSensorElevated = snap.batteryTempC >= 40.0f;
        snap.isThermalElevated = thermalApiElevated || tempSensorElevated || LiteMode.isThermalThrottlingActive();
        return snap;
    }

    public static AdvisorReport evaluate(Context context) {
        DeviceSnapshot snap = captureDeviceSnapshot(context);
        KronoConfig.loadConfig();

        boolean isLowEnd = snap.hardwarePerfClass == SharedConfig.PERFORMANCE_CLASS_LOW
                || (snap.totalRamMb > 0 && snap.totalRamMb <= 4200L);
        boolean isMidRange = !isLowEnd && (snap.hardwarePerfClass == SharedConfig.PERFORMANCE_CLASS_AVERAGE
                || (snap.totalRamMb > 0 && snap.totalRamMb <= 6500L));
        boolean isLowBatteryUnplugged = !snap.isCharging && snap.batteryLevel >= 0 && snap.batteryLevel <= 25;
        boolean isPowerOrHeatConstrained = snap.systemPowerSave || snap.isThermalElevated || isLowBatteryUnplugged;

        int liteFlags = LiteMode.getValue(true);
        int glassMode = KronoConfig.glassMode;
        int activeGlassBars = getEnabledGlassBarCount();
        int score = 100;
        ArrayList<AdvisorFinding> findings = new ArrayList<>();

        // 1. Glass rendering impact
        if (glassMode == KronoConfig.GLASS_MODE_LIQUID) {
            int penalty = isLowEnd ? 22 : (isMidRange ? 14 : 8);
            if (activeGlassBars >= 4 && (isLowEnd || isMidRange)) {
                penalty += 6;
            }
            if (isPowerOrHeatConstrained) {
                penalty += 6;
            }
            score -= penalty;

            int sev = (isLowEnd || isPowerOrHeatConstrained) ? SEVERITY_HIGH
                    : (isMidRange ? SEVERITY_MEDIUM : SEVERITY_LOW);
            String desc = isLowEnd || isPowerOrHeatConstrained
                    ? LocaleController.getString(R.string.KronoPerfFindingLiquidGlassHeavyDescLow)
                    : LocaleController.getString(R.string.KronoPerfFindingLiquidGlassHeavyDescMid);
            findings.add(new AdvisorFinding(
                    FINDING_LIQUID_GLASS_HEAVY,
                    sev,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingLiquidGlassTitle),
                    desc
            ));
        } else if (glassMode == KronoConfig.GLASS_MODE_FROSTED) {
            int penalty = isLowEnd ? 8 : (isMidRange ? 4 : 2);
            if (activeGlassBars >= 4 && (KronoConfig.glassOnSettingsBar || KronoConfig.glassOnSearchBars)) {
                penalty += isLowEnd ? 6 : 4;
                findings.add(new AdvisorFinding(
                        FINDING_GLASS_ALL_BARS,
                        isLowEnd ? SEVERITY_MEDIUM : SEVERITY_LOW,
                        isLowEnd ? 6 : 4,
                        LocaleController.getString(R.string.KronoPerfFindingGlassBarsTitle),
                        LocaleController.getString(R.string.KronoPerfFindingGlassBarsDesc)
                ));
            }
            score -= penalty;
        }

        // 2. Smart Battery Optimization
        if (!KronoConfig.isSmartBatteryOptimization()) {
            int penalty = isPowerOrHeatConstrained ? 18 : 12;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_SMART_BATTERY_OFF,
                    isPowerOrHeatConstrained ? SEVERITY_HIGH : SEVERITY_MEDIUM,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingSmartBatteryTitle),
                    LocaleController.getString(R.string.KronoPerfFindingSmartBatteryDesc)
            ));
        }

        // 3. Download & Upload Speed Boosts
        if (KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_EXTREME) {
            int penalty = isPowerOrHeatConstrained ? 16 : 12;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_DOWNLOAD_BOOST,
                    SEVERITY_HIGH,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingDownloadExtremeTitle),
                    LocaleController.getString(R.string.KronoPerfFindingDownloadExtremeDesc)
            ));
        } else if (KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_FAST && isPowerOrHeatConstrained) {
            score -= 5;
            findings.add(new AdvisorFinding(
                    FINDING_DOWNLOAD_BOOST,
                    SEVERITY_LOW,
                    5,
                    LocaleController.getString(R.string.KronoPerfFindingDownloadFastTitle),
                    LocaleController.getString(R.string.KronoPerfFindingDownloadFastDesc)
            ));
        } else if (KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_FAST) {
            score -= 4;
        }

        if (KronoConfig.uploadSpeedBoost == KronoConfig.UPLOAD_SPEED_BOOST_EXTREME) {
            int penalty = isPowerOrHeatConstrained ? 14 : 10;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_UPLOAD_BOOST,
                    SEVERITY_HIGH,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingUploadExtremeTitle),
                    LocaleController.getString(R.string.KronoPerfFindingUploadExtremeDesc)
            ));
        } else if (KronoConfig.uploadSpeedBoost == KronoConfig.UPLOAD_SPEED_BOOST_FAST && isPowerOrHeatConstrained) {
            score -= 4;
            findings.add(new AdvisorFinding(
                    FINDING_UPLOAD_BOOST,
                    SEVERITY_LOW,
                    4,
                    LocaleController.getString(R.string.KronoPerfFindingUploadFastTitle),
                    LocaleController.getString(R.string.KronoPerfFindingUploadFastDesc)
            ));
        } else if (KronoConfig.uploadSpeedBoost == KronoConfig.UPLOAD_SPEED_BOOST_FAST) {
            score -= 3;
        }

        // 4. Media Autoplay (Videos & GIFs)
        if ((liteFlags & LiteMode.FLAG_AUTOPLAY_VIDEOS) != 0) {
            int penalty = (isLowEnd || isPowerOrHeatConstrained) ? 12 : 8;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_AUTOPLAY_VIDEOS,
                    (isLowEnd || isPowerOrHeatConstrained) ? SEVERITY_HIGH : SEVERITY_MEDIUM,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingAutoplayVideoTitle),
                    LocaleController.getString(R.string.KronoPerfFindingAutoplayVideoDesc)
            ));
        }

        if ((liteFlags & LiteMode.FLAG_AUTOPLAY_GIFS) != 0 && (isLowEnd || isPowerOrHeatConstrained)) {
            int penalty = 6;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_AUTOPLAY_GIFS,
                    SEVERITY_MEDIUM,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingAutoplayGifTitle),
                    LocaleController.getString(R.string.KronoPerfFindingAutoplayGifDesc)
            ));
        } else if ((liteFlags & LiteMode.FLAG_AUTOPLAY_GIFS) != 0) {
            score -= 3;
        }

        // 5. Heavy extra animations & particles
        final int heavyAnimMask = LiteMode.FLAG_PARTICLES | LiteMode.FLAG_CHAT_BACKGROUND | LiteMode.FLAG_CHAT_SCALE | LiteMode.FLAG_CHAT_THANOS;
        int activeHeavyAnims = liteFlags & heavyAnimMask;
        if (activeHeavyAnims != 0 && (isLowEnd || isMidRange || isPowerOrHeatConstrained)) {
            int penalty = isLowEnd ? 10 : 6;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_HEAVY_ANIMATIONS,
                    isLowEnd ? SEVERITY_MEDIUM : SEVERITY_LOW,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingHeavyAnimsTitle),
                    LocaleController.getString(R.string.KronoPerfFindingHeavyAnimsDesc)
            ));
        }

        // 6. Performance class forced above hardware rating
        if (snap.overridePerfClass == SharedConfig.PERFORMANCE_CLASS_HIGH
                && snap.hardwarePerfClass < SharedConfig.PERFORMANCE_CLASS_HIGH) {
            int penalty = 14;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_PERF_CLASS_FORCED_HIGH,
                    SEVERITY_HIGH,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingPerfClassForcedTitle),
                    LocaleController.getString(R.string.KronoPerfFindingPerfClassForcedDesc)
            ));
        }

        // 7. Telegram built-in Power Saver battery threshold disabled
        if (LiteMode.getPowerSaverLevel() <= 0) {
            score -= 5;
            findings.add(new AdvisorFinding(
                    FINDING_POWER_SAVER_THRESHOLD_OFF,
                    SEVERITY_LOW,
                    5,
                    LocaleController.getString(R.string.KronoPerfFindingPowerSaverLevelTitle),
                    LocaleController.getString(R.string.KronoPerfFindingPowerSaverLevelDesc)
            ));
        }

        // 8. Auto-transcribe short voice notes
        if (KronoConfig.autoTranscribeShortVoice) {
            int penalty = isPowerOrHeatConstrained ? 8 : 5;
            score -= penalty;
            findings.add(new AdvisorFinding(
                    FINDING_AUTO_TRANSCRIBE_SHORT,
                    isPowerOrHeatConstrained ? SEVERITY_MEDIUM : SEVERITY_LOW,
                    penalty,
                    LocaleController.getString(R.string.KronoPerfFindingAutoTranscribeTitle),
                    LocaleController.getString(R.string.KronoPerfFindingAutoTranscribeDesc)
            ));
        }

        // 9. Persistent foreground service (only flag when battery/power save is constrained)
        if (KronoConfig.persistentForegroundService && isPowerOrHeatConstrained) {
            score -= 6;
            findings.add(new AdvisorFinding(
                    FINDING_PERSISTENT_SERVICE,
                    SEVERITY_LOW,
                    6,
                    LocaleController.getString(R.string.KronoPerfFindingPersistentSvcTitle),
                    LocaleController.getString(R.string.KronoPerfFindingPersistentSvcDesc)
            ));
        }

        score = Math.max(10, Math.min(100, score));
        Collections.sort(findings, (a, b) -> {
            int cmp = Integer.compare(b.severity, a.severity);
            return cmp != 0 ? cmp : Integer.compare(b.estimatedGain, a.estimatedGain);
        });

        int scoreLevel;
        if (score >= 85) {
            scoreLevel = SCORE_OPTIMAL;
        } else if (score >= 65) {
            scoreLevel = SCORE_BALANCED;
        } else if (score >= 45) {
            scoreLevel = SCORE_HEAVY;
        } else {
            scoreLevel = SCORE_HIGH_DRAIN;
        }

        int recommendedProfileId;
        String recommendationReason;
        if (snap.isThermalElevated) {
            recommendedProfileId = PROFILE_MAX_BATTERY;
            recommendationReason = LocaleController.getString(R.string.KronoPerfRecommendReasonThermal);
        } else if (snap.systemPowerSave || isLowBatteryUnplugged) {
            recommendedProfileId = PROFILE_MAX_BATTERY;
            recommendationReason = LocaleController.getString(R.string.KronoPerfRecommendReasonBattery);
        } else if (isLowEnd) {
            recommendedProfileId = PROFILE_MAX_BATTERY;
            recommendationReason = LocaleController.getString(R.string.KronoPerfRecommendReasonLowDevice);
        } else if (isMidRange) {
            recommendedProfileId = PROFILE_BALANCED;
            recommendationReason = LocaleController.getString(R.string.KronoPerfRecommendReasonBalancedDevice);
        } else {
            recommendedProfileId = PROFILE_BALANCED;
            recommendationReason = LocaleController.getString(R.string.KronoPerfRecommendReasonHighDevice);
        }

        boolean hasHeavySetting = glassMode == KronoConfig.GLASS_MODE_LIQUID
                || KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_EXTREME
                || KronoConfig.uploadSpeedBoost == KronoConfig.UPLOAD_SPEED_BOOST_EXTREME
                || !KronoConfig.isSmartBatteryOptimization()
                || (liteFlags & LiteMode.FLAG_AUTOPLAY_VIDEOS) != 0;

        boolean highDrainCondition = (isPowerOrHeatConstrained && hasHeavySetting)
                || (score < 55 && findings.size() >= 2);

        return new AdvisorReport(
                snap,
                score,
                scoreLevel,
                recommendedProfileId,
                detectActiveProfile(),
                recommendationReason,
                findings,
                highDrainCondition
        );
    }

    public static int detectActiveProfile() {
        KronoConfig.loadConfig();
        int liteFlags = LiteMode.getValue(true);
        boolean autoplayVideo = (liteFlags & LiteMode.FLAG_AUTOPLAY_VIDEOS) != 0;
        boolean autoplayGif = (liteFlags & LiteMode.FLAG_AUTOPLAY_GIFS) != 0;
        boolean particles = (liteFlags & LiteMode.FLAG_PARTICLES) != 0;

        if (KronoConfig.glassMode == KronoConfig.GLASS_MODE_OFF
                && KronoConfig.smartBatteryOptimization
                && KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_OFF
                && KronoConfig.uploadSpeedBoost == KronoConfig.UPLOAD_SPEED_BOOST_OFF
                && !KronoConfig.autoTranscribeShortVoice
                && !autoplayVideo && !autoplayGif && !particles) {
            return PROFILE_MAX_BATTERY;
        }
        if (KronoConfig.glassMode == KronoConfig.GLASS_MODE_FROSTED
                && KronoConfig.glassOnBottomBar && KronoConfig.glassOnChatBars
                && !KronoConfig.glassOnSettingsBar && !KronoConfig.glassOnSearchBars
                && KronoConfig.smartBatteryOptimization
                && KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_OFF
                && KronoConfig.uploadSpeedBoost == KronoConfig.UPLOAD_SPEED_BOOST_OFF
                && !KronoConfig.autoTranscribeShortVoice
                && !autoplayVideo && autoplayGif && !particles) {
            return PROFILE_BALANCED;
        }
        if (KronoConfig.glassMode == KronoConfig.GLASS_MODE_LIQUID
                && KronoConfig.glassOnBottomBar && KronoConfig.glassOnChatBars
                && KronoConfig.glassOnSettingsBar && KronoConfig.glassOnSearchBars
                && KronoConfig.smartBatteryOptimization
                && KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_FAST
                && KronoConfig.uploadSpeedBoost == KronoConfig.UPLOAD_SPEED_BOOST_OFF
                && autoplayVideo && autoplayGif) {
            return PROFILE_VISUAL_QUALITY;
        }
        return PROFILE_CUSTOM;
    }

    public static boolean shouldShowHighDrainAlert(Context context) {
        return shouldShowHighDrainAlert(context, null);
    }

    public static boolean shouldShowHighDrainAlert(Context context, AdvisorReport precomputed) {
        KronoConfig.loadConfig();
        if (!KronoConfig.isPerformanceAdvisorAlerts()) {
            return false;
        }
        Context appCtx = resolveContext(context);
        if (appCtx != null) {
            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            long dismissedUntil = prefs.getLong(KEY_ALERT_DISMISSED_UNTIL, 0L);
            if (dismissedUntil > System.currentTimeMillis()) {
                return false;
            }
        }
        AdvisorReport report = precomputed != null ? precomputed : evaluate(appCtx);
        return report.highDrainCondition && !report.findings.isEmpty();
    }

    public static void snoozeHighDrainAlert(Context context) {
        Context appCtx = resolveContext(context);
        if (appCtx == null) {
            return;
        }
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putLong(KEY_ALERT_DISMISSED_UNTIL, System.currentTimeMillis() + ALERT_SNOOZE_DURATION_MS).apply();
    }

    public static void clearHighDrainAlertSnooze(Context context) {
        Context appCtx = resolveContext(context);
        if (appCtx == null) {
            return;
        }
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().remove(KEY_ALERT_DISMISSED_UNTIL).apply();
    }

    private static synchronized void saveUndoSnapshot(String label) {
        Context appCtx = ApplicationLoader.applicationContext;
        if (appCtx == null) {
            return;
        }
        KronoConfig.loadConfig();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_UNDO_HAS, true)
                .putInt(KEY_UNDO_GLASS_MODE, KronoConfig.glassMode)
                .putBoolean(KEY_UNDO_GLASS_SETTINGS, KronoConfig.glassOnSettingsBar)
                .putBoolean(KEY_UNDO_GLASS_SEARCH, KronoConfig.glassOnSearchBars)
                .putBoolean(KEY_UNDO_GLASS_BOTTOM, KronoConfig.glassOnBottomBar)
                .putBoolean(KEY_UNDO_GLASS_CHAT, KronoConfig.glassOnChatBars)
                .putBoolean(KEY_UNDO_SMART_BATTERY, KronoConfig.smartBatteryOptimization)
                .putInt(KEY_UNDO_DOWNLOAD_BOOST, KronoConfig.downloadSpeedBoost)
                .putInt(KEY_UNDO_UPLOAD_BOOST, KronoConfig.uploadSpeedBoost)
                .putInt(KEY_UNDO_PERF_OVERRIDE, KronoConfig.getDevicePerformanceClassOverride())
                .putBoolean(KEY_UNDO_AUTO_TRANSCRIBE, KronoConfig.autoTranscribeShortVoice)
                .putBoolean(KEY_UNDO_PERSISTENT_SVC, KronoConfig.persistentForegroundService)
                .putInt(KEY_UNDO_LITE_FLAGS, LiteMode.getValue(true))
                .putInt(KEY_UNDO_POWER_LEVEL, LiteMode.getPowerSaverLevel())
                .putString(KEY_UNDO_LABEL, label != null ? label : "")
                .apply();
    }

    public static synchronized boolean hasUndoSnapshot() {
        Context appCtx = ApplicationLoader.applicationContext;
        if (appCtx == null) {
            return false;
        }
        return appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_UNDO_HAS, false);
    }

    public static synchronized String getUndoLabel() {
        Context appCtx = ApplicationLoader.applicationContext;
        if (appCtx == null) {
            return "";
        }
        return appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_UNDO_LABEL, "");
    }

    public static synchronized boolean undoLastChange() {
        Context appCtx = ApplicationLoader.applicationContext;
        if (appCtx == null) {
            return false;
        }
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_UNDO_HAS, false)) {
            return false;
        }
        int prevGlassMode = prefs.getInt(KEY_UNDO_GLASS_MODE, KronoConfig.GLASS_MODE_LIQUID);
        boolean prevGlassSettings = prefs.getBoolean(KEY_UNDO_GLASS_SETTINGS, true);
        boolean prevGlassSearch = prefs.getBoolean(KEY_UNDO_GLASS_SEARCH, true);
        boolean prevGlassBottom = prefs.getBoolean(KEY_UNDO_GLASS_BOTTOM, true);
        boolean prevGlassChat = prefs.getBoolean(KEY_UNDO_GLASS_CHAT, true);
        boolean prevSmartBattery = prefs.getBoolean(KEY_UNDO_SMART_BATTERY, true);
        int prevDownloadBoost = prefs.getInt(KEY_UNDO_DOWNLOAD_BOOST, KronoConfig.DOWNLOAD_SPEED_BOOST_OFF);
        int prevUploadBoost = prefs.getInt(KEY_UNDO_UPLOAD_BOOST, KronoConfig.UPLOAD_SPEED_BOOST_OFF);
        int prevPerfOverride = prefs.getInt(KEY_UNDO_PERF_OVERRIDE, KronoConfig.PERF_CLASS_AUTO);
        boolean prevAutoTranscribe = prefs.getBoolean(KEY_UNDO_AUTO_TRANSCRIBE, false);
        boolean prevPersistentSvc = prefs.getBoolean(KEY_UNDO_PERSISTENT_SVC, false);
        int prevLiteFlags = prefs.getInt(KEY_UNDO_LITE_FLAGS, LiteMode.getValue(true));
        int prevPowerLevel = prefs.getInt(KEY_UNDO_POWER_LEVEL, LiteMode.getPowerSaverLevel());

        KronoConfig.setGlassOnSettingsBar(prevGlassSettings);
        KronoConfig.setGlassOnSearchBars(prevGlassSearch);
        KronoConfig.setGlassOnBottomBar(prevGlassBottom);
        KronoConfig.setGlassOnChatBars(prevGlassChat);
        KronoConfig.setDownloadSpeedBoost(prevDownloadBoost);
        KronoConfig.setUploadSpeedBoost(prevUploadBoost);
        KronoConfig.setDevicePerformanceClassOverride(prevPerfOverride);
        KronoConfig.setAutoTranscribeShortVoice(prevAutoTranscribe);
        KronoConfig.setPersistentForegroundService(prevPersistentSvc);
        LiteMode.applyFlagsWithUpdate(prevLiteFlags);
        LiteMode.setPowerSaverLevel(prevPowerLevel);
        KronoConfig.setGlassMode(prevGlassMode);
        KronoConfig.setSmartBatteryOptimization(prevSmartBattery);
        GlassEngine.refreshFromSettings();

        prefs.edit().putBoolean(KEY_UNDO_HAS, false).remove(KEY_UNDO_LABEL).apply();
        return true;
    }

    public static synchronized void applyProfile(int profileId) {
        String profileLabel = getProfileName(profileId);
        saveUndoSnapshot(profileLabel);

        int currentFlags = LiteMode.getValue(true);
        if (profileId == PROFILE_MAX_BATTERY) {
            KronoConfig.setSmartBatteryOptimization(true);
            KronoConfig.setDownloadSpeedBoost(KronoConfig.DOWNLOAD_SPEED_BOOST_OFF);
            KronoConfig.setUploadSpeedBoost(KronoConfig.UPLOAD_SPEED_BOOST_OFF);
            if (KronoConfig.getDevicePerformanceClassOverride() == SharedConfig.PERFORMANCE_CLASS_HIGH) {
                KronoConfig.setDevicePerformanceClassOverride(KronoConfig.PERF_CLASS_AUTO);
            }
            KronoConfig.setAutoTranscribeShortVoice(false);
            int nextFlags = currentFlags;
            nextFlags &= ~LiteMode.FLAG_AUTOPLAY_VIDEOS;
            nextFlags &= ~LiteMode.FLAG_AUTOPLAY_GIFS;
            nextFlags &= ~LiteMode.FLAG_PARTICLES;
            nextFlags &= ~LiteMode.FLAG_CHAT_BACKGROUND;
            nextFlags &= ~LiteMode.FLAG_CHAT_SCALE;
            nextFlags &= ~LiteMode.FLAG_CHAT_THANOS;
            nextFlags &= ~LiteMode.FLAG_CHAT_BLUR;
            nextFlags &= ~LiteMode.FLAG_LIQUID_GLASS;
            LiteMode.applyFlagsWithUpdate(nextFlags);
            if (LiteMode.getPowerSaverLevel() < 25) {
                LiteMode.setPowerSaverLevel(25);
            }
            KronoConfig.setGlassMode(KronoConfig.GLASS_MODE_OFF);
        } else if (profileId == PROFILE_BALANCED) {
            KronoConfig.setSmartBatteryOptimization(true);
            KronoConfig.setDownloadSpeedBoost(KronoConfig.DOWNLOAD_SPEED_BOOST_OFF);
            KronoConfig.setUploadSpeedBoost(KronoConfig.UPLOAD_SPEED_BOOST_OFF);
            if (KronoConfig.getDevicePerformanceClassOverride() == SharedConfig.PERFORMANCE_CLASS_HIGH) {
                KronoConfig.setDevicePerformanceClassOverride(KronoConfig.PERF_CLASS_AUTO);
            }
            KronoConfig.setAutoTranscribeShortVoice(false);
            KronoConfig.setGlassOnBottomBar(true);
            KronoConfig.setGlassOnChatBars(true);
            KronoConfig.setGlassOnSettingsBar(false);
            KronoConfig.setGlassOnSearchBars(false);
            int nextFlags = currentFlags;
            nextFlags |= LiteMode.FLAG_AUTOPLAY_GIFS;
            nextFlags |= LiteMode.FLAGS_ANIMATED_STICKERS;
            nextFlags |= LiteMode.FLAGS_ANIMATED_EMOJI;
            nextFlags |= LiteMode.FLAG_CHAT_BLUR;
            nextFlags &= ~LiteMode.FLAG_AUTOPLAY_VIDEOS;
            nextFlags &= ~LiteMode.FLAG_PARTICLES;
            nextFlags &= ~LiteMode.FLAG_LIQUID_GLASS;
            LiteMode.applyFlagsWithUpdate(nextFlags);
            if (LiteMode.getPowerSaverLevel() < 20) {
                LiteMode.setPowerSaverLevel(20);
            }
            KronoConfig.setGlassMode(KronoConfig.GLASS_MODE_FROSTED);
        } else if (profileId == PROFILE_VISUAL_QUALITY) {
            KronoConfig.setSmartBatteryOptimization(true);
            KronoConfig.setDownloadSpeedBoost(KronoConfig.DOWNLOAD_SPEED_BOOST_FAST);
            KronoConfig.setUploadSpeedBoost(KronoConfig.UPLOAD_SPEED_BOOST_OFF);
            KronoConfig.setDevicePerformanceClassOverride(KronoConfig.PERF_CLASS_AUTO);
            KronoConfig.setGlassOnBottomBar(true);
            KronoConfig.setGlassOnChatBars(true);
            KronoConfig.setGlassOnSettingsBar(true);
            KronoConfig.setGlassOnSearchBars(true);
            int nextFlags = LiteMode.PRESET_HIGH | LiteMode.FLAG_LIQUID_GLASS | LiteMode.FLAG_CHAT_BLUR;
            LiteMode.applyFlagsWithUpdate(nextFlags);
            if (LiteMode.getPowerSaverLevel() <= 0) {
                LiteMode.setPowerSaverLevel(15);
            }
            KronoConfig.setGlassMode(KronoConfig.GLASS_MODE_LIQUID);
        }
        GlassEngine.refreshFromSettings();
    }

    public static synchronized boolean applyFindingFix(Context context, AdvisorFinding finding) {
        if (finding == null) {
            return false;
        }
        saveUndoSnapshot(finding.title);
        DeviceSnapshot snap = captureDeviceSnapshot(context);
        return applySingleFindingInternal(snap, finding.id);
    }

    public static synchronized int applyAllFixes(Context context) {
        AdvisorReport report = evaluate(context);
        if (report.findings.isEmpty()) {
            return 0;
        }
        saveUndoSnapshot(LocaleController.getString(R.string.KronoPerfFixAllTitle));
        int count = 0;
        for (AdvisorFinding finding : report.findings) {
            if (applySingleFindingInternal(report.device, finding.id)) {
                count++;
            }
        }
        GlassEngine.refreshFromSettings();
        return count;
    }

    private static boolean applySingleFindingInternal(DeviceSnapshot snap, int findingId) {
        boolean isLowEnd = snap.hardwarePerfClass == SharedConfig.PERFORMANCE_CLASS_LOW
                || (snap.totalRamMb > 0 && snap.totalRamMb <= 4200L);
        boolean constrained = snap.systemPowerSave || snap.isThermalElevated
                || (!snap.isCharging && snap.batteryLevel >= 0 && snap.batteryLevel <= 25);

        switch (findingId) {
            case FINDING_LIQUID_GLASS_HEAVY:
                if (isLowEnd || constrained) {
                    KronoConfig.setGlassMode(KronoConfig.GLASS_MODE_OFF);
                } else {
                    KronoConfig.setGlassOnBottomBar(true);
                    KronoConfig.setGlassOnChatBars(true);
                    KronoConfig.setGlassOnSettingsBar(false);
                    KronoConfig.setGlassOnSearchBars(false);
                    KronoConfig.setGlassMode(KronoConfig.GLASS_MODE_FROSTED);
                }
                return true;
            case FINDING_GLASS_ALL_BARS:
                KronoConfig.setGlassOnSettingsBar(false);
                KronoConfig.setGlassOnSearchBars(false);
                return true;
            case FINDING_SMART_BATTERY_OFF:
                KronoConfig.setSmartBatteryOptimization(true);
                return true;
            case FINDING_DOWNLOAD_BOOST:
                if (KronoConfig.downloadSpeedBoost == KronoConfig.DOWNLOAD_SPEED_BOOST_EXTREME && !constrained) {
                    KronoConfig.setDownloadSpeedBoost(KronoConfig.DOWNLOAD_SPEED_BOOST_FAST);
                } else {
                    KronoConfig.setDownloadSpeedBoost(KronoConfig.DOWNLOAD_SPEED_BOOST_OFF);
                }
                return true;
            case FINDING_UPLOAD_BOOST:
                KronoConfig.setUploadSpeedBoost(KronoConfig.UPLOAD_SPEED_BOOST_OFF);
                return true;
            case FINDING_AUTOPLAY_VIDEOS: {
                int next = LiteMode.getValue(true) & ~LiteMode.FLAG_AUTOPLAY_VIDEOS;
                LiteMode.applyFlagsWithUpdate(next);
                return true;
            }
            case FINDING_AUTOPLAY_GIFS: {
                int next = LiteMode.getValue(true) & ~LiteMode.FLAG_AUTOPLAY_GIFS;
                LiteMode.applyFlagsWithUpdate(next);
                return true;
            }
            case FINDING_HEAVY_ANIMATIONS: {
                int next = LiteMode.getValue(true)
                        & ~(LiteMode.FLAG_PARTICLES | LiteMode.FLAG_CHAT_BACKGROUND | LiteMode.FLAG_CHAT_SCALE | LiteMode.FLAG_CHAT_THANOS);
                LiteMode.applyFlagsWithUpdate(next);
                return true;
            }
            case FINDING_PERF_CLASS_FORCED_HIGH:
                KronoConfig.setDevicePerformanceClassOverride(KronoConfig.PERF_CLASS_AUTO);
                return true;
            case FINDING_POWER_SAVER_THRESHOLD_OFF:
                LiteMode.setPowerSaverLevel(20);
                return true;
            case FINDING_AUTO_TRANSCRIBE_SHORT:
                KronoConfig.setAutoTranscribeShortVoice(false);
                return true;
            case FINDING_PERSISTENT_SERVICE:
                KronoConfig.setPersistentForegroundService(false);
                return true;
            default:
                return false;
        }
    }

    public static int getEnabledGlassBarCount() {
        KronoConfig.loadConfig();
        if (KronoConfig.glassMode == KronoConfig.GLASS_MODE_OFF) {
            return 0;
        }
        int c = 0;
        if (KronoConfig.glassOnSettingsBar) c++;
        if (KronoConfig.glassOnSearchBars) c++;
        if (KronoConfig.glassOnBottomBar) c++;
        if (KronoConfig.glassOnChatBars) c++;
        return c;
    }

    public static String getProfileName(int profileId) {
        if (profileId == PROFILE_MAX_BATTERY) {
            return LocaleController.getString(R.string.KronoPerfProfileMaxBattery);
        } else if (profileId == PROFILE_BALANCED) {
            return LocaleController.getString(R.string.KronoPerfProfileBalanced);
        } else if (profileId == PROFILE_VISUAL_QUALITY) {
            return LocaleController.getString(R.string.KronoPerfProfileVisual);
        }
        return LocaleController.getString(R.string.KronoPerfProfileCustom);
    }

    public static String getScoreLevelLabel(int scoreLevel) {
        if (scoreLevel == SCORE_OPTIMAL) {
            return LocaleController.getString(R.string.KronoPerfLevelOptimal);
        } else if (scoreLevel == SCORE_BALANCED) {
            return LocaleController.getString(R.string.KronoPerfLevelBalanced);
        } else if (scoreLevel == SCORE_HEAVY) {
            return LocaleController.getString(R.string.KronoPerfLevelHeavy);
        }
        return LocaleController.getString(R.string.KronoPerfLevelHighDrain);
    }

    public static String formatDeviceSummary(DeviceSnapshot snap) {
        String perfLabel = KronoConfig.getPerformanceClassLabel(snap.effectivePerfClass);
        if (snap.totalRamMb > 0) {
            double ramGb = snap.totalRamMb / 1024.0;
            String ramStr = String.format(getAppLocale(), "%.1f GB", ramGb);
            return ramStr + " · " + perfLabel;
        }
        return perfLabel;
    }

    public static String formatBatterySummary(DeviceSnapshot snap) {
        String levelPart = snap.batteryLevel >= 0 ? (snap.batteryLevel + "%") : LocaleController.getString(R.string.KronoPerfUnknown);
        String statePart;
        if (snap.systemPowerSave) {
            statePart = LocaleController.getString(R.string.KronoPerfBatteryStatePowerSave);
        } else if (snap.isCharging) {
            statePart = LocaleController.getString(R.string.KronoPerfBatteryStateCharging);
        } else {
            statePart = LocaleController.getString(R.string.KronoPerfBatteryStateDischarging);
        }
        return levelPart + " · " + statePart;
    }

    public static String formatThermalSummary(DeviceSnapshot snap) {
        String statusLabel;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && snap.thermalStatus >= 0) {
            if (snap.thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
                statusLabel = LocaleController.getString(R.string.KronoPerfThermalSevere);
            } else if (snap.thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
                statusLabel = LocaleController.getString(R.string.KronoPerfThermalModerate);
            } else if (snap.thermalStatus == PowerManager.THERMAL_STATUS_LIGHT) {
                statusLabel = LocaleController.getString(R.string.KronoPerfThermalLight);
            } else {
                statusLabel = LocaleController.getString(R.string.KronoPerfThermalNormal);
            }
        } else if (snap.batteryTempC >= 42.0f) {
            statusLabel = LocaleController.getString(R.string.KronoPerfThermalSevere);
        } else if (snap.batteryTempC >= 39.5f) {
            statusLabel = LocaleController.getString(R.string.KronoPerfThermalModerate);
        } else {
            statusLabel = LocaleController.getString(R.string.KronoPerfThermalNormal);
        }

        StringBuilder sb = new StringBuilder(statusLabel);
        if (snap.batteryTempC > 0f) {
            sb.append(" (").append(String.format(getAppLocale(), "%.1f°C", snap.batteryTempC)).append(")");
        }
        if (snap.isLiquidGlassAutoDowngraded && KronoConfig.glassMode == KronoConfig.GLASS_MODE_LIQUID) {
            sb.append(" · ").append(LocaleController.getString(R.string.KronoPerfGlassThrottledShort));
        }
        return sb.toString();
    }

    public static String formatGlassSummary() {
        KronoConfig.loadConfig();
        if (KronoConfig.glassMode == KronoConfig.GLASS_MODE_OFF) {
            return LocaleController.getString(R.string.KronoGlassOff);
        }
        String modeLabel = KronoConfig.getGlassModeName();
        return LocaleController.formatString(R.string.KronoPerfGlassBarsSummary, modeLabel, getEnabledGlassBarCount());
    }

    public static String formatHighDrainBannerSubtitle(AdvisorReport report) {
        if (report == null) {
            return "";
        }
        if (report.device.isThermalElevated) {
            return LocaleController.formatString(R.string.KronoPerfAlertReasonThermal, report.score);
        }
        if (report.device.systemPowerSave || (!report.device.isCharging && report.device.batteryLevel >= 0 && report.device.batteryLevel <= 25)) {
            return LocaleController.formatString(R.string.KronoPerfAlertReasonBattery, report.score);
        }
        return LocaleController.formatString(R.string.KronoPerfAlertReasonHeavy, report.score, report.findings.size());
    }
}
