package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.Spannable;
import android.text.TextUtils;

import android.util.Base64;
import android.util.SparseArray;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.TextStyleSpan;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;

public class KronoConfig {

    public static final String PRIVACY_POLICY_URL = "https://acuicultor.github.io/KronoGram/privacy-policy.html";
    public static final String PRIVACY_POLICY_GITHUB_ES_URL = "https://github.com/acuicultor/KronoGram/blob/HEAD/PRIVACY_POLICY.md";
    public static final String PRIVACY_POLICY_GITHUB_EN_URL = "https://github.com/acuicultor/KronoGram/blob/HEAD/PRIVACY_POLICY.en.md";

    public static String getPrivacyPolicyLanguageCode() {
        String lang = null;
        try {
            Locale locale = LocaleController.getInstance().getCurrentLocale();
            if (locale != null) {
                lang = locale.getLanguage();
            }
        } catch (Throwable ignored) {
        }
        if (TextUtils.isEmpty(lang)) {
            lang = Locale.getDefault().getLanguage();
        }
        return "es".equalsIgnoreCase(lang) ? "es" : "en";
    }

    public static String getPrivacyPolicyWebUrl() {
        return PRIVACY_POLICY_URL + "?lang=" + getPrivacyPolicyLanguageCode();
    }

    public static String getPrivacyPolicyGitHubUrl() {
        return "es".equals(getPrivacyPolicyLanguageCode()) ? PRIVACY_POLICY_GITHUB_ES_URL : PRIVACY_POLICY_GITHUB_EN_URL;
    }

    public static boolean isPlayBuild() {
        return BuildConfig.IS_PLAY_BUILD;
    }

    private static final String PREFS_NAME = "kronoconfig";
    private static volatile SharedPreferences preferences;
    private static volatile boolean loaded = false;
    private static volatile boolean pendingGlassModeMigrationFromLiteMode = false;
    private static volatile boolean postInitCompleted = false;
    private static final Object VAULT_CRYPTO_LOCK = new Object();
    private static final Object AI_KEY_LOCK = new Object();
    private static final Object DIALOG_SETS_LOCK = new Object();

    // 1. Ghost Mode & Privacy
    public static volatile boolean ghostMode = false;
    public static volatile boolean dontReadMessages = false;
    public static volatile boolean dontReadStories = false;
    public static volatile boolean dontSendTyping = false;
    public static volatile boolean dontSendOnline = false;
    public static final int GHOST_EXCEPTIONS_BLACKLIST = 0;
    public static final int GHOST_EXCEPTIONS_WHITELIST = 1;
    public static volatile int ghostExceptionsMode = GHOST_EXCEPTIONS_BLACKLIST;
    public static volatile boolean ghostReadOnReply = false;
    public static volatile boolean ghostForceOfflineAfterSend = false;
    public static volatile boolean ghostBlockReadMediaContents = true;
    public static volatile boolean publicPrivacyMode = false;
    public static volatile boolean hidePhoneNumber = false;
    public static volatile boolean hideChatListNamesAvatars = false;
    private static final ConcurrentHashMap<Integer, Set<Long>> ghostExceptionDialogsByAccount = new ConcurrentHashMap<>();
    public static volatile boolean blockSecretChats = false;
    public static volatile boolean antiDeleteMessages = false;
    public static volatile boolean antiDeleteExcludeChannels = true;
    public static final int ANTI_DELETE_PREFETCH_OFF = 0;
    public static final int ANTI_DELETE_PREFETCH_WIFI = 1;
    public static final int ANTI_DELETE_PREFETCH_ALL = 2;
    public static final int ANTI_DELETE_PREFETCH_CHAT_PRIVATE = 1 << 0;
    public static final int ANTI_DELETE_PREFETCH_CHAT_GROUPS = 1 << 1;
    public static final int ANTI_DELETE_PREFETCH_CHAT_CHANNELS = 1 << 2;
    public static final int ANTI_DELETE_PREFETCH_CHAT_BOTS = 1 << 3;
    public static final int ANTI_DELETE_PREFETCH_CHAT_ALL = ANTI_DELETE_PREFETCH_CHAT_PRIVATE
            | ANTI_DELETE_PREFETCH_CHAT_GROUPS
            | ANTI_DELETE_PREFETCH_CHAT_CHANNELS
            | ANTI_DELETE_PREFETCH_CHAT_BOTS;
    public static final int ANTI_DELETE_PREFETCH_CHAT_DEFAULT = ANTI_DELETE_PREFETCH_CHAT_PRIVATE
            | ANTI_DELETE_PREFETCH_CHAT_GROUPS;
    public static final int ANTI_DELETE_PREFETCH_MEDIA_PHOTOS = 1 << 0;
    public static final int ANTI_DELETE_PREFETCH_MEDIA_VOICE = 1 << 1;
    public static final int ANTI_DELETE_PREFETCH_MEDIA_VIDEO = 1 << 2;
    public static final int ANTI_DELETE_PREFETCH_MEDIA_DOCS = 1 << 3;
    public static final int ANTI_DELETE_PREFETCH_MEDIA_ALL = ANTI_DELETE_PREFETCH_MEDIA_PHOTOS
            | ANTI_DELETE_PREFETCH_MEDIA_VOICE
            | ANTI_DELETE_PREFETCH_MEDIA_VIDEO
            | ANTI_DELETE_PREFETCH_MEDIA_DOCS;
    public static final int ANTI_DELETE_PREFETCH_MEDIA_DEFAULT = ANTI_DELETE_PREFETCH_MEDIA_PHOTOS
            | ANTI_DELETE_PREFETCH_MEDIA_VOICE
            | ANTI_DELETE_PREFETCH_MEDIA_VIDEO;
    public static volatile int antiDeleteMediaPrefetchMode = ANTI_DELETE_PREFETCH_WIFI;
    public static volatile int antiDeleteMediaPrefetchChats = ANTI_DELETE_PREFETCH_CHAT_DEFAULT;
    public static volatile int antiDeleteMediaPrefetchTypes = ANTI_DELETE_PREFETCH_MEDIA_DEFAULT;
    public static volatile int antiDeleteMediaMaxSizeMb = 15;
    public static volatile boolean antiDeleteMediaUnlimitedOnWifi = false;
    public static final int ANTI_DELETE_AUTOCLEAN_NEVER = 0;
    public static final int ANTI_DELETE_AUTOCLEAN_1D = 1;
    public static final int ANTI_DELETE_AUTOCLEAN_3D = 3;
    public static final int ANTI_DELETE_AUTOCLEAN_1W = 7;
    public static final int ANTI_DELETE_AUTOCLEAN_2W = 14;
    public static final int ANTI_DELETE_AUTOCLEAN_1M = 30;
    public static final int ANTI_DELETE_AUTOCLEAN_3M = 90;
    public static final int ANTI_DELETE_AUTOCLEAN_SCOPE_ALL = 0;
    public static final int ANTI_DELETE_AUTOCLEAN_SCOPE_MEDIA_ONLY = 1;
    public static volatile int antiDeleteAutoCleanPeriod = ANTI_DELETE_AUTOCLEAN_NEVER;
    public static volatile int antiDeleteAutoCleanScope = ANTI_DELETE_AUTOCLEAN_SCOPE_ALL;
    public static volatile boolean saveEditHistory = false;
    public static volatile boolean unlimitedViewOnce = false;
    public static volatile boolean viewOnceAllowSaveAndScreenshots = false;
    public static volatile boolean allowRestrictedContentBypass = !BuildConfig.IS_PLAY_BUILD;
    public static volatile boolean zeroTelemetry = false;
    public static volatile boolean blockTelegramTelemetry = false;
    public static volatile boolean disableFirebaseAnalytics = false;
    public static volatile boolean blockSponsoredMessages = false;
    public static volatile boolean stripUrlTrackers = false;
    public static volatile boolean disableFirebasePush = false;
    public static volatile boolean persistentForegroundService = false;
    public static volatile boolean smartBatteryOptimization = true;
    public static volatile boolean performanceAdvisorAlerts = true;
    public static volatile boolean confirmBeforeCall = false;
    public static volatile boolean confirmSendStickersGifs = false;
    public static volatile boolean confirmSendVoice = false;
    public static volatile boolean confirmMarkFolderRead = true;
    public static volatile boolean autoCheckUpdates = true;
    public static volatile int autoCheckUpdateIntervalHours = 6;
    private static final ConcurrentHashMap<Long, Long> manualMarkAsReadUntilByDialog = new ConcurrentHashMap<>();

    // 2. Chats, Folders & Files
    public static volatile boolean keepOriginalFilename = false;
    public static volatile boolean saveSentMediaToGallery = false;
    public static final int DOWNLOAD_SPEED_BOOST_OFF = 0;
    public static final int DOWNLOAD_SPEED_BOOST_FAST = 1;
    public static final int DOWNLOAD_SPEED_BOOST_EXTREME = 2;
    public static volatile int downloadSpeedBoost = DOWNLOAD_SPEED_BOOST_OFF;
    public static final int UPLOAD_SPEED_BOOST_OFF = 0;
    public static final int UPLOAD_SPEED_BOOST_FAST = 1;
    public static final int UPLOAD_SPEED_BOOST_EXTREME = 2;
    public static volatile int uploadSpeedBoost = UPLOAD_SPEED_BOOST_OFF;
    public static final int PERF_CLASS_AUTO = -1;
    public static volatile int devicePerformanceClassOverride = PERF_CLASS_AUTO;
    public static volatile boolean deleteForAllByDefault = false;
    public static volatile boolean showTimeWithSeconds = false;
    public static volatile boolean spoilerWordsEnabled = false;
    public static volatile String spoilerWordsRaw = "";
    public static volatile int contentFilterMode = KronoContentFilterManager.MODE_SPOILER;
    public static volatile int contentFilterScope = KronoContentFilterManager.SCOPE_ALL;
    public static volatile boolean forwardNoAuthorByDefault = false;
    public static volatile boolean hideAllChatsTab = false;
    public static volatile boolean showFavoritesFolder = true;
    public static volatile boolean showUnreadFolder = false;
    public static volatile boolean unlimitedPinnedChats = false;
    public static volatile boolean unlockMoreAccounts = true;
    public static volatile boolean quickGoToMessageInSearch = true;
    public static volatile boolean longClickMediaShowsMenu = true;
    public static volatile boolean disablePullToNextChannel = false;
    private static final ConcurrentHashMap<Integer, Set<Long>> localPinnedDialogsByAccount = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Set<Long>> favoriteDialogsByAccount = new ConcurrentHashMap<>();

    // Hidden Chats & Folders Vault
    public static final int HIDDEN_LOCK_NONE = 0;
    public static final int HIDDEN_LOCK_PIN = 1;
    public static final int HIDDEN_LOCK_PASSWORD = 2;
    public static volatile int hiddenLockType = HIDDEN_LOCK_NONE;
    public static volatile String hiddenLockHash = "";
    public static volatile String hiddenDecoyLockHash = "";
    public static volatile String hiddenPanicLockHash = "";
    public static final int PANIC_ACTION_WIPE_VAULT = 0;
    public static final int PANIC_ACTION_WIPE_LOCAL = 1;
    public static final int PANIC_ACTION_LOGOUT = 2;
    public static volatile int hiddenPanicAction = PANIC_ACTION_WIPE_VAULT;
    public static volatile boolean lockPrivacySettings = false;
    public static volatile boolean hiddenUseBiometric = true;
    public static volatile boolean hiddenBiometricConfirmed = false;
    public static volatile boolean hiddenMuteNotifications = true;
    public static volatile boolean hiddenHideFolderChatsEverywhere = true;
    public static volatile boolean hiddenAutoLockOnBackground = true;
    private static final ConcurrentHashMap<Integer, Set<Long>> hiddenDialogsByAccount = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Set<Integer>> hiddenFiltersByAccount = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Set<Long>> lockedDialogsByAccount = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, Set<Long>> unlockedLockedDialogsByAccount = new ConcurrentHashMap<>();
    private static final SparseArray<ArrayList<Integer>> customFilterOrderByAccount = new SparseArray<>();
    private static final SparseArray<ArrayList<Integer>> lastRemoteFilterOrderByAccount = new SparseArray<>();
    private static volatile boolean hiddenVaultUnlocked = false;
    private static volatile boolean hiddenVaultDecoyActive = false;

    // Chat Folder Tabs customization
    public static final int TAB_MODE_TEXT = 0;
    public static final int TAB_MODE_ICON_TEXT = 1;
    public static final int TAB_MODE_ICON = 2;
    public static volatile int tabMode = TAB_MODE_TEXT;

    public static final int TAB_STYLE_DEFAULT = 0;
    public static final int TAB_STYLE_ROUNDED = 1;
    public static final int TAB_STYLE_PILL = 2;
    public static final int TAB_STYLE_VKUI = 3;
    public static final int TAB_STYLE_TEXT_ONLY = 4;
    public static volatile int tabStyle = TAB_STYLE_DEFAULT;

    public static volatile boolean tabStyleStroke = false;
    public static volatile boolean hideTabsCounters = false;
    public static volatile boolean folderNameInHeader = false;
    public static volatile boolean disableTabsSwipe = false;
    public static volatile boolean infiniteFolderScroll = true;
    public static volatile boolean autoSendFolderSyncLogs = false;
    public static final int UNREAD_FIRST_OFF = 0;
    public static final int UNREAD_FIRST_ALL = 1;
    public static final int UNREAD_FIRST_UNMUTED = 2;
    public static volatile int sortUnreadFirstMode = UNREAD_FIRST_OFF;
    public static final int UNREAD_FIRST_SCOPE_FOLDERS = 0;
    public static final int UNREAD_FIRST_SCOPE_ALL_AND_FOLDERS = 1;
    public static volatile int sortUnreadFirstScope = UNREAD_FIRST_SCOPE_FOLDERS;

    // Swipe gesture actions
    public static final int SWIPE_ACTION_REPLY = 0;
    public static final int SWIPE_ACTION_EDIT_OR_REPLY = 1;
    public static final int SWIPE_ACTION_SAVE = 2;
    public static final int SWIPE_ACTION_TRANSLATE = 3;
    public static final int SWIPE_ACTION_FORWARD = 4;
    public static final int SWIPE_ACTION_COPY = 5;
    public static final int SWIPE_ACTION_DISABLED = 6;
    public static volatile int messageSwipeAction = SWIPE_ACTION_REPLY;
    public static volatile boolean swipeToEditOwnMessage = false;

    // Double-tap gesture actions on messages
    public static final int DOUBLE_TAP_ACTION_REACTION = 0;
    public static final int DOUBLE_TAP_ACTION_REPLY = 1;
    public static final int DOUBLE_TAP_ACTION_EDIT_OR_REPLY = 2;
    public static final int DOUBLE_TAP_ACTION_SAVE = 3;
    public static final int DOUBLE_TAP_ACTION_TRANSLATE = 4;
    public static final int DOUBLE_TAP_ACTION_FORWARD = 5;
    public static final int DOUBLE_TAP_ACTION_COPY = 6;
    public static final int DOUBLE_TAP_ACTION_DISABLED = 7;
    public static final int DOUBLE_TAP_ACTION_NONE = DOUBLE_TAP_ACTION_DISABLED;
    public static volatile int messageDoubleTapAction = DOUBLE_TAP_ACTION_REACTION;

    // Media & Playback controls
    public static volatile boolean disableNextVoiceAutoplay = false;
    public static volatile boolean disableProximitySensor = false;
    public static volatile boolean pauseVideoOnBackground = false;

    // 3. Appearance / UI Style
    public static final int UI_STYLE_MATERIAL_YOU = 0;
    public static final int UI_STYLE_IOS = 1;
    public static final int UI_STYLE_TELEGRAM_X = 2;
    public static volatile int uiStyle = UI_STYLE_MATERIAL_YOU;
    public static volatile boolean disableTitleMarquee = false;
    public static volatile boolean smoothSplashAnimation = true;
    public static volatile boolean hideContactsTab = false;
    public static volatile boolean hideNewsTab = false;
    public static volatile boolean hideStories = false;
    public static volatile boolean hideStoriesFab = false;
    public static volatile boolean hideComposeFab = false;
    public static volatile boolean hideEmojiStatuses = false;
    public static volatile boolean showIdAndDc = false;
    public static volatile boolean monetCustomThemesAccent = false;

    // 3a. Quick Navigation Shortcuts, Chat Input Bar, Emojis, Stickers & Camera2
    public static volatile boolean quickShortcutGhost = true;
    public static volatile boolean quickShortcutVault = true;
    public static volatile boolean quickShortcutDownloads = true;
    public static volatile boolean quickShortcutProxy = true;
    public static volatile boolean quickShortcutSettings = true;

    public static volatile boolean hideChatGiftButton = false;
    public static volatile boolean hideChatBotButton = false;
    public static volatile boolean hideChatEmojiButton = false;
    public static volatile boolean hideChatAttachButton = false;
    public static volatile boolean hideChatVoiceVideoButton = false;
    public static final int CHAT_TYPING_BTN_HIDE = 0;
    public static final int CHAT_TYPING_BTN_ATTACH = 1;
    public static final int CHAT_TYPING_BTN_MENU = 2;
    public static volatile int chatTypingActionButtonMode = CHAT_TYPING_BTN_MENU;

    public static volatile int emojiPackStyle = KronoEmojiManager.PACK_DEFAULT;
    public static volatile int stickerSizeScale = 100;

    public static final int ROUND_CAMERA_FRONT = 0;
    public static final int ROUND_CAMERA_REAR = 1;
    public static final int ROUND_CAMERA_REMEMBER = 2;
    public static volatile int roundVideoDefaultCamera = ROUND_CAMERA_FRONT;
    public static volatile boolean roundVideoLastFront = true;
    public static volatile boolean cameraPreferWideAngle = false;
    public static volatile boolean cameraVideoStabilization = true;

    public static final int ROUND_FRONT_FLASH_MANUAL = 0;
    public static final int ROUND_FRONT_FLASH_AUTO_WARM = 1;
    public static final int ROUND_FRONT_FLASH_AUTO_BRIGHT = 2;
    public static volatile int roundVideoFrontFlashMode = ROUND_FRONT_FLASH_MANUAL;
    public static volatile int roundVideoFrontFlashIntensity = 1; // 0=Soft, 1=Balanced, 2=Max
    public static volatile String kronoRulesJson = "";
    public static volatile String kronoRulesMatchLogJson = "";
    public static volatile String kronoRulesMatchCountsJson = "";

    public static final int PHOTO_QUALITY_STANDARD = 0;
    public static final int PHOTO_QUALITY_HIGH = 1;
    public static final int PHOTO_QUALITY_MAX = 2;
    public static volatile int photoCompressionPreset = PHOTO_QUALITY_STANDARD;

    // 3b. Glass / Blur Mode & Per-Component Toggles
    public static final int GLASS_MODE_LIQUID = 0;
    public static final int GLASS_MODE_FROSTED = 1;
    public static final int GLASS_MODE_OFF = 2;
    public static volatile int glassMode = GLASS_MODE_LIQUID;
    public static volatile boolean glassOnSettingsBar = true;
    public static volatile boolean glassOnSearchBars = true;
    public static volatile boolean glassOnBottomBar = true;
    public static volatile boolean glassOnChatBars = true;

    // 4. AI, Voice & Translation
    public static volatile boolean freeVoiceTranscription = true;
    public static volatile boolean freeChatTranslation = true;
    public static final int VOICE_TRANSCRIBE_MODE_AUTO = 0;
    public static final int VOICE_TRANSCRIBE_MODE_LOCAL_ONLY = 1;
    public static volatile int voiceTranscriptionMode = VOICE_TRANSCRIBE_MODE_AUTO;
    public static volatile String voiceTranscriptionLanguage = "auto";
    public static final int TRANSLATE_PROVIDER_TELEGRAM = 0;
    public static final int TRANSLATE_PROVIDER_GOOGLE = 1;
    public static final int TRANSLATE_PROVIDER_YANDEX = 3;
    public static final int TRANSLATE_PROVIDER_LINGVA = 4;
    public static volatile int translationProvider = TRANSLATE_PROVIDER_GOOGLE;
    public static volatile boolean translationDualMode = false;
    public static volatile String translationGlossaryTerms = "";
    public static volatile String outgoingTranslateLang = "en";
    public static volatile boolean autoTranscribeShortVoice = false;

    // 4b. AI Assistant (Phase 1: OpenAI-compatible Free & Local Providers + Phase 2: On-Device GGUF)
    public static final int AI_PROVIDER_GROQ = 0;
    public static final int AI_PROVIDER_GEMINI = 1;
    public static final int AI_PROVIDER_OPENROUTER = 2;
    public static final int AI_PROVIDER_MISTRAL = 3;
    public static final int AI_PROVIDER_LOCAL = 4;
    public static final int AI_PROVIDER_CUSTOM = 5;
    public static final int AI_PROVIDER_ON_DEVICE = 6;

    public static final int AI_TEMP_PRECISE = 0;
    public static final int AI_TEMP_BALANCED = 1;
    public static final int AI_TEMP_CREATIVE = 2;

    public static final int AI_SUMMARY_ALL_UNREAD = 0;

    public static volatile boolean aiAssistantEnabled = false;
    public static volatile int aiProviderPreset = AI_PROVIDER_GROQ;
    public static volatile String aiBaseUrl = "";
    public static volatile String aiModel = "";
    public static volatile String aiResponseLanguage = "auto";
    public static volatile int aiSummaryMaxMessages = 50;
    public static volatile int aiTemperatureMode = AI_TEMP_BALANCED;
    public static volatile boolean aiBlockInPrivateChats = true;
    public static volatile boolean aiAnonymizeSenders = true;
    public static volatile String aiCustomPromptsJson = "";

    // 5. Cloud & Local Backup
    public static final int CLOUD_BACKUP_MANUAL = 0;
    public static final int CLOUD_BACKUP_DAILY = 1;
    public static final int CLOUD_BACKUP_WEEKLY = 2;
    public static final int CLOUD_BACKUP_ON_CHANGE = 3;
    public static volatile int cloudBackupMode = CLOUD_BACKUP_ON_CHANGE;
    public static volatile boolean cloudAutoIncludeTelegram = true;
    public static volatile boolean cloudAutoIncludeTheme = true;
    public static volatile boolean cloudAutoIncludeNotifications = true;
    public static volatile boolean cloudAutoIncludeVault = false;

    static {
        loadConfig();
    }

    public static void loadConfig() {
        if (loaded) {
            return;
        }
        loadConfigLocked();
    }

    private static synchronized void loadConfigLocked() {
        if (loaded) {
            return;
        }
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        ghostMode = preferences.getBoolean("ghostMode", false);
        dontReadMessages = preferences.getBoolean("dontReadMessages", false);
        dontReadStories = preferences.getBoolean("dontReadStories", false);
        dontSendTyping = preferences.getBoolean("dontSendTyping", false);
        dontSendOnline = preferences.getBoolean("dontSendOnline", false);
        ghostExceptionsMode = preferences.getInt("ghostExceptionsMode", GHOST_EXCEPTIONS_BLACKLIST);
        if (ghostExceptionsMode != GHOST_EXCEPTIONS_BLACKLIST && ghostExceptionsMode != GHOST_EXCEPTIONS_WHITELIST) {
            ghostExceptionsMode = GHOST_EXCEPTIONS_BLACKLIST;
        }
        ghostReadOnReply = preferences.getBoolean("ghostReadOnReply", false);
        ghostForceOfflineAfterSend = preferences.getBoolean("ghostForceOfflineAfterSend", false);
        ghostBlockReadMediaContents = preferences.getBoolean("ghostBlockReadMediaContents", true);
        publicPrivacyMode = preferences.getBoolean("publicPrivacyMode", false);
        hidePhoneNumber = preferences.getBoolean("hidePhoneNumber", false);
        hideChatListNamesAvatars = preferences.getBoolean("hideChatListNamesAvatars", false);
        blockSecretChats = preferences.getBoolean("blockSecretChats", false);
        antiDeleteMessages = preferences.getBoolean("antiDeleteMessages", false);
        antiDeleteExcludeChannels = preferences.getBoolean("antiDeleteExcludeChannels", true);
        int prefetchMode = preferences.getInt("antiDeleteMediaPrefetchMode", ANTI_DELETE_PREFETCH_WIFI);
        if (prefetchMode < ANTI_DELETE_PREFETCH_OFF || prefetchMode > ANTI_DELETE_PREFETCH_ALL) {
            prefetchMode = ANTI_DELETE_PREFETCH_WIFI;
        }
        antiDeleteMediaPrefetchMode = prefetchMode;
        antiDeleteMediaPrefetchChats = preferences.getInt("antiDeleteMediaPrefetchChats", ANTI_DELETE_PREFETCH_CHAT_DEFAULT)
                & ANTI_DELETE_PREFETCH_CHAT_ALL;
        antiDeleteMediaPrefetchTypes = preferences.getInt("antiDeleteMediaPrefetchTypes", ANTI_DELETE_PREFETCH_MEDIA_DEFAULT)
                & ANTI_DELETE_PREFETCH_MEDIA_ALL;
        int maxMb = preferences.getInt("antiDeleteMediaMaxSizeMb", 15);
        antiDeleteMediaMaxSizeMb = Math.max(5, Math.min(50, maxMb));
        antiDeleteMediaUnlimitedOnWifi = preferences.getBoolean("antiDeleteMediaUnlimitedOnWifi", false);
        antiDeleteAutoCleanPeriod = sanitizeAntiDeleteAutoCleanPeriod(
                preferences.getInt("antiDeleteAutoCleanPeriod", ANTI_DELETE_AUTOCLEAN_NEVER)
        );
        int autoCleanScope = preferences.getInt("antiDeleteAutoCleanScope", ANTI_DELETE_AUTOCLEAN_SCOPE_ALL);
        antiDeleteAutoCleanScope = (autoCleanScope == ANTI_DELETE_AUTOCLEAN_SCOPE_MEDIA_ONLY)
                ? ANTI_DELETE_AUTOCLEAN_SCOPE_MEDIA_ONLY
                : ANTI_DELETE_AUTOCLEAN_SCOPE_ALL;
        saveEditHistory = preferences.getBoolean("saveEditHistory", false);
        unlimitedViewOnce = !isPlayBuild() && preferences.getBoolean("unlimitedViewOnce", false);
        viewOnceAllowSaveAndScreenshots = !isPlayBuild() && preferences.getBoolean("viewOnceAllowSaveAndScreenshots", false);
        allowRestrictedContentBypass = !isPlayBuild() && preferences.getBoolean("allowRestrictedContentBypass", true);
        boolean legacyZeroTelemetry = preferences.getBoolean("zeroTelemetry", false);
        blockTelegramTelemetry = preferences.getBoolean("blockTelegramTelemetry", false) || legacyZeroTelemetry;
        disableFirebaseAnalytics = preferences.getBoolean("disableFirebaseAnalytics", false) || legacyZeroTelemetry;
        blockSponsoredMessages = !isPlayBuild() && (preferences.getBoolean("blockSponsoredMessages", false) || legacyZeroTelemetry);
        stripUrlTrackers = preferences.getBoolean("stripUrlTrackers", false) || legacyZeroTelemetry;
        zeroTelemetry = blockTelegramTelemetry && disableFirebaseAnalytics && stripUrlTrackers && (isPlayBuild() || blockSponsoredMessages);
        disableFirebasePush = preferences.getBoolean("disableFirebasePush", false);
        persistentForegroundService = preferences.getBoolean("persistentForegroundService", false);
        smartBatteryOptimization = preferences.getBoolean("smartBatteryOptimization", true);
        performanceAdvisorAlerts = preferences.getBoolean("performanceAdvisorAlerts", true);
        confirmBeforeCall = preferences.getBoolean("confirmBeforeCall", false);
        confirmSendStickersGifs = preferences.getBoolean("confirmSendStickersGifs", false);
        confirmSendVoice = preferences.getBoolean("confirmSendVoice", false);
        confirmMarkFolderRead = preferences.getBoolean("confirmMarkFolderRead", true);
        if (!preferences.getBoolean("autoCheckUpdatesDefaultV2", false)) {
            autoCheckUpdates = !isPlayBuild();
            preferences.edit()
                    .putBoolean("autoCheckUpdatesDefaultV2", true)
                    .putBoolean("autoCheckUpdates", autoCheckUpdates)
                    .apply();
        } else {
            autoCheckUpdates = !isPlayBuild() && preferences.getBoolean("autoCheckUpdates", true);
        }
        autoCheckUpdateIntervalHours = sanitizeAutoCheckIntervalHours(preferences.getInt("autoCheckUpdateIntervalHours", 6));

        keepOriginalFilename = preferences.getBoolean("keepOriginalFilename", false);
        saveSentMediaToGallery = preferences.getBoolean("saveSentMediaToGallery", false);
        downloadSpeedBoost = preferences.getInt("downloadSpeedBoost", DOWNLOAD_SPEED_BOOST_OFF);
        if (downloadSpeedBoost < DOWNLOAD_SPEED_BOOST_OFF || downloadSpeedBoost > DOWNLOAD_SPEED_BOOST_EXTREME) {
            downloadSpeedBoost = DOWNLOAD_SPEED_BOOST_OFF;
        }
        uploadSpeedBoost = preferences.getInt("uploadSpeedBoost", UPLOAD_SPEED_BOOST_OFF);
        if (uploadSpeedBoost < UPLOAD_SPEED_BOOST_OFF || uploadSpeedBoost > UPLOAD_SPEED_BOOST_EXTREME) {
            uploadSpeedBoost = UPLOAD_SPEED_BOOST_OFF;
        }
        if (preferences.contains("devicePerformanceClassOverride")) {
            devicePerformanceClassOverride = preferences.getInt("devicePerformanceClassOverride", PERF_CLASS_AUTO);
        } else {
            devicePerformanceClassOverride = SharedConfig.getOverrideDevicePerformanceClass();
        }
        if (devicePerformanceClassOverride < PERF_CLASS_AUTO || devicePerformanceClassOverride > SharedConfig.PERFORMANCE_CLASS_HIGH) {
            devicePerformanceClassOverride = PERF_CLASS_AUTO;
        }
        deleteForAllByDefault = preferences.getBoolean("deleteForAllByDefault", false);
        showTimeWithSeconds = preferences.getBoolean("showTimeWithSeconds", false);
        spoilerWordsEnabled = preferences.getBoolean("spoilerWordsEnabled", false);
        spoilerWordsRaw = preferences.getString("spoilerWordsRaw", "");
        contentFilterMode = preferences.getInt("contentFilterMode", KronoContentFilterManager.MODE_SPOILER);
        if (contentFilterMode < KronoContentFilterManager.MODE_SPOILER || contentFilterMode > KronoContentFilterManager.MODE_HIDE) {
            contentFilterMode = KronoContentFilterManager.MODE_SPOILER;
        }
        contentFilterScope = preferences.getInt("contentFilterScope", KronoContentFilterManager.SCOPE_ALL);
        if (contentFilterScope < KronoContentFilterManager.SCOPE_ALL || contentFilterScope > KronoContentFilterManager.SCOPE_CHANNELS) {
            contentFilterScope = KronoContentFilterManager.SCOPE_ALL;
        }
        forwardNoAuthorByDefault = preferences.getBoolean("forwardNoAuthorByDefault", false);
        hideAllChatsTab = preferences.getBoolean("hideAllChatsTab", false);
        showFavoritesFolder = preferences.getBoolean("showFavoritesFolder", true);
        showUnreadFolder = preferences.getBoolean("showUnreadFolder", false);
        unlimitedPinnedChats = preferences.getBoolean("unlimitedPinnedChats", false);
        unlockMoreAccounts = preferences.getBoolean("unlockMoreAccounts", true);
        quickGoToMessageInSearch = preferences.getBoolean("quickGoToMessageInSearch", true);
        longClickMediaShowsMenu = preferences.getBoolean("longClickMediaShowsMenu", true);
        disablePullToNextChannel = preferences.getBoolean("disablePullToNextChannel", false);
        disableNextVoiceAutoplay = preferences.getBoolean("disableNextVoiceAutoplay", false);
        disableProximitySensor = preferences.getBoolean("disableProximitySensor", false);
        pauseVideoOnBackground = preferences.getBoolean("pauseVideoOnBackground", false);
        tabMode = preferences.getInt("tabMode", TAB_MODE_TEXT);
        if (tabMode < TAB_MODE_TEXT || tabMode > TAB_MODE_ICON) {
            tabMode = TAB_MODE_TEXT;
        }
        tabStyle = preferences.getInt("tabStyle", TAB_STYLE_DEFAULT);
        if (tabStyle < TAB_STYLE_DEFAULT || tabStyle > TAB_STYLE_TEXT_ONLY) {
            tabStyle = TAB_STYLE_DEFAULT;
        }
        tabStyleStroke = preferences.getBoolean("tabStyleStroke", false);
        hideTabsCounters = preferences.getBoolean("hideTabsCounters", false);
        folderNameInHeader = preferences.getBoolean("folderNameInHeader", false);
        disableTabsSwipe = preferences.getBoolean("disableTabsSwipe", false);
        infiniteFolderScroll = preferences.getBoolean("infiniteFolderScroll", true);
        autoSendFolderSyncLogs = preferences.getBoolean("autoSendFolderSyncLogs", false);
        sortUnreadFirstMode = preferences.getInt("sortUnreadFirstMode", UNREAD_FIRST_OFF);
        if (sortUnreadFirstMode < UNREAD_FIRST_OFF || sortUnreadFirstMode > UNREAD_FIRST_UNMUTED) {
            sortUnreadFirstMode = UNREAD_FIRST_OFF;
        }
        sortUnreadFirstScope = preferences.getInt("sortUnreadFirstScope", UNREAD_FIRST_SCOPE_FOLDERS);
        if (sortUnreadFirstScope < UNREAD_FIRST_SCOPE_FOLDERS || sortUnreadFirstScope > UNREAD_FIRST_SCOPE_ALL_AND_FOLDERS) {
            sortUnreadFirstScope = UNREAD_FIRST_SCOPE_FOLDERS;
        }

        uiStyle = preferences.getInt("uiStyle", UI_STYLE_MATERIAL_YOU);
        if (uiStyle < UI_STYLE_MATERIAL_YOU || uiStyle > UI_STYLE_TELEGRAM_X) {
            uiStyle = UI_STYLE_MATERIAL_YOU;
        }
        disableTitleMarquee = preferences.getBoolean("disableTitleMarquee", false);
        smoothSplashAnimation = preferences.getBoolean("smoothSplashAnimation", true);
        hideContactsTab = preferences.getBoolean("hideContactsTab", false);
        hideNewsTab = preferences.getBoolean("hideNewsTab", false);
        hideStories = preferences.getBoolean("hideStories", false);
        hideStoriesFab = preferences.getBoolean("hideStoriesFab", false);
        hideComposeFab = preferences.getBoolean("hideComposeFab", false);
        hideEmojiStatuses = preferences.getBoolean("hideEmojiStatuses", false);
        showIdAndDc = preferences.getBoolean("showIdAndDc", false);
        monetCustomThemesAccent = preferences.getBoolean("monetCustomThemesAccent", false);

        quickShortcutGhost = preferences.getBoolean("quickShortcutGhost", true);
        quickShortcutVault = preferences.getBoolean("quickShortcutVault", true);
        quickShortcutDownloads = preferences.getBoolean("quickShortcutDownloads", true);
        quickShortcutProxy = preferences.getBoolean("quickShortcutProxy", true);
        quickShortcutSettings = preferences.getBoolean("quickShortcutSettings", true);

        hideChatGiftButton = preferences.getBoolean("hideChatGiftButton", false);
        hideChatBotButton = preferences.getBoolean("hideChatBotButton", false);
        hideChatEmojiButton = preferences.getBoolean("hideChatEmojiButton", false);
        hideChatAttachButton = preferences.getBoolean("hideChatAttachButton", false);
        hideChatVoiceVideoButton = preferences.getBoolean("hideChatVoiceVideoButton", false);
        chatTypingActionButtonMode = preferences.getInt("chatTypingActionButtonMode", CHAT_TYPING_BTN_MENU);
        if (chatTypingActionButtonMode < CHAT_TYPING_BTN_HIDE || chatTypingActionButtonMode > CHAT_TYPING_BTN_MENU) {
            chatTypingActionButtonMode = CHAT_TYPING_BTN_MENU;
        }

        emojiPackStyle = preferences.getInt("emojiPackStyle", KronoEmojiManager.PACK_DEFAULT);
        if (emojiPackStyle < KronoEmojiManager.PACK_DEFAULT || emojiPackStyle > KronoEmojiManager.PACK_OPENMOJI) {
            emojiPackStyle = KronoEmojiManager.PACK_DEFAULT;
        }
        stickerSizeScale = preferences.getInt("stickerSizeScale", 100);
        if (stickerSizeScale < 50 || stickerSizeScale > 100) {
            stickerSizeScale = 100;
        }

        roundVideoDefaultCamera = preferences.getInt("roundVideoDefaultCamera", ROUND_CAMERA_FRONT);
        if (roundVideoDefaultCamera < ROUND_CAMERA_FRONT || roundVideoDefaultCamera > ROUND_CAMERA_REMEMBER) {
            roundVideoDefaultCamera = ROUND_CAMERA_FRONT;
        }
        roundVideoLastFront = preferences.getBoolean("roundVideoLastFront", true);
        cameraPreferWideAngle = preferences.getBoolean("cameraPreferWideAngle", false);
        cameraVideoStabilization = preferences.getBoolean("cameraVideoStabilization", true);
        roundVideoFrontFlashMode = preferences.getInt("roundVideoFrontFlashMode", ROUND_FRONT_FLASH_MANUAL);
        if (roundVideoFrontFlashMode < ROUND_FRONT_FLASH_MANUAL || roundVideoFrontFlashMode > ROUND_FRONT_FLASH_AUTO_BRIGHT) {
            roundVideoFrontFlashMode = ROUND_FRONT_FLASH_MANUAL;
        }
        roundVideoFrontFlashIntensity = preferences.getInt("roundVideoFrontFlashIntensity", 1);
        if (roundVideoFrontFlashIntensity < 0 || roundVideoFrontFlashIntensity > 2) {
            roundVideoFrontFlashIntensity = 1;
        }
        kronoRulesJson = preferences.getString("kronoRulesJson", "");
        kronoRulesMatchLogJson = preferences.getString("kronoRulesMatchLogJson", "");
        kronoRulesMatchCountsJson = preferences.getString("kronoRulesMatchCountsJson", "");
        photoCompressionPreset = preferences.getInt("photoCompressionPreset", PHOTO_QUALITY_STANDARD);
        if (photoCompressionPreset < PHOTO_QUALITY_STANDARD || photoCompressionPreset > PHOTO_QUALITY_MAX) {
            photoCompressionPreset = PHOTO_QUALITY_STANDARD;
        }
        messageDoubleTapAction = preferences.getInt("messageDoubleTapAction", DOUBLE_TAP_ACTION_REACTION);
        if (messageDoubleTapAction < DOUBLE_TAP_ACTION_REACTION || messageDoubleTapAction > DOUBLE_TAP_ACTION_DISABLED) {
            messageDoubleTapAction = DOUBLE_TAP_ACTION_REACTION;
        }
        if (preferences.contains("glassMode")) {
            glassMode = preferences.getInt("glassMode", GLASS_MODE_LIQUID);
            pendingGlassModeMigrationFromLiteMode = false;
        } else {
            glassMode = GLASS_MODE_LIQUID;
            pendingGlassModeMigrationFromLiteMode = true;
        }
        if (glassMode < GLASS_MODE_LIQUID || glassMode > GLASS_MODE_OFF) {
            glassMode = GLASS_MODE_LIQUID;
        }
        glassOnSettingsBar = preferences.getBoolean("glassOnSettingsBar", true);
        glassOnSearchBars = preferences.getBoolean("glassOnSearchBars", true);
        glassOnBottomBar = preferences.getBoolean("glassOnBottomBar", true);
        glassOnChatBars = preferences.getBoolean("glassOnChatBars", true);
        freeVoiceTranscription = preferences.getBoolean("freeVoiceTranscription", true);
        freeChatTranslation = preferences.getBoolean("freeChatTranslation", true);
        voiceTranscriptionMode = preferences.getInt("voiceTranscriptionMode", VOICE_TRANSCRIBE_MODE_AUTO);
        if (voiceTranscriptionMode != VOICE_TRANSCRIBE_MODE_AUTO && voiceTranscriptionMode != VOICE_TRANSCRIBE_MODE_LOCAL_ONLY) {
            voiceTranscriptionMode = VOICE_TRANSCRIBE_MODE_AUTO;
        }
        voiceTranscriptionLanguage = preferences.getString("voiceTranscriptionLanguage", "auto");
        if (TextUtils.isEmpty(voiceTranscriptionLanguage)) {
            voiceTranscriptionLanguage = "auto";
        }
        translationProvider = preferences.getInt("translationProvider", TRANSLATE_PROVIDER_GOOGLE);
        if (translationProvider == 2 || (translationProvider != TRANSLATE_PROVIDER_TELEGRAM
                && translationProvider != TRANSLATE_PROVIDER_GOOGLE
                && translationProvider != TRANSLATE_PROVIDER_YANDEX
                && translationProvider != TRANSLATE_PROVIDER_LINGVA)) {
            translationProvider = TRANSLATE_PROVIDER_GOOGLE;
            preferences.edit().putInt("translationProvider", translationProvider).apply();
        }
        translationDualMode = preferences.getBoolean("translationDualMode", false);
        translationGlossaryTerms = preferences.getString("translationGlossaryTerms", "");
        outgoingTranslateLang = preferences.getString("outgoingTranslateLang", "en");
        if (TextUtils.isEmpty(outgoingTranslateLang)) {
            outgoingTranslateLang = "en";
        }
        autoTranscribeShortVoice = preferences.getBoolean("autoTranscribeShortVoice", false);
        aiAssistantEnabled = preferences.getBoolean("aiAssistantEnabled", false);
        aiProviderPreset = preferences.getInt("aiProviderPreset", AI_PROVIDER_GROQ);
        if (aiProviderPreset < AI_PROVIDER_GROQ || aiProviderPreset > AI_PROVIDER_ON_DEVICE) {
            aiProviderPreset = AI_PROVIDER_GROQ;
        }
        aiBaseUrl = preferences.getString("aiBaseUrl", getDefaultAiBaseUrl(aiProviderPreset));
        if (TextUtils.isEmpty(aiBaseUrl) && aiProviderPreset != AI_PROVIDER_ON_DEVICE) {
            aiBaseUrl = getDefaultAiBaseUrl(aiProviderPreset);
        }
        aiModel = normalizeAiModelId(aiProviderPreset, preferences.getString("aiModel", getDefaultAiModel(aiProviderPreset)));
        if (TextUtils.isEmpty(aiModel)) {
            aiModel = getDefaultAiModel(aiProviderPreset);
        }
        aiResponseLanguage = preferences.getString("aiResponseLanguage", "auto");
        if (TextUtils.isEmpty(aiResponseLanguage)) {
            aiResponseLanguage = "auto";
        }
        aiSummaryMaxMessages = preferences.getInt("aiSummaryMaxMessages", 50);
        if (aiSummaryMaxMessages != AI_SUMMARY_ALL_UNREAD && aiSummaryMaxMessages != 20 && aiSummaryMaxMessages != 50 && aiSummaryMaxMessages != 100) {
            aiSummaryMaxMessages = 50;
        }
        aiTemperatureMode = preferences.getInt("aiTemperatureMode", AI_TEMP_BALANCED);
        if (aiTemperatureMode < AI_TEMP_PRECISE || aiTemperatureMode > AI_TEMP_CREATIVE) {
            aiTemperatureMode = AI_TEMP_BALANCED;
        }
        aiBlockInPrivateChats = preferences.getBoolean("aiBlockInPrivateChats", true);
        aiAnonymizeSenders = preferences.getBoolean("aiAnonymizeSenders", true);
        aiCustomPromptsJson = preferences.getString("aiCustomPromptsJson", "");
        messageSwipeAction = preferences.getInt("messageSwipeAction", SWIPE_ACTION_REPLY);
        if (messageSwipeAction < SWIPE_ACTION_REPLY || messageSwipeAction > SWIPE_ACTION_DISABLED) {
            messageSwipeAction = SWIPE_ACTION_REPLY;
        }
        swipeToEditOwnMessage = (messageSwipeAction == SWIPE_ACTION_EDIT_OR_REPLY);

        hiddenLockType = preferences.getInt("hiddenLockType", HIDDEN_LOCK_NONE);
        hiddenLockHash = preferences.getString("hiddenLockHash", "");
        hiddenDecoyLockHash = preferences.getString("hiddenDecoyLockHash", "");
        hiddenPanicLockHash = preferences.getString("hiddenPanicLockHash", "");
        hiddenPanicAction = preferences.getInt("hiddenPanicAction", PANIC_ACTION_WIPE_VAULT);
        if (hiddenPanicAction < PANIC_ACTION_WIPE_VAULT || hiddenPanicAction > PANIC_ACTION_LOGOUT) {
            hiddenPanicAction = PANIC_ACTION_WIPE_VAULT;
        }
        lockPrivacySettings = preferences.getBoolean("lockPrivacySettings", false);
        hiddenUseBiometric = preferences.getBoolean("hiddenUseBiometric", true);
        hiddenBiometricConfirmed = preferences.getBoolean("hiddenBiometricConfirmed", false);
        hiddenMuteNotifications = preferences.getBoolean("hiddenMuteNotifications", true);
        hiddenHideFolderChatsEverywhere = preferences.getBoolean("hiddenHideFolderChatsEverywhere", true);
        hiddenAutoLockOnBackground = preferences.getBoolean("hiddenAutoLockOnBackground", true);
        synchronized (DIALOG_SETS_LOCK) {
            hiddenDialogsByAccount.clear();
            hiddenFiltersByAccount.clear();
            lockedDialogsByAccount.clear();
            ghostExceptionDialogsByAccount.clear();
            favoriteDialogsByAccount.clear();
            localPinnedDialogsByAccount.clear();
        }
        customFilterOrderByAccount.clear();
        lastRemoteFilterOrderByAccount.clear();

        cloudBackupMode = preferences.getInt("cloudBackupMode", CLOUD_BACKUP_ON_CHANGE);
        if (cloudBackupMode != CLOUD_BACKUP_MANUAL
                && cloudBackupMode != CLOUD_BACKUP_DAILY
                && cloudBackupMode != CLOUD_BACKUP_WEEKLY
                && cloudBackupMode != CLOUD_BACKUP_ON_CHANGE) {
            cloudBackupMode = CLOUD_BACKUP_ON_CHANGE;
        }
        cloudAutoIncludeTelegram = preferences.getBoolean("cloudAutoIncludeTelegram", true);
        cloudAutoIncludeTheme = preferences.getBoolean("cloudAutoIncludeTheme", true);
        cloudAutoIncludeNotifications = preferences.getBoolean("cloudAutoIncludeNotifications", true);
        cloudAutoIncludeVault = preferences.getBoolean("cloudAutoIncludeVault", false);
        KronoContentFilterManager.invalidateCache();
        loaded = true;
    }

    public static synchronized void reloadConfigFromDisk() {
        loaded = false;
        preferences = null;
        loadConfig();
        try {
            if (saveEditHistory) {
                KronoEditHistoryStore.warmCacheAsync();
            }
            if (postInitCompleted) {
                syncInitialGlassModeIfNeeded();
            }
            if (preferences != null && preferences.contains("glassMode")) {
                LiteMode.setGlassFlagsFromKrono(glassMode != GLASS_MODE_OFF, glassMode == GLASS_MODE_LIQUID);
            }
            if (SharedConfig.getOverrideDevicePerformanceClass() != devicePerformanceClassOverride) {
                SharedConfig.overrideDevicePerformanceClass(devicePerformanceClassOverride);
            }
            LiteMode.onSmartBatterySettingChanged();
            org.telegram.utils.glass.GlassEngine.refreshFromSettings();
        } catch (Throwable ignore) {
        }
    }

    public static synchronized void resetKronoDefaults(boolean preserveVault) {
        loadConfig();
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return;
        }
        KronoBackupManager.setSuppressObserver(true);
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int savedLockType = hiddenLockType;
            String savedLockHash = hiddenLockHash;
            String savedDecoyHash = hiddenDecoyLockHash;
            String savedPanicHash = hiddenPanicLockHash;
            int savedPanicAction = hiddenPanicAction;
            boolean savedLockPrivacySettings = lockPrivacySettings;
            boolean savedUseBio = hiddenUseBiometric;
            boolean savedBioConfirmed = hiddenBiometricConfirmed;
            boolean savedMuteNotif = hiddenMuteNotifications;
            boolean savedHideFolderChats = hiddenHideFolderChatsEverywhere;
            boolean savedAutoLock = hiddenAutoLockOnBackground;
            int savedFailCount = prefs.getInt("hiddenLockFailCount", 0);
            long savedLockUntilMs = prefs.getLong("hiddenLockUntilMs", 0L);
            long savedLockUntilElapsedMs = prefs.getLong(PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS, 0L);
            final boolean hadMonetCustomAccent = monetCustomThemesAccent;
            final boolean hadCustomEmojiPack = emojiPackStyle != KronoEmojiManager.PACK_DEFAULT;
            java.util.Map<String, ?> all = prefs.getAll();
            SharedPreferences.Editor editor = prefs.edit();
            editor.clear();
            editor.putInt("glassMode", GLASS_MODE_LIQUID);
            editor.putInt("devicePerformanceClassOverride", PERF_CLASS_AUTO);
            if (preserveVault) {
                editor.putInt("hiddenLockType", savedLockType);
                editor.putString("hiddenLockHash", savedLockHash != null ? savedLockHash : "");
                editor.putString("hiddenDecoyLockHash", savedDecoyHash != null ? savedDecoyHash : "");
                editor.putString("hiddenPanicLockHash", savedPanicHash != null ? savedPanicHash : "");
                editor.putInt("hiddenPanicAction", savedPanicAction);
                editor.putBoolean("lockPrivacySettings", savedLockPrivacySettings);
                editor.putBoolean("hiddenUseBiometric", savedUseBio);
                editor.putBoolean("hiddenBiometricConfirmed", savedBioConfirmed);
                editor.putBoolean("hiddenMuteNotifications", savedMuteNotif);
                editor.putBoolean("hiddenHideFolderChatsEverywhere", savedHideFolderChats);
                editor.putBoolean("hiddenAutoLockOnBackground", savedAutoLock);
                if (savedFailCount > 0) {
                    editor.putInt("hiddenLockFailCount", savedFailCount);
                }
                if (savedLockUntilMs > 0L) {
                    editor.putLong("hiddenLockUntilMs", savedLockUntilMs);
                }
                if (savedLockUntilElapsedMs > 0L) {
                    editor.putLong(PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS, savedLockUntilElapsedMs);
                }
                if (all != null) {
                    for (java.util.Map.Entry<String, ?> entry : all.entrySet()) {
                        String k = entry.getKey();
                        if (k != null && (k.startsWith("hiddenDialogs_") || k.startsWith("hiddenFilters_") || k.startsWith("lockedDialogs_")) && entry.getValue() instanceof String) {
                            editor.putString(k, (String) entry.getValue());
                        }
                    }
                }
            }
            editor.apply();
            try {
                context.getSharedPreferences("krono_theme_editor", Context.MODE_PRIVATE).edit().clear().apply();
            } catch (Throwable ignore) {
            }
            try {
                SharedConfig.overrideDevicePerformanceClass(PERF_CLASS_AUTO);
            } catch (Throwable ignore) {
            }
            KronoEmojiManager.clearTypefaceCache();
            KronoContentFilterManager.clearRevealedMessages();
            setHiddenVaultDecoyActive(false);
            setHiddenVaultUnlocked(false);
            clearAllUnlockedLockedDialogs();
            reloadConfigFromDisk();
            applyFirebaseAnalyticsPreference(context);
            applyFirebasePushPreference();
            try {
                ApplicationLoader.reinitPushServices();
            } catch (Throwable ignore) {
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (hadMonetCustomAccent) {
                    try {
                        org.telegram.ui.ActionBar.Theme.refreshMonetThemeIfChanged(org.telegram.ui.LaunchActivity.instance, true);
                    } catch (Throwable ignore) {
                    }
                }
                if (hadCustomEmojiPack) {
                    KronoEmojiManager.notifyEmojiStyleChanged();
                }
                for (int acc = 0; acc < UserConfig.MAX_ACCOUNT_COUNT; acc++) {
                    if (UserConfig.getInstance(acc).isClientActivated()) {
                        MessagesController.getInstance(acc).sortDialogs(null);
                        NotificationCenter.getInstance(acc).postNotificationName(NotificationCenter.dialogsNeedReload, true);
                    }
                }
            });
        } finally {
            KronoBackupManager.releaseSuppressObserverAfterMainDrain();
        }
    }

    public static synchronized void setCloudBackupMode(int mode) {
        loadConfig();
        if (mode != CLOUD_BACKUP_MANUAL
                && mode != CLOUD_BACKUP_DAILY
                && mode != CLOUD_BACKUP_WEEKLY
                && mode != CLOUD_BACKUP_ON_CHANGE) {
            mode = CLOUD_BACKUP_ON_CHANGE;
        }
        cloudBackupMode = mode;
        saveConfig();
    }

    public static String getCloudBackupModeName() {
        loadConfig();
        switch (cloudBackupMode) {
            case CLOUD_BACKUP_ON_CHANGE:
                return LocaleController.getString(R.string.KronoBackupModeAuto);
            case CLOUD_BACKUP_DAILY:
                return LocaleController.getString(R.string.KronoBackupModeDaily);
            case CLOUD_BACKUP_WEEKLY:
                return LocaleController.getString(R.string.KronoBackupModeWeekly);
            case CLOUD_BACKUP_MANUAL:
            default:
                return LocaleController.getString(R.string.KronoBackupModeManual);
        }
    }

    public static synchronized void setCloudAutoBackupScope(boolean includeTelegram, boolean includeTheme, boolean includeNotifications, boolean includeVault) {
        loadConfig();
        cloudAutoIncludeTelegram = includeTelegram;
        cloudAutoIncludeTheme = includeTheme;
        cloudAutoIncludeNotifications = includeNotifications;
        // Option A: Auto-backups are unencrypted, so Hidden Vault metadata is never included automatically.
        cloudAutoIncludeVault = false;
        saveConfig();
    }

    public static synchronized long getCloudLastBackupTime(int account) {
        loadConfig();
        if (preferences == null) {
            return 0L;
        }
        String key = "cloudLastBackupTime_" + account;
        if (preferences.contains(key)) {
            return preferences.getLong(key, 0L);
        }
        return account == 0 ? preferences.getLong("cloudLastBackupTime", 0L) : 0L;
    }

    public static synchronized String getCloudLastBackupHash(int account) {
        loadConfig();
        if (preferences == null) {
            return "";
        }
        String key = "cloudLastBackupHash_" + account;
        if (preferences.contains(key)) {
            return preferences.getString(key, "");
        }
        return account == 0 ? preferences.getString("cloudLastBackupHash", "") : "";
    }

    public static synchronized boolean isCloudBackupPending(int account) {
        loadConfig();
        if (preferences == null) {
            return false;
        }
        String key = "cloudBackupPending_" + account;
        if (preferences.contains(key)) {
            return preferences.getBoolean(key, false);
        }
        return account == 0 && preferences.getBoolean("cloudBackupPending", false);
    }

    public static synchronized void setCloudBackupPending(int account, boolean pending) {
        loadConfig();
        if (preferences == null) {
            return;
        }
        String key = "cloudBackupPending_" + account;
        if (preferences.contains(key) && preferences.getBoolean(key, false) == pending) {
            return;
        }
        preferences.edit().putBoolean(key, pending).apply();
    }

    public static synchronized void recordCloudBackupCompleted(int account, long timestampMs, String sha256) {
        loadConfig();
        String safeHash = sha256 != null ? sha256 : "";
        if (preferences != null) {
            preferences.edit()
                    .putLong("cloudLastBackupTime_" + account, timestampMs)
                    .putString("cloudLastBackupHash_" + account, safeHash)
                    .putBoolean("cloudBackupPending_" + account, false)
                    .apply();
        }
    }

    private static boolean putBoolIfChanged(SharedPreferences prefs, SharedPreferences.Editor editor, String key, boolean value) {
        try {
            if (prefs.contains(key) && prefs.getBoolean(key, !value) == value) {
                return false;
            }
        } catch (ClassCastException ignore) {
        }
        editor.putBoolean(key, value);
        return true;
    }

    private static boolean putIntIfChanged(SharedPreferences prefs, SharedPreferences.Editor editor, String key, int value) {
        try {
            if (prefs.contains(key) && prefs.getInt(key, value ^ 1) == value) {
                return false;
            }
        } catch (ClassCastException ignore) {
        }
        editor.putInt(key, value);
        return true;
    }

    private static boolean putStringIfChanged(SharedPreferences prefs, SharedPreferences.Editor editor, String key, String value) {
        String safe = value != null ? value : "";
        try {
            if (prefs.contains(key) && safe.equals(prefs.getString(key, null))) {
                return false;
            }
        } catch (ClassCastException ignore) {
        }
        editor.putString(key, safe);
        return true;
    }

    public static synchronized void saveConfig() {
        if (!loaded) {
            loadConfig();
            if (!loaded) {
                return;
            }
        }
        SharedPreferences prefs = preferences;
        if (prefs == null && ApplicationLoader.applicationContext != null) {
            prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            preferences = prefs;
        }
        if (prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        boolean changed = false;
        changed |= putBoolIfChanged(prefs, editor, "ghostMode", ghostMode);
        changed |= putBoolIfChanged(prefs, editor, "dontReadMessages", dontReadMessages);
        changed |= putBoolIfChanged(prefs, editor, "dontReadStories", dontReadStories);
        changed |= putBoolIfChanged(prefs, editor, "dontSendTyping", dontSendTyping);
        changed |= putBoolIfChanged(prefs, editor, "dontSendOnline", dontSendOnline);
        changed |= putIntIfChanged(prefs, editor, "ghostExceptionsMode", ghostExceptionsMode);
        changed |= putBoolIfChanged(prefs, editor, "ghostReadOnReply", ghostReadOnReply);
        changed |= putBoolIfChanged(prefs, editor, "ghostForceOfflineAfterSend", ghostForceOfflineAfterSend);
        changed |= putBoolIfChanged(prefs, editor, "ghostBlockReadMediaContents", ghostBlockReadMediaContents);
        changed |= putBoolIfChanged(prefs, editor, "publicPrivacyMode", publicPrivacyMode);
        changed |= putBoolIfChanged(prefs, editor, "hidePhoneNumber", hidePhoneNumber);
        changed |= putBoolIfChanged(prefs, editor, "hideChatListNamesAvatars", hideChatListNamesAvatars);
        changed |= putBoolIfChanged(prefs, editor, "blockSecretChats", blockSecretChats);
        changed |= putBoolIfChanged(prefs, editor, "antiDeleteMessages", antiDeleteMessages);
        changed |= putBoolIfChanged(prefs, editor, "antiDeleteExcludeChannels", antiDeleteExcludeChannels);
        changed |= putIntIfChanged(prefs, editor, "antiDeleteMediaPrefetchMode", antiDeleteMediaPrefetchMode);
        changed |= putIntIfChanged(prefs, editor, "antiDeleteMediaPrefetchChats", antiDeleteMediaPrefetchChats);
        changed |= putIntIfChanged(prefs, editor, "antiDeleteMediaPrefetchTypes", antiDeleteMediaPrefetchTypes);
        changed |= putIntIfChanged(prefs, editor, "antiDeleteMediaMaxSizeMb", antiDeleteMediaMaxSizeMb);
        changed |= putBoolIfChanged(prefs, editor, "antiDeleteMediaUnlimitedOnWifi", antiDeleteMediaUnlimitedOnWifi);
        changed |= putIntIfChanged(prefs, editor, "antiDeleteAutoCleanPeriod", antiDeleteAutoCleanPeriod);
        changed |= putIntIfChanged(prefs, editor, "antiDeleteAutoCleanScope", antiDeleteAutoCleanScope);
        changed |= putBoolIfChanged(prefs, editor, "saveEditHistory", saveEditHistory);
        changed |= putBoolIfChanged(prefs, editor, "unlimitedViewOnce", unlimitedViewOnce);
        changed |= putBoolIfChanged(prefs, editor, "viewOnceAllowSaveAndScreenshots", viewOnceAllowSaveAndScreenshots);
        changed |= putBoolIfChanged(prefs, editor, "allowRestrictedContentBypass", allowRestrictedContentBypass);
        changed |= putBoolIfChanged(prefs, editor, "zeroTelemetry", zeroTelemetry);
        changed |= putBoolIfChanged(prefs, editor, "blockTelegramTelemetry", blockTelegramTelemetry);
        changed |= putBoolIfChanged(prefs, editor, "disableFirebaseAnalytics", disableFirebaseAnalytics);
        changed |= putBoolIfChanged(prefs, editor, "blockSponsoredMessages", blockSponsoredMessages);
        changed |= putBoolIfChanged(prefs, editor, "stripUrlTrackers", stripUrlTrackers);
        changed |= putBoolIfChanged(prefs, editor, "disableFirebasePush", disableFirebasePush);
        changed |= putBoolIfChanged(prefs, editor, "persistentForegroundService", persistentForegroundService);
        changed |= putBoolIfChanged(prefs, editor, "smartBatteryOptimization", smartBatteryOptimization);
        changed |= putBoolIfChanged(prefs, editor, "performanceAdvisorAlerts", performanceAdvisorAlerts);
        changed |= putBoolIfChanged(prefs, editor, "confirmBeforeCall", confirmBeforeCall);
        changed |= putBoolIfChanged(prefs, editor, "confirmSendStickersGifs", confirmSendStickersGifs);
        changed |= putBoolIfChanged(prefs, editor, "confirmSendVoice", confirmSendVoice);
        changed |= putBoolIfChanged(prefs, editor, "confirmMarkFolderRead", confirmMarkFolderRead);
        changed |= putBoolIfChanged(prefs, editor, "autoCheckUpdates", autoCheckUpdates);
        changed |= putIntIfChanged(prefs, editor, "autoCheckUpdateIntervalHours", autoCheckUpdateIntervalHours);
        changed |= putBoolIfChanged(prefs, editor, "keepOriginalFilename", keepOriginalFilename);
        changed |= putBoolIfChanged(prefs, editor, "saveSentMediaToGallery", saveSentMediaToGallery);
        changed |= putIntIfChanged(prefs, editor, "downloadSpeedBoost", downloadSpeedBoost);
        changed |= putIntIfChanged(prefs, editor, "uploadSpeedBoost", uploadSpeedBoost);
        changed |= putIntIfChanged(prefs, editor, "devicePerformanceClassOverride", devicePerformanceClassOverride);
        changed |= putBoolIfChanged(prefs, editor, "deleteForAllByDefault", deleteForAllByDefault);
        changed |= putBoolIfChanged(prefs, editor, "showTimeWithSeconds", showTimeWithSeconds);
        changed |= putBoolIfChanged(prefs, editor, "spoilerWordsEnabled", spoilerWordsEnabled);
        changed |= putStringIfChanged(prefs, editor, "spoilerWordsRaw", spoilerWordsRaw);
        changed |= putIntIfChanged(prefs, editor, "contentFilterMode", contentFilterMode);
        changed |= putIntIfChanged(prefs, editor, "contentFilterScope", contentFilterScope);
        changed |= putBoolIfChanged(prefs, editor, "forwardNoAuthorByDefault", forwardNoAuthorByDefault);
        changed |= putBoolIfChanged(prefs, editor, "hideAllChatsTab", hideAllChatsTab);
        changed |= putBoolIfChanged(prefs, editor, "showFavoritesFolder", showFavoritesFolder);
        changed |= putBoolIfChanged(prefs, editor, "showUnreadFolder", showUnreadFolder);
        changed |= putBoolIfChanged(prefs, editor, "unlimitedPinnedChats", unlimitedPinnedChats);
        changed |= putBoolIfChanged(prefs, editor, "unlockMoreAccounts", unlockMoreAccounts);
        changed |= putBoolIfChanged(prefs, editor, "quickGoToMessageInSearch", quickGoToMessageInSearch);
        changed |= putBoolIfChanged(prefs, editor, "longClickMediaShowsMenu", longClickMediaShowsMenu);
        changed |= putBoolIfChanged(prefs, editor, "disablePullToNextChannel", disablePullToNextChannel);
        changed |= putBoolIfChanged(prefs, editor, "disableNextVoiceAutoplay", disableNextVoiceAutoplay);
        changed |= putBoolIfChanged(prefs, editor, "disableProximitySensor", disableProximitySensor);
        changed |= putBoolIfChanged(prefs, editor, "pauseVideoOnBackground", pauseVideoOnBackground);
        changed |= putIntIfChanged(prefs, editor, "tabMode", tabMode);
        changed |= putIntIfChanged(prefs, editor, "tabStyle", tabStyle);
        changed |= putBoolIfChanged(prefs, editor, "tabStyleStroke", tabStyleStroke);
        changed |= putBoolIfChanged(prefs, editor, "hideTabsCounters", hideTabsCounters);
        changed |= putBoolIfChanged(prefs, editor, "folderNameInHeader", folderNameInHeader);
        changed |= putBoolIfChanged(prefs, editor, "disableTabsSwipe", disableTabsSwipe);
        changed |= putBoolIfChanged(prefs, editor, "infiniteFolderScroll", infiniteFolderScroll);
        changed |= putBoolIfChanged(prefs, editor, "autoSendFolderSyncLogs", autoSendFolderSyncLogs);
        changed |= putIntIfChanged(prefs, editor, "sortUnreadFirstMode", sortUnreadFirstMode);
        changed |= putIntIfChanged(prefs, editor, "sortUnreadFirstScope", sortUnreadFirstScope);
        changed |= putIntIfChanged(prefs, editor, "uiStyle", uiStyle);
        changed |= putBoolIfChanged(prefs, editor, "disableTitleMarquee", disableTitleMarquee);
        changed |= putBoolIfChanged(prefs, editor, "smoothSplashAnimation", smoothSplashAnimation);
        changed |= putBoolIfChanged(prefs, editor, "hideContactsTab", hideContactsTab);
        changed |= putBoolIfChanged(prefs, editor, "hideNewsTab", hideNewsTab);
        changed |= putBoolIfChanged(prefs, editor, "hideStories", hideStories);
        changed |= putBoolIfChanged(prefs, editor, "hideStoriesFab", hideStoriesFab);
        changed |= putBoolIfChanged(prefs, editor, "hideComposeFab", hideComposeFab);
        changed |= putBoolIfChanged(prefs, editor, "hideEmojiStatuses", hideEmojiStatuses);
        changed |= putBoolIfChanged(prefs, editor, "showIdAndDc", showIdAndDc);
        changed |= putBoolIfChanged(prefs, editor, "monetCustomThemesAccent", monetCustomThemesAccent);
        changed |= putBoolIfChanged(prefs, editor, "quickShortcutGhost", quickShortcutGhost);
        changed |= putBoolIfChanged(prefs, editor, "quickShortcutVault", quickShortcutVault);
        changed |= putBoolIfChanged(prefs, editor, "quickShortcutDownloads", quickShortcutDownloads);
        changed |= putBoolIfChanged(prefs, editor, "quickShortcutProxy", quickShortcutProxy);
        changed |= putBoolIfChanged(prefs, editor, "quickShortcutSettings", quickShortcutSettings);
        changed |= putBoolIfChanged(prefs, editor, "hideChatGiftButton", hideChatGiftButton);
        changed |= putBoolIfChanged(prefs, editor, "hideChatBotButton", hideChatBotButton);
        changed |= putBoolIfChanged(prefs, editor, "hideChatEmojiButton", hideChatEmojiButton);
        changed |= putBoolIfChanged(prefs, editor, "hideChatAttachButton", hideChatAttachButton);
        changed |= putBoolIfChanged(prefs, editor, "hideChatVoiceVideoButton", hideChatVoiceVideoButton);
        changed |= putIntIfChanged(prefs, editor, "chatTypingActionButtonMode", chatTypingActionButtonMode);
        changed |= putIntIfChanged(prefs, editor, "emojiPackStyle", emojiPackStyle);
        changed |= putIntIfChanged(prefs, editor, "stickerSizeScale", stickerSizeScale);
        changed |= putIntIfChanged(prefs, editor, "roundVideoDefaultCamera", roundVideoDefaultCamera);
        changed |= putBoolIfChanged(prefs, editor, "roundVideoLastFront", roundVideoLastFront);
        changed |= putBoolIfChanged(prefs, editor, "cameraPreferWideAngle", cameraPreferWideAngle);
        changed |= putBoolIfChanged(prefs, editor, "cameraVideoStabilization", cameraVideoStabilization);
        changed |= putIntIfChanged(prefs, editor, "roundVideoFrontFlashMode", roundVideoFrontFlashMode);
        changed |= putIntIfChanged(prefs, editor, "roundVideoFrontFlashIntensity", roundVideoFrontFlashIntensity);
        changed |= putStringIfChanged(prefs, editor, "kronoRulesJson", kronoRulesJson != null ? kronoRulesJson : "");
        changed |= putStringIfChanged(prefs, editor, "kronoRulesMatchLogJson", kronoRulesMatchLogJson != null ? kronoRulesMatchLogJson : "");
        changed |= putStringIfChanged(prefs, editor, "kronoRulesMatchCountsJson", kronoRulesMatchCountsJson != null ? kronoRulesMatchCountsJson : "");
        changed |= putIntIfChanged(prefs, editor, "photoCompressionPreset", photoCompressionPreset);
        changed |= putIntIfChanged(prefs, editor, "glassMode", glassMode);
        changed |= putBoolIfChanged(prefs, editor, "glassOnSettingsBar", glassOnSettingsBar);
        changed |= putBoolIfChanged(prefs, editor, "glassOnSearchBars", glassOnSearchBars);
        changed |= putBoolIfChanged(prefs, editor, "glassOnBottomBar", glassOnBottomBar);
        changed |= putBoolIfChanged(prefs, editor, "glassOnChatBars", glassOnChatBars);
        changed |= putBoolIfChanged(prefs, editor, "freeVoiceTranscription", freeVoiceTranscription);
        changed |= putBoolIfChanged(prefs, editor, "freeChatTranslation", freeChatTranslation);
        changed |= putIntIfChanged(prefs, editor, "voiceTranscriptionMode", voiceTranscriptionMode);
        changed |= putStringIfChanged(prefs, editor, "voiceTranscriptionLanguage", voiceTranscriptionLanguage);
        changed |= putIntIfChanged(prefs, editor, "translationProvider", translationProvider);
        changed |= putBoolIfChanged(prefs, editor, "translationDualMode", translationDualMode);
        changed |= putStringIfChanged(prefs, editor, "translationGlossaryTerms", translationGlossaryTerms != null ? translationGlossaryTerms : "");
        changed |= putStringIfChanged(prefs, editor, "outgoingTranslateLang", !TextUtils.isEmpty(outgoingTranslateLang) ? outgoingTranslateLang : "en");
        changed |= putBoolIfChanged(prefs, editor, "autoTranscribeShortVoice", autoTranscribeShortVoice);
        changed |= putBoolIfChanged(prefs, editor, "aiAssistantEnabled", aiAssistantEnabled);
        changed |= putIntIfChanged(prefs, editor, "aiProviderPreset", aiProviderPreset);
        changed |= putStringIfChanged(prefs, editor, "aiBaseUrl", aiBaseUrl);
        changed |= putStringIfChanged(prefs, editor, "aiModel", aiModel);
        changed |= putStringIfChanged(prefs, editor, "aiResponseLanguage", !TextUtils.isEmpty(aiResponseLanguage) ? aiResponseLanguage : "auto");
        changed |= putIntIfChanged(prefs, editor, "aiSummaryMaxMessages", aiSummaryMaxMessages);
        changed |= putIntIfChanged(prefs, editor, "aiTemperatureMode", aiTemperatureMode);
        changed |= putBoolIfChanged(prefs, editor, "aiBlockInPrivateChats", aiBlockInPrivateChats);
        changed |= putBoolIfChanged(prefs, editor, "aiAnonymizeSenders", aiAnonymizeSenders);
        changed |= putStringIfChanged(prefs, editor, "aiCustomPromptsJson", aiCustomPromptsJson);
        changed |= putIntIfChanged(prefs, editor, "messageSwipeAction", messageSwipeAction);
        changed |= putIntIfChanged(prefs, editor, "messageDoubleTapAction", messageDoubleTapAction);
        changed |= putIntIfChanged(prefs, editor, "hiddenLockType", hiddenLockType);
        changed |= putStringIfChanged(prefs, editor, "hiddenLockHash", hiddenLockHash);
        changed |= putStringIfChanged(prefs, editor, "hiddenDecoyLockHash", hiddenDecoyLockHash);
        changed |= putStringIfChanged(prefs, editor, "hiddenPanicLockHash", hiddenPanicLockHash);
        changed |= putIntIfChanged(prefs, editor, "hiddenPanicAction", hiddenPanicAction);
        changed |= putBoolIfChanged(prefs, editor, "lockPrivacySettings", lockPrivacySettings);
        changed |= putBoolIfChanged(prefs, editor, "hiddenUseBiometric", hiddenUseBiometric);
        changed |= putBoolIfChanged(prefs, editor, "hiddenBiometricConfirmed", hiddenBiometricConfirmed);
        changed |= putBoolIfChanged(prefs, editor, "hiddenMuteNotifications", hiddenMuteNotifications);
        changed |= putBoolIfChanged(prefs, editor, "hiddenHideFolderChatsEverywhere", hiddenHideFolderChatsEverywhere);
        changed |= putBoolIfChanged(prefs, editor, "hiddenAutoLockOnBackground", hiddenAutoLockOnBackground);
        changed |= putIntIfChanged(prefs, editor, "cloudBackupMode", cloudBackupMode);
        changed |= putBoolIfChanged(prefs, editor, "cloudAutoIncludeTelegram", cloudAutoIncludeTelegram);
        changed |= putBoolIfChanged(prefs, editor, "cloudAutoIncludeTheme", cloudAutoIncludeTheme);
        changed |= putBoolIfChanged(prefs, editor, "cloudAutoIncludeNotifications", cloudAutoIncludeNotifications);
        changed |= putBoolIfChanged(prefs, editor, "cloudAutoIncludeVault", cloudAutoIncludeVault);
        if (changed) {
            editor.apply();
        }
    }

    /**
     * Returns a complete snapshot of every non-vault KronoGram setting currently in memory
     * so backups always contain 100% of settings even if some keys still hold defaults and
     * have never been explicitly written to kronoconfig.xml yet.
     */
    public static synchronized java.util.Map<String, Object> exportAllSettingsSnapshot() {
        loadConfig();
        java.util.LinkedHashMap<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("ghostMode", ghostMode);
        map.put("dontReadMessages", dontReadMessages);
        map.put("dontReadStories", dontReadStories);
        map.put("dontSendTyping", dontSendTyping);
        map.put("dontSendOnline", dontSendOnline);
        map.put("ghostExceptionsMode", ghostExceptionsMode);
        map.put("ghostReadOnReply", ghostReadOnReply);
        map.put("ghostForceOfflineAfterSend", ghostForceOfflineAfterSend);
        map.put("ghostBlockReadMediaContents", ghostBlockReadMediaContents);
        map.put("publicPrivacyMode", publicPrivacyMode);
        map.put("hidePhoneNumber", hidePhoneNumber);
        map.put("hideChatListNamesAvatars", hideChatListNamesAvatars);
        map.put("blockSecretChats", blockSecretChats);
        map.put("antiDeleteMessages", antiDeleteMessages);
        map.put("antiDeleteExcludeChannels", antiDeleteExcludeChannels);
        map.put("antiDeleteMediaPrefetchMode", antiDeleteMediaPrefetchMode);
        map.put("antiDeleteMediaPrefetchChats", antiDeleteMediaPrefetchChats);
        map.put("antiDeleteMediaPrefetchTypes", antiDeleteMediaPrefetchTypes);
        map.put("antiDeleteMediaMaxSizeMb", antiDeleteMediaMaxSizeMb);
        map.put("antiDeleteMediaUnlimitedOnWifi", antiDeleteMediaUnlimitedOnWifi);
        map.put("antiDeleteAutoCleanPeriod", antiDeleteAutoCleanPeriod);
        map.put("antiDeleteAutoCleanScope", antiDeleteAutoCleanScope);
        map.put("saveEditHistory", saveEditHistory);
        map.put("unlimitedViewOnce", unlimitedViewOnce);
        map.put("viewOnceAllowSaveAndScreenshots", viewOnceAllowSaveAndScreenshots);
        map.put("allowRestrictedContentBypass", allowRestrictedContentBypass);
        map.put("zeroTelemetry", zeroTelemetry);
        map.put("blockTelegramTelemetry", blockTelegramTelemetry);
        map.put("disableFirebaseAnalytics", disableFirebaseAnalytics);
        map.put("blockSponsoredMessages", blockSponsoredMessages);
        map.put("stripUrlTrackers", stripUrlTrackers);
        map.put("disableFirebasePush", disableFirebasePush);
        map.put("persistentForegroundService", persistentForegroundService);
        map.put("smartBatteryOptimization", smartBatteryOptimization);
        map.put("performanceAdvisorAlerts", performanceAdvisorAlerts);
        map.put("confirmBeforeCall", confirmBeforeCall);
        map.put("confirmSendStickersGifs", confirmSendStickersGifs);
        map.put("confirmSendVoice", confirmSendVoice);
        map.put("confirmMarkFolderRead", confirmMarkFolderRead);
        map.put("autoCheckUpdates", autoCheckUpdates);
        map.put("autoCheckUpdateIntervalHours", autoCheckUpdateIntervalHours);
        map.put("keepOriginalFilename", keepOriginalFilename);
        map.put("saveSentMediaToGallery", saveSentMediaToGallery);
        map.put("downloadSpeedBoost", downloadSpeedBoost);
        map.put("uploadSpeedBoost", uploadSpeedBoost);
        map.put("devicePerformanceClassOverride", devicePerformanceClassOverride);
        map.put("deleteForAllByDefault", deleteForAllByDefault);
        map.put("showTimeWithSeconds", showTimeWithSeconds);
        map.put("spoilerWordsEnabled", spoilerWordsEnabled);
        map.put("spoilerWordsRaw", spoilerWordsRaw != null ? spoilerWordsRaw : "");
        map.put("contentFilterMode", contentFilterMode);
        map.put("contentFilterScope", contentFilterScope);
        map.put("forwardNoAuthorByDefault", forwardNoAuthorByDefault);
        map.put("hideAllChatsTab", hideAllChatsTab);
        map.put("showFavoritesFolder", showFavoritesFolder);
        map.put("showUnreadFolder", showUnreadFolder);
        map.put("unlimitedPinnedChats", unlimitedPinnedChats);
        map.put("unlockMoreAccounts", unlockMoreAccounts);
        map.put("quickGoToMessageInSearch", quickGoToMessageInSearch);
        map.put("longClickMediaShowsMenu", longClickMediaShowsMenu);
        map.put("disablePullToNextChannel", disablePullToNextChannel);
        map.put("disableNextVoiceAutoplay", disableNextVoiceAutoplay);
        map.put("disableProximitySensor", disableProximitySensor);
        map.put("pauseVideoOnBackground", pauseVideoOnBackground);
        map.put("tabMode", tabMode);
        map.put("tabStyle", tabStyle);
        map.put("tabStyleStroke", tabStyleStroke);
        map.put("hideTabsCounters", hideTabsCounters);
        map.put("folderNameInHeader", folderNameInHeader);
        map.put("disableTabsSwipe", disableTabsSwipe);
        map.put("infiniteFolderScroll", infiniteFolderScroll);
        map.put("autoSendFolderSyncLogs", autoSendFolderSyncLogs);
        map.put("sortUnreadFirstMode", sortUnreadFirstMode);
        map.put("sortUnreadFirstScope", sortUnreadFirstScope);
        map.put("uiStyle", uiStyle);
        map.put("disableTitleMarquee", disableTitleMarquee);
        map.put("smoothSplashAnimation", smoothSplashAnimation);
        map.put("hideContactsTab", hideContactsTab);
        map.put("hideNewsTab", hideNewsTab);
        map.put("hideStories", hideStories);
        map.put("hideStoriesFab", hideStoriesFab);
        map.put("hideComposeFab", hideComposeFab);
        map.put("hideEmojiStatuses", hideEmojiStatuses);
        map.put("showIdAndDc", showIdAndDc);
        map.put("monetCustomThemesAccent", monetCustomThemesAccent);
        map.put("quickShortcutGhost", quickShortcutGhost);
        map.put("quickShortcutVault", quickShortcutVault);
        map.put("quickShortcutDownloads", quickShortcutDownloads);
        map.put("quickShortcutProxy", quickShortcutProxy);
        map.put("quickShortcutSettings", quickShortcutSettings);
        map.put("hideChatGiftButton", hideChatGiftButton);
        map.put("hideChatBotButton", hideChatBotButton);
        map.put("hideChatEmojiButton", hideChatEmojiButton);
        map.put("hideChatAttachButton", hideChatAttachButton);
        map.put("hideChatVoiceVideoButton", hideChatVoiceVideoButton);
        map.put("chatTypingActionButtonMode", chatTypingActionButtonMode);
        map.put("emojiPackStyle", emojiPackStyle);
        map.put("stickerSizeScale", stickerSizeScale);
        map.put("roundVideoDefaultCamera", roundVideoDefaultCamera);
        map.put("roundVideoLastFront", roundVideoLastFront);
        map.put("cameraPreferWideAngle", cameraPreferWideAngle);
        map.put("cameraVideoStabilization", cameraVideoStabilization);
        map.put("photoCompressionPreset", photoCompressionPreset);
        map.put("roundVideoFrontFlashMode", roundVideoFrontFlashMode);
        map.put("roundVideoFrontFlashIntensity", roundVideoFrontFlashIntensity);
        map.put("kronoRulesJson", kronoRulesJson != null ? kronoRulesJson : "");
        map.put("glassMode", glassMode);
        map.put("glassOnSettingsBar", glassOnSettingsBar);
        map.put("glassOnSearchBars", glassOnSearchBars);
        map.put("glassOnBottomBar", glassOnBottomBar);
        map.put("glassOnChatBars", glassOnChatBars);
        map.put("freeVoiceTranscription", freeVoiceTranscription);
        map.put("freeChatTranslation", freeChatTranslation);
        map.put("voiceTranscriptionMode", voiceTranscriptionMode);
        map.put("voiceTranscriptionLanguage", !TextUtils.isEmpty(voiceTranscriptionLanguage) ? voiceTranscriptionLanguage : "auto");
        map.put("translationProvider", translationProvider);
        map.put("translationDualMode", translationDualMode);
        map.put("translationGlossaryTerms", translationGlossaryTerms != null ? translationGlossaryTerms : "");
        map.put("outgoingTranslateLang", !TextUtils.isEmpty(outgoingTranslateLang) ? outgoingTranslateLang : "en");
        map.put("autoTranscribeShortVoice", autoTranscribeShortVoice);
        map.put("aiAssistantEnabled", aiAssistantEnabled);
        map.put("aiProviderPreset", aiProviderPreset);
        map.put("aiBaseUrl", aiBaseUrl != null ? aiBaseUrl : "");
        map.put("aiModel", aiModel != null ? aiModel : "");
        map.put("aiResponseLanguage", !TextUtils.isEmpty(aiResponseLanguage) ? aiResponseLanguage : "auto");
        map.put("aiSummaryMaxMessages", aiSummaryMaxMessages);
        map.put("aiTemperatureMode", aiTemperatureMode);
        map.put("aiBlockInPrivateChats", aiBlockInPrivateChats);
        map.put("aiAnonymizeSenders", aiAnonymizeSenders);
        map.put("aiCustomPromptsJson", aiCustomPromptsJson != null ? aiCustomPromptsJson : "");
        map.put("messageSwipeAction", messageSwipeAction);
        map.put("swipeToEditOwnMessage", swipeToEditOwnMessage);
        map.put("messageDoubleTapAction", messageDoubleTapAction);
        map.put("cloudBackupMode", cloudBackupMode);
        map.put("cloudAutoIncludeTelegram", cloudAutoIncludeTelegram);
        map.put("cloudAutoIncludeTheme", cloudAutoIncludeTheme);
        map.put("cloudAutoIncludeNotifications", cloudAutoIncludeNotifications);
        map.put("cloudAutoIncludeVault", cloudAutoIncludeVault);
        return map;
    }

    public static synchronized void setGhostMode(boolean enabled) {
        loadConfig();
        if (enabled) {
            if (!ghostMode && preferences != null) {
                preferences.edit()
                        .putBoolean("ghostPrev_hasSnapshot", true)
                        .putBoolean("ghostPrev_dontReadMessages", dontReadMessages)
                        .putBoolean("ghostPrev_dontReadStories", dontReadStories)
                        .putBoolean("ghostPrev_dontSendTyping", dontSendTyping)
                        .putBoolean("ghostPrev_dontSendOnline", dontSendOnline)
                        .apply();
            }
            ghostMode = true;
            dontReadMessages = true;
            dontReadStories = true;
            dontSendTyping = true;
            dontSendOnline = true;
        } else {
            boolean restored = false;
            if (preferences != null && preferences.getBoolean("ghostPrev_hasSnapshot", false)) {
                boolean prevMsg = preferences.getBoolean("ghostPrev_dontReadMessages", false);
                boolean prevStory = preferences.getBoolean("ghostPrev_dontReadStories", false);
                boolean prevTyping = preferences.getBoolean("ghostPrev_dontSendTyping", false);
                boolean prevOnline = preferences.getBoolean("ghostPrev_dontSendOnline", false);
                preferences.edit().remove("ghostPrev_hasSnapshot").apply();
                if (!(prevMsg && prevStory && prevTyping && prevOnline)) {
                    dontReadMessages = prevMsg;
                    dontReadStories = prevStory;
                    dontSendTyping = prevTyping;
                    dontSendOnline = prevOnline;
                    restored = true;
                }
            }
            ghostMode = false;
            if (!restored) {
                dontReadMessages = false;
                dontReadStories = false;
                dontSendTyping = false;
                dontSendOnline = false;
            }
        }
        saveConfig();
    }

    public static synchronized void toggleHideAllChatsTab() {
        loadConfig();
        hideAllChatsTab = !hideAllChatsTab;
        saveConfig();
    }

    public static synchronized void toggleShowFavoritesFolder() {
        loadConfig();
        showFavoritesFolder = !showFavoritesFolder;
        saveConfig();
    }

    public static synchronized void toggleShowUnreadFolder() {
        loadConfig();
        showUnreadFolder = !showUnreadFolder;
        saveConfig();
    }

    public static synchronized void setShowFavoritesFolder(boolean value) {
        loadConfig();
        showFavoritesFolder = value;
        saveConfig();
    }

    public static synchronized void setShowUnreadFolder(boolean value) {
        loadConfig();
        showUnreadFolder = value;
        saveConfig();
    }

    public static synchronized void setForwardNoAuthorByDefault(boolean value) {
        loadConfig();
        forwardNoAuthorByDefault = value;
        saveConfig();
    }

    public static synchronized void setContentFilterMode(int mode) {
        loadConfig();
        if (mode < KronoContentFilterManager.MODE_SPOILER || mode > KronoContentFilterManager.MODE_HIDE) {
            mode = KronoContentFilterManager.MODE_SPOILER;
        }
        contentFilterMode = mode;
        KronoContentFilterManager.clearRevealedMessages();
        saveConfig();
    }

    public static String getContentFilterModeName() {
        loadConfig();
        if (contentFilterMode == KronoContentFilterManager.MODE_COLLAPSE) {
            return LocaleController.getString(R.string.KronoFilterModeCollapse);
        } else if (contentFilterMode == KronoContentFilterManager.MODE_HIDE) {
            return LocaleController.getString(R.string.KronoFilterModeHide);
        }
        return LocaleController.getString(R.string.KronoFilterModeSpoiler);
    }

    public static synchronized void setContentFilterScope(int scope) {
        loadConfig();
        if (scope < KronoContentFilterManager.SCOPE_ALL || scope > KronoContentFilterManager.SCOPE_CHANNELS) {
            scope = KronoContentFilterManager.SCOPE_ALL;
        }
        contentFilterScope = scope;
        saveConfig();
    }

    public static String getContentFilterScopeName() {
        loadConfig();
        if (contentFilterScope == KronoContentFilterManager.SCOPE_CHANNELS) {
            return LocaleController.getString(R.string.KronoFilterScopeChannels);
        }
        return LocaleController.getString(R.string.KronoFilterScopeAll);
    }

    public static synchronized void setAutoSendFolderSyncLogs(boolean value) {
        loadConfig();
        autoSendFolderSyncLogs = value;
        saveConfig();
    }

    public static synchronized void setDontReadMessages(boolean value) {
        loadConfig();
        dontReadMessages = value;
        syncGhostMasterState();
    }

    public static synchronized void setDontReadStories(boolean value) {
        loadConfig();
        dontReadStories = value;
        syncGhostMasterState();
    }

    public static synchronized void setDontSendTyping(boolean value) {
        loadConfig();
        dontSendTyping = value;
        syncGhostMasterState();
    }

    public static synchronized void setDontSendOnline(boolean value) {
        loadConfig();
        dontSendOnline = value;
        syncGhostMasterState();
    }

    public static synchronized void setHiddenUseBiometric(boolean value) {
        loadConfig();
        hiddenUseBiometric = value;
        if (!value) {
            hiddenBiometricConfirmed = false;
        }
        saveConfig();
    }

    public static synchronized void markHiddenBiometricConfirmed() {
        loadConfig();
        if (!hiddenBiometricConfirmed) {
            hiddenBiometricConfirmed = true;
            saveConfig();
        }
    }

    public static boolean hasAnyHiddenContent() {
        if (!loaded) {
            loadConfig();
        }
        for (int acc = 0; acc < UserConfig.MAX_ACCOUNT_COUNT; acc++) {
            if (!getOrLoadHiddenDialogs(acc).isEmpty() || !getOrLoadHiddenFilters(acc).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBiometricVaultProtectionActive() {
        if (!loaded) {
            loadConfig();
        }
        return hiddenUseBiometric && (hiddenBiometricConfirmed || hasAnyHiddenContent());
    }

    public static synchronized void setHiddenMuteNotifications(boolean value) {
        loadConfig();
        hiddenMuteNotifications = value;
        saveConfig();
    }

    public static synchronized void setHiddenHideFolderChatsEverywhere(boolean value) {
        loadConfig();
        hiddenHideFolderChatsEverywhere = value;
        saveConfig();
    }

    public static synchronized void setHiddenAutoLockOnBackground(boolean value) {
        loadConfig();
        hiddenAutoLockOnBackground = value;
        saveConfig();
    }

    public static synchronized void setHidePhoneNumber(boolean value) {
        loadConfig();
        hidePhoneNumber = value;
        saveConfig();
    }

    public static synchronized void setHideChatListNamesAvatars(boolean value) {
        loadConfig();
        hideChatListNamesAvatars = value;
        saveConfig();
    }

    public static synchronized void setPublicPrivacyMode(boolean value) {
        loadConfig();
        publicPrivacyMode = value;
        saveConfig();
        if (value) {
            KronoTranslateManager.clearCache();
            Utilities.globalQueue.postRunnable(() -> org.telegram.ui.KronoMessageDetailsHelper.clearClipboardCache());
        }
        KronoPublicModeTileService.requestTileUpdate(ApplicationLoader.applicationContext);
        try {
            for (int acc = 0; acc < UserConfig.MAX_ACCOUNT_COUNT; acc++) {
                if (UserConfig.getInstance(acc).isClientActivated()) {
                    NotificationCenter.getInstance(acc).postNotificationName(NotificationCenter.dialogsNeedReload, true);
                    NotificationCenter.getInstance(acc).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                }
            }
        } catch (Throwable ignore) {
        }
    }

    public static boolean shouldHideChatListNamesAvatars() {
        loadConfig();
        return hideChatListNamesAvatars || publicPrivacyMode;
    }

    public static synchronized void setGhostExceptionsMode(int mode) {
        loadConfig();
        ghostExceptionsMode = (mode == GHOST_EXCEPTIONS_WHITELIST) ? GHOST_EXCEPTIONS_WHITELIST : GHOST_EXCEPTIONS_BLACKLIST;
        saveConfig();
    }

    public static synchronized void setGhostReadOnReply(boolean value) {
        loadConfig();
        ghostReadOnReply = value;
        saveConfig();
    }

    public static synchronized void setGhostForceOfflineAfterSend(boolean value) {
        loadConfig();
        ghostForceOfflineAfterSend = value;
        saveConfig();
    }

    public static synchronized void setGhostBlockReadMediaContents(boolean value) {
        loadConfig();
        ghostBlockReadMediaContents = value;
        saveConfig();
    }

    public static synchronized void setHiddenPanicAction(int action) {
        loadConfig();
        if (action < PANIC_ACTION_WIPE_VAULT || action > PANIC_ACTION_LOGOUT) {
            action = PANIC_ACTION_WIPE_VAULT;
        }
        hiddenPanicAction = action;
        saveConfig();
    }

    public static synchronized void setLockPrivacySettings(boolean value) {
        loadConfig();
        lockPrivacySettings = value;
        saveConfig();
    }

    public static synchronized void setBlockSecretChats(boolean value) {
        loadConfig();
        blockSecretChats = value;
        saveConfig();
    }

    public static synchronized void setAntiDeleteMessages(boolean value) {
        loadConfig();
        antiDeleteMessages = value;
        saveConfig();
    }

    public static synchronized void setAntiDeleteExcludeChannels(boolean value) {
        loadConfig();
        antiDeleteExcludeChannels = value;
        saveConfig();
    }

    public static synchronized void setAntiDeleteMediaPrefetchMode(int mode) {
        loadConfig();
        if (mode < ANTI_DELETE_PREFETCH_OFF || mode > ANTI_DELETE_PREFETCH_ALL) {
            mode = ANTI_DELETE_PREFETCH_WIFI;
        }
        antiDeleteMediaPrefetchMode = mode;
        saveConfig();
    }

    private static int sanitizeAntiDeleteAutoCleanPeriod(int days) {
        switch (days) {
            case ANTI_DELETE_AUTOCLEAN_1D:
            case ANTI_DELETE_AUTOCLEAN_3D:
            case ANTI_DELETE_AUTOCLEAN_1W:
            case ANTI_DELETE_AUTOCLEAN_2W:
            case ANTI_DELETE_AUTOCLEAN_1M:
            case ANTI_DELETE_AUTOCLEAN_3M:
                return days;
            default:
                return ANTI_DELETE_AUTOCLEAN_NEVER;
        }
    }

    public static synchronized void setAntiDeleteMediaPrefetchOptions(int chatsMask, int typesMask, int maxSizeMb) {
        setAntiDeleteMediaPrefetchOptions(chatsMask, typesMask, maxSizeMb, antiDeleteMediaUnlimitedOnWifi);
    }

    public static synchronized void setAntiDeleteMediaPrefetchOptions(int chatsMask, int typesMask, int maxSizeMb, boolean unlimitedOnWifi) {
        loadConfig();
        antiDeleteMediaPrefetchChats = chatsMask & ANTI_DELETE_PREFETCH_CHAT_ALL;
        antiDeleteMediaPrefetchTypes = typesMask & ANTI_DELETE_PREFETCH_MEDIA_ALL;
        antiDeleteMediaMaxSizeMb = Math.max(5, Math.min(50, maxSizeMb));
        antiDeleteMediaUnlimitedOnWifi = unlimitedOnWifi;
        saveConfig();
    }

    public static synchronized void setAntiDeleteAutoClean(int periodDays, int scope) {
        loadConfig();
        antiDeleteAutoCleanPeriod = sanitizeAntiDeleteAutoCleanPeriod(periodDays);
        antiDeleteAutoCleanScope = (scope == ANTI_DELETE_AUTOCLEAN_SCOPE_MEDIA_ONLY)
                ? ANTI_DELETE_AUTOCLEAN_SCOPE_MEDIA_ONLY
                : ANTI_DELETE_AUTOCLEAN_SCOPE_ALL;
        saveConfig();
    }

    public static String getAntiDeleteMediaPrefetchModeName() {
        if (!antiDeleteMessages) {
            return LocaleController.getString(R.string.KronoAntiDeletePrefetchOff);
        }
        if (antiDeleteMediaPrefetchMode == ANTI_DELETE_PREFETCH_WIFI) {
            return LocaleController.getString(R.string.KronoAntiDeletePrefetchWifi);
        } else if (antiDeleteMediaPrefetchMode == ANTI_DELETE_PREFETCH_ALL) {
            return LocaleController.getString(R.string.KronoAntiDeletePrefetchAll);
        }
        return LocaleController.getString(R.string.KronoAntiDeletePrefetchOff);
    }

    public static String getAntiDeleteMediaPrefetchOptionsSummary() {
        int chatsCount = Integer.bitCount(antiDeleteMediaPrefetchChats & ANTI_DELETE_PREFETCH_CHAT_ALL);
        int typesCount = Integer.bitCount(antiDeleteMediaPrefetchTypes & ANTI_DELETE_PREFETCH_MEDIA_ALL);
        int resId = antiDeleteMediaUnlimitedOnWifi
                ? R.string.KronoAntiDeletePrefetchOptionsSummaryWifiUnlimited
                : R.string.KronoAntiDeletePrefetchOptionsSummary;
        return LocaleController.formatString(
                resId,
                chatsCount,
                typesCount,
                antiDeleteMediaMaxSizeMb
        );
    }

    public static String getAntiDeleteAutoCleanPeriodName(int days) {
        switch (sanitizeAntiDeleteAutoCleanPeriod(days)) {
            case ANTI_DELETE_AUTOCLEAN_1D:
                return LocaleController.getString(R.string.KronoAntiDeleteAutoClean1d);
            case ANTI_DELETE_AUTOCLEAN_3D:
                return LocaleController.getString(R.string.KronoAntiDeleteAutoClean3d);
            case ANTI_DELETE_AUTOCLEAN_1W:
                return LocaleController.getString(R.string.KronoAntiDeleteAutoClean1w);
            case ANTI_DELETE_AUTOCLEAN_2W:
                return LocaleController.getString(R.string.KronoAntiDeleteAutoClean2w);
            case ANTI_DELETE_AUTOCLEAN_1M:
                return LocaleController.getString(R.string.KronoAntiDeleteAutoClean1m);
            case ANTI_DELETE_AUTOCLEAN_3M:
                return LocaleController.getString(R.string.KronoAntiDeleteAutoClean3m);
            default:
                return LocaleController.getString(R.string.KronoAntiDeleteAutoCleanNever);
        }
    }

    public static String getAntiDeleteAutoCleanSummary() {
        int period = sanitizeAntiDeleteAutoCleanPeriod(antiDeleteAutoCleanPeriod);
        String periodName = getAntiDeleteAutoCleanPeriodName(period);
        if (period == ANTI_DELETE_AUTOCLEAN_NEVER) {
            return periodName;
        }
        if (antiDeleteAutoCleanScope == ANTI_DELETE_AUTOCLEAN_SCOPE_MEDIA_ONLY) {
            return LocaleController.formatString(R.string.KronoAntiDeleteAutoCleanSummaryMediaOnly, periodName);
        }
        return periodName;
    }

    public static synchronized void setUnlimitedViewOnce(boolean value) {
        loadConfig();
        unlimitedViewOnce = !isPlayBuild() && value;
        saveConfig();
    }

    public static synchronized void setViewOnceAllowSaveAndScreenshots(boolean value) {
        loadConfig();
        viewOnceAllowSaveAndScreenshots = !isPlayBuild() && value;
        saveConfig();
    }

    public static synchronized void setAllowRestrictedContentBypass(boolean value) {
        loadConfig();
        allowRestrictedContentBypass = !isPlayBuild() && value;
        saveConfig();
    }

    public static synchronized void setBlockTelegramTelemetry(boolean value) {
        loadConfig();
        blockTelegramTelemetry = value;
        syncZeroTelemetryMasterState();
    }

    public static synchronized void setDisableFirebaseAnalytics(boolean value) {
        loadConfig();
        disableFirebaseAnalytics = value;
        syncZeroTelemetryMasterState();
        applyFirebaseAnalyticsPreference(ApplicationLoader.applicationContext);
    }

    public static synchronized void setBlockSponsoredMessages(boolean value) {
        loadConfig();
        blockSponsoredMessages = !isPlayBuild() && value;
        syncZeroTelemetryMasterState();
    }

    public static synchronized void setStripUrlTrackers(boolean value) {
        loadConfig();
        stripUrlTrackers = value;
        syncZeroTelemetryMasterState();
    }

    public static synchronized void setDisableFirebasePush(boolean value) {
        loadConfig();
        disableFirebasePush = value;
        saveConfig();
    }

    public static synchronized void setPersistentForegroundService(boolean value) {
        loadConfig();
        persistentForegroundService = value;
        saveConfig();
    }

    public static synchronized void setSmartBatteryOptimization(boolean value) {
        loadConfig();
        smartBatteryOptimization = value;
        saveConfig();
        LiteMode.onSmartBatterySettingChanged();
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void setPerformanceAdvisorAlerts(boolean value) {
        loadConfig();
        performanceAdvisorAlerts = value;
        saveConfig();
    }

    public static synchronized void setUiStyle(int style) {
        loadConfig();
        uiStyle = style;
        saveConfig();
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void setDisableTitleMarquee(boolean value) {
        loadConfig();
        disableTitleMarquee = value;
        saveConfig();
    }

    public static synchronized void setSmoothSplashAnimation(boolean value) {
        loadConfig();
        smoothSplashAnimation = value;
        saveConfig();
    }

    public static boolean isMonetCustomThemesAccent() {
        loadConfig();
        return monetCustomThemesAccent;
    }

    public static synchronized void setMonetCustomThemesAccent(boolean value) {
        loadConfig();
        monetCustomThemesAccent = value;
        saveConfig();
    }

    public static synchronized void setHideContactsTab(boolean value) {
        loadConfig();
        hideContactsTab = value;
        saveConfig();
    }

    public static boolean isHideNewsTab() {
        loadConfig();
        return hideNewsTab;
    }

    public static synchronized void setHideNewsTab(boolean value) {
        loadConfig();
        hideNewsTab = value;
        saveConfig();
    }

    public static synchronized void setSaveEditHistory(boolean value) {
        loadConfig();
        saveEditHistory = value;
        saveConfig();
        if (value) {
            KronoEditHistoryStore.warmCacheAsync();
        }
    }

    public static synchronized void setConfirmBeforeCall(boolean value) {
        loadConfig();
        confirmBeforeCall = value;
        saveConfig();
    }

    public static synchronized void setConfirmSendStickersGifs(boolean value) {
        loadConfig();
        confirmSendStickersGifs = value;
        saveConfig();
    }

    public static synchronized void setConfirmSendVoice(boolean value) {
        loadConfig();
        confirmSendVoice = value;
        saveConfig();
    }

    public static synchronized void setConfirmMarkFolderRead(boolean value) {
        loadConfig();
        confirmMarkFolderRead = value;
        saveConfig();
    }

    public static synchronized void setMessageDoubleTapAction(int action) {
        loadConfig();
        if (action < DOUBLE_TAP_ACTION_REACTION || action > DOUBLE_TAP_ACTION_DISABLED) {
            action = DOUBLE_TAP_ACTION_REACTION;
        }
        messageDoubleTapAction = action;
        saveConfig();
    }

    public static synchronized void setHideStories(boolean value) {
        loadConfig();
        hideStories = value;
        saveConfig();
    }

    public static synchronized void setHideStoriesFab(boolean value) {
        loadConfig();
        hideStoriesFab = value;
        saveConfig();
    }

    public static synchronized void setHideComposeFab(boolean value) {
        loadConfig();
        hideComposeFab = value;
        saveConfig();
    }

    public static synchronized void setHideEmojiStatuses(boolean value) {
        loadConfig();
        hideEmojiStatuses = value;
        saveConfig();
    }

    public static synchronized void setShowIdAndDc(boolean value) {
        loadConfig();
        showIdAndDc = value;
        saveConfig();
    }

    public static synchronized void setDisableNextVoiceAutoplay(boolean value) {
        loadConfig();
        disableNextVoiceAutoplay = value;
        saveConfig();
    }

    public static synchronized void setDisableProximitySensor(boolean value) {
        loadConfig();
        disableProximitySensor = value;
        saveConfig();
    }

    public static synchronized void setPauseVideoOnBackground(boolean value) {
        loadConfig();
        pauseVideoOnBackground = value;
        saveConfig();
    }

    public static synchronized void setAutoCheckUpdates(boolean value) {
        loadConfig();
        autoCheckUpdates = !isPlayBuild() && value;
        saveConfig();
        KronoUpdater.syncBackgroundCheckSchedule(ApplicationLoader.applicationContext);
    }

    public static int sanitizeAutoCheckIntervalHours(int hours) {
        if (hours == 1 || hours == 3 || hours == 6 || hours == 12 || hours == 24) {
            return hours;
        }
        return 6;
    }

    public static int getAutoCheckUpdateIntervalHours() {
        loadConfig();
        return sanitizeAutoCheckIntervalHours(autoCheckUpdateIntervalHours);
    }

    public static synchronized void setAutoCheckUpdateIntervalHours(int hours) {
        loadConfig();
        autoCheckUpdateIntervalHours = sanitizeAutoCheckIntervalHours(hours);
        saveConfig();
        KronoUpdater.syncBackgroundCheckSchedule(ApplicationLoader.applicationContext);
    }

    public static synchronized void setGlassMode(int mode) {
        loadConfig();
        if (mode < GLASS_MODE_LIQUID || mode > GLASS_MODE_OFF) {
            mode = GLASS_MODE_LIQUID;
        }
        glassMode = mode;
        pendingGlassModeMigrationFromLiteMode = false;
        saveConfig();
        LiteMode.setGlassFlagsFromKrono(mode != GLASS_MODE_OFF, mode == GLASS_MODE_LIQUID);
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void syncInitialGlassModeIfNeeded() {
        postInitCompleted = true;
        loadConfig();
        if (saveEditHistory) {
            KronoEditHistoryStore.warmCacheAsync();
        }
        if (!pendingGlassModeMigrationFromLiteMode || preferences == null) {
            return;
        }
        pendingGlassModeMigrationFromLiteMode = false;
        if (preferences.contains("glassMode")) {
            return;
        }
        int oldMode = glassMode;
        boolean hasBlur = LiteMode.isEnabledSetting(LiteMode.FLAG_CHAT_BLUR);
        boolean hasLiquid = LiteMode.isEnabledSetting(LiteMode.FLAG_LIQUID_GLASS);
        glassMode = !hasBlur ? GLASS_MODE_OFF : (hasLiquid ? GLASS_MODE_LIQUID : GLASS_MODE_FROSTED);
        if (glassMode < GLASS_MODE_LIQUID || glassMode > GLASS_MODE_OFF) {
            glassMode = GLASS_MODE_LIQUID;
        }
        preferences.edit().putInt("glassMode", glassMode).apply();
        if (glassMode != oldMode) {
            org.telegram.utils.glass.GlassEngine.refreshFromSettings();
        }
    }

    public static synchronized void syncGlassModeFromLiteMode() {
        loadConfig();
        pendingGlassModeMigrationFromLiteMode = false;
        boolean blur = LiteMode.isEnabledSetting(LiteMode.FLAG_CHAT_BLUR);
        boolean liquid = LiteMode.isEnabledSetting(LiteMode.FLAG_LIQUID_GLASS);
        int derived = !blur ? GLASS_MODE_OFF : (liquid ? GLASS_MODE_LIQUID : GLASS_MODE_FROSTED);
        if (glassMode != derived) {
            glassMode = derived;
            saveConfig();
        }
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void setGlassOnSettingsBar(boolean value) {
        loadConfig();
        glassOnSettingsBar = value;
        saveConfig();
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void setGlassOnSearchBars(boolean value) {
        loadConfig();
        glassOnSearchBars = value;
        saveConfig();
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void setGlassOnBottomBar(boolean value) {
        loadConfig();
        glassOnBottomBar = value;
        saveConfig();
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void setGlassOnChatBars(boolean value) {
        loadConfig();
        glassOnChatBars = value;
        saveConfig();
        org.telegram.utils.glass.GlassEngine.refreshFromSettings();
    }

    public static synchronized void setTabMode(int mode) {
        loadConfig();
        tabMode = mode;
        saveConfig();
    }

    public static synchronized void setTabStyle(int style) {
        loadConfig();
        tabStyle = style;
        saveConfig();
    }

    public static synchronized void setTabStyleStroke(boolean value) {
        loadConfig();
        tabStyleStroke = value;
        saveConfig();
    }

    public static synchronized void setHideTabsCounters(boolean value) {
        loadConfig();
        hideTabsCounters = value;
        saveConfig();
    }

    public static synchronized void setFolderNameInHeader(boolean value) {
        loadConfig();
        folderNameInHeader = value;
        saveConfig();
    }

    public static synchronized void setDisableTabsSwipe(boolean value) {
        loadConfig();
        disableTabsSwipe = value;
        saveConfig();
    }

    public static synchronized void setInfiniteFolderScroll(boolean value) {
        loadConfig();
        infiniteFolderScroll = value;
        saveConfig();
    }

    public static boolean isSortUnreadFirstEnabled() {
        return sortUnreadFirstMode != UNREAD_FIRST_OFF;
    }

    public static boolean isSortUnreadFirstForFolders() {
        return sortUnreadFirstMode != UNREAD_FIRST_OFF;
    }

    public static boolean isSortUnreadFirstForAllChats() {
        return sortUnreadFirstMode != UNREAD_FIRST_OFF && sortUnreadFirstScope == UNREAD_FIRST_SCOPE_ALL_AND_FOLDERS;
    }

    public static boolean isSortUnreadFirstUnmutedOnly() {
        return sortUnreadFirstMode == UNREAD_FIRST_UNMUTED;
    }

    public static synchronized void setSortUnreadFirstMode(int mode) {
        loadConfig();
        if (mode < UNREAD_FIRST_OFF || mode > UNREAD_FIRST_UNMUTED) {
            mode = UNREAD_FIRST_OFF;
        }
        sortUnreadFirstMode = mode;
        saveConfig();
    }

    public static synchronized void setSortUnreadFirstScope(int scope) {
        loadConfig();
        if (scope < UNREAD_FIRST_SCOPE_FOLDERS || scope > UNREAD_FIRST_SCOPE_ALL_AND_FOLDERS) {
            scope = UNREAD_FIRST_SCOPE_FOLDERS;
        }
        sortUnreadFirstScope = scope;
        saveConfig();
    }

    public static synchronized void setMessageSwipeAction(int action) {
        loadConfig();
        if (action < SWIPE_ACTION_REPLY || action > SWIPE_ACTION_DISABLED) {
            action = SWIPE_ACTION_REPLY;
        }
        messageSwipeAction = action;
        swipeToEditOwnMessage = (action == SWIPE_ACTION_EDIT_OR_REPLY);
        saveConfig();
    }

    public static synchronized void setSwipeToEditOwnMessage(boolean value) {
        loadConfig();
        swipeToEditOwnMessage = value;
        if (value && messageSwipeAction == SWIPE_ACTION_REPLY) {
            messageSwipeAction = SWIPE_ACTION_EDIT_OR_REPLY;
        } else if (!value && messageSwipeAction == SWIPE_ACTION_EDIT_OR_REPLY) {
            messageSwipeAction = SWIPE_ACTION_REPLY;
        }
        saveConfig();
    }

    public static synchronized void setDeleteForAllByDefault(boolean value) {
        loadConfig();
        deleteForAllByDefault = value;
        saveConfig();
    }

    public static synchronized void setShowTimeWithSeconds(boolean value) {
        loadConfig();
        showTimeWithSeconds = value;
        saveConfig();
    }

    public static synchronized void setUnlimitedPinnedChats(boolean value) {
        loadConfig();
        unlimitedPinnedChats = value;
        saveConfig();
    }

    public static synchronized void setUnlockMoreAccounts(boolean value) {
        loadConfig();
        unlockMoreAccounts = value;
        saveConfig();
    }

    public static synchronized void setQuickGoToMessageInSearch(boolean value) {
        loadConfig();
        quickGoToMessageInSearch = value;
        saveConfig();
    }

    public static synchronized void setLongClickMediaShowsMenu(boolean value) {
        loadConfig();
        longClickMediaShowsMenu = value;
        saveConfig();
    }

    public static synchronized void setDisablePullToNextChannel(boolean value) {
        loadConfig();
        disablePullToNextChannel = value;
        saveConfig();
    }

    public static synchronized void setSpoilerWordsEnabled(boolean value) {
        loadConfig();
        spoilerWordsEnabled = value;
        saveConfig();
    }

    public static synchronized void setSpoilerWordsRaw(String raw) {
        loadConfig();
        spoilerWordsRaw = raw != null ? raw : "";
        KronoContentFilterManager.invalidateCache();
        saveConfig();
    }

    public static synchronized void setKeepOriginalFilename(boolean value) {
        loadConfig();
        keepOriginalFilename = value;
        saveConfig();
    }

    public static synchronized void setSaveSentMediaToGallery(boolean value) {
        loadConfig();
        saveSentMediaToGallery = value;
        saveConfig();
    }

    public static synchronized void setDownloadSpeedBoost(int mode) {
        loadConfig();
        if (mode < DOWNLOAD_SPEED_BOOST_OFF || mode > DOWNLOAD_SPEED_BOOST_EXTREME) {
            mode = DOWNLOAD_SPEED_BOOST_OFF;
        }
        downloadSpeedBoost = mode;
        saveConfig();
    }

    public static int getDownloadSpeedBoost() {
        loadConfig();
        return downloadSpeedBoost;
    }

    public static String getDownloadSpeedBoostName() {
        loadConfig();
        if (downloadSpeedBoost == DOWNLOAD_SPEED_BOOST_FAST) {
            return LocaleController.getString(R.string.KronoDownloadSpeedBoostFast);
        } else if (downloadSpeedBoost == DOWNLOAD_SPEED_BOOST_EXTREME) {
            return LocaleController.getString(R.string.KronoDownloadSpeedBoostExtreme);
        }
        return LocaleController.getString(R.string.KronoDisabled);
    }

    public static synchronized void setUploadSpeedBoost(int mode) {
        loadConfig();
        if (mode < UPLOAD_SPEED_BOOST_OFF || mode > UPLOAD_SPEED_BOOST_EXTREME) {
            mode = UPLOAD_SPEED_BOOST_OFF;
        }
        uploadSpeedBoost = mode;
        saveConfig();
    }

    public static int getUploadSpeedBoost() {
        loadConfig();
        return uploadSpeedBoost;
    }

    public static String getUploadSpeedBoostName() {
        loadConfig();
        if (uploadSpeedBoost == UPLOAD_SPEED_BOOST_FAST) {
            return LocaleController.getString(R.string.KronoDownloadSpeedBoostFast);
        } else if (uploadSpeedBoost == UPLOAD_SPEED_BOOST_EXTREME) {
            return LocaleController.getString(R.string.KronoDownloadSpeedBoostExtreme);
        }
        return LocaleController.getString(R.string.KronoDisabled);
    }

    public static synchronized void setDevicePerformanceClassOverride(int perfClass) {
        loadConfig();
        if (perfClass < PERF_CLASS_AUTO || perfClass > SharedConfig.PERFORMANCE_CLASS_HIGH) {
            perfClass = PERF_CLASS_AUTO;
        }
        devicePerformanceClassOverride = perfClass;
        SharedConfig.overrideDevicePerformanceClass(perfClass);
        saveConfig();
    }

    public static int getDevicePerformanceClassOverride() {
        loadConfig();
        int sharedOverride = SharedConfig.getOverrideDevicePerformanceClass();
        if (preferences == null || !preferences.contains("devicePerformanceClassOverride")) {
            devicePerformanceClassOverride = sharedOverride;
        }
        return devicePerformanceClassOverride;
    }

    public static String getPerformanceClassLabel(int perfClass) {
        if (perfClass == SharedConfig.PERFORMANCE_CLASS_LOW) {
            return LocaleController.getString(R.string.KronoPerfClassLow);
        } else if (perfClass == SharedConfig.PERFORMANCE_CLASS_AVERAGE) {
            return LocaleController.getString(R.string.KronoPerfClassAverage);
        } else if (perfClass == SharedConfig.PERFORMANCE_CLASS_HIGH) {
            return LocaleController.getString(R.string.KronoPerfClassHigh);
        }
        int measured = SharedConfig.getMeasuredDevicePerformanceClass();
        return LocaleController.formatString(R.string.KronoPerfClassAutoValue, getPerformanceClassLabel(measured));
    }

    public static synchronized void setFreeVoiceTranscription(boolean value) {
        loadConfig();
        freeVoiceTranscription = value;
        saveConfig();
    }

    public static synchronized void setVoiceTranscriptionMode(int mode) {
        loadConfig();
        voiceTranscriptionMode = mode;
        saveConfig();
    }

    public static synchronized void setVoiceTranscriptionLanguage(String lang) {
        loadConfig();
        voiceTranscriptionLanguage = TextUtils.isEmpty(lang) ? "auto" : lang;
        saveConfig();
    }

    public static synchronized void setFreeChatTranslation(boolean value) {
        loadConfig();
        freeChatTranslation = value;
        saveConfig();
    }

    public static synchronized void setTranslationProvider(int provider) {
        loadConfig();
        if (provider != TRANSLATE_PROVIDER_TELEGRAM
                && provider != TRANSLATE_PROVIDER_GOOGLE
                && provider != TRANSLATE_PROVIDER_YANDEX
                && provider != TRANSLATE_PROVIDER_LINGVA) {
            provider = TRANSLATE_PROVIDER_GOOGLE;
        }
        translationProvider = provider;
        saveConfig();
    }

    public static synchronized void setTranslationDualMode(boolean value) {
        loadConfig();
        translationDualMode = value;
        KronoTranslateManager.clearCache();
        saveConfig();
    }

    public static synchronized void setTranslationGlossaryTerms(String terms) {
        loadConfig();
        translationGlossaryTerms = terms != null ? terms.trim() : "";
        KronoTranslateManager.clearCache();
        saveConfig();
    }

    public static synchronized void setOutgoingTranslateLang(String lang) {
        loadConfig();
        outgoingTranslateLang = !TextUtils.isEmpty(lang) ? lang.trim().toLowerCase(java.util.Locale.US) : "en";
        saveConfig();
    }

    public static synchronized void setAutoTranscribeShortVoice(boolean value) {
        loadConfig();
        autoTranscribeShortVoice = value;
        saveConfig();
    }

    public static String getChatOutgoingTranslateLang(int account, long dialogId) {
        loadConfig();
        if (dialogId != 0 && preferences != null) {
            String key = "outgoingLang_" + account + "_" + dialogId;
            String saved = preferences.getString(key, null);
            if (!TextUtils.isEmpty(saved)) {
                return saved;
            }
        }
        return !TextUtils.isEmpty(outgoingTranslateLang) ? outgoingTranslateLang : "en";
    }

    public static synchronized void setChatOutgoingTranslateLang(int account, long dialogId, String lang) {
        loadConfig();
        if (dialogId != 0 && preferences != null && !TextUtils.isEmpty(lang)) {
            preferences.edit().putString("outgoingLang_" + account + "_" + dialogId, lang.trim().toLowerCase(java.util.Locale.US)).apply();
        }
    }

    public static synchronized void setRoundVideoFrontFlashMode(int mode) {
        loadConfig();
        if (mode < ROUND_FRONT_FLASH_MANUAL || mode > ROUND_FRONT_FLASH_AUTO_BRIGHT) {
            mode = ROUND_FRONT_FLASH_MANUAL;
        }
        roundVideoFrontFlashMode = mode;
        saveConfig();
    }

    public static synchronized void setRoundVideoFrontFlashIntensity(int intensity) {
        loadConfig();
        if (intensity < 0 || intensity > 2) {
            intensity = 1;
        }
        roundVideoFrontFlashIntensity = intensity;
        saveConfig();
    }

    public static String getRoundVideoFrontFlashModeName() {
        loadConfig();
        switch (roundVideoFrontFlashMode) {
            case ROUND_FRONT_FLASH_AUTO_WARM:
                return LocaleController.getString(R.string.KronoFrontFlashAutoWarm);
            case ROUND_FRONT_FLASH_AUTO_BRIGHT:
                return LocaleController.getString(R.string.KronoFrontFlashAutoBright);
            case ROUND_FRONT_FLASH_MANUAL:
            default:
                return LocaleController.getString(R.string.KronoFrontFlashManual);
        }
    }

    public static synchronized void setKronoRulesJson(String json) {
        loadConfig();
        kronoRulesJson = json != null ? json : "";
        saveConfig();
    }

    public static synchronized String getKronoRulesMatchLogJson() {
        loadConfig();
        return kronoRulesMatchLogJson != null ? kronoRulesMatchLogJson : "";
    }

    public static synchronized void setKronoRulesMatchLogJson(String json) {
        loadConfig();
        String safe = json != null ? json : "";
        if (TextUtils.equals(kronoRulesMatchLogJson, safe)) {
            return;
        }
        kronoRulesMatchLogJson = safe;
        if (preferences != null) {
            preferences.edit().putString("kronoRulesMatchLogJson", safe).apply();
        }
    }

    public static synchronized String getKronoRulesMatchCountsJson() {
        loadConfig();
        return kronoRulesMatchCountsJson != null ? kronoRulesMatchCountsJson : "";
    }

    public static synchronized void setKronoRulesMatchCountsJson(String json) {
        loadConfig();
        String safe = json != null ? json : "";
        if (TextUtils.equals(kronoRulesMatchCountsJson, safe)) {
            return;
        }
        kronoRulesMatchCountsJson = safe;
        if (preferences != null) {
            preferences.edit().putString("kronoRulesMatchCountsJson", safe).apply();
        }
    }

    private static Set<Long> getOrLoadFavoriteDialogs(int account) {
        if (loaded) {
            Set<Long> cached = favoriteDialogsByAccount.get(account);
            if (cached != null) {
                return cached;
            }
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> set = favoriteDialogsByAccount.get(account);
            if (set != null) {
                return set;
            }
            Set<Long> parsed = new HashSet<>();
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                String key = "favoriteDialogs_" + account;
                String raw;
                if (prefs.contains(key)) {
                    raw = prefs.getString(key, "");
                } else if (account == 0) {
                    raw = prefs.getString("favoriteDialogs", "");
                } else {
                    raw = "";
                }
                if (!TextUtils.isEmpty(raw)) {
                    String[] parts = raw.split(",");
                    for (String p : parts) {
                        try {
                            parsed.add(Long.parseLong(p.trim()));
                        } catch (Exception ignore) {}
                    }
                }
            }
            Set<Long> snapshot = Collections.unmodifiableSet(parsed);
            favoriteDialogsByAccount.put(account, snapshot);
            return snapshot;
        }
    }

    private static void saveFavoriteDialogsLocked(int account, Set<Long> set) {
        SharedPreferences prefs = preferences;
        if (prefs == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Long did : set) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(did);
        }
        SharedPreferences.Editor editor = prefs.edit().putString("favoriteDialogs_" + account, sb.toString());
        if (account == 0) {
            editor.putString("favoriteDialogs", sb.toString());
        }
        editor.apply();
    }

    public static boolean isFavoriteDialog(int account, long dialogId) {
        return getOrLoadFavoriteDialogs(account).contains(dialogId);
    }

    public static boolean isFavoriteDialog(long dialogId) {
        return isFavoriteDialog(UserConfig.selectedAccount, dialogId);
    }

    public static void setFavoriteDialog(int account, long dialogId, boolean favorite) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> current = getOrLoadFavoriteDialogs(account);
            if (current.contains(dialogId) == favorite) {
                return;
            }
            HashSet<Long> updated = new HashSet<>(current);
            if (favorite) {
                updated.add(dialogId);
            } else {
                updated.remove(dialogId);
            }
            Set<Long> snapshot = Collections.unmodifiableSet(updated);
            favoriteDialogsByAccount.put(account, snapshot);
            saveFavoriteDialogsLocked(account, snapshot);
        }
    }

    public static void setFavoriteDialog(long dialogId, boolean favorite) {
        setFavoriteDialog(UserConfig.selectedAccount, dialogId, favorite);
    }

    public static boolean toggleFavoriteDialog(int account, long dialogId) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> current = getOrLoadFavoriteDialogs(account);
            boolean nowFavorite = !current.contains(dialogId);
            HashSet<Long> updated = new HashSet<>(current);
            if (nowFavorite) {
                updated.add(dialogId);
            } else {
                updated.remove(dialogId);
            }
            Set<Long> snapshot = Collections.unmodifiableSet(updated);
            favoriteDialogsByAccount.put(account, snapshot);
            saveFavoriteDialogsLocked(account, snapshot);
            return nowFavorite;
        }
    }

    public static boolean toggleFavoriteDialog(long dialogId) {
        return toggleFavoriteDialog(UserConfig.selectedAccount, dialogId);
    }

    public static Set<Long> getFavoriteDialogs(int account) {
        return new HashSet<>(getOrLoadFavoriteDialogs(account));
    }

    public static Set<Long> getFavoriteDialogs() {
        return getFavoriteDialogs(UserConfig.selectedAccount);
    }

    // ==================== Hidden Chats & Folders Vault ====================

    public static boolean isHiddenVaultUnlocked() {
        return hiddenVaultUnlocked && !hiddenVaultDecoyActive;
    }

    /**
     * Returns true when the vault UI may stay open (either genuinely unlocked OR in decoy mode).
     * All real hidden-chat access checks MUST use {@link #isHiddenVaultUnlocked()} instead.
     */
    public static boolean isHiddenVaultSessionOpen() {
        return hiddenVaultUnlocked || hiddenVaultDecoyActive;
    }

    public static void setHiddenVaultUnlocked(boolean unlocked) {
        hiddenVaultUnlocked = unlocked;
        if (!unlocked) {
            hiddenVaultDecoyActive = false;
            KronoTranslateManager.clearCache();
            Utilities.globalQueue.postRunnable(() -> org.telegram.ui.KronoMessageDetailsHelper.clearClipboardCache());
        }
    }

    public static boolean isHiddenVaultDecoyActive() {
        return hiddenVaultDecoyActive;
    }

    public static void setHiddenVaultDecoyActive(boolean decoy) {
        hiddenVaultDecoyActive = decoy;
    }

    public static boolean hasHiddenPasscode() {
        if (!loaded) {
            loadConfig();
        }
        return hiddenLockType != HIDDEN_LOCK_NONE && !TextUtils.isEmpty(hiddenLockHash);
    }

    public static boolean hasHiddenDecoyPasscode() {
        if (!loaded) {
            loadConfig();
        }
        return hasHiddenPasscode() && !TextUtils.isEmpty(hiddenDecoyLockHash);
    }

    public static boolean hasHiddenPanicPasscode() {
        if (!loaded) {
            loadConfig();
        }
        return hasHiddenPasscode() && !TextUtils.isEmpty(hiddenPanicLockHash);
    }

    private static final String PBKDF2_PREFIX = "pbkdf2$";
    private static final String PBKDF2_SHA1_PREFIX = "pbkdf2sha1$";
    private static final int PBKDF2_ITERATIONS = 100000;
    private static final int PBKDF2_KEY_BITS = 256;
    private static final String PREF_HIDDEN_LOCK_FAIL_COUNT = "hiddenLockFailCount";
    private static final String PREF_HIDDEN_LOCK_UNTIL_MS = "hiddenLockUntilMs";
    private static final String PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS = "hiddenLockUntilElapsedMs";
    private static final long MAX_VAULT_LOCKOUT_MS = 60_000L;

    public static long getHiddenVaultLockoutRemainingMs() {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            SharedPreferences prefs = preferences;
            if (prefs == null) {
                return 0L;
            }
            long untilWall = prefs.getLong(PREF_HIDDEN_LOCK_UNTIL_MS, 0L);
            long untilElapsed = prefs.getLong(PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS, 0L);
            long nowWall = System.currentTimeMillis();
            long nowElapsed = SystemClock.elapsedRealtime();

            long remWall = untilWall > nowWall ? (untilWall - nowWall) : 0L;
            // Elapsed monotonic clock prevents bypassing lockout by advancing the device clock.
            // If the device rebooted (untilElapsed > nowElapsed + MAX_VAULT_LOCKOUT_MS * 2), ignore stale elapsed timestamp.
            long remElapsed = 0L;
            if (untilElapsed > nowElapsed) {
                long diff = untilElapsed - nowElapsed;
                if (diff <= MAX_VAULT_LOCKOUT_MS * 2L) {
                    remElapsed = diff;
                } else {
                    prefs.edit().remove(PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS).apply();
                }
            }
            long remaining = Math.max(remWall, remElapsed);
            if (remaining <= 0L) {
                return 0L;
            }
            // Clamp against backwards system clock jumps so the user is never permanently locked out.
            if (remaining > MAX_VAULT_LOCKOUT_MS * 2L) {
                long clampedWall = nowWall + MAX_VAULT_LOCKOUT_MS;
                long clampedElapsed = nowElapsed + MAX_VAULT_LOCKOUT_MS;
                prefs.edit()
                        .putLong(PREF_HIDDEN_LOCK_UNTIL_MS, clampedWall)
                        .putLong(PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS, clampedElapsed)
                        .apply();
                return MAX_VAULT_LOCKOUT_MS;
            }
            return remaining;
        }
    }

    public static long recordHiddenVaultFailedAttempt() {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            SharedPreferences prefs = preferences;
            if (prefs == null) {
                return 0L;
            }
            int failCount = prefs.getInt(PREF_HIDDEN_LOCK_FAIL_COUNT, 0) + 1;
            long cooldownMs = 0L;
            if (failCount == 5) {
                cooldownMs = 5_000L;
            } else if (failCount == 6) {
                cooldownMs = 15_000L;
            } else if (failCount == 7) {
                cooldownMs = 30_000L;
            } else if (failCount >= 8) {
                cooldownMs = MAX_VAULT_LOCKOUT_MS;
            }
            SharedPreferences.Editor editor = prefs.edit().putInt(PREF_HIDDEN_LOCK_FAIL_COUNT, failCount);
            if (cooldownMs > 0L) {
                editor.putLong(PREF_HIDDEN_LOCK_UNTIL_MS, System.currentTimeMillis() + cooldownMs);
                editor.putLong(PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS, SystemClock.elapsedRealtime() + cooldownMs);
            }
            editor.apply();
            return cooldownMs;
        }
    }

    public static void resetHiddenVaultFailedAttempts() {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                prefs.edit()
                        .remove(PREF_HIDDEN_LOCK_FAIL_COUNT)
                        .remove(PREF_HIDDEN_LOCK_UNTIL_MS)
                        .remove(PREF_HIDDEN_LOCK_UNTIL_ELAPSED_MS)
                        .apply();
            }
        }
    }

    public static void setHiddenPasscode(int type, String rawSecret) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            if (type == HIDDEN_LOCK_NONE || TextUtils.isEmpty(rawSecret)) {
                hiddenLockType = HIDDEN_LOCK_NONE;
                hiddenLockHash = "";
                hiddenDecoyLockHash = "";
                hiddenPanicLockHash = "";
                lockPrivacySettings = false;
                hiddenBiometricConfirmed = false;
                setHiddenVaultDecoyActive(false);
                setHiddenVaultUnlocked(false);
                clearAllUnlockedLockedDialogs();
                resetHiddenVaultFailedAttempts();
                saveConfig();
                return;
            }
            byte[] salt = new byte[16];
            Utilities.random.nextBytes(salt);
            String saltHex = Utilities.bytesToHex(salt);
            String pbkdf2Hex = pbkdf2Hex(rawSecret, salt, PBKDF2_ITERATIONS, "PBKDF2WithHmacSHA256");
            if (!TextUtils.isEmpty(pbkdf2Hex)) {
                hiddenLockType = type;
                hiddenLockHash = PBKDF2_PREFIX + PBKDF2_ITERATIONS + "$" + saltHex + "$" + pbkdf2Hex;
                resetHiddenVaultFailedAttempts();
                saveConfig();
                return;
            }
            String pbkdf2Sha1Hex = pbkdf2Hex(rawSecret, salt, PBKDF2_ITERATIONS, "PBKDF2WithHmacSHA1");
            if (!TextUtils.isEmpty(pbkdf2Sha1Hex)) {
                hiddenLockType = type;
                hiddenLockHash = PBKDF2_SHA1_PREFIX + PBKDF2_ITERATIONS + "$" + saltHex + "$" + pbkdf2Sha1Hex;
                resetHiddenVaultFailedAttempts();
                saveConfig();
                return;
            }
            String digestHex = sha256Hex(saltHex + ":" + rawSecret);
            if (!TextUtils.isEmpty(digestHex)) {
                hiddenLockType = type;
                hiddenLockHash = saltHex + ":" + digestHex;
                resetHiddenVaultFailedAttempts();
                saveConfig();
            }
        }
    }

    public static void clearHiddenPasscode() {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            hiddenLockType = HIDDEN_LOCK_NONE;
            hiddenLockHash = "";
            hiddenDecoyLockHash = "";
            hiddenPanicLockHash = "";
            lockPrivacySettings = false;
            hiddenBiometricConfirmed = false;
            setHiddenVaultDecoyActive(false);
            setHiddenVaultUnlocked(false);
            clearAllUnlockedLockedDialogs();
            resetHiddenVaultFailedAttempts();
            saveConfig();
        }
    }

    public static boolean verifyHiddenPasscode(String input) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            if (!hasHiddenPasscode() || TextUtils.isEmpty(input)) {
                return false;
            }
            String storedHash = hiddenLockHash;
            boolean isSha256Pbkdf2 = storedHash.startsWith(PBKDF2_PREFIX);
            boolean isSha1Pbkdf2 = !isSha256Pbkdf2 && storedHash.startsWith(PBKDF2_SHA1_PREFIX);
            if (isSha256Pbkdf2 || isSha1Pbkdf2) {
                String[] parts = storedHash.split("\\$");
                if (parts.length != 4) {
                    return false;
                }
                int iterations;
                try {
                    iterations = Integer.parseInt(parts[1]);
                } catch (Exception e) {
                    return false;
                }
                if (iterations < 1000 || iterations > 500000) {
                    return false;
                }
                byte[] salt = Utilities.hexToBytes(parts[2]);
                if (salt == null || salt.length == 0) {
                    return false;
                }
                String algo = isSha256Pbkdf2 ? "PBKDF2WithHmacSHA256" : "PBKDF2WithHmacSHA1";
                String actualHex = pbkdf2Hex(input, salt, iterations, algo);
                boolean matched = constantTimeEquals(actualHex, parts[3]);
                if (matched && isSha1Pbkdf2 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // Upgrade PBKDF2-SHA1 hash to PBKDF2-SHA256 on API 26+.
                    setHiddenPasscode(hiddenLockType, input);
                }
                return matched;
            }
            // Legacy SHA-256 format (saltHex:digestHex) — migrate silently on success
            int sep = storedHash.indexOf(':');
            if (sep <= 0 || sep >= storedHash.length() - 1) {
                return false;
            }
            String saltHex = storedHash.substring(0, sep);
            String expectedHex = storedHash.substring(sep + 1);
            String actualHex = sha256Hex(saltHex + ":" + input);
            if (constantTimeEquals(actualHex, expectedHex)) {
                setHiddenPasscode(hiddenLockType, input);
                return true;
            }
            return false;
        }
    }

    private static String computePbkdf2Hash(String rawSecret) {
        if (TextUtils.isEmpty(rawSecret)) {
            return "";
        }
        byte[] salt = new byte[16];
        Utilities.random.nextBytes(salt);
        String saltHex = Utilities.bytesToHex(salt);
        String pbkdf2Hex = pbkdf2Hex(rawSecret, salt, PBKDF2_ITERATIONS, "PBKDF2WithHmacSHA256");
        if (!TextUtils.isEmpty(pbkdf2Hex)) {
            return PBKDF2_PREFIX + PBKDF2_ITERATIONS + "$" + saltHex + "$" + pbkdf2Hex;
        }
        String pbkdf2Sha1Hex = pbkdf2Hex(rawSecret, salt, PBKDF2_ITERATIONS, "PBKDF2WithHmacSHA1");
        if (!TextUtils.isEmpty(pbkdf2Sha1Hex)) {
            return PBKDF2_SHA1_PREFIX + PBKDF2_ITERATIONS + "$" + saltHex + "$" + pbkdf2Sha1Hex;
        }
        String digestHex = sha256Hex(saltHex + ":" + rawSecret);
        return !TextUtils.isEmpty(digestHex) ? (saltHex + ":" + digestHex) : "";
    }

    private static boolean verifyStoredHash(String storedHash, String input) {
        if (TextUtils.isEmpty(storedHash) || TextUtils.isEmpty(input)) {
            return false;
        }
        boolean isSha256Pbkdf2 = storedHash.startsWith(PBKDF2_PREFIX);
        boolean isSha1Pbkdf2 = !isSha256Pbkdf2 && storedHash.startsWith(PBKDF2_SHA1_PREFIX);
        if (isSha256Pbkdf2 || isSha1Pbkdf2) {
            String[] parts = storedHash.split("\\$");
            if (parts.length != 4) {
                return false;
            }
            int iterations;
            try {
                iterations = Integer.parseInt(parts[1]);
            } catch (Exception e) {
                return false;
            }
            if (iterations < 1000 || iterations > 500000) {
                return false;
            }
            byte[] salt = Utilities.hexToBytes(parts[2]);
            if (salt == null || salt.length == 0) {
                return false;
            }
            String algo = isSha256Pbkdf2 ? "PBKDF2WithHmacSHA256" : "PBKDF2WithHmacSHA1";
            String actualHex = pbkdf2Hex(input, salt, iterations, algo);
            return constantTimeEquals(actualHex, parts[3]);
        }
        int sep = storedHash.indexOf(':');
        if (sep <= 0 || sep >= storedHash.length() - 1) {
            return false;
        }
        String saltHex = storedHash.substring(0, sep);
        String expectedHex = storedHash.substring(sep + 1);
        return constantTimeEquals(sha256Hex(saltHex + ":" + input), expectedHex);
    }

    public static void setHiddenDecoyPasscode(String rawSecret) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            hiddenDecoyLockHash = TextUtils.isEmpty(rawSecret) ? "" : computePbkdf2Hash(rawSecret);
            saveConfig();
        }
    }

    public static void setHiddenPanicPasscode(String rawSecret) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            hiddenPanicLockHash = TextUtils.isEmpty(rawSecret) ? "" : computePbkdf2Hash(rawSecret);
            saveConfig();
        }
    }

    public static boolean verifyHiddenDecoyPasscode(String input) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            if (!hasHiddenDecoyPasscode()) {
                return false;
            }
            if (verifyStoredHash(hiddenDecoyLockHash, input)) {
                if (!hiddenDecoyLockHash.startsWith(PBKDF2_PREFIX)) {
                    String upgraded = computePbkdf2Hash(input);
                    if (!TextUtils.isEmpty(upgraded)) {
                        hiddenDecoyLockHash = upgraded;
                        saveConfig();
                    }
                }
                return true;
            }
            return false;
        }
    }

    public static boolean verifyHiddenPanicPasscode(String input) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (VAULT_CRYPTO_LOCK) {
            if (!hasHiddenPanicPasscode()) {
                return false;
            }
            if (verifyStoredHash(hiddenPanicLockHash, input)) {
                if (!hiddenPanicLockHash.startsWith(PBKDF2_PREFIX)) {
                    String upgraded = computePbkdf2Hash(input);
                    if (!TextUtils.isEmpty(upgraded)) {
                        hiddenPanicLockHash = upgraded;
                        saveConfig();
                    }
                }
                return true;
            }
            return false;
        }
    }

    public static void clearAllHiddenVaultItems() {
        loadConfig();
        synchronized (DIALOG_SETS_LOCK) {
            for (int acc = 0; acc < UserConfig.MAX_ACCOUNT_COUNT; acc++) {
                hiddenDialogsByAccount.put(acc, Collections.emptySet());
                hiddenFiltersByAccount.put(acc, Collections.emptySet());
                lockedDialogsByAccount.put(acc, Collections.emptySet());
                unlockedLockedDialogsByAccount.remove(acc);
                if (preferences != null) {
                    preferences.edit()
                            .remove("hiddenDialogs_" + acc)
                            .remove("hiddenFilters_" + acc)
                            .remove("lockedDialogs_" + acc)
                            .apply();
                }
            }
        }
        setHiddenVaultUnlocked(false);
    }

    // ==================== Per-Chat Lock (Visible Chats) ====================

    private static Set<Long> getOrLoadLockedDialogs(int account) {
        if (loaded) {
            Set<Long> cached = lockedDialogsByAccount.get(account);
            if (cached != null) {
                return cached;
            }
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> set = lockedDialogsByAccount.get(account);
            if (set != null) {
                return set;
            }
            Set<Long> parsed = new HashSet<>();
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                String raw = prefs.getString("lockedDialogs_" + account, "");
                if (!TextUtils.isEmpty(raw)) {
                    for (String p : raw.split(",")) {
                        try {
                            parsed.add(Long.parseLong(p.trim()));
                        } catch (Exception ignore) {}
                    }
                }
            }
            Set<Long> snapshot = Collections.unmodifiableSet(parsed);
            lockedDialogsByAccount.put(account, snapshot);
            return snapshot;
        }
    }

    public static boolean isDialogLocked(int account, long dialogId) {
        if (dialogId == 0) {
            return false;
        }
        return getOrLoadLockedDialogs(account).contains(dialogId);
    }

    public static void setDialogLocked(int account, long dialogId, boolean locked) {
        if (dialogId == 0) {
            return;
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> current = getOrLoadLockedDialogs(account);
            if (current.contains(dialogId) == locked) {
                return;
            }
            HashSet<Long> updated = new HashSet<>(current);
            if (locked) {
                updated.add(dialogId);
            } else {
                updated.remove(dialogId);
            }
            Set<Long> snapshot = Collections.unmodifiableSet(updated);
            lockedDialogsByAccount.put(account, snapshot);
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                StringBuilder sb = new StringBuilder();
                for (Long did : snapshot) {
                    if (sb.length() > 0) sb.append(",");
                    sb.append(did);
                }
                prefs.edit().putString("lockedDialogs_" + account, sb.toString()).apply();
            }
        }
        if (!locked) {
            setDialogSessionUnlocked(account, dialogId, false);
        }
    }

    public static boolean isDialogSessionUnlocked(int account, long dialogId) {
        Set<Long> set = unlockedLockedDialogsByAccount.get(account);
        return set != null && set.contains(dialogId);
    }

    public static void setDialogSessionUnlocked(int account, long dialogId, boolean unlocked) {
        if (dialogId == 0) {
            return;
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> current = unlockedLockedDialogsByAccount.get(account);
            HashSet<Long> updated = current != null ? new HashSet<>(current) : new HashSet<>();
            if (unlocked) {
                updated.add(dialogId);
            } else {
                updated.remove(dialogId);
            }
            unlockedLockedDialogsByAccount.put(account, Collections.unmodifiableSet(updated));
        }
    }

    public static void clearAllUnlockedLockedDialogs() {
        synchronized (DIALOG_SETS_LOCK) {
            unlockedLockedDialogsByAccount.clear();
        }
    }

    // ==================== Ghost Mode Per-Chat Exceptions ====================

    private static Set<Long> getOrLoadGhostExceptionDialogs(int account) {
        if (loaded) {
            Set<Long> cached = ghostExceptionDialogsByAccount.get(account);
            if (cached != null) {
                return cached;
            }
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> set = ghostExceptionDialogsByAccount.get(account);
            if (set != null) {
                return set;
            }
            Set<Long> parsed = new HashSet<>();
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                String raw = prefs.getString("ghostExceptionDialogs_" + account, "");
                if (!TextUtils.isEmpty(raw)) {
                    for (String p : raw.split(",")) {
                        try {
                            parsed.add(Long.parseLong(p.trim()));
                        } catch (Exception ignore) {}
                    }
                }
            }
            Set<Long> snapshot = Collections.unmodifiableSet(parsed);
            ghostExceptionDialogsByAccount.put(account, snapshot);
            return snapshot;
        }
    }

    public static boolean isDialogGhostException(int account, long dialogId) {
        if (dialogId == 0) {
            return false;
        }
        return getOrLoadGhostExceptionDialogs(account).contains(dialogId);
    }

    public static void setDialogGhostException(int account, long dialogId, boolean inList) {
        if (dialogId == 0) {
            return;
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> current = getOrLoadGhostExceptionDialogs(account);
            if (current.contains(dialogId) == inList) {
                return;
            }
            HashSet<Long> updated = new HashSet<>(current);
            if (inList) {
                updated.add(dialogId);
            } else {
                updated.remove(dialogId);
            }
            Set<Long> snapshot = Collections.unmodifiableSet(updated);
            ghostExceptionDialogsByAccount.put(account, snapshot);
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                StringBuilder sb = new StringBuilder();
                for (Long did : snapshot) {
                    if (sb.length() > 0) sb.append(",");
                    sb.append(did);
                }
                prefs.edit().putString("ghostExceptionDialogs_" + account, sb.toString()).apply();
            }
        }
    }

    public static List<Long> getGhostExceptionDialogs(int account) {
        return new ArrayList<>(getOrLoadGhostExceptionDialogs(account));
    }

    public static void clearGhostExceptionDialogs(int account) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            ghostExceptionDialogsByAccount.put(account, Collections.emptySet());
            if (preferences != null) {
                preferences.edit().remove("ghostExceptionDialogs_" + account).apply();
            }
        }
    }

    public static boolean isGhostAppliesToDialog(int account, long dialogId) {
        loadConfig();
        if (dialogId == 0) {
            return true;
        }
        boolean listed = isDialogGhostException(account, dialogId);
        if (ghostExceptionsMode == GHOST_EXCEPTIONS_WHITELIST) {
            return listed;
        }
        return !listed;
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    private static String pbkdf2Hex(String secret, byte[] salt, int iterations, String algorithm) {
        try {
            PBEKeySpec spec = new PBEKeySpec(secret.toCharArray(), salt, iterations, PBKDF2_KEY_BITS);
            try {
                SecretKeyFactory skf = SecretKeyFactory.getInstance(algorithm);
                byte[] derived = skf.generateSecret(spec).getEncoded();
                return Utilities.bytesToHex(derived);
            } finally {
                spec.clearPassword();
            }
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return Utilities.bytesToHex(bytes);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    public static String getHiddenLockSummary(boolean deviceHasBiometrics) {
        if (!loaded) {
            loadConfig();
        }
        boolean bio = hiddenUseBiometric && deviceHasBiometrics;
        if (hiddenLockType == HIDDEN_LOCK_PIN) {
            return LocaleController.getString(bio ? R.string.KronoLockPinBio : R.string.KronoLockPin);
        } else if (hiddenLockType == HIDDEN_LOCK_PASSWORD) {
            return LocaleController.getString(bio ? R.string.KronoLockPassBio : R.string.KronoLockPass);
        } else if (bio) {
            return LocaleController.getString(R.string.KronoLockBioOnly);
        }
        return LocaleController.getString(R.string.KronoNotConfigured);
    }

    private static Set<Long> getOrLoadHiddenDialogs(int account) {
        if (loaded) {
            Set<Long> cached = hiddenDialogsByAccount.get(account);
            if (cached != null) {
                return cached;
            }
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> set = hiddenDialogsByAccount.get(account);
            if (set != null) {
                return set;
            }
            Set<Long> parsed = new HashSet<>();
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                String raw = prefs.getString("hiddenDialogs_" + account, "");
                if (!TextUtils.isEmpty(raw)) {
                    String[] parts = raw.split(",");
                    for (String p : parts) {
                        try {
                            parsed.add(Long.parseLong(p.trim()));
                        } catch (Exception ignore) {}
                    }
                }
            }
            Set<Long> snapshot = Collections.unmodifiableSet(parsed);
            hiddenDialogsByAccount.put(account, snapshot);
            return snapshot;
        }
    }

    private static void saveHiddenDialogsLocked(int account, Set<Long> set) {
        SharedPreferences prefs = preferences;
        if (prefs == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Long did : set) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(did);
        }
        prefs.edit().putString("hiddenDialogs_" + account, sb.toString()).apply();
    }

    private static Set<Integer> getOrLoadHiddenFilters(int account) {
        if (loaded) {
            Set<Integer> cached = hiddenFiltersByAccount.get(account);
            if (cached != null) {
                return cached;
            }
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Integer> set = hiddenFiltersByAccount.get(account);
            if (set != null) {
                return set;
            }
            Set<Integer> parsed = new HashSet<>();
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                String raw = prefs.getString("hiddenFilters_" + account, "");
                if (!TextUtils.isEmpty(raw)) {
                    String[] parts = raw.split(",");
                    for (String p : parts) {
                        try {
                            parsed.add(Integer.parseInt(p.trim()));
                        } catch (Exception ignore) {}
                    }
                }
            }
            Set<Integer> snapshot = Collections.unmodifiableSet(parsed);
            hiddenFiltersByAccount.put(account, snapshot);
            return snapshot;
        }
    }

    private static void saveHiddenFiltersLocked(int account, Set<Integer> set) {
        SharedPreferences prefs = preferences;
        if (prefs == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Integer fid : set) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(fid);
        }
        prefs.edit().putString("hiddenFilters_" + account, sb.toString()).apply();
    }

    public static boolean isDialogHiddenDirectly(int account, long dialogId) {
        if (dialogId == 0) {
            return false;
        }
        return getOrLoadHiddenDialogs(account).contains(dialogId);
    }

    private static void refreshShortcutsAsync(int account) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                MediaDataController.getInstance(account).buildShortcuts();
            } catch (Throwable ignore) {
            }
        });
    }

    public static void setDialogHidden(int account, long dialogId, boolean hidden) {
        if (dialogId == 0) {
            return;
        }
        if (!loaded) {
            loadConfig();
        }
        boolean changed;
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> current = getOrLoadHiddenDialogs(account);
            if (current.contains(dialogId) == hidden) {
                return;
            }
            HashSet<Long> updated = new HashSet<>(current);
            changed = hidden ? updated.add(dialogId) : updated.remove(dialogId);
            if (changed) {
                Set<Long> snapshot = Collections.unmodifiableSet(updated);
                hiddenDialogsByAccount.put(account, snapshot);
                saveHiddenDialogsLocked(account, snapshot);
            }
        }
        if (changed) {
            if (hidden) {
                KronoEditHistoryStore.deleteDialogHistory(account, dialogId);
            }
            refreshShortcutsAsync(account);
        }
    }

    public static List<Long> getHiddenDialogs(int account) {
        return new ArrayList<>(getOrLoadHiddenDialogs(account));
    }

    public static boolean isFilterHidden(int account, int filterId) {
        return getOrLoadHiddenFilters(account).contains(filterId);
    }

    public static void setFilterHidden(int account, int filterId, boolean hidden) {
        if (!loaded) {
            loadConfig();
        }
        boolean changed;
        synchronized (DIALOG_SETS_LOCK) {
            Set<Integer> current = getOrLoadHiddenFilters(account);
            if (current.contains(filterId) == hidden) {
                return;
            }
            HashSet<Integer> updated = new HashSet<>(current);
            changed = hidden ? updated.add(filterId) : updated.remove(filterId);
            if (changed) {
                Set<Integer> snapshot = Collections.unmodifiableSet(updated);
                hiddenFiltersByAccount.put(account, snapshot);
                saveHiddenFiltersLocked(account, snapshot);
            }
        }
        if (changed) {
            if (hidden) {
                KronoEditHistoryStore.deleteHiddenChatsHistoryForAccount(account);
                KronoAntiDeleteStore.deleteHiddenChatsForAccount(account);
            }
            refreshShortcutsAsync(account);
        }
    }

    public static List<Integer> getHiddenFilterIds(int account) {
        return new ArrayList<>(getOrLoadHiddenFilters(account));
    }

    public static boolean hasAnyHiddenItems(int account) {
        return !getOrLoadHiddenDialogs(account).isEmpty() || !getOrLoadHiddenFilters(account).isEmpty();
    }

    private static ArrayList<Integer> getOrLoadCustomFilterOrderLocked(int account) {
        loadConfig();
        ArrayList<Integer> list = customFilterOrderByAccount.get(account);
        if (list != null) {
            return list;
        }
        list = new ArrayList<>();
        if (preferences != null) {
            String raw = preferences.getString("customFilterOrder_" + account, "");
            if (!TextUtils.isEmpty(raw)) {
                String[] parts = raw.split(",");
                for (String p : parts) {
                    try {
                        int id = Integer.parseInt(p.trim());
                        if (!list.contains(id)) {
                            list.add(id);
                        }
                    } catch (Exception ignore) {}
                }
            }
        }
        customFilterOrderByAccount.put(account, list);
        return list;
    }

    public static synchronized ArrayList<Integer> getCustomFilterOrder(int account) {
        return new ArrayList<>(getOrLoadCustomFilterOrderLocked(account));
    }

    public static synchronized boolean hasCustomFilterOrder(int account) {
        return !getOrLoadCustomFilterOrderLocked(account).isEmpty();
    }

    public static synchronized void saveCustomFilterOrder(int account, List<Integer> orderIds) {
        loadConfig();
        ArrayList<Integer> list = new ArrayList<>();
        if (orderIds != null) {
            for (Integer id : orderIds) {
                if (id != null && !list.contains(id)) {
                    list.add(id);
                }
            }
        }
        customFilterOrderByAccount.put(account, list);
        if (preferences != null) {
            StringBuilder sb = new StringBuilder();
            for (Integer id : list) {
                if (sb.length() > 0) {
                    sb.append(",");
                }
                sb.append(id);
            }
            preferences.edit().putString("customFilterOrder_" + account, sb.toString()).apply();
        }
    }

    private static ArrayList<Integer> getOrLoadLastRemoteFilterOrderLocked(int account) {
        loadConfig();
        ArrayList<Integer> list = lastRemoteFilterOrderByAccount.get(account);
        if (list != null) {
            return list;
        }
        list = new ArrayList<>();
        if (preferences != null) {
            String raw = preferences.getString("lastRemoteFilterOrder_" + account, "");
            if (!TextUtils.isEmpty(raw)) {
                String[] parts = raw.split(",");
                for (String p : parts) {
                    try {
                        int id = Integer.parseInt(p.trim());
                        if (!list.contains(id)) {
                            list.add(id);
                        }
                    } catch (Exception ignore) {}
                }
            }
        }
        lastRemoteFilterOrderByAccount.put(account, list);
        return list;
    }

    public static synchronized ArrayList<Integer> getLastRemoteFilterOrder(int account) {
        return new ArrayList<>(getOrLoadLastRemoteFilterOrderLocked(account));
    }

    public static synchronized void saveLastRemoteFilterOrder(int account, List<Integer> orderIds) {
        loadConfig();
        ArrayList<Integer> list = new ArrayList<>();
        if (orderIds != null) {
            for (Integer id : orderIds) {
                if (id != null && !list.contains(id)) {
                    list.add(id);
                }
            }
        }
        lastRemoteFilterOrderByAccount.put(account, list);
        if (preferences != null) {
            StringBuilder sb = new StringBuilder();
            for (Integer id : list) {
                if (sb.length() > 0) {
                    sb.append(",");
                }
                sb.append(id);
            }
            preferences.edit().putString("lastRemoteFilterOrder_" + account, sb.toString()).apply();
        }
    }

    public static boolean isDialogHiddenInHiddenFolder(int account, long dialogId) {
        if (dialogId == 0 || !hiddenHideFolderChatsEverywhere) {
            return false;
        }
        final Set<Integer> hiddenFiltersSnapshot = getOrLoadHiddenFilters(account);
        if (hiddenFiltersSnapshot.isEmpty()) {
            return false;
        }
        MessagesController mc = MessagesController.getInstance(account);
        AccountInstance ai = AccountInstance.getInstance(account);
        if (mc == null || ai == null) {
            return false;
        }
        try {
            ArrayList<MessagesController.DialogFilter> filters = mc.getDialogFilters();
            if (filters == null) {
                return false;
            }
            for (int i = 0; i < filters.size(); i++) {
                MessagesController.DialogFilter filter = filters.get(i);
                if (filter != null && hiddenFiltersSnapshot.contains(filter.id)) {
                    if (filter.includesDialog(ai, dialogId)) {
                        return true;
                    }
                }
            }
        } catch (IndexOutOfBoundsException | java.util.ConcurrentModificationException ignored) {
            // Filters mutated concurrently on UI thread; fall back to SparseArray lookup.
            try {
                for (Integer filterId : hiddenFiltersSnapshot) {
                    if (filterId == null) continue;
                    MessagesController.DialogFilter filter = mc.dialogFiltersById.get(filterId);
                    if (filter != null && filter.includesDialog(ai, dialogId)) {
                        return true;
                    }
                }
            } catch (Throwable ignored2) {
            }
        }
        return false;
    }

    public static boolean isDialogOrFolderHidden(int account, long dialogId) {
        return isDialogOrFolderHidden(account, dialogId, null);
    }

    public static boolean isDialogOrFolderHidden(int account, long dialogId, MessagesController.DialogFilter activeFilter) {
        if (dialogId == 0) {
            return false;
        }
        if (isDialogHiddenDirectly(account, dialogId)) {
            return true;
        }
        if (activeFilter != null && !activeFilter.isDefault() && !isFilterHidden(account, activeFilter.id)) {
            if (activeFilter.alwaysShow.contains(dialogId) || activeFilter.pinnedDialogs.indexOfKey(dialogId) >= 0) {
                return false;
            }
        }
        return isDialogHiddenInHiddenFolder(account, dialogId);
    }

    public static synchronized void syncGhostMasterState() {
        loadConfig();
        if (preferences != null && preferences.getBoolean("ghostPrev_hasSnapshot", false)) {
            preferences.edit().remove("ghostPrev_hasSnapshot").apply();
        }
        ghostMode = dontReadMessages && dontReadStories && dontSendTyping && dontSendOnline;
        saveConfig();
    }

    public static void allowManualMarkAsReadForDialog(long dialogId) {
        if (dialogId == 0L) {
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        manualMarkAsReadUntilByDialog.put(dialogId, now + 5000L);
        if (manualMarkAsReadUntilByDialog.size() > 8) {
            for (java.util.Map.Entry<Long, Long> entry : manualMarkAsReadUntilByDialog.entrySet()) {
                Long expiry = entry.getValue();
                if (expiry == null || expiry <= now) {
                    manualMarkAsReadUntilByDialog.remove(entry.getKey(), expiry);
                }
            }
        }
    }

    public static boolean isManualMarkAsReadBypassed(long dialogId) {
        if (dialogId == 0L) {
            return false;
        }
        Long until = manualMarkAsReadUntilByDialog.get(dialogId);
        if (until == null) {
            return false;
        }
        if (android.os.SystemClock.elapsedRealtime() < until) {
            return true;
        }
        manualMarkAsReadUntilByDialog.remove(dialogId, until);
        return false;
    }

    public static boolean isGhostDontReadMessages() {
        loadConfig();
        return ghostMode || dontReadMessages;
    }

    public static boolean isGhostDontReadMessages(long dialogId) {
        return isGhostDontReadMessages(UserConfig.selectedAccount, dialogId);
    }

    public static boolean isGhostDontReadMessages(int account, long dialogId) {
        if (isManualMarkAsReadBypassed(dialogId)) {
            return false;
        }
        return isGhostDontReadMessages() && isGhostAppliesToDialog(account, dialogId);
    }

    public static boolean isGhostDontReadStories() {
        loadConfig();
        return ghostMode || dontReadStories;
    }

    public static boolean isGhostDontSendTyping() {
        loadConfig();
        return ghostMode || dontSendTyping;
    }

    public static boolean isGhostDontSendTyping(int account, long dialogId) {
        return isGhostDontSendTyping() && isGhostAppliesToDialog(account, dialogId);
    }

    public static boolean isGhostBlockReadMediaContents(int account, long dialogId) {
        loadConfig();
        if (!ghostBlockReadMediaContents) {
            return false;
        }
        return isGhostDontReadMessages(account, dialogId);
    }

    public static boolean isGhostDontSendOnline() {
        loadConfig();
        return ghostMode || dontSendOnline;
    }

    public static boolean isAllowRestrictedContentBypass() {
        loadConfig();
        return !isPlayBuild() && allowRestrictedContentBypass;
    }

    public static boolean isFreeChatTranslation() {
        loadConfig();
        return freeChatTranslation;
    }

    public static synchronized void setZeroTelemetry(boolean enabled) {
        loadConfig();
        if (preferences != null && preferences.getBoolean("telemetryPrev_hasSnapshot", false)) {
            preferences.edit()
                    .remove("telemetryPrev_hasSnapshot")
                    .remove("telemetryPrev_blockTelegramTelemetry")
                    .remove("telemetryPrev_disableFirebaseAnalytics")
                    .remove("telemetryPrev_blockSponsoredMessages")
                    .remove("telemetryPrev_stripUrlTrackers")
                    .apply();
        }
        blockTelegramTelemetry = enabled;
        disableFirebaseAnalytics = enabled;
        blockSponsoredMessages = !isPlayBuild() && enabled;
        stripUrlTrackers = enabled;
        zeroTelemetry = enabled;
        saveConfig();
        applyFirebaseAnalyticsPreference(ApplicationLoader.applicationContext);
    }

    public static synchronized void syncZeroTelemetryMasterState() {
        loadConfig();
        if (preferences != null && preferences.getBoolean("telemetryPrev_hasSnapshot", false)) {
            preferences.edit()
                    .remove("telemetryPrev_hasSnapshot")
                    .remove("telemetryPrev_blockTelegramTelemetry")
                    .remove("telemetryPrev_disableFirebaseAnalytics")
                    .remove("telemetryPrev_blockSponsoredMessages")
                    .remove("telemetryPrev_stripUrlTrackers")
                    .apply();
        }
        zeroTelemetry = blockTelegramTelemetry && disableFirebaseAnalytics && stripUrlTrackers && (isPlayBuild() || blockSponsoredMessages);
        saveConfig();
    }

    public static boolean areAllTelemetryBlockersEnabled() {
        loadConfig();
        return blockTelegramTelemetry && disableFirebaseAnalytics && stripUrlTrackers && (isPlayBuild() || blockSponsoredMessages);
    }

    public static boolean isBlockTelegramTelemetry() {
        loadConfig();
        return blockTelegramTelemetry;
    }

    public static boolean isDisableFirebaseAnalytics() {
        loadConfig();
        return disableFirebaseAnalytics;
    }

    public static boolean isBlockSponsoredMessages() {
        loadConfig();
        return !isPlayBuild() && blockSponsoredMessages;
    }

    public static boolean isStripUrlTrackers() {
        loadConfig();
        return stripUrlTrackers;
    }

    public static boolean isDisableFirebasePush() {
        loadConfig();
        return disableFirebasePush;
    }

    public static boolean isPersistentForegroundService() {
        loadConfig();
        return persistentForegroundService;
    }

    public static boolean isSmartBatteryOptimization() {
        loadConfig();
        return smartBatteryOptimization;
    }

    public static boolean isPerformanceAdvisorAlerts() {
        loadConfig();
        return performanceAdvisorAlerts;
    }

    public static void applyFirebaseAnalyticsPreference(Context context) {
        if (context == null) {
            return;
        }
        try {
            boolean enabled = !isDisableFirebaseAnalytics();
            com.google.firebase.analytics.FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(enabled);
        } catch (Throwable ignore) {
        }
    }

    public static void applyFirebasePushPreference() {
        try {
            boolean enabled = !isDisableFirebasePush();
            com.google.firebase.messaging.FirebaseMessaging.getInstance().setAutoInitEnabled(enabled);
        } catch (Throwable ignore) {
        }
    }

    public static synchronized int getGhostLocalReadMaxId(int currentAccount, long dialogId) {
        loadConfig();
        if (!isGhostDontReadMessages() || preferences == null) {
            return 0;
        }
        return preferences.getInt("ghost_read_max_" + currentAccount + "_" + dialogId, 0);
    }

    public static synchronized void setGhostLocalReadMaxId(int currentAccount, long dialogId, int maxId) {
        loadConfig();
        if (preferences == null || maxId <= 0 || maxId == Integer.MAX_VALUE) {
            return;
        }
        String key = "ghost_read_max_" + currentAccount + "_" + dialogId;
        int prev = preferences.getInt(key, 0);
        if (maxId > prev) {
            preferences.edit().putInt(key, maxId).apply();
        }
    }

    private static Set<Long> getOrLoadLocalPinned(int account) {
        if (loaded) {
            Set<Long> cached = localPinnedDialogsByAccount.get(account);
            if (cached != null) {
                return cached;
            }
        }
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> set = localPinnedDialogsByAccount.get(account);
            if (set != null) {
                return set;
            }
            Set<Long> parsed = new HashSet<>();
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                String key = "localPinnedDialogs_" + account;
                String raw;
                if (prefs.contains(key)) {
                    raw = prefs.getString(key, "");
                } else if (account == 0) {
                    raw = prefs.getString("localPinnedDialogs", "");
                } else {
                    raw = "";
                }
                if (!TextUtils.isEmpty(raw)) {
                    String[] parts = raw.split(",");
                    for (String p : parts) {
                        try {
                            parsed.add(Long.parseLong(p.trim()));
                        } catch (Exception ignore) {}
                    }
                }
            }
            Set<Long> snapshot = Collections.unmodifiableSet(parsed);
            localPinnedDialogsByAccount.put(account, snapshot);
            return snapshot;
        }
    }

    private static void saveLocalPinnedLocked(int account, Set<Long> set) {
        SharedPreferences prefs = preferences;
        if (prefs == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Long did : set) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(did);
        }
        SharedPreferences.Editor editor = prefs.edit().putString("localPinnedDialogs_" + account, sb.toString());
        if (account == 0) {
            editor.putString("localPinnedDialogs", sb.toString());
        }
        editor.apply();
    }

    public static boolean isLocallyPinned(int account, long dialogId) {
        if (!loaded) {
            loadConfig();
        }
        return unlimitedPinnedChats && getOrLoadLocalPinned(account).contains(dialogId);
    }

    public static boolean isLocallyPinned(long dialogId) {
        return isLocallyPinned(UserConfig.selectedAccount, dialogId);
    }

    public static void setLocallyPinned(int account, long dialogId, boolean pinned) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (DIALOG_SETS_LOCK) {
            Set<Long> current = getOrLoadLocalPinned(account);
            if (current.contains(dialogId) == pinned) {
                return;
            }
            HashSet<Long> updated = new HashSet<>(current);
            if (pinned) {
                updated.add(dialogId);
            } else {
                updated.remove(dialogId);
            }
            Set<Long> snapshot = Collections.unmodifiableSet(updated);
            localPinnedDialogsByAccount.put(account, snapshot);
            saveLocalPinnedLocked(account, snapshot);
        }
    }

    public static void setLocallyPinned(long dialogId, boolean pinned) {
        setLocallyPinned(UserConfig.selectedAccount, dialogId, pinned);
    }

    public static ArrayList<String> getSpoilerWordsList() {
        loadConfig();
        ArrayList<String> list = new ArrayList<>();
        if (TextUtils.isEmpty(spoilerWordsRaw)) {
            return list;
        }
        String[] parts = spoilerWordsRaw.split("[,\\n]");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        return list;
    }

    public static void applySpoilerFilterIfNeeded(CharSequence text, ArrayList<TLRPC.MessageEntity> entities) {
        KronoContentFilterManager.applySpoilerFilterIfNeeded(text, entities, 0L, false);
    }

    public static String getTabModeName() {
        loadConfig();
        switch (tabMode) {
            case TAB_MODE_ICON_TEXT:
                return LocaleController.getString(R.string.KronoTabModeIconTitle);
            case TAB_MODE_ICON:
                return LocaleController.getString(R.string.KronoTabModeIconOnly);
            case TAB_MODE_TEXT:
            default:
                return LocaleController.getString(R.string.KronoTabModeTitleOnly);
        }
    }

    public static String getTabStyleName() {
        loadConfig();
        switch (tabStyle) {
            case TAB_STYLE_ROUNDED:
                return LocaleController.getString(R.string.KronoTabStyleRounded);
            case TAB_STYLE_PILL:
                return LocaleController.getString(R.string.KronoTabStylePill);
            case TAB_STYLE_VKUI:
                return LocaleController.getString(R.string.KronoTabStyleVkui);
            case TAB_STYLE_TEXT_ONLY:
                return LocaleController.getString(R.string.KronoTabStyleTextOnly);
            case TAB_STYLE_DEFAULT:
            default:
                return LocaleController.getString(R.string.KronoDefault);
        }
    }

    public static String getSortUnreadFirstModeName() {
        loadConfig();
        switch (sortUnreadFirstMode) {
            case UNREAD_FIRST_ALL:
                return LocaleController.getString(R.string.KronoSortUnreadFirstAll);
            case UNREAD_FIRST_UNMUTED:
                return LocaleController.getString(R.string.KronoSortUnreadFirstUnmuted);
            case UNREAD_FIRST_OFF:
            default:
                return LocaleController.getString(R.string.KronoDisabled);
        }
    }

    public static String getSortUnreadFirstScopeName() {
        loadConfig();
        switch (sortUnreadFirstScope) {
            case UNREAD_FIRST_SCOPE_ALL_AND_FOLDERS:
                return LocaleController.getString(R.string.KronoSortUnreadFirstScopeAllAndFolders);
            case UNREAD_FIRST_SCOPE_FOLDERS:
            default:
                return LocaleController.getString(R.string.KronoSortUnreadFirstScopeFolders);
        }
    }

    public static String getFilterCustomIcon(int currentAccount, int filterId) {
        loadConfig();
        if (preferences == null) {
            return "";
        }
        return preferences.getString("filter_icon_" + currentAccount + "_" + filterId, "");
    }

    public static void setFilterCustomIcon(int currentAccount, int filterId, String emoticon) {
        loadConfig();
        if (preferences == null) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit();
        String key = "filter_icon_" + currentAccount + "_" + filterId;
        if (TextUtils.isEmpty(emoticon)) {
            editor.remove(key);
        } else {
            editor.putString(key, emoticon);
        }
        editor.apply();
    }

    public static String getUiStyleName() {
        loadConfig();
        switch (uiStyle) {
            case UI_STYLE_IOS:
                return LocaleController.getString(R.string.KronoUiStyleIos);
            case UI_STYLE_TELEGRAM_X:
                return LocaleController.getString(R.string.KronoUiStyleClassic);
            case UI_STYLE_MATERIAL_YOU:
            default:
                return LocaleController.getString(R.string.KronoUiStyleMaterial);
        }
    }

    public static boolean isMaterialYouStyle() {
        loadConfig();
        return uiStyle == UI_STYLE_MATERIAL_YOU;
    }

    public static boolean isIosStyle() {
        loadConfig();
        return uiStyle == UI_STYLE_IOS;
    }

    public static boolean isTelegramXStyle() {
        loadConfig();
        return uiStyle == UI_STYLE_TELEGRAM_X;
    }

    public static int getEffectiveSectionPaddingPx(int defaultPaddingPx) {
        loadConfig();
        switch (uiStyle) {
            case UI_STYLE_IOS:
                return defaultPaddingPx > 0 ? AndroidUtilities.dp(16) : 0;
            case UI_STYLE_TELEGRAM_X:
                return 0;
            case UI_STYLE_MATERIAL_YOU:
            default:
                return defaultPaddingPx > 0 ? AndroidUtilities.dp(12) : 0;
        }
    }

    public static float getEffectiveSectionRadiusPx(float defaultRadiusPx) {
        loadConfig();
        switch (uiStyle) {
            case UI_STYLE_IOS:
                return defaultRadiusPx > 0 ? AndroidUtilities.dp(12) : 0;
            case UI_STYLE_TELEGRAM_X:
                return 0;
            case UI_STYLE_MATERIAL_YOU:
            default:
                return defaultRadiusPx > 0 ? AndroidUtilities.dp(20) : 0;
        }
    }

    public static int getEffectiveSectionCardColor(int cardColor, int canvasBgColor) {
        loadConfig();
        if (uiStyle == UI_STYLE_TELEGRAM_X) {
            return cardColor;
        }
        int opaqueCard = cardColor | 0xFF000000;
        int opaqueBg = canvasBgColor | 0xFF000000;
        if (AndroidUtilities.getColorDistance(opaqueCard, opaqueBg) < 1200) {
            float lum = AndroidUtilities.computePerceivedBrightness(opaqueBg);
            if (lum < 0.25f) {
                int elevated = uiStyle == UI_STYLE_IOS ? 0xFF16161A : 0xFF14151B;
                return androidx.core.graphics.ColorUtils.blendARGB(opaqueCard, elevated, uiStyle == UI_STYLE_IOS ? 0.92f : 0.96f);
            } else if (lum > 0.85f) {
                return androidx.core.graphics.ColorUtils.blendARGB(opaqueCard, 0xFFF2F4F8, 0.55f);
            }
        }
        return cardColor;
    }

    public static int getEffectiveSectionStrokeColor(int cardColor, int canvasBgColor) {
        loadConfig();
        if (uiStyle == UI_STYLE_TELEGRAM_X) {
            return 0;
        }
        int opaqueBg = canvasBgColor | 0xFF000000;
        float lum = AndroidUtilities.computePerceivedBrightness(opaqueBg);
        if (lum < 0.25f) {
            return uiStyle == UI_STYLE_IOS ? 0x26FFFFFF : 0x1AFFFFFF;
        }
        return uiStyle == UI_STYLE_IOS ? 0x16000000 : 0x10000000;
    }

    public static int getDialogRowHeightDp(int defaultHeightDp) {
        loadConfig();
        if (defaultHeightDp != 70) {
            return defaultHeightDp;
        }
        switch (uiStyle) {
            case UI_STYLE_IOS:
                return 68;
            case UI_STYLE_TELEGRAM_X:
                return 64;
            case UI_STYLE_MATERIAL_YOU:
            default:
                return 74;
        }
    }

    public static int getDialogAvatarTopDp() {
        loadConfig();
        switch (uiStyle) {
            case UI_STYLE_IOS:
                return 8;
            case UI_STYLE_TELEGRAM_X:
                return 6;
            case UI_STYLE_MATERIAL_YOU:
            default:
                return 11;
        }
    }

    public static int getRecommendedBubbleRadius() {
        loadConfig();
        switch (uiStyle) {
            case UI_STYLE_TELEGRAM_X:
                return 10;
            case UI_STYLE_IOS:
                return 16;
            case UI_STYLE_MATERIAL_YOU:
            default:
                return 18;
        }
    }

    public static boolean isLiquidGlassSelected() {
        loadConfig();
        return glassMode == GLASS_MODE_LIQUID;
    }

    public static boolean isGlassOff() {
        loadConfig();
        return glassMode == GLASS_MODE_OFF;
    }

    public static boolean isGlassEnabledForSettingsBar() {
        loadConfig();
        return glassMode != GLASS_MODE_OFF && glassOnSettingsBar;
    }

    public static boolean isGlassEnabledForSearchBars() {
        loadConfig();
        return glassMode != GLASS_MODE_OFF && glassOnSearchBars;
    }

    public static boolean isGlassEnabledForBottomBar() {
        loadConfig();
        return glassMode != GLASS_MODE_OFF && glassOnBottomBar;
    }

    public static boolean isGlassEnabledForChatBars() {
        loadConfig();
        return glassMode != GLASS_MODE_OFF && glassOnChatBars;
    }

    public static int getGlassTogglesMask() {
        loadConfig();
        int mask = (glassMode & 0x3);
        if (glassOnSettingsBar) mask |= (1 << 2);
        if (glassOnSearchBars) mask |= (1 << 3);
        if (glassOnBottomBar) mask |= (1 << 4);
        if (glassOnChatBars) mask |= (1 << 5);
        mask |= ((uiStyle & 0x3) << 6);
        return mask;
    }

    public static int getActionBarGlassRadiusDp() {
        loadConfig();
        switch (uiStyle) {
            case UI_STYLE_IOS:
                return 19;
            case UI_STYLE_TELEGRAM_X:
                return 14;
            case UI_STYLE_MATERIAL_YOU:
            default:
                return 23;
        }
    }

    public static int getSearchFieldGlassRadiusDp() {
        loadConfig();
        switch (uiStyle) {
            case UI_STYLE_IOS:
                return 16;
            case UI_STYLE_TELEGRAM_X:
                return 12;
            case UI_STYLE_MATERIAL_YOU:
            default:
                return 22;
        }
    }

    public static String getGlassModeName() {
        loadConfig();
        switch (glassMode) {
            case GLASS_MODE_FROSTED:
                return LocaleController.getString(R.string.KronoGlassFrostedDesc);
            case GLASS_MODE_OFF:
                return LocaleController.getString(R.string.KronoGlassOff);
            case GLASS_MODE_LIQUID:
            default:
                if (android.os.Build.VERSION.SDK_INT < 33) {
                    return LocaleController.getString(R.string.KronoGlassLiquidSpecular);
                }
                return "Liquid Glass";
        }
    }

    public static String getVoiceTranscriptionModeName() {
        loadConfig();
        if (voiceTranscriptionMode == VOICE_TRANSCRIBE_MODE_LOCAL_ONLY) {
            return LocaleController.getString(R.string.KronoVoiceModeLocal);
        }
        return LocaleController.getString(R.string.KronoVoiceModeAuto);
    }

    public static String getVoiceTranscriptionLanguageName() {
        loadConfig();
        return KronoVoiceTranscriber.getLanguageDisplayName(voiceTranscriptionLanguage);
    }

    public static String getTranslationProviderName() {
        loadConfig();
        switch (translationProvider) {
            case TRANSLATE_PROVIDER_GOOGLE:
                return "Google Translate";
            case TRANSLATE_PROVIDER_YANDEX:
                return "Yandex Translate";
            case TRANSLATE_PROVIDER_LINGVA:
                return "Lingva Translate";
            case TRANSLATE_PROVIDER_TELEGRAM:
            default:
                return LocaleController.getString(R.string.KronoProviderTelegram);
        }
    }

    public static String getMessageSwipeActionName() {
        loadConfig();
        switch (messageSwipeAction) {
            case SWIPE_ACTION_EDIT_OR_REPLY:
                return LocaleController.getString(R.string.KronoMsgSwipeEditReply);
            case SWIPE_ACTION_SAVE:
                return LocaleController.getString(R.string.KronoMsgSwipeSave);
            case SWIPE_ACTION_TRANSLATE:
                return LocaleController.getString(R.string.KronoMsgSwipeTranslate);
            case SWIPE_ACTION_FORWARD:
                return LocaleController.getString(R.string.KronoMsgSwipeForward);
            case SWIPE_ACTION_COPY:
                return LocaleController.getString(R.string.KronoMsgSwipeCopy);
            case SWIPE_ACTION_DISABLED:
                return LocaleController.getString(R.string.KronoDisabled);
            case SWIPE_ACTION_REPLY:
            default:
                return LocaleController.getString(R.string.KronoMsgSwipeReply);
        }
    }

    public static String getMessageDoubleTapActionName() {
        loadConfig();
        switch (messageDoubleTapAction) {
            case DOUBLE_TAP_ACTION_REPLY:
                return LocaleController.getString(R.string.KronoMsgSwipeReply);
            case DOUBLE_TAP_ACTION_EDIT_OR_REPLY:
                return LocaleController.getString(R.string.KronoMsgSwipeEditReply);
            case DOUBLE_TAP_ACTION_SAVE:
                return LocaleController.getString(R.string.KronoMsgSwipeSave);
            case DOUBLE_TAP_ACTION_TRANSLATE:
                return LocaleController.getString(R.string.KronoMsgSwipeTranslate);
            case DOUBLE_TAP_ACTION_FORWARD:
                return LocaleController.getString(R.string.KronoMsgSwipeForward);
            case DOUBLE_TAP_ACTION_COPY:
                return LocaleController.getString(R.string.KronoMsgSwipeCopy);
            case DOUBLE_TAP_ACTION_NONE:
                return LocaleController.getString(R.string.KronoDisabled);
            case DOUBLE_TAP_ACTION_REACTION:
            default:
                return LocaleController.getString(R.string.KronoDoubleTapReaction);
        }
    }

    public static boolean canDeleteMessageFromCache(int currentAccount, MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return false;
        }
        if (msg.isSticker() || msg.isAnimatedSticker() || msg.isAnimatedEmoji()) {
            return false;
        }
        try {
            if (!TextUtils.isEmpty(msg.messageOwner.attachPath)) {
                File f = new File(msg.messageOwner.attachPath);
                if (f.exists() && f.isFile() && isInsideAppManagedStorage(f)) {
                    return true;
                }
            }
            File f = FileLoader.getInstance(currentAccount).getPathToMessage(msg.messageOwner);
            if (f != null && f.exists() && f.isFile()) {
                return true;
            }
            if (msg.getDocument() != null) {
                File docFile = FileLoader.getInstance(currentAccount).getPathToAttach(msg.getDocument(), true);
                if (docFile != null && docFile.exists() && docFile.isFile()) {
                    return true;
                }
            }
        } catch (Exception ignore) {}
        return false;
    }

    private static boolean isInsideAppManagedStorage(File file) {
        if (file == null) {
            return false;
        }
        try {
            String targetPath = file.getCanonicalPath();
            for (File dir : getClearableCacheDirs()) {
                if (dir == null) {
                    continue;
                }
                String dirPath = dir.getCanonicalPath();
                if (targetPath.startsWith(dirPath + File.separator)) {
                    return true;
                }
            }
            Context context = ApplicationLoader.applicationContext;
            if (context != null) {
                File filesDir = context.getFilesDir();
                if (filesDir != null) {
                    String filesPath = filesDir.getCanonicalPath();
                    if (targetPath.startsWith(filesPath + File.separator)) {
                        return true;
                    }
                }
                File extFilesDir = context.getExternalFilesDir(null);
                if (extFilesDir != null) {
                    String extFilesPath = extFilesDir.getCanonicalPath();
                    if (targetPath.startsWith(extFilesPath + File.separator)) {
                        return true;
                    }
                }
            }
        } catch (Exception ignore) {}
        return false;
    }

    public static long deleteSingleMessageFromCache(int currentAccount, MessageObject msg) {
        if (msg == null || msg.messageOwner == null) {
            return 0;
        }
        long freed = 0;
        try {
            File f1 = FileLoader.getInstance(currentAccount).getPathToMessage(msg.messageOwner);
            if (f1 != null && f1.exists() && f1.isFile() && isInsideAppManagedStorage(f1)) {
                long len = f1.length();
                if (f1.delete()) {
                    freed += len;
                }
            }
            if (msg.getDocument() != null) {
                File f2 = FileLoader.getInstance(currentAccount).getPathToAttach(msg.getDocument(), true);
                if (f2 != null && f2.exists() && f2.isFile() && isInsideAppManagedStorage(f2)) {
                    long len = f2.length();
                    if (f2.delete()) {
                        freed += len;
                    }
                }
                File f3 = FileLoader.getInstance(currentAccount).getPathToAttach(msg.getDocument(), false);
                if (f3 != null && f3.exists() && f3.isFile() && isInsideAppManagedStorage(f3)) {
                    long len = f3.length();
                    if (f3.delete()) {
                        freed += len;
                    }
                }
            }
            if (msg.messageOwner.media != null && msg.messageOwner.media.photo != null && msg.messageOwner.media.photo.sizes != null) {
                for (TLRPC.PhotoSize size : msg.messageOwner.media.photo.sizes) {
                    File pf = FileLoader.getInstance(currentAccount).getPathToAttach(size, true);
                    if (pf != null && pf.exists() && pf.isFile() && isInsideAppManagedStorage(pf)) {
                        long len = pf.length();
                        if (pf.delete()) {
                            freed += len;
                        }
                    }
                }
            }
            if (!TextUtils.isEmpty(msg.messageOwner.attachPath)) {
                File attach = new File(msg.messageOwner.attachPath);
                if (attach.exists() && attach.isFile() && isInsideAppManagedStorage(attach)) {
                    long len = attach.length();
                    if (attach.delete()) {
                        freed += len;
                    }
                    msg.messageOwner.attachPath = "";
                }
            }
            msg.mediaExists = false;
            msg.checkMediaExistance();
        } catch (Exception ignore) {}
        return freed;
    }

    public static long deleteMessageMediaFromCache(int currentAccount, MessageObject msg, MessageObject.GroupedMessages group) {
        long freed = 0;
        if (group != null && group.messages != null && !group.messages.isEmpty()) {
            for (int i = 0; i < group.messages.size(); i++) {
                freed += deleteSingleMessageFromCache(currentAccount, group.messages.get(i));
            }
        } else {
            freed += deleteSingleMessageFromCache(currentAccount, msg);
        }
        return freed;
    }

    private static List<File> getClearableCacheDirs() {
        ArrayList<File> dirs = new ArrayList<>();
        HashSet<String> seenPaths = new HashSet<>();
        try {
            File downloadsPub = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            String downloadsPath = downloadsPub != null ? downloadsPub.getAbsolutePath() : null;

            Context context = ApplicationLoader.applicationContext;
            if (context != null) {
                addCacheDirIfValid(dirs, seenPaths, context.getCacheDir(), downloadsPath);
                addCacheDirIfValid(dirs, seenPaths, context.getExternalCacheDir(), downloadsPath);
            }
            int[] cacheMediaDirs = new int[]{
                    FileLoader.MEDIA_DIR_CACHE,
                    FileLoader.MEDIA_DIR_IMAGE,
                    FileLoader.MEDIA_DIR_VIDEO,
                    FileLoader.MEDIA_DIR_AUDIO,
                    FileLoader.MEDIA_DIR_DOCUMENT,
                    FileLoader.MEDIA_DIR_STORIES
            };
            for (int dirType : cacheMediaDirs) {
                addCacheDirIfValid(dirs, seenPaths, FileLoader.checkDirectory(dirType), downloadsPath);
            }
        } catch (Exception ignore) {}
        return dirs;
    }

    private static void addCacheDirIfValid(List<File> dirs, Set<String> seenPaths, File dir, String downloadsPath) {
        if (dir == null || !dir.exists()) {
            return;
        }
        String path;
        try {
            path = dir.getCanonicalPath();
        } catch (Exception e) {
            path = dir.getAbsolutePath();
        }
        if (downloadsPath != null && path.startsWith(downloadsPath)) {
            return;
        }
        for (String existing : seenPaths) {
            if (path.equals(existing) || path.startsWith(existing + File.separator)) {
                return;
            }
        }
        seenPaths.add(path);
        dirs.add(dir);
    }

    public static long calculateCacheSize() {
        long total = 0;
        try {
            for (File dir : getClearableCacheDirs()) {
                total += getDirSize(dir);
            }
        } catch (Exception ignore) {}
        return total;
    }

    public static long clearCacheFilesSync() {
        long freed = 0;
        try {
            for (File dir : getClearableCacheDirs()) {
                freed += deleteDirContents(dir);
            }
        } catch (Exception ignore) {}
        return freed;
    }

    private static long getDirSize(File dir) {
        if (dir == null || !dir.exists()) {
            return 0;
        }
        long size = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) {
                    size += getDirSize(f);
                } else {
                    size += f.length();
                }
            }
        }
        return size;
    }

    private static long deleteDirContents(File dir) {
        if (dir == null || !dir.exists()) {
            return 0;
        }
        long freed = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) {
                    freed += deleteDirContents(f);
                } else {
                    long len = f.length();
                    if (f.delete()) {
                        freed += len;
                    }
                }
            }
        }
        return freed;
    }

    public static String translateTextSync(String text, String toLang) {
        return KronoTranslateManager.translateTextSync(text, toLang);
    }

    public static String translateTextSync(String text, String fromLang, String toLang) {
        return KronoTranslateManager.translateTextSync(text, fromLang, toLang);
    }

    public static void translateWithSelectedEngine(String text, boolean isUrlEncoded, String fromLng, String toLng, Utilities.Callback2<String, Boolean> done) {
        KronoTranslateManager.translateWithSelectedEngine(text, isUrlEncoded, fromLng, toLng, done);
    }

    // ==================== AI Assistant Config ====================

    public static String getDefaultAiBaseUrl(int preset) {
        switch (preset) {
            case AI_PROVIDER_GEMINI:
                return "https://generativelanguage.googleapis.com/v1beta/openai";
            case AI_PROVIDER_OPENROUTER:
                return "https://openrouter.ai/api/v1";
            case AI_PROVIDER_MISTRAL:
                return "https://api.mistral.ai/v1";
            case AI_PROVIDER_LOCAL:
                return "http://127.0.0.1:11434/v1";
            case AI_PROVIDER_CUSTOM:
            case AI_PROVIDER_ON_DEVICE:
                return "";
            case AI_PROVIDER_GROQ:
            default:
                return "https://api.groq.com/openai/v1";
        }
    }

    public static String getDefaultAiModel(int preset) {
        switch (preset) {
            case AI_PROVIDER_GEMINI:
                return "gemini-3.5-flash-lite";
            case AI_PROVIDER_OPENROUTER:
                return "openrouter/free";
            case AI_PROVIDER_MISTRAL:
                return "mistral-small-latest";
            case AI_PROVIDER_LOCAL:
                return "llama3.2";
            case AI_PROVIDER_ON_DEVICE:
                return "smollm2-135m-q8";
            case AI_PROVIDER_CUSTOM:
                return "";
            case AI_PROVIDER_GROQ:
            default:
                return "openai/gpt-oss-20b";
        }
    }

    public static String[] getPresetAiSuggestedModels(int preset) {
        switch (preset) {
            case AI_PROVIDER_GEMINI:
                return new String[]{"gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.8-flash"};
            case AI_PROVIDER_OPENROUTER:
                return new String[]{"openrouter/free", "google/gemma-4-31b-it:free", "google/gemma-4-26b-a4b-it:free", "nvidia/nemotron-3.5-lightning:free"};
            case AI_PROVIDER_MISTRAL:
                return new String[]{"mistral-small-latest", "ministral-8b-latest", "mistral-medium-latest"};
            case AI_PROVIDER_LOCAL:
                return new String[]{"llama3.2", "qwen2.5:7b", "gemma3:4b", "mistral", "deepseek-r1:8b"};
            case AI_PROVIDER_ON_DEVICE:
                return new String[]{"smollm2-135m-q8", "smollm2-360m-q4km", "qwen2.5-0.5b-q4km"};
            case AI_PROVIDER_CUSTOM:
                return new String[0];
            case AI_PROVIDER_GROQ:
            default:
                return new String[]{"openai/gpt-oss-20b", "openai/gpt-oss-120b", "llama-3.1-8b-instant", "llama-3.3-70b-versatile"};
        }
    }

    public static String stripAiModelPrefix(int preset, String model) {
        if (model == null) {
            return "";
        }
        String trimmed = model.trim();
        if (preset == AI_PROVIDER_GEMINI && trimmed.startsWith("models/")) {
            trimmed = trimmed.substring("models/".length()).trim();
        }
        return trimmed;
    }

    public static String normalizeAiModelId(int preset, String model) {
        String trimmed = stripAiModelPrefix(preset, model);
        if (TextUtils.isEmpty(trimmed)) {
            return "";
        }
        String lower = trimmed.toLowerCase(java.util.Locale.US);
        if (preset == AI_PROVIDER_GROQ && "gemma2-9b-it".equals(lower)) {
            return getDefaultAiModel(AI_PROVIDER_GROQ);
        }
        if (preset == AI_PROVIDER_GEMINI && (
                lower.startsWith("gemini-2.5-")
                        || lower.startsWith("gemini-2.0-")
                        || lower.startsWith("gemini-1.5-")
                        || lower.startsWith("gemini-1.0-")
        )) {
            return getDefaultAiModel(AI_PROVIDER_GEMINI);
        }
        if (preset == AI_PROVIDER_MISTRAL && "open-mistral-nemo".equals(lower)) {
            return getDefaultAiModel(AI_PROVIDER_MISTRAL);
        }
        return trimmed;
    }

    public static boolean isAiProviderLocal(int preset) {
        return preset == AI_PROVIDER_LOCAL || preset == AI_PROVIDER_ON_DEVICE;
    }

    public static boolean isAiProviderApiKeyRequired(int preset) {
        return preset != AI_PROVIDER_LOCAL && preset != AI_PROVIDER_CUSTOM && preset != AI_PROVIDER_ON_DEVICE;
    }

    public static String getAiProviderName(int preset) {
        switch (preset) {
            case AI_PROVIDER_GEMINI:
                return LocaleController.getString(R.string.KronoAiProviderGemini);
            case AI_PROVIDER_OPENROUTER:
                return LocaleController.getString(R.string.KronoAiProviderOpenRouter);
            case AI_PROVIDER_MISTRAL:
                return LocaleController.getString(R.string.KronoAiProviderMistral);
            case AI_PROVIDER_LOCAL:
                return LocaleController.getString(R.string.KronoAiProviderLocal);
            case AI_PROVIDER_CUSTOM:
                return LocaleController.getString(R.string.KronoAiProviderCustom);
            case AI_PROVIDER_ON_DEVICE:
                return LocaleController.getString(R.string.KronoAiProviderOnDevice);
            case AI_PROVIDER_GROQ:
            default:
                return LocaleController.getString(R.string.KronoAiProviderGroq);
        }
    }

    public static String getAiProviderName() {
        loadConfig();
        return getAiProviderName(aiProviderPreset);
    }

    public static synchronized void setAiAssistantEnabled(boolean enabled) {
        loadConfig();
        aiAssistantEnabled = enabled;
        saveConfig();
    }

    public static boolean isAiAssistantEnabled() {
        loadConfig();
        return aiAssistantEnabled;
    }

    public static synchronized void setAiProviderPreset(int preset) {
        loadConfig();
        if (preset < AI_PROVIDER_GROQ || preset > AI_PROVIDER_ON_DEVICE) {
            preset = AI_PROVIDER_GROQ;
        }
        aiProviderPreset = preset;
        if (preferences != null) {
            String savedUrl = preferences.getString("aiBaseUrl_" + preset, "");
            aiBaseUrl = !TextUtils.isEmpty(savedUrl) ? savedUrl : getDefaultAiBaseUrl(preset);
            String savedModel = normalizeAiModelId(preset, preferences.getString("aiModel_" + preset, ""));
            aiModel = !TextUtils.isEmpty(savedModel) ? savedModel : getDefaultAiModel(preset);
        } else {
            aiBaseUrl = getDefaultAiBaseUrl(preset);
            aiModel = getDefaultAiModel(preset);
        }
        saveConfig();
    }

    public static synchronized void setAiBaseUrl(String url) {
        loadConfig();
        String trimmed = url != null ? url.trim() : "";
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        aiBaseUrl = trimmed;
        if (preferences != null) {
            preferences.edit().putString("aiBaseUrl_" + aiProviderPreset, aiBaseUrl).apply();
        }
        saveConfig();
    }

    public static String getEffectiveAiBaseUrl() {
        loadConfig();
        String u = !TextUtils.isEmpty(aiBaseUrl) ? aiBaseUrl.trim() : getDefaultAiBaseUrl(aiProviderPreset);
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    public static synchronized void setAiModel(String model) {
        loadConfig();
        aiModel = normalizeAiModelId(aiProviderPreset, model);
        if (preferences != null) {
            preferences.edit().putString("aiModel_" + aiProviderPreset, aiModel).apply();
        }
        saveConfig();
    }

    public static String getEffectiveAiModel() {
        loadConfig();
        String normalized = normalizeAiModelId(aiProviderPreset, aiModel);
        return !TextUtils.isEmpty(normalized) ? normalized : getDefaultAiModel(aiProviderPreset);
    }

    private static final String AI_KEYSTORE_PROVIDER = "AndroidKeyStore";
    private static final String AI_KEYSTORE_ALIAS = "krono_ai_api_key_v1";
    private static final String AI_KEYSTORE_ALIAS_V2_PREFIX = "krono_ai_api_key_v2_";
    private static final String AI_KEY_ENC_PREFIX = "enc_v1$";
    private static final String AI_KEY_ENC_V2_PREFIX = "enc_v2$";

    private static SecretKey getOrCreateAiSecretKey(String alias, boolean forceRegenerate) throws Exception {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return null;
        }
        KeyStore ks = KeyStore.getInstance(AI_KEYSTORE_PROVIDER);
        ks.load(null);
        if (forceRegenerate) {
            try {
                if (ks.containsAlias(alias)) {
                    ks.deleteEntry(alias);
                }
            } catch (Throwable ignore) {
            }
        } else {
            KeyStore.Entry existing = ks.getEntry(alias, null);
            if (existing instanceof KeyStore.SecretKeyEntry) {
                SecretKey key = ((KeyStore.SecretKeyEntry) existing).getSecretKey();
                if (key != null) {
                    return key;
                }
            }
        }
        KeyGenerator keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, AI_KEYSTORE_PROVIDER);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        keyGen.init(spec);
        return keyGen.generateKey();
    }

    private static String encryptAiApiKeyOnce(int preset, String plaintext, boolean forceRegenerate) throws Exception {
        String alias = AI_KEYSTORE_ALIAS_V2_PREFIX + preset;
        SecretKey secretKey = getOrCreateAiSecretKey(alias, forceRegenerate);
        if (secretKey == null) {
            return null;
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey);
        byte[] iv = cipher.getIV();
        byte[] cipherBytes = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        if (iv == null || iv.length == 0 || iv.length > 64) {
            return null;
        }
        byte[] combined = new byte[1 + iv.length + cipherBytes.length];
        combined[0] = (byte) iv.length;
        System.arraycopy(iv, 0, combined, 1, iv.length);
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.length, cipherBytes.length);
        return AI_KEY_ENC_V2_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private static String encryptAiApiKey(int preset, String plaintext) {
        if (TextUtils.isEmpty(plaintext)) {
            return "";
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return plaintext;
        }
        try {
            String encrypted = encryptAiApiKeyOnce(preset, plaintext, false);
            if (!TextUtils.isEmpty(encrypted)) {
                return encrypted;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // Retry once by regenerating ONLY this provider's isolated Keystore alias.
        try {
            String encrypted = encryptAiApiKeyOnce(preset, plaintext, true);
            if (!TextUtils.isEmpty(encrypted)) {
                return encrypted;
            }
        } catch (Throwable retryErr) {
            FileLog.e(retryErr);
        }
        // Fail closed on API 23+: never silently persist API keys in plaintext.
        return null;
    }

    private static String decryptAiApiKey(int preset, String stored) {
        if (TextUtils.isEmpty(stored)) {
            return "";
        }
        final String prefix;
        final String alias;
        if (stored.startsWith(AI_KEY_ENC_V2_PREFIX)) {
            prefix = AI_KEY_ENC_V2_PREFIX;
            alias = AI_KEYSTORE_ALIAS_V2_PREFIX + preset;
        } else if (stored.startsWith(AI_KEY_ENC_PREFIX)) {
            prefix = AI_KEY_ENC_PREFIX;
            alias = AI_KEYSTORE_ALIAS;
        } else {
            return stored.trim();
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return "";
        }
        try {
            byte[] combined = Base64.decode(stored.substring(prefix.length()), Base64.NO_WRAP);
            if (combined == null || combined.length < 14) {
                return "";
            }
            int ivLen = combined[0] & 0xFF;
            if (ivLen < 12 || ivLen > 64 || combined.length <= 1 + ivLen) {
                return "";
            }
            byte[] iv = new byte[ivLen];
            System.arraycopy(combined, 1, iv, 0, ivLen);
            int ctLen = combined.length - 1 - ivLen;
            byte[] cipherBytes = new byte[ctLen];
            System.arraycopy(combined, 1 + ivLen, cipherBytes, 0, ctLen);

            KeyStore ks = KeyStore.getInstance(AI_KEYSTORE_PROVIDER);
            ks.load(null);
            KeyStore.Entry entry = ks.getEntry(alias, null);
            if (!(entry instanceof KeyStore.SecretKeyEntry)) {
                return "";
            }
            SecretKey secretKey = ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            if (secretKey == null) {
                return "";
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(128, iv));
            byte[] plainBytes = cipher.doFinal(cipherBytes);
            return new String(plainBytes, StandardCharsets.UTF_8).trim();
        } catch (Throwable e) {
            FileLog.e(e);
            return "";
        }
    }

    private static boolean hasAnyPerPresetAiApiKeyLocked() {
        if (preferences == null) {
            return false;
        }
        for (int p = AI_PROVIDER_GROQ; p <= AI_PROVIDER_ON_DEVICE; p++) {
            if (!TextUtils.isEmpty(preferences.getString("aiApiKey_" + p, ""))) {
                return true;
            }
        }
        return false;
    }

    public static String getAiApiKey() {
        return getAiApiKey(aiProviderPreset);
    }

    public static String getAiApiKey(int preset) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (AI_KEY_LOCK) {
            SharedPreferences prefs = preferences;
            if (prefs == null) {
                return "";
            }
            boolean fromLegacyKey = false;
            String stored = prefs.getString("aiApiKey_" + preset, "");
            // Only migrate legacy unscoped "aiApiKey" if no provider-scoped key has been stored yet
            // and the caller is requesting the currently active preset (prevents leaking keys across providers).
            if (TextUtils.isEmpty(stored) && preset == aiProviderPreset && !hasAnyPerPresetAiApiKeyLocked()) {
                stored = prefs.getString("aiApiKey", "");
                fromLegacyKey = !TextUtils.isEmpty(stored);
            }
            if (TextUtils.isEmpty(stored)) {
                return "";
            }
            if (stored.startsWith(AI_KEY_ENC_V2_PREFIX) || stored.startsWith(AI_KEY_ENC_PREFIX)) {
                return decryptAiApiKey(preset, stored);
            }
            String plain = stored.trim();
            if (!TextUtils.isEmpty(plain) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                String encrypted = encryptAiApiKey(preset, plain);
                if (!TextUtils.isEmpty(encrypted) && encrypted.startsWith(AI_KEY_ENC_V2_PREFIX)) {
                    SharedPreferences.Editor editor = prefs.edit().putString("aiApiKey_" + preset, encrypted);
                    if (fromLegacyKey) {
                        editor.remove("aiApiKey");
                    }
                    editor.apply();
                }
            }
            return plain;
        }
    }

    public static boolean setAiApiKey(String apiKey) {
        if (!loaded) {
            loadConfig();
        }
        synchronized (AI_KEY_LOCK) {
            String trimmed = apiKey != null ? apiKey.trim() : "";
            SharedPreferences prefs = preferences;
            if (prefs != null) {
                int activePreset = aiProviderPreset;
                SharedPreferences.Editor editor = prefs.edit();
                if (TextUtils.isEmpty(trimmed)) {
                    editor.remove("aiApiKey_" + activePreset);
                    editor.remove("aiApiKey");
                    editor.apply();
                    return true;
                } else {
                    String encrypted = encryptAiApiKey(activePreset, trimmed);
                    if (TextUtils.isEmpty(encrypted)) {
                        return false;
                    }
                    editor.putString("aiApiKey_" + activePreset, encrypted);
                    editor.remove("aiApiKey");
                    editor.apply();
                    return true;
                }
            }
            return false;
        }
    }

    public static String getMaskedAiApiKey() {
        String key = getAiApiKey();
        if (TextUtils.isEmpty(key)) {
            return LocaleController.getString(isAiProviderApiKeyRequired(aiProviderPreset)
                    ? R.string.KronoAiApiKeyNotSet
                    : R.string.KronoAiApiKeyOptional);
        }
        if (key.length() <= 8) {
            return "••••••";
        }
        return key.substring(0, 4) + "••••" + key.substring(key.length() - 4);
    }

    public static synchronized void setAiResponseLanguage(String lang) {
        loadConfig();
        aiResponseLanguage = !TextUtils.isEmpty(lang) ? lang.trim() : "auto";
        saveConfig();
    }

    public static String getAiResponseLanguageName() {
        loadConfig();
        if (TextUtils.isEmpty(aiResponseLanguage) || "auto".equalsIgnoreCase(aiResponseLanguage)) {
            return LocaleController.getString(R.string.KronoAiLangAuto);
        }
        try {
            Locale appLocale = LocaleController.getInstance().getCurrentLocale();
            if (appLocale == null) {
                appLocale = Locale.getDefault();
            }
            Locale loc = Locale.forLanguageTag(aiResponseLanguage);
            String display = loc.getDisplayLanguage(appLocale);
            if (!TextUtils.isEmpty(display)) {
                return display.substring(0, 1).toUpperCase(appLocale) + display.substring(1);
            }
        } catch (Throwable ignore) {
        }
        return aiResponseLanguage.toUpperCase(Locale.US);
    }

    public static synchronized void setAiSummaryMaxMessages(int maxMessages) {
        loadConfig();
        if (maxMessages != AI_SUMMARY_ALL_UNREAD && maxMessages != 20 && maxMessages != 50 && maxMessages != 100) {
            maxMessages = 50;
        }
        aiSummaryMaxMessages = maxMessages;
        saveConfig();
    }

    public static String getAiSummaryMaxMessagesLabel() {
        loadConfig();
        if (aiSummaryMaxMessages == AI_SUMMARY_ALL_UNREAD) {
            return LocaleController.getString(R.string.KronoAiSummaryAllUnread);
        }
        return LocaleController.formatString(R.string.KronoAiSummaryCountValue, aiSummaryMaxMessages);
    }

    public static synchronized void setAiTemperatureMode(int mode) {
        loadConfig();
        if (mode < AI_TEMP_PRECISE || mode > AI_TEMP_CREATIVE) {
            mode = AI_TEMP_BALANCED;
        }
        aiTemperatureMode = mode;
        saveConfig();
    }

    public static double getAiTemperatureValue() {
        loadConfig();
        switch (aiTemperatureMode) {
            case AI_TEMP_PRECISE:
                return 0.2;
            case AI_TEMP_CREATIVE:
                return 0.9;
            case AI_TEMP_BALANCED:
            default:
                return 0.6;
        }
    }

    public static String getAiTemperatureModeName() {
        loadConfig();
        switch (aiTemperatureMode) {
            case AI_TEMP_PRECISE:
                return LocaleController.getString(R.string.KronoAiTempPrecise);
            case AI_TEMP_CREATIVE:
                return LocaleController.getString(R.string.KronoAiTempCreative);
            case AI_TEMP_BALANCED:
            default:
                return LocaleController.getString(R.string.KronoAiTempBalanced);
        }
    }

    public static synchronized void setAiBlockInPrivateChats(boolean enabled) {
        loadConfig();
        aiBlockInPrivateChats = enabled;
        saveConfig();
    }

    public static synchronized void setAiAnonymizeSenders(boolean enabled) {
        loadConfig();
        aiAnonymizeSenders = enabled;
        saveConfig();
    }

    public static synchronized ArrayList<KronoAiPrompt> getAiCustomPrompts() {
        loadConfig();
        return KronoAiPrompt.parseList(aiCustomPromptsJson);
    }

    public static synchronized void saveAiCustomPrompts(List<KronoAiPrompt> prompts) {
        loadConfig();
        aiCustomPromptsJson = KronoAiPrompt.serializeList(prompts);
        saveConfig();
    }

    // Phase 3 Helpers: Quick Shortcuts, Chat Bar, Emoji Packs, Sticker Size & Camera2
    public static synchronized void setQuickShortcuts(boolean ghost, boolean vault, boolean downloads, boolean proxy, boolean settings) {
        loadConfig();
        quickShortcutGhost = ghost;
        quickShortcutVault = vault;
        quickShortcutDownloads = downloads;
        quickShortcutProxy = proxy;
        quickShortcutSettings = settings;
        saveConfig();
    }

    public static int getEnabledQuickShortcutsCount() {
        loadConfig();
        int count = 0;
        if (quickShortcutGhost) count++;
        if (quickShortcutVault) count++;
        if (quickShortcutDownloads) count++;
        if (quickShortcutProxy) count++;
        if (quickShortcutSettings) count++;
        return count;
    }

    public static synchronized void setHiddenChatButtons(boolean gift, boolean bot, boolean emoji, boolean attach, boolean voiceVideo) {
        loadConfig();
        hideChatGiftButton = gift;
        hideChatBotButton = bot;
        hideChatEmojiButton = emoji;
        hideChatAttachButton = attach;
        hideChatVoiceVideoButton = voiceVideo;
        saveConfig();
    }

    public static int getHiddenChatButtonsCount() {
        loadConfig();
        int count = 0;
        if (hideChatGiftButton) count++;
        if (hideChatBotButton) count++;
        if (hideChatEmojiButton) count++;
        if (hideChatAttachButton) count++;
        if (hideChatVoiceVideoButton) count++;
        return count;
    }

    public static synchronized void setChatTypingActionButtonMode(int mode) {
        loadConfig();
        if (mode < CHAT_TYPING_BTN_HIDE || mode > CHAT_TYPING_BTN_MENU) {
            mode = CHAT_TYPING_BTN_MENU;
        }
        chatTypingActionButtonMode = mode;
        saveConfig();
    }

    public static String getChatTypingActionButtonModeName() {
        loadConfig();
        if (chatTypingActionButtonMode == CHAT_TYPING_BTN_ATTACH) {
            return LocaleController.getString(R.string.KronoTypingBtnModeAttach);
        } else if (chatTypingActionButtonMode == CHAT_TYPING_BTN_HIDE) {
            return LocaleController.getString(R.string.KronoTypingBtnModeHide);
        }
        return LocaleController.getString(R.string.KronoTypingBtnModeMenu);
    }

    public static synchronized void setEmojiPackStyle(int style) {
        loadConfig();
        if (style < KronoEmojiManager.PACK_DEFAULT || style > KronoEmojiManager.PACK_OPENMOJI) {
            style = KronoEmojiManager.PACK_DEFAULT;
        }
        emojiPackStyle = style;
        saveConfig();
    }

    public static synchronized void setStickerSizeScale(int percent) {
        loadConfig();
        if (percent < 50) percent = 50;
        if (percent > 100) percent = 100;
        stickerSizeScale = percent;
        saveConfig();
    }

    public static float getStickerSizeScaleFloat() {
        int pct = stickerSizeScale;
        if (pct < 50) pct = 50;
        if (pct > 100) pct = 100;
        return pct / 100f;
    }

    public static synchronized void setRoundVideoDefaultCamera(int mode) {
        loadConfig();
        if (mode < ROUND_CAMERA_FRONT || mode > ROUND_CAMERA_REMEMBER) {
            mode = ROUND_CAMERA_FRONT;
        }
        roundVideoDefaultCamera = mode;
        saveConfig();
    }

    public static synchronized void setRoundVideoLastFront(boolean front) {
        loadConfig();
        if (roundVideoLastFront == front) {
            return;
        }
        roundVideoLastFront = front;
        saveConfig();
    }

    public static boolean getInitialRoundVideoFront() {
        loadConfig();
        switch (roundVideoDefaultCamera) {
            case ROUND_CAMERA_REAR:
                return false;
            case ROUND_CAMERA_REMEMBER:
                return roundVideoLastFront;
            case ROUND_CAMERA_FRONT:
            default:
                return true;
        }
    }

    public static String getRoundVideoDefaultCameraName() {
        loadConfig();
        switch (roundVideoDefaultCamera) {
            case ROUND_CAMERA_REAR:
                return LocaleController.getString(R.string.KronoCameraDefaultRear);
            case ROUND_CAMERA_REMEMBER:
                return LocaleController.getString(R.string.KronoCameraDefaultRemember);
            case ROUND_CAMERA_FRONT:
            default:
                return LocaleController.getString(R.string.KronoCameraDefaultFront);
        }
    }

    public static synchronized void setCameraPreferWideAngle(boolean enabled) {
        loadConfig();
        cameraPreferWideAngle = enabled;
        saveConfig();
    }

    public static synchronized void setCameraVideoStabilization(boolean enabled) {
        loadConfig();
        cameraVideoStabilization = enabled;
        saveConfig();
    }

    public static synchronized void setPhotoCompressionPreset(int preset) {
        loadConfig();
        if (preset < PHOTO_QUALITY_STANDARD || preset > PHOTO_QUALITY_MAX) {
            preset = PHOTO_QUALITY_STANDARD;
        }
        photoCompressionPreset = preset;
        saveConfig();
    }

    public static int getPhotoCompressionMaxSide() {
        switch (photoCompressionPreset) {
            case PHOTO_QUALITY_HIGH:
                return 2048;
            case PHOTO_QUALITY_MAX:
                return 2560;
            case PHOTO_QUALITY_STANDARD:
            default:
                return 1280;
        }
    }

    public static int getPhotoCompressionQuality() {
        switch (photoCompressionPreset) {
            case PHOTO_QUALITY_HIGH:
                return 88;
            case PHOTO_QUALITY_MAX:
                return 95;
            case PHOTO_QUALITY_STANDARD:
            default:
                return 80;
        }
    }

    public static String getPhotoCompressionPresetName() {
        loadConfig();
        switch (photoCompressionPreset) {
            case PHOTO_QUALITY_HIGH:
                return LocaleController.getString(R.string.KronoPhotoQualityHigh);
            case PHOTO_QUALITY_MAX:
                return LocaleController.getString(R.string.KronoPhotoQualityMax);
            case PHOTO_QUALITY_STANDARD:
            default:
                return LocaleController.getString(R.string.KronoPhotoQualityStandard);
        }
    }
}


