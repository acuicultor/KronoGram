package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.utils.proxy.ProxySettings;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Local, zero-network auditable privacy counter store for KronoGram's Privacy Shield dashboard.
 * Tracks real blocked telemetry events, stripped URL trackers, blocked sponsored content,
 * and private-engine fallback preventions with debounced async persistence.
 */
public final class KronoPrivacyShieldStats {

    private static final String PREFS_NAME = "krono_shield_stats";
    private static final String KEY_URLS_CLEANED = "urls_cleaned";
    private static final String KEY_TRACKER_PARAMS = "tracker_params";
    private static final String KEY_TELEMETRY_BLOCKED = "telemetry_blocked";
    private static final String KEY_SPONSORED_BLOCKED = "sponsored_blocked";
    private static final String KEY_FALLBACK_BLOCKED = "fallback_blocked";
    private static final String KEY_SINCE_MS = "since_ms";

    private static final AtomicBoolean loaded = new AtomicBoolean(false);
    private static final AtomicBoolean flushScheduled = new AtomicBoolean(false);

    private static final AtomicLong urlsCleaned = new AtomicLong(0L);
    private static final AtomicLong trackerParamsStripped = new AtomicLong(0L);
    private static final AtomicLong telemetryBlocked = new AtomicLong(0L);
    private static final AtomicLong sponsoredBlocked = new AtomicLong(0L);
    private static final AtomicLong privateFallbackBlocked = new AtomicLong(0L);
    private static final AtomicLong sinceTimestampMs = new AtomicLong(0L);

    private KronoPrivacyShieldStats() {
    }

    private static void ensureLoaded() {
        if (loaded.get()) {
            return;
        }
        synchronized (KronoPrivacyShieldStats.class) {
            if (loaded.get()) {
                return;
            }
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return;
            }
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            urlsCleaned.set(Math.max(0L, prefs.getLong(KEY_URLS_CLEANED, 0L)));
            trackerParamsStripped.set(Math.max(0L, prefs.getLong(KEY_TRACKER_PARAMS, 0L)));
            telemetryBlocked.set(Math.max(0L, prefs.getLong(KEY_TELEMETRY_BLOCKED, 0L)));
            sponsoredBlocked.set(Math.max(0L, prefs.getLong(KEY_SPONSORED_BLOCKED, 0L)));
            privateFallbackBlocked.set(Math.max(0L, prefs.getLong(KEY_FALLBACK_BLOCKED, 0L)));
            long since = prefs.getLong(KEY_SINCE_MS, 0L);
            if (since <= 0L) {
                since = System.currentTimeMillis();
                prefs.edit().putLong(KEY_SINCE_MS, since).apply();
            }
            sinceTimestampMs.set(since);
            loaded.set(true);
        }
    }

    private static void scheduleFlush() {
        if (!flushScheduled.compareAndSet(false, true)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            flushScheduled.set(false);
            persistNow();
        }, 1500);
    }

    private static void persistNow() {
        Context ctx = ApplicationLoader.applicationContext;
        if (ctx == null) {
            return;
        }
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit()
                    .putLong(KEY_URLS_CLEANED, urlsCleaned.get())
                    .putLong(KEY_TRACKER_PARAMS, trackerParamsStripped.get())
                    .putLong(KEY_TELEMETRY_BLOCKED, telemetryBlocked.get())
                    .putLong(KEY_SPONSORED_BLOCKED, sponsoredBlocked.get())
                    .putLong(KEY_FALLBACK_BLOCKED, privateFallbackBlocked.get())
                    .putLong(KEY_SINCE_MS, sinceTimestampMs.get())
                    .apply();
        } catch (Throwable ignore) {
        }
    }

    public static void recordUrlCleaned(int removedParamsCount) {
        if (removedParamsCount <= 0) {
            return;
        }
        ensureLoaded();
        urlsCleaned.incrementAndGet();
        trackerParamsStripped.addAndGet(removedParamsCount);
        scheduleFlush();
    }

    public static void recordTelemetryBlocked() {
        ensureLoaded();
        telemetryBlocked.incrementAndGet();
        scheduleFlush();
    }

    public static void recordSponsoredBlocked() {
        ensureLoaded();
        sponsoredBlocked.incrementAndGet();
        scheduleFlush();
    }

    public static void recordPrivateFallbackBlocked() {
        ensureLoaded();
        privateFallbackBlocked.incrementAndGet();
        scheduleFlush();
    }

    public static long getUrlsCleaned() {
        ensureLoaded();
        return urlsCleaned.get();
    }

    public static long getTrackerParamsStripped() {
        ensureLoaded();
        return trackerParamsStripped.get();
    }

    public static long getTelemetryBlocked() {
        ensureLoaded();
        return telemetryBlocked.get();
    }

    public static long getSponsoredBlocked() {
        ensureLoaded();
        return sponsoredBlocked.get();
    }

    public static long getPrivateFallbackBlocked() {
        ensureLoaded();
        return privateFallbackBlocked.get();
    }

    public static long getTotalProtections() {
        ensureLoaded();
        return trackerParamsStripped.get()
                + telemetryBlocked.get()
                + sponsoredBlocked.get()
                + privateFallbackBlocked.get();
    }

    public static long getSinceTimestampMs() {
        ensureLoaded();
        return sinceTimestampMs.get();
    }

    public static void resetAll() {
        ensureLoaded();
        urlsCleaned.set(0L);
        trackerParamsStripped.set(0L);
        telemetryBlocked.set(0L);
        sponsoredBlocked.set(0L);
        privateFallbackBlocked.set(0L);
        sinceTimestampMs.set(System.currentTimeMillis());
        Utilities.globalQueue.postRunnable(KronoPrivacyShieldStats::persistNow);
    }

    public static boolean isSocks5ProxyActive() {
        try {
            if (!SharedConfig.isProxyEnabled()) {
                return false;
            }
            SharedConfig.ProxyInfo info = SharedConfig.currentProxy;
            if (info == null || info.settings == null) {
                return false;
            }
            return info.settings.getType() == ProxySettings.Type.SOCKS5 && info.settings.isValid();
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static String getProxyStatusSummary() {
        try {
            if (!SharedConfig.isProxyEnabled() || SharedConfig.currentProxy == null || SharedConfig.currentProxy.settings == null) {
                return LocaleController.getString(R.string.KronoShieldProxyDirect);
            }
            ProxySettings settings = SharedConfig.currentProxy.settings;
            if (!settings.isValid()) {
                return LocaleController.getString(R.string.KronoShieldProxyDirect);
            }
            if (settings.getType() == ProxySettings.Type.SOCKS5) {
                return LocaleController.formatString(R.string.KronoShieldProxySocks5Active, settings.getAddress(), settings.getPort());
            }
            return LocaleController.getString(R.string.KronoShieldProxyMtprotoOnly);
        } catch (Throwable ignore) {
            return LocaleController.getString(R.string.KronoShieldProxyDirect);
        }
    }

    public static String getAiEndpointPrivacySummary() {
        KronoConfig.loadConfig();
        if (!KronoConfig.aiAssistantEnabled) {
            return LocaleController.getString(R.string.KronoShieldAiDisabled);
        }
        if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
            return LocaleController.getString(R.string.KronoShieldAiOnDevice);
        }
        String url = KronoConfig.getEffectiveAiBaseUrl();
        if (KronoAiManager.isEndpointLocal(url)) {
            return LocaleController.getString(R.string.KronoShieldAiLocalLan);
        }
        if (!TextUtils.isEmpty(url) && url.toLowerCase(java.util.Locale.US).startsWith("https://")) {
            return LocaleController.getString(R.string.KronoShieldAiCloudHttps);
        }
        return LocaleController.getString(R.string.KronoShieldAiUnconfigured);
    }

    /**
     * Computes a transparent 0..100 privacy posture score based on active KronoGram protections.
     */
    public static int computePrivacyScore() {
        KronoConfig.loadConfig();
        int score = 0;
        if (KronoConfig.isBlockTelegramTelemetry()) score += 20;
        if (KronoConfig.isDisableFirebaseAnalytics()) score += 15;
        if (KronoConfig.isStripUrlTrackers()) score += 15;
        if (KronoConfig.isPlayBuild() || KronoConfig.isBlockSponsoredMessages()) score += 15;
        if (KronoConfig.isDisableFirebasePush()) score += 10;
        if (KronoConfig.hidePhoneNumber) score += 5;
        if (KronoConfig.confirmBeforeCall) score += 5;
        if (KronoConfig.hasHiddenPasscode() || KronoConfig.isBiometricVaultProtectionActive()) score += 5;
        if (!KronoConfig.aiAssistantEnabled
                || KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE
                || (KronoConfig.aiBlockInPrivateChats && KronoConfig.aiAnonymizeSenders)) score += 5;
        if (isSocks5ProxyActive()) score += 5;
        return Math.min(100, score);
    }
}
