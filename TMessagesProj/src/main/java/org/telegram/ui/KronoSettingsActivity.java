package org.telegram.ui;

import org.telegram.tlgen.*;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.FolderSyncLogger;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.KronoAiManager;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.KronoLocalAiDiscovery;
import org.telegram.messenger.KronoLocalModelManager;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.NotificationsController;
import org.telegram.messenger.NotificationsService;
import org.telegram.messenger.PushListenerController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EmojiThemes;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class KronoSettingsActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    public static final int SECTION_MAIN = 0;
    public static final int SECTION_PRIVACY = 1;
    public static final int SECTION_APPEARANCE = 2;
    public static final int SECTION_CHATS = 3;
    public static final int SECTION_AI = 4;
    public static final int SECTION_NOTIFICATIONS = 5;

    private final int currentSection;
    private final boolean privacyPreAuthorized;
    private boolean privacySectionUnlocked;
    private boolean privacyAuthInFlight;
    private RecyclerListView listView;
    private ListAdapter listAdapter;
    private RecyclerListView searchListView;
    private ProfileActivity.SearchAdapter searchAdapter;
    private TextView searchEmptyView;
    private ActionBarMenuItem searchItem;
    private boolean isSearching;

    private String pendingScrollRowKey;
    private boolean pendingScrollExecuted;
    private Runnable pendingScrollFallbackRunnable;

    private int rowCount;

    // Main section rows
    private int highDrainAlertRow = -1;
    private int highDrainAlertDividerRow = -1;
    private int categoriesHeaderRow = -1;
    private int privacyCategoryRow = -1;
    private int appearanceCategoryRow = -1;
    private int chatsCategoryRow = -1;
    private int aiCategoryRow = -1;
    private int notificationsCategoryRow = -1;
    private int shieldCategoryRow = -1;
    private int performanceAdvisorCategoryRow = -1;
    private int rulesCategoryRow = -1;
    private int backupCategoryRow = -1;
    private org.telegram.messenger.KronoPerformanceAdvisor.AdvisorReport mainPerfReport;
    private int updatesDividerRow = -1;
    private int updatesHeaderRow = -1;
    private int checkUpdatesNowRow = -1;
    private int autoCheckUpdatesRow = -1;
    private int autoCheckIntervalRow = -1;
    private int privacyPolicyRow = -1;
    private int updatesInfoRow = -1;

    // Privacy section rows
    private int ghostHeaderRow = -1;
    private int ghostMasterRow = -1;
    private int ghostDontReadMessagesRow = -1;
    private int ghostDontReadStoriesRow = -1;
    private int ghostDontSendTypingRow = -1;
    private int ghostDontSendOnlineRow = -1;
    private int ghostBlockReadMediaContentsRow = -1;
    private int ghostReadOnReplyRow = -1;
    private int ghostForceOfflineAfterSendRow = -1;
    private int ghostExceptionsModeRow = -1;
    private int ghostExceptionsManageRow = -1;
    private int ghostInfoRow = -1;
    private int hiddenVaultHeaderRow = -1;
    private int hiddenVaultOpenRow = -1;
    private int hiddenVaultLockMethodRow = -1;
    private int hiddenDecoyPasscodeRow = -1;
    private int hiddenPanicPasscodeRow = -1;
    private int hiddenPanicActionRow = -1;
    private int hiddenVaultBiometricRow = -1;
    private int hiddenVaultMuteNotifRow = -1;
    private int hiddenVaultHideFolderChatsRow = -1;
    private int hiddenVaultAutoLockRow = -1;
    private int lockPrivacySettingsRow = -1;
    private int hiddenVaultInfoRow = -1;
    private int privacyExtraHeaderRow = -1;
    private int publicPrivacyModeRow = -1;
    private int hidePhoneNumberRow = -1;
    private int hideChatListNamesRow = -1;
    private int blockSecretChatsRow = -1;
    private int antiDeleteMessagesRow = -1;
    private int antiDeleteExcludeChannelsRow = -1;
    private int antiDeleteMediaPrefetchRow = -1;
    private int antiDeleteMediaPrefetchOptionsRow = -1;
    private int antiDeleteAutoCleanRow = -1;
    private int antiDeleteArchiveRow = -1;
    private int saveEditHistoryRow = -1;
    private int confirmBeforeCallRow = -1;
    private int unlimitedViewOnceRow = -1;
    private int viewOnceAllowSaveRow = -1;
    private int allowRestrictedContentBypassRow = -1;
    private int privacyExtraInfoRow = -1;
    private int telemetryHeaderRow = -1;
    private int zeroTelemetryRow = -1;
    private int blockTelegramTelemetryRow = -1;
    private int disableFirebaseAnalyticsRow = -1;
    private int blockSponsoredMessagesRow = -1;
    private int stripUrlTrackersRow = -1;
    private int disableFirebasePushRow = -1;
    private int telemetryInfoRow = -1;

    // Appearance section rows
    private int themeHeaderRow = -1;
    private int openThemesRow = -1;
    private int themeEditorRow = -1;
    private int monetThemeRow = -1;
    private int monetCustomAccentRow = -1;
    private int uiStyleRow = -1;
    private int glassModeRow = -1;
    private int glassSettingsBarRow = -1;
    private int glassSearchBarsRow = -1;
    private int glassBottomBarRow = -1;
    private int glassChatBarsRow = -1;
    private int disableTitleMarqueeRow = -1;
    private int smoothSplashAnimationRow = -1;
    private int performanceClassRow = -1;
    private int emojiPackRow = -1;
    private int stickerSizeRow = -1;
    private int quickShortcutsRow = -1;
    private int chatInputButtonsRow = -1;
    private int chatTypingActionButtonRow = -1;
    private int hideContactsTabRow = -1;
    private int hideNewsTabRow = -1;
    private int hideStoriesRow = -1;
    private int hideStoriesFabRow = -1;
    private int hideComposeFabRow = -1;
    private int hideEmojiStatusesRow = -1;
    private int showIdAndDcRow = -1;
    private int themeInfoRow = -1;

    // Chats, Folders & Storage section rows
    private int tabsHeaderRow = -1;
    private int tabModeRow = -1;
    private int tabStyleRow = -1;
    private int tabStyleStrokeRow = -1;
    private int hideTabsCountersRow = -1;
    private int folderNameInHeaderRow = -1;
    private int disableTabsSwipeRow = -1;
    private int infiniteFolderScrollRow = -1;
    private int showFavoritesFolderRow = -1;
    private int showUnreadFolderRow = -1;
    private int hideAllChatsTabRow = -1;
    private int sortUnreadFirstModeRow = -1;
    private int sortUnreadFirstScopeRow = -1;
    private int autoSendFolderLogsRow = -1;
    private int sendFolderLogsNowRow = -1;
    private int tabsDividerRow = -1;
    private int chatsHeaderRow = -1;
    private int messageSwipeActionRow = -1;
    private int messageDoubleTapActionRow = -1;
    private int doubleTapReactionEmojiRow = -1;
    private int confirmSendStickersGifsRow = -1;
    private int confirmSendVoiceRow = -1;
    private int confirmMarkFolderReadRow = -1;
    private int disableNextVoiceAutoplayRow = -1;
    private int disableProximitySensorRow = -1;
    private int pauseVideoOnBackgroundRow = -1;
    private int roundVideoCameraRow = -1;
    private int roundVideoFrontFlashRow = -1;
    private int cameraPreferWideAngleRow = -1;
    private int cameraVideoStabilizationRow = -1;
    private int photoCompressionRow = -1;
    private int deleteForAllDefaultRow = -1;
    private int forwardNoAuthorByDefaultRow = -1;
    private int showTimeWithSecondsRow = -1;
    private int unlimitedPinnedChatsRow = -1;
    private int unlockMoreAccountsRow = -1;
    private int quickGoToMessageRow = -1;
    private int longClickMediaMenuRow = -1;
    private int disablePullToNextChannelRow = -1;
    private int spoilerWordsToggleRow = -1;
    private int contentFilterModeRow = -1;
    private int contentFilterScopeRow = -1;
    private int spoilerWordsEditRow = -1;
    private int chatsDividerRow = -1;
    private int storageHeaderRow = -1;
    private int downloadSpeedBoostRow = -1;
    private int uploadSpeedBoostRow = -1;
    private int keepOriginalFilenameRow = -1;
    private int saveSentMediaToGalleryRow = -1;
    private int clearCacheNowRow = -1;
    private int openStorageUsageRow = -1;
    private int storageInfoRow = -1;

    // AI & Translation section rows
    private int aiHeaderRow = -1;
    private int freeVoiceTranscriptionRow = -1;
    private int voiceTranscriptionModeRow = -1;
    private int voiceTranscriptionLanguageRow = -1;
    private int voiceTranscriptionModelsRow = -1;
    private int autoTranscribeShortVoiceRow = -1;
    private int voiceTranscriptCacheRow = -1;
    private int freeChatTranslationRow = -1;
    private int translationProviderRow = -1;
    private int outgoingTranslateLangRow = -1;
    private int translationDualModeRow = -1;
    private int translationGlossaryRow = -1;
    private int aiInfoRow = -1;
    private int aiAssistantDividerRow = -1;
    private int aiAssistantHeaderRow = -1;
    private int aiAssistantEnabledRow = -1;
    private int aiProviderRow = -1;
    private int aiApiKeyRow = -1;
    private int aiBaseUrlRow = -1;
    private int aiModelRow = -1;
    private int aiTestConnectionRow = -1;
    private int aiUnreadDigestRow = -1;
    private int aiResponseLanguageRow = -1;
    private int aiSummaryMaxMessagesRow = -1;
    private int aiTemperatureRow = -1;
    private int aiCustomPromptsRow = -1;
    private int aiBlockPrivateChatsRow = -1;
    private int aiAnonymizeSendersRow = -1;
    private int aiAssistantInfoRow = -1;
    private boolean aiConnectionTesting = false;

    // Notifications & Diagnostics section rows
    private int notifServiceHeaderRow = -1;
    private int persistentForegroundServiceRow = -1;
    private int backgroundPushConnectionRow = -1;
    private int smartBatteryOptimizationRow = -1;
    private int notifServiceInfoRow = -1;
    private int notifDividerRow = -1;
    private int diagHeaderRow = -1;
    private int diagPlayServicesRow = -1;
    private int diagFcmStatusRow = -1;
    private int diagFcmTokenRow = -1;
    private int diagNotifPermRow = -1;
    private int diagBatteryOptRow = -1;
    private int diagServiceRunningRow = -1;
    private int diagLastPushRow = -1;
    private int diagRefreshPushRow = -1;
    private int diagTestNotificationRow = -1;
    private int diagSystemBatteryRow = -1;
    private int diagDcMonitorRow = -1;
    private int diagInfoRow = -1;

    private static final int REQ_IMPORT_GGUF = 4912;

    private String cacheSizeText = LocaleController.getString(R.string.KronoCalculating);
    private String voiceModelsStatusText = LocaleController.getString(R.string.KronoChecking);

    public KronoSettingsActivity() {
        this(SECTION_MAIN, null);
    }

    public KronoSettingsActivity(int section) {
        this(section, null);
    }

    public KronoSettingsActivity(int section, String targetRowKey) {
        this(section, targetRowKey, false);
    }

    KronoSettingsActivity(int section, String targetRowKey, boolean privacyPreAuthorized) {
        super();
        this.currentSection = section;
        this.pendingScrollRowKey = targetRowKey;
        this.privacyPreAuthorized = privacyPreAuthorized;
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        KronoConfig.loadConfig();
        if (currentSection == SECTION_PRIVACY) {
            boolean decoyActive = KronoConfig.isHiddenVaultDecoyActive();
            privacySectionUnlocked = !decoyActive
                    && (privacyPreAuthorized
                    || !KronoConfig.lockPrivacySettings
                    || !KronoHiddenLockHelper.isProtectionConfigured(getParentActivity()));
        } else {
            privacySectionUnlocked = true;
        }
        updateRows();
        if (currentSection == SECTION_CHATS) {
            getNotificationCenter().addObserver(this, NotificationCenter.reactionsDidLoad);
            if (getMediaDataController().getReactionsList().isEmpty()) {
                getMediaDataController().loadReactions(true, null);
            }
            refreshCacheSize();
        } else if (currentSection == SECTION_AI) {
            refreshVoiceModelsStatus();
        }
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (currentSection == SECTION_CHATS) {
            getNotificationCenter().removeObserver(this, NotificationCenter.reactionsDidLoad);
        }
        if (pendingScrollFallbackRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(pendingScrollFallbackRunnable);
            pendingScrollFallbackRunnable = null;
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.reactionsDidLoad && currentSection == SECTION_CHATS) {
            if (listAdapter != null && doubleTapReactionEmojiRow >= 0) {
                listAdapter.notifyItemChanged(doubleTapReactionEmojiRow);
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (currentSection == SECTION_PRIVACY && !privacySectionUnlocked) {
            if (listView != null) {
                listView.setVisibility(View.INVISIBLE);
            }
            if (searchItem != null) {
                searchItem.setVisibility(View.GONE);
            }
            if (!privacyAuthInFlight && getParentActivity() != null) {
                privacyAuthInFlight = true;
                KronoHiddenLockHelper.authenticate(
                        this,
                        LocaleController.getString(R.string.KronoSectionPrivacyTitle),
                        LocaleController.getString(R.string.KronoLockPrivacySettings),
                        true,
                        () -> {
                            privacyAuthInFlight = false;
                            privacySectionUnlocked = true;
                            if (listView != null) {
                                listView.setVisibility(View.VISIBLE);
                            }
                            if (searchItem != null) {
                                searchItem.setVisibility(View.VISIBLE);
                            }
                            if (listAdapter != null) {
                                listAdapter.notifyDataSetChanged();
                            }
                            if (!TextUtils.isEmpty(pendingScrollRowKey) && !pendingScrollExecuted) {
                                schedulePendingRowScroll(false);
                            }
                        },
                        () -> {
                            privacyAuthInFlight = false;
                            if (!privacySectionUnlocked && !isFinishing()) {
                                finishFragment(false);
                            }
                        }
                );
            }
            return;
        }
        if (currentSection == SECTION_MAIN) {
            updateRows();
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
        } else if ((currentSection == SECTION_NOTIFICATIONS || currentSection == SECTION_PRIVACY || currentSection == SECTION_APPEARANCE) && listAdapter != null) {
            listAdapter.notifyDataSetChanged();
            if (!TextUtils.isEmpty(pendingScrollRowKey) && !pendingScrollExecuted && listView != null) {
                listView.post(this::scrollToPendingRowPositionImmediate);
            }
        } else if (currentSection == SECTION_CHATS) {
            if (listAdapter != null && doubleTapReactionEmojiRow >= 0) {
                listAdapter.notifyItemChanged(doubleTapReactionEmojiRow);
            }
            refreshCacheSize();
        } else if (currentSection == SECTION_AI) {
            refreshVoiceModelsStatus();
            updateRows();
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == REQ_IMPORT_GGUF && resultCode == Activity.RESULT_OK && data != null && data.getData() != null && getParentActivity() != null) {
            Uri uri = data.getData();
            AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
            progress.setTitle(LocaleController.getString(R.string.KronoAiLocalImportingTitle));
            progress.setCanCancel(false);
            progress.show();
            KronoLocalModelManager.importGgufFromUriAsync(getParentActivity(), uri, new KronoLocalModelManager.DownloadListener() {
                @Override
                public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                }

                @Override
                public void onComplete(boolean success, String modelId, String message) {
                    try {
                        progress.dismiss();
                    } catch (Throwable ignore) {
                    }
                    if (getParentActivity() == null) {
                        return;
                    }
                    if (success && !TextUtils.isEmpty(modelId)) {
                        KronoConfig.setAiModel(modelId);
                        updateRows();
                        if (listAdapter != null) {
                            listAdapter.notifyDataSetChanged();
                        }
                        if (fragmentView != null && BulletinFactory.canShowBulletin(KronoSettingsActivity.this)) {
                            BulletinFactory.of(KronoSettingsActivity.this).createSimpleBulletin(R.drawable.msg_check_s, message).show();
                        }
                    } else {
                        AlertDialog.Builder err = new AlertDialog.Builder(getParentActivity());
                        err.setTitle(LocaleController.getString(R.string.KronoAiErrorTitle));
                        err.setMessage(!TextUtils.isEmpty(message) ? message : LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf));
                        err.setPositiveButton(LocaleController.getString(R.string.OK), null);
                        showDialog(err.create());
                    }
                }
            });
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (simpleActionBar != null && simpleActionBar.isSearchFieldVisible()) {
            if (invoked) {
                simpleActionBar.closeSearchField();
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public boolean scrollToRow(String rowName) {
        if (TextUtils.isEmpty(rowName)) {
            return false;
        }
        if (rowName.equals(pendingScrollRowKey) && !pendingScrollExecuted) {
            return true;
        }
        pendingScrollRowKey = rowName;
        pendingScrollExecuted = false;
        schedulePendingRowScroll(false);
        return true;
    }

    @Override
    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        if (privacySectionUnlocked && isOpen && !TextUtils.isEmpty(pendingScrollRowKey) && !pendingScrollExecuted) {
            performPendingRowScrollAndHighlight();
        }
    }

    private int resolveRowPosition(String rowKey) {
        if (TextUtils.isEmpty(rowKey)) {
            return -1;
        }
        switch (rowKey) {
            // Main section
            case "privacyCategoryRow": return privacyCategoryRow;
            case "appearanceCategoryRow": return appearanceCategoryRow;
            case "chatsCategoryRow": return chatsCategoryRow;
            case "aiCategoryRow": return aiCategoryRow;
            case "notificationsCategoryRow": return notificationsCategoryRow;
            case "shieldCategoryRow": return shieldCategoryRow;
            case "performanceAdvisorCategoryRow": return performanceAdvisorCategoryRow;
            case "rulesCategoryRow": return rulesCategoryRow;
            case "backupCategoryRow": return backupCategoryRow;
            case "checkUpdatesNowRow": return checkUpdatesNowRow;
            case "autoCheckUpdatesRow": return autoCheckUpdatesRow;
            case "autoCheckIntervalRow": return autoCheckIntervalRow;
            case "privacyPolicyRow": return privacyPolicyRow;
            // Privacy section
            case "ghostMasterRow": return ghostMasterRow;
            case "ghostDontReadMessagesRow": return ghostDontReadMessagesRow;
            case "ghostDontReadStoriesRow": return ghostDontReadStoriesRow;
            case "ghostDontSendTypingRow": return ghostDontSendTypingRow;
            case "ghostDontSendOnlineRow": return ghostDontSendOnlineRow;
            case "ghostBlockReadMediaContentsRow": return ghostBlockReadMediaContentsRow;
            case "ghostReadOnReplyRow": return ghostReadOnReplyRow;
            case "ghostForceOfflineAfterSendRow": return ghostForceOfflineAfterSendRow;
            case "ghostExceptionsModeRow": return ghostExceptionsModeRow;
            case "ghostExceptionsManageRow": return ghostExceptionsManageRow;
            case "hiddenVaultOpenRow": return hiddenVaultOpenRow;
            case "hiddenVaultLockMethodRow": return hiddenVaultLockMethodRow;
            case "hiddenDecoyPasscodeRow": return hiddenDecoyPasscodeRow;
            case "hiddenPanicPasscodeRow": return hiddenPanicPasscodeRow;
            case "hiddenPanicActionRow": return hiddenPanicActionRow;
            case "hiddenVaultBiometricRow": return hiddenVaultBiometricRow;
            case "hiddenVaultMuteNotifRow": return hiddenVaultMuteNotifRow;
            case "hiddenVaultHideFolderChatsRow": return hiddenVaultHideFolderChatsRow;
            case "hiddenVaultAutoLockRow": return hiddenVaultAutoLockRow;
            case "lockPrivacySettingsRow": return lockPrivacySettingsRow;
            case "publicPrivacyModeRow": return publicPrivacyModeRow;
            case "hidePhoneNumberRow": return hidePhoneNumberRow;
            case "hideChatListNamesRow": return hideChatListNamesRow;
            case "blockSecretChatsRow": return blockSecretChatsRow;
            case "antiDeleteMessagesRow": return antiDeleteMessagesRow;
            case "antiDeleteExcludeChannelsRow": return antiDeleteExcludeChannelsRow;
            case "antiDeleteMediaPrefetchRow": return antiDeleteMediaPrefetchRow;
            case "antiDeleteMediaPrefetchOptionsRow": return antiDeleteMediaPrefetchOptionsRow;
            case "antiDeleteAutoCleanRow": return antiDeleteAutoCleanRow;
            case "antiDeleteArchiveRow": return antiDeleteArchiveRow;
            case "saveEditHistoryRow": return saveEditHistoryRow;
            case "confirmBeforeCallRow": return confirmBeforeCallRow;
            case "unlimitedViewOnceRow": return unlimitedViewOnceRow;
            case "viewOnceAllowSaveRow": return viewOnceAllowSaveRow;
            case "allowRestrictedContentBypassRow": return allowRestrictedContentBypassRow;
            case "zeroTelemetryRow": return zeroTelemetryRow;
            case "blockTelegramTelemetryRow": return blockTelegramTelemetryRow;
            case "disableFirebaseAnalyticsRow": return disableFirebaseAnalyticsRow;
            case "blockSponsoredMessagesRow": return blockSponsoredMessagesRow;
            case "stripUrlTrackersRow": return stripUrlTrackersRow;
            case "disableFirebasePushRow": return disableFirebasePushRow;
            // Appearance section
            case "openThemesRow": return openThemesRow;
            case "themeEditorRow": return themeEditorRow;
            case "monetThemeRow": return monetThemeRow;
            case "monetCustomAccentRow": return monetCustomAccentRow;
            case "uiStyleRow": return uiStyleRow;
            case "glassModeRow": return glassModeRow;
            case "glassSettingsBarRow": return glassSettingsBarRow;
            case "glassSearchBarsRow": return glassSearchBarsRow;
            case "glassBottomBarRow": return glassBottomBarRow;
            case "glassChatBarsRow": return glassChatBarsRow;
            case "hideContactsTabRow": return hideContactsTabRow;
            case "hideNewsTabRow": return hideNewsTabRow;
            case "hideStoriesRow": return hideStoriesRow;
            case "hideStoriesFabRow": return hideStoriesFabRow;
            case "hideComposeFabRow": return hideComposeFabRow;
            case "hideEmojiStatusesRow": return hideEmojiStatusesRow;
            case "showIdAndDcRow": return showIdAndDcRow;
            case "disableTitleMarqueeRow": return disableTitleMarqueeRow;
            case "smoothSplashAnimationRow": return smoothSplashAnimationRow;
            case "performanceClassRow": return performanceClassRow;
            case "emojiPackRow": return emojiPackRow;
            case "stickerSizeRow": return stickerSizeRow;
            case "quickShortcutsRow": return quickShortcutsRow;
            case "chatInputButtonsRow": return chatInputButtonsRow;
            case "chatTypingActionButtonRow": return chatTypingActionButtonRow;
            // Chats, Folders & Storage section
            case "tabModeRow": return tabModeRow;
            case "tabStyleRow": return tabStyleRow;
            case "tabStyleStrokeRow": return tabStyleStrokeRow;
            case "hideTabsCountersRow": return hideTabsCountersRow;
            case "folderNameInHeaderRow": return folderNameInHeaderRow;
            case "disableTabsSwipeRow": return disableTabsSwipeRow;
            case "infiniteFolderScrollRow": return infiniteFolderScrollRow;
            case "showFavoritesFolderRow": return showFavoritesFolderRow;
            case "showUnreadFolderRow": return showUnreadFolderRow;
            case "hideAllChatsTabRow": return hideAllChatsTabRow;
            case "sortUnreadFirstModeRow": return sortUnreadFirstModeRow;
            case "sortUnreadFirstScopeRow": return sortUnreadFirstScopeRow;
            case "autoSendFolderLogsRow": return autoSendFolderLogsRow;
            case "sendFolderLogsNowRow": return sendFolderLogsNowRow;
            case "messageSwipeActionRow": return messageSwipeActionRow;
            case "messageDoubleTapActionRow": return messageDoubleTapActionRow;
            case "doubleTapReactionEmojiRow": return doubleTapReactionEmojiRow;
            case "confirmSendStickersGifsRow": return confirmSendStickersGifsRow;
            case "confirmSendVoiceRow": return confirmSendVoiceRow;
            case "confirmMarkFolderReadRow": return confirmMarkFolderReadRow;
            case "disableNextVoiceAutoplayRow": return disableNextVoiceAutoplayRow;
            case "disableProximitySensorRow": return disableProximitySensorRow;
            case "pauseVideoOnBackgroundRow": return pauseVideoOnBackgroundRow;
            case "roundVideoCameraRow": return roundVideoCameraRow;
            case "roundVideoFrontFlashRow": return roundVideoFrontFlashRow;
            case "cameraPreferWideAngleRow": return cameraPreferWideAngleRow;
            case "cameraVideoStabilizationRow": return cameraVideoStabilizationRow;
            case "photoCompressionRow": return photoCompressionRow;
            case "deleteForAllDefaultRow": return deleteForAllDefaultRow;
            case "forwardNoAuthorByDefaultRow": return forwardNoAuthorByDefaultRow;
            case "showTimeWithSecondsRow": return showTimeWithSecondsRow;
            case "unlimitedPinnedChatsRow": return unlimitedPinnedChatsRow;
            case "unlockMoreAccountsRow": return unlockMoreAccountsRow;
            case "quickGoToMessageRow": return quickGoToMessageRow;
            case "longClickMediaMenuRow": return longClickMediaMenuRow;
            case "disablePullToNextChannelRow": return disablePullToNextChannelRow;
            case "spoilerWordsToggleRow": return spoilerWordsToggleRow;
            case "contentFilterModeRow": return contentFilterModeRow;
            case "contentFilterScopeRow": return contentFilterScopeRow;
            case "spoilerWordsEditRow": return spoilerWordsEditRow;
            case "downloadSpeedBoostRow": return downloadSpeedBoostRow;
            case "uploadSpeedBoostRow": return uploadSpeedBoostRow;
            case "keepOriginalFilenameRow": return keepOriginalFilenameRow;
            case "saveSentMediaToGalleryRow": return saveSentMediaToGalleryRow;
            case "clearCacheNowRow": return clearCacheNowRow;
            case "openStorageUsageRow": return openStorageUsageRow;
            // AI & Translation section
            case "freeVoiceTranscriptionRow": return freeVoiceTranscriptionRow;
            case "voiceTranscriptionModeRow": return voiceTranscriptionModeRow;
            case "voiceTranscriptionLanguageRow": return voiceTranscriptionLanguageRow;
            case "voiceTranscriptionModelsRow": return voiceTranscriptionModelsRow;
            case "autoTranscribeShortVoiceRow": return autoTranscribeShortVoiceRow;
            case "voiceTranscriptCacheRow": return voiceTranscriptCacheRow;
            case "freeChatTranslationRow": return freeChatTranslationRow;
            case "translationProviderRow": return translationProviderRow;
            case "outgoingTranslateLangRow": return outgoingTranslateLangRow;
            case "translationDualModeRow": return translationDualModeRow;
            case "translationGlossaryRow": return translationGlossaryRow;
            case "aiAssistantEnabledRow": return aiAssistantEnabledRow;
            case "aiProviderRow": return aiProviderRow;
            case "aiApiKeyRow": return aiApiKeyRow;
            case "aiBaseUrlRow": return aiBaseUrlRow;
            case "aiModelRow": return aiModelRow;
            case "aiTestConnectionRow": return aiTestConnectionRow;
            case "aiUnreadDigestRow": return aiUnreadDigestRow;
            case "aiResponseLanguageRow": return aiResponseLanguageRow;
            case "aiSummaryMaxMessagesRow": return aiSummaryMaxMessagesRow;
            case "aiTemperatureRow": return aiTemperatureRow;
            case "aiCustomPromptsRow": return aiCustomPromptsRow;
            case "aiBlockPrivateChatsRow": return aiBlockPrivateChatsRow;
            case "aiAnonymizeSendersRow": return aiAnonymizeSendersRow;
            // Notifications & Diagnostics section
            case "persistentForegroundServiceRow": return persistentForegroundServiceRow;
            case "backgroundPushConnectionRow": return backgroundPushConnectionRow;
            case "smartBatteryOptimizationRow": return smartBatteryOptimizationRow;
            case "diagPlayServicesRow": return diagPlayServicesRow;
            case "diagFcmStatusRow": return diagFcmStatusRow;
            case "diagFcmTokenRow": return diagFcmTokenRow;
            case "diagNotifPermRow": return diagNotifPermRow;
            case "diagBatteryOptRow": return diagBatteryOptRow;
            case "diagServiceRunningRow": return diagServiceRunningRow;
            case "diagLastPushRow": return diagLastPushRow;
            case "diagRefreshPushRow": return diagRefreshPushRow;
            case "diagTestNotificationRow": return diagTestNotificationRow;
            case "diagSystemBatteryRow": return diagSystemBatteryRow;
            case "diagDcMonitorRow": return diagDcMonitorRow;
            default: return -1;
        }
    }

    private void scrollToPendingRowPositionImmediate() {
        if (listView == null || TextUtils.isEmpty(pendingScrollRowKey)) {
            return;
        }
        int pos = resolveRowPosition(pendingScrollRowKey);
        if (pos >= 0) {
            AndroidUtilities.scrollToRecyclerRowImmediate(listView, pos);
        }
    }

    private void performPendingRowScrollAndHighlight() {
        if (pendingScrollFallbackRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(pendingScrollFallbackRunnable);
            pendingScrollFallbackRunnable = null;
        }
        if (listView == null || TextUtils.isEmpty(pendingScrollRowKey)) {
            return;
        }
        int pos = resolveRowPosition(pendingScrollRowKey);
        pendingScrollExecuted = true;
        pendingScrollRowKey = null;
        if (pos >= 0) {
            AndroidUtilities.scrollAndHighlightRecyclerRow(listView, pos, resourceProvider);
        }
    }

    private void schedulePendingRowScroll(boolean fromCreateView) {
        if (TextUtils.isEmpty(pendingScrollRowKey) || listView == null) {
            return;
        }
        listView.post(this::scrollToPendingRowPositionImmediate);
        if (pendingScrollFallbackRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(pendingScrollFallbackRunnable);
        }
        pendingScrollFallbackRunnable = () -> {
            pendingScrollFallbackRunnable = null;
            if (!pendingScrollExecuted && !TextUtils.isEmpty(pendingScrollRowKey)) {
                performPendingRowScrollAndHighlight();
            }
        };
        AndroidUtilities.runOnUIThread(pendingScrollFallbackRunnable, fromCreateView ? 380 : 120);
    }

    private void updateSearchEmptyVisibility() {
        if (searchEmptyView == null || searchAdapter == null) {
            return;
        }
        boolean showEmpty = isSearching && searchAdapter.isEmptySearchResult();
        searchEmptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
    }

    private void refreshVoiceModelsStatus() {
        Utilities.globalQueue.postRunnable(() -> {
            long size = org.telegram.messenger.KronoVoiceTranscriber.getDownloadedModelsSizeBytes();
            boolean activeReady = org.telegram.messenger.KronoVoiceTranscriber.isModelDownloaded(KronoConfig.voiceTranscriptionLanguage);
            String label;
            if (size <= 0L) {
                label = LocaleController.getString(R.string.KronoNotDownloaded);
            } else {
                String formatted = AndroidUtilities.formatFileSize(size);
                label = activeReady ? LocaleController.formatString(R.string.KronoReadyWithSize, formatted) : formatted;
            }
            AndroidUtilities.runOnUIThread(() -> {
                voiceModelsStatusText = label;
                if (listAdapter != null && voiceTranscriptionModelsRow >= 0) {
                    listAdapter.notifyItemChanged(voiceTranscriptionModelsRow);
                }
            });
        });
    }

    private void refreshCacheSize() {
        Utilities.globalQueue.postRunnable(() -> {
            long size = KronoConfig.calculateCacheSize();
            String formatted = AndroidUtilities.formatFileSize(size);
            AndroidUtilities.runOnUIThread(() -> {
                cacheSizeText = formatted;
                if (listAdapter != null && clearCacheNowRow >= 0) {
                    listAdapter.notifyItemChanged(clearCacheNowRow);
                }
            });
        });
    }

    private void resetRowIndices() {
        rowCount = 0;
        highDrainAlertRow = -1;
        highDrainAlertDividerRow = -1;
        categoriesHeaderRow = -1;
        privacyCategoryRow = -1;
        appearanceCategoryRow = -1;
        chatsCategoryRow = -1;
        aiCategoryRow = -1;
        notificationsCategoryRow = -1;
        shieldCategoryRow = -1;
        performanceAdvisorCategoryRow = -1;
        rulesCategoryRow = -1;
        backupCategoryRow = -1;
        updatesDividerRow = -1;
        updatesHeaderRow = -1;
        checkUpdatesNowRow = -1;
        autoCheckUpdatesRow = -1;
        autoCheckIntervalRow = -1;
        privacyPolicyRow = -1;
        updatesInfoRow = -1;

        ghostHeaderRow = -1;
        ghostMasterRow = -1;
        ghostDontReadMessagesRow = -1;
        ghostDontReadStoriesRow = -1;
        ghostDontSendTypingRow = -1;
        ghostDontSendOnlineRow = -1;
        ghostBlockReadMediaContentsRow = -1;
        ghostReadOnReplyRow = -1;
        ghostForceOfflineAfterSendRow = -1;
        ghostExceptionsModeRow = -1;
        ghostExceptionsManageRow = -1;
        ghostInfoRow = -1;
        hiddenVaultHeaderRow = -1;
        hiddenVaultOpenRow = -1;
        hiddenVaultLockMethodRow = -1;
        hiddenDecoyPasscodeRow = -1;
        hiddenPanicPasscodeRow = -1;
        hiddenPanicActionRow = -1;
        hiddenVaultBiometricRow = -1;
        hiddenVaultMuteNotifRow = -1;
        hiddenVaultHideFolderChatsRow = -1;
        hiddenVaultAutoLockRow = -1;
        lockPrivacySettingsRow = -1;
        hiddenVaultInfoRow = -1;
        privacyExtraHeaderRow = -1;
        publicPrivacyModeRow = -1;
        hidePhoneNumberRow = -1;
        hideChatListNamesRow = -1;
        blockSecretChatsRow = -1;
        antiDeleteMessagesRow = -1;
        antiDeleteExcludeChannelsRow = -1;
        antiDeleteMediaPrefetchRow = -1;
        antiDeleteMediaPrefetchOptionsRow = -1;
        antiDeleteAutoCleanRow = -1;
        antiDeleteArchiveRow = -1;
        saveEditHistoryRow = -1;
        confirmBeforeCallRow = -1;
        unlimitedViewOnceRow = -1;
        viewOnceAllowSaveRow = -1;
        allowRestrictedContentBypassRow = -1;
        privacyExtraInfoRow = -1;
        telemetryHeaderRow = -1;
        zeroTelemetryRow = -1;
        blockTelegramTelemetryRow = -1;
        disableFirebaseAnalyticsRow = -1;
        blockSponsoredMessagesRow = -1;
        stripUrlTrackersRow = -1;
        disableFirebasePushRow = -1;
        telemetryInfoRow = -1;

        themeHeaderRow = -1;
        openThemesRow = -1;
        themeEditorRow = -1;
        monetThemeRow = -1;
        monetCustomAccentRow = -1;
        uiStyleRow = -1;
        glassModeRow = -1;
        glassSettingsBarRow = -1;
        glassSearchBarsRow = -1;
        glassBottomBarRow = -1;
        glassChatBarsRow = -1;
        disableTitleMarqueeRow = -1;
        smoothSplashAnimationRow = -1;
        performanceClassRow = -1;
        emojiPackRow = -1;
        stickerSizeRow = -1;
        quickShortcutsRow = -1;
        chatInputButtonsRow = -1;
        chatTypingActionButtonRow = -1;
        hideContactsTabRow = -1;
        hideNewsTabRow = -1;
        hideStoriesRow = -1;
        hideStoriesFabRow = -1;
        hideComposeFabRow = -1;
        hideEmojiStatusesRow = -1;
        showIdAndDcRow = -1;
        themeInfoRow = -1;

        tabsHeaderRow = -1;
        tabModeRow = -1;
        tabStyleRow = -1;
        tabStyleStrokeRow = -1;
        hideTabsCountersRow = -1;
        folderNameInHeaderRow = -1;
        disableTabsSwipeRow = -1;
        infiniteFolderScrollRow = -1;
        showFavoritesFolderRow = -1;
        showUnreadFolderRow = -1;
        hideAllChatsTabRow = -1;
        sortUnreadFirstModeRow = -1;
        sortUnreadFirstScopeRow = -1;
        autoSendFolderLogsRow = -1;
        sendFolderLogsNowRow = -1;
        tabsDividerRow = -1;
        chatsHeaderRow = -1;
        messageSwipeActionRow = -1;
        messageDoubleTapActionRow = -1;
        doubleTapReactionEmojiRow = -1;
        confirmSendStickersGifsRow = -1;
        confirmSendVoiceRow = -1;
        confirmMarkFolderReadRow = -1;
        disableNextVoiceAutoplayRow = -1;
        disableProximitySensorRow = -1;
        pauseVideoOnBackgroundRow = -1;
        roundVideoCameraRow = -1;
        roundVideoFrontFlashRow = -1;
        cameraPreferWideAngleRow = -1;
        cameraVideoStabilizationRow = -1;
        photoCompressionRow = -1;
        deleteForAllDefaultRow = -1;
        forwardNoAuthorByDefaultRow = -1;
        showTimeWithSecondsRow = -1;
        unlimitedPinnedChatsRow = -1;
        unlockMoreAccountsRow = -1;
        quickGoToMessageRow = -1;
        longClickMediaMenuRow = -1;
        disablePullToNextChannelRow = -1;
        spoilerWordsToggleRow = -1;
        contentFilterModeRow = -1;
        contentFilterScopeRow = -1;
        spoilerWordsEditRow = -1;
        chatsDividerRow = -1;
        storageHeaderRow = -1;
        downloadSpeedBoostRow = -1;
        uploadSpeedBoostRow = -1;
        keepOriginalFilenameRow = -1;
        saveSentMediaToGalleryRow = -1;
        clearCacheNowRow = -1;
        openStorageUsageRow = -1;
        storageInfoRow = -1;

        aiHeaderRow = -1;
        freeVoiceTranscriptionRow = -1;
        voiceTranscriptionModeRow = -1;
        voiceTranscriptionLanguageRow = -1;
        voiceTranscriptionModelsRow = -1;
        autoTranscribeShortVoiceRow = -1;
        voiceTranscriptCacheRow = -1;
        freeChatTranslationRow = -1;
        translationProviderRow = -1;
        outgoingTranslateLangRow = -1;
        translationDualModeRow = -1;
        translationGlossaryRow = -1;
        aiInfoRow = -1;
        aiAssistantDividerRow = -1;
        aiAssistantHeaderRow = -1;
        aiAssistantEnabledRow = -1;
        aiProviderRow = -1;
        aiApiKeyRow = -1;
        aiBaseUrlRow = -1;
        aiModelRow = -1;
        aiTestConnectionRow = -1;
        aiUnreadDigestRow = -1;
        aiResponseLanguageRow = -1;
        aiSummaryMaxMessagesRow = -1;
        aiTemperatureRow = -1;
        aiCustomPromptsRow = -1;
        aiBlockPrivateChatsRow = -1;
        aiAnonymizeSendersRow = -1;
        aiAssistantInfoRow = -1;

        notifServiceHeaderRow = -1;
        persistentForegroundServiceRow = -1;
        backgroundPushConnectionRow = -1;
        smartBatteryOptimizationRow = -1;
        notifServiceInfoRow = -1;
        notifDividerRow = -1;
        diagHeaderRow = -1;
        diagPlayServicesRow = -1;
        diagFcmStatusRow = -1;
        diagFcmTokenRow = -1;
        diagNotifPermRow = -1;
        diagBatteryOptRow = -1;
        diagServiceRunningRow = -1;
        diagLastPushRow = -1;
        diagRefreshPushRow = -1;
        diagTestNotificationRow = -1;
        diagSystemBatteryRow = -1;
        diagDcMonitorRow = -1;
        diagInfoRow = -1;
    }

    private void updateRows() {
        resetRowIndices();
        if (currentSection == SECTION_MAIN) {
            Context ctx = getParentActivity() != null ? getParentActivity() : getContext();
            mainPerfReport = org.telegram.messenger.KronoPerformanceAdvisor.evaluate(ctx);
            if (org.telegram.messenger.KronoPerformanceAdvisor.shouldShowHighDrainAlert(ctx, mainPerfReport)) {
                highDrainAlertRow = rowCount++;
                highDrainAlertDividerRow = rowCount++;
            }
            categoriesHeaderRow = rowCount++;
            privacyCategoryRow = rowCount++;
            appearanceCategoryRow = rowCount++;
            chatsCategoryRow = rowCount++;
            aiCategoryRow = rowCount++;
            notificationsCategoryRow = rowCount++;
            shieldCategoryRow = rowCount++;
            performanceAdvisorCategoryRow = rowCount++;
            rulesCategoryRow = rowCount++;
            backupCategoryRow = rowCount++;
            updatesDividerRow = rowCount++;
            updatesHeaderRow = rowCount++;
            checkUpdatesNowRow = rowCount++;
            if (!KronoConfig.isPlayBuild()) {
                autoCheckUpdatesRow = rowCount++;
                autoCheckIntervalRow = rowCount++;
            }
            privacyPolicyRow = rowCount++;
            updatesInfoRow = rowCount++;
        } else if (currentSection == SECTION_PRIVACY) {
            ghostHeaderRow = rowCount++;
            ghostMasterRow = rowCount++;
            ghostDontReadMessagesRow = rowCount++;
            ghostDontReadStoriesRow = rowCount++;
            ghostDontSendTypingRow = rowCount++;
            ghostDontSendOnlineRow = rowCount++;
            ghostBlockReadMediaContentsRow = rowCount++;
            ghostReadOnReplyRow = rowCount++;
            ghostForceOfflineAfterSendRow = rowCount++;
            ghostExceptionsModeRow = rowCount++;
            ghostExceptionsManageRow = rowCount++;
            ghostInfoRow = rowCount++;
            hiddenVaultHeaderRow = rowCount++;
            hiddenVaultOpenRow = rowCount++;
            hiddenVaultLockMethodRow = rowCount++;
            hiddenDecoyPasscodeRow = rowCount++;
            hiddenPanicPasscodeRow = rowCount++;
            hiddenPanicActionRow = rowCount++;
            hiddenVaultBiometricRow = rowCount++;
            hiddenVaultMuteNotifRow = rowCount++;
            hiddenVaultHideFolderChatsRow = rowCount++;
            hiddenVaultAutoLockRow = rowCount++;
            lockPrivacySettingsRow = rowCount++;
            hiddenVaultInfoRow = rowCount++;
            privacyExtraHeaderRow = rowCount++;
            publicPrivacyModeRow = rowCount++;
            hidePhoneNumberRow = rowCount++;
            hideChatListNamesRow = rowCount++;
            blockSecretChatsRow = rowCount++;
            antiDeleteMessagesRow = rowCount++;
            antiDeleteExcludeChannelsRow = rowCount++;
            antiDeleteMediaPrefetchRow = rowCount++;
            antiDeleteMediaPrefetchOptionsRow = rowCount++;
            antiDeleteAutoCleanRow = rowCount++;
            antiDeleteArchiveRow = rowCount++;
            saveEditHistoryRow = rowCount++;
            confirmBeforeCallRow = rowCount++;
            if (!KronoConfig.isPlayBuild()) {
                unlimitedViewOnceRow = rowCount++;
                viewOnceAllowSaveRow = rowCount++;
                allowRestrictedContentBypassRow = rowCount++;
            }
            privacyExtraInfoRow = rowCount++;
            telemetryHeaderRow = rowCount++;
            zeroTelemetryRow = rowCount++;
            blockTelegramTelemetryRow = rowCount++;
            disableFirebaseAnalyticsRow = rowCount++;
            if (!KronoConfig.isPlayBuild()) {
                blockSponsoredMessagesRow = rowCount++;
            }
            stripUrlTrackersRow = rowCount++;
            disableFirebasePushRow = rowCount++;
            telemetryInfoRow = rowCount++;
        } else if (currentSection == SECTION_APPEARANCE) {
            themeHeaderRow = rowCount++;
            openThemesRow = rowCount++;
            themeEditorRow = rowCount++;
            monetThemeRow = rowCount++;
            monetCustomAccentRow = rowCount++;
            uiStyleRow = rowCount++;
            glassModeRow = rowCount++;
            glassSettingsBarRow = rowCount++;
            glassSearchBarsRow = rowCount++;
            glassBottomBarRow = rowCount++;
            glassChatBarsRow = rowCount++;
            hideContactsTabRow = rowCount++;
            hideNewsTabRow = rowCount++;
            hideStoriesRow = rowCount++;
            hideStoriesFabRow = rowCount++;
            hideComposeFabRow = rowCount++;
            hideEmojiStatusesRow = rowCount++;
            showIdAndDcRow = rowCount++;
            disableTitleMarqueeRow = rowCount++;
            smoothSplashAnimationRow = rowCount++;
            performanceClassRow = rowCount++;
            emojiPackRow = rowCount++;
            stickerSizeRow = rowCount++;
            quickShortcutsRow = rowCount++;
            chatInputButtonsRow = rowCount++;
            chatTypingActionButtonRow = rowCount++;
            themeInfoRow = rowCount++;
        } else if (currentSection == SECTION_CHATS) {
            tabsHeaderRow = rowCount++;
            tabModeRow = rowCount++;
            tabStyleRow = rowCount++;
            tabStyleStrokeRow = rowCount++;
            hideTabsCountersRow = rowCount++;
            folderNameInHeaderRow = rowCount++;
            disableTabsSwipeRow = rowCount++;
            infiniteFolderScrollRow = rowCount++;
            showFavoritesFolderRow = rowCount++;
            showUnreadFolderRow = rowCount++;
            hideAllChatsTabRow = rowCount++;
            sortUnreadFirstModeRow = rowCount++;
            sortUnreadFirstScopeRow = rowCount++;
            autoSendFolderLogsRow = rowCount++;
            sendFolderLogsNowRow = rowCount++;
            tabsDividerRow = rowCount++;
            chatsHeaderRow = rowCount++;
            messageSwipeActionRow = rowCount++;
            messageDoubleTapActionRow = rowCount++;
            doubleTapReactionEmojiRow = rowCount++;
            confirmSendStickersGifsRow = rowCount++;
            confirmSendVoiceRow = rowCount++;
            confirmMarkFolderReadRow = rowCount++;
            disableNextVoiceAutoplayRow = rowCount++;
            disableProximitySensorRow = rowCount++;
            pauseVideoOnBackgroundRow = rowCount++;
            roundVideoCameraRow = rowCount++;
            roundVideoFrontFlashRow = rowCount++;
            cameraPreferWideAngleRow = rowCount++;
            cameraVideoStabilizationRow = rowCount++;
            photoCompressionRow = rowCount++;
            deleteForAllDefaultRow = rowCount++;
            forwardNoAuthorByDefaultRow = rowCount++;
            showTimeWithSecondsRow = rowCount++;
            unlimitedPinnedChatsRow = rowCount++;
            unlockMoreAccountsRow = rowCount++;
            quickGoToMessageRow = rowCount++;
            longClickMediaMenuRow = rowCount++;
            disablePullToNextChannelRow = rowCount++;
            spoilerWordsToggleRow = rowCount++;
            contentFilterModeRow = rowCount++;
            contentFilterScopeRow = rowCount++;
            spoilerWordsEditRow = rowCount++;
            chatsDividerRow = rowCount++;
            storageHeaderRow = rowCount++;
            downloadSpeedBoostRow = rowCount++;
            uploadSpeedBoostRow = rowCount++;
            keepOriginalFilenameRow = rowCount++;
            saveSentMediaToGalleryRow = rowCount++;
            clearCacheNowRow = rowCount++;
            openStorageUsageRow = rowCount++;
            storageInfoRow = rowCount++;
        } else if (currentSection == SECTION_AI) {
            aiHeaderRow = rowCount++;
            freeVoiceTranscriptionRow = rowCount++;
            voiceTranscriptionModeRow = rowCount++;
            voiceTranscriptionLanguageRow = rowCount++;
            voiceTranscriptionModelsRow = rowCount++;
            autoTranscribeShortVoiceRow = rowCount++;
            voiceTranscriptCacheRow = rowCount++;
            freeChatTranslationRow = rowCount++;
            translationProviderRow = rowCount++;
            outgoingTranslateLangRow = rowCount++;
            translationDualModeRow = rowCount++;
            translationGlossaryRow = rowCount++;
            aiInfoRow = rowCount++;
            aiAssistantDividerRow = rowCount++;
            aiAssistantHeaderRow = rowCount++;
            aiAssistantEnabledRow = rowCount++;
            aiProviderRow = rowCount++;
            if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
                aiApiKeyRow = -1;
                aiBaseUrlRow = rowCount++;
            } else {
                aiApiKeyRow = rowCount++;
                aiBaseUrlRow = rowCount++;
            }
            aiModelRow = rowCount++;
            aiTestConnectionRow = rowCount++;
            aiUnreadDigestRow = rowCount++;
            aiResponseLanguageRow = rowCount++;
            aiSummaryMaxMessagesRow = rowCount++;
            aiTemperatureRow = rowCount++;
            aiCustomPromptsRow = rowCount++;
            aiBlockPrivateChatsRow = rowCount++;
            aiAnonymizeSendersRow = rowCount++;
            aiAssistantInfoRow = rowCount++;
        } else if (currentSection == SECTION_NOTIFICATIONS) {
            notifServiceHeaderRow = rowCount++;
            persistentForegroundServiceRow = rowCount++;
            backgroundPushConnectionRow = rowCount++;
            smartBatteryOptimizationRow = rowCount++;
            notifServiceInfoRow = rowCount++;
            notifDividerRow = rowCount++;
            diagHeaderRow = rowCount++;
            diagPlayServicesRow = rowCount++;
            diagFcmStatusRow = rowCount++;
            diagFcmTokenRow = rowCount++;
            diagNotifPermRow = rowCount++;
            diagBatteryOptRow = rowCount++;
            diagServiceRunningRow = rowCount++;
            diagLastPushRow = rowCount++;
            diagRefreshPushRow = rowCount++;
            diagTestNotificationRow = rowCount++;
            diagSystemBatteryRow = rowCount++;
            diagDcMonitorRow = rowCount++;
            diagInfoRow = rowCount++;
        }
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);

        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        switch (currentSection) {
            case SECTION_PRIVACY:
                simpleActionBar.setTitle(LocaleController.getString(R.string.KronoSectionPrivacyTitle));
                break;
            case SECTION_APPEARANCE:
                simpleActionBar.setTitle(LocaleController.getString(R.string.KronoSectionAppearanceTitle));
                break;
            case SECTION_CHATS:
                simpleActionBar.setTitle(LocaleController.getString(R.string.KronoSectionChatsTitle));
                break;
            case SECTION_AI:
                simpleActionBar.setTitle(LocaleController.getString(R.string.KronoSectionAiTitle));
                break;
            case SECTION_NOTIFICATIONS:
                simpleActionBar.setTitle(LocaleController.getString(R.string.KronoSectionNotifTitle));
                break;
            case SECTION_MAIN:
            default:
                simpleActionBar.setTitle(LocaleController.getString(R.string.KronoSettingsTitle));
                break;
        }
        if (parentLayout != null && parentLayout.isRightLayout()) {
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_close);
        }
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    if (simpleActionBar.isSearchFieldVisible()) {
                        simpleActionBar.closeSearchField();
                    } else {
                        finishFragment();
                    }
                }
            }
        });

        SimpleActionBarMenu menu = simpleActionBar.createMenu();
        searchItem = menu.addItem(1, R.drawable.outline_header_search, resourceProvider)
                .setIsSearchField(true)
                .setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                    @Override
                    public void onSearchExpand() {
                        isSearching = true;
                        if (searchAdapter != null) {
                            searchAdapter.search("");
                        }
                        if (listView != null) {
                            listView.setVisibility(View.GONE);
                        }
                        if (searchListView != null) {
                            searchListView.setVisibility(View.VISIBLE);
                            searchListView.scrollToPosition(0);
                        }
                        updateSearchEmptyVisibility();
                    }

                    @Override
                    public void onSearchCollapse() {
                        isSearching = false;
                        if (searchAdapter != null) {
                            searchAdapter.search("");
                        }
                        if (searchListView != null) {
                            searchListView.setVisibility(View.GONE);
                        }
                        if (searchEmptyView != null) {
                            searchEmptyView.setVisibility(View.GONE);
                        }
                        if (listView != null) {
                            listView.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onTextChanged(EditText editText) {
                        if (searchAdapter != null) {
                            searchAdapter.search(editText.getText().toString());
                        }
                    }
                });
        searchItem.setSearchFieldHint(LocaleController.getString(R.string.Search));
        searchItem.setContentDescription(LocaleController.getString(R.string.Search));
        if (currentSection == SECTION_PRIVACY && !privacySectionUnlocked) {
            searchItem.setVisibility(View.GONE);
        }

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        fragmentView = frameLayout;

        listView = new RecyclerListView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.setClipToPadding(false);
        listView.setPadding(0, AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight(), 0, AndroidUtilities.navigationBarHeight);
        listView.setVerticalScrollBarEnabled(false);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        if (currentSection == SECTION_PRIVACY && !privacySectionUnlocked) {
            listView.setVisibility(View.INVISIBLE);
        }
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));

        listAdapter = new ListAdapter(context);
        listView.setAdapter(listAdapter);
        listView.setOnItemLongClickListener((view, position) -> {
            if (position == highDrainAlertRow) {
                org.telegram.messenger.KronoPerformanceAdvisor.snoozeHighDrainAlert(getParentActivity());
                updateRows();
                if (listAdapter != null) {
                    listAdapter.notifyDataSetChanged();
                }
                if (BulletinFactory.canShowBulletin(this)) {
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.drawable.msg_check_s, LocaleController.getString(R.string.KronoPerfAlertSnoozed))
                            .show();
                }
                return true;
            }
            return false;
        });
        listView.setOnItemClickListener((view, position, x, y) -> {
            if (position == highDrainAlertRow) {
                presentFragment(new KronoPerformanceAdvisorActivity());
            } else if (position == privacyCategoryRow) {
                if (KronoConfig.lockPrivacySettings && KronoHiddenLockHelper.isProtectionConfigured(getParentActivity())) {
                    KronoHiddenLockHelper.authenticate(
                            this,
                            LocaleController.getString(R.string.KronoSectionPrivacyTitle),
                            LocaleController.getString(R.string.KronoLockPrivacySettings),
                            true,
                            () -> presentFragment(new KronoSettingsActivity(SECTION_PRIVACY, null, true)),
                            null
                    );
                } else {
                    presentFragment(new KronoSettingsActivity(SECTION_PRIVACY, null, true));
                }
            } else if (position == appearanceCategoryRow) {
                presentFragment(new KronoSettingsActivity(SECTION_APPEARANCE));
            } else if (position == chatsCategoryRow) {
                presentFragment(new KronoSettingsActivity(SECTION_CHATS));
            } else if (position == aiCategoryRow) {
                presentFragment(new KronoSettingsActivity(SECTION_AI));
            } else if (position == notificationsCategoryRow) {
                presentFragment(new KronoSettingsActivity(SECTION_NOTIFICATIONS));
            } else if (position == shieldCategoryRow) {
                presentFragment(new KronoShieldActivity());
            } else if (position == performanceAdvisorCategoryRow) {
                presentFragment(new KronoPerformanceAdvisorActivity());
            } else if (position == rulesCategoryRow) {
                presentFragment(new KronoRulesActivity());
            } else if (position == backupCategoryRow) {
                presentFragment(new KronoBackupActivity());
            } else if (position == checkUpdatesNowRow) {
                org.telegram.messenger.KronoUpdater.checkForUpdates(this, true, this::refreshUpdatesRows);
            } else if (position == autoCheckUpdatesRow) {
                boolean next = !KronoConfig.autoCheckUpdates;
                KronoConfig.setAutoCheckUpdates(next);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.autoCheckUpdates);
                }
                refreshUpdatesRows();
                if (next && !org.telegram.messenger.KronoUpdater.hasUpdateNotificationPermission(getParentActivity())) {
                    requestUpdateNotificationPermissionIfNeeded();
                }
            } else if (position == autoCheckIntervalRow) {
                if (KronoConfig.autoCheckUpdates) {
                    showUpdateCheckIntervalDialog();
                }
            } else if (position == privacyPolicyRow) {
                presentFragment(new KronoPrivacyPolicyActivity());
            } else if (position == ghostMasterRow) {
                boolean newState = !KronoConfig.ghostMode;
                KronoConfig.setGhostMode(newState);
                updateVisibleGhostRows();
            } else if (position == ghostDontReadMessagesRow) {
                KronoConfig.setDontReadMessages(!KronoConfig.isGhostDontReadMessages());
                updateVisibleGhostRows();
            } else if (position == ghostDontReadStoriesRow) {
                KronoConfig.setDontReadStories(!KronoConfig.isGhostDontReadStories());
                updateVisibleGhostRows();
            } else if (position == ghostDontSendTypingRow) {
                KronoConfig.setDontSendTyping(!KronoConfig.isGhostDontSendTyping());
                updateVisibleGhostRows();
            } else if (position == ghostDontSendOnlineRow) {
                KronoConfig.setDontSendOnline(!KronoConfig.isGhostDontSendOnline());
                updateVisibleGhostRows();
            } else if (position == ghostBlockReadMediaContentsRow) {
                KronoConfig.setGhostBlockReadMediaContents(!KronoConfig.ghostBlockReadMediaContents);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.ghostBlockReadMediaContents);
                }
            } else if (position == ghostReadOnReplyRow) {
                KronoConfig.setGhostReadOnReply(!KronoConfig.ghostReadOnReply);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.ghostReadOnReply);
                }
            } else if (position == ghostForceOfflineAfterSendRow) {
                KronoConfig.setGhostForceOfflineAfterSend(!KronoConfig.ghostForceOfflineAfterSend);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.ghostForceOfflineAfterSend);
                }
            } else if (position == ghostExceptionsModeRow) {
                if (getParentActivity() != null) {
                    String[] items = new String[]{
                            LocaleController.getString(R.string.KronoGhostExceptionsBlacklist),
                            LocaleController.getString(R.string.KronoGhostExceptionsWhitelist)
                    };
                    AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
                    builder.setTitle(LocaleController.getString(R.string.KronoGhostExceptionsMode));
                    builder.setItems(items, (d, which) -> {
                        KronoConfig.setGhostExceptionsMode(which == 1 ? KronoConfig.GHOST_EXCEPTIONS_WHITELIST : KronoConfig.GHOST_EXCEPTIONS_BLACKLIST);
                        if (listAdapter != null && ghostExceptionsModeRow >= 0) {
                            listAdapter.notifyItemChanged(ghostExceptionsModeRow);
                        }
                    });
                    showDialog(builder.create());
                }
            } else if (position == ghostExceptionsManageRow) {
                if (getParentActivity() != null) {
                    int exCount = KronoConfig.getGhostExceptionDialogs(currentAccount).size();
                    AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
                    builder.setTitle(LocaleController.getString(R.string.KronoGhostExceptionsManage));
                    if (exCount == 0) {
                        builder.setMessage(LocaleController.getString(R.string.KronoGhostExceptionsEmpty));
                        builder.setPositiveButton(LocaleController.getString(R.string.OK), null);
                    } else {
                        builder.setMessage(LocaleController.formatString(R.string.KronoGhostExceptionsClearConfirm, exCount));
                        builder.setPositiveButton(LocaleController.getString(R.string.Clear), (d, w) -> {
                            KronoConfig.clearGhostExceptionDialogs(currentAccount);
                            if (listAdapter != null && ghostExceptionsManageRow >= 0) {
                                listAdapter.notifyItemChanged(ghostExceptionsManageRow);
                            }
                        });
                        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                    }
                    showDialog(builder.create());
                }
            } else if (position == hiddenVaultOpenRow) {
                KronoHiddenLockHelper.authenticate(this, LocaleController.getString(R.string.KronoVaultTitle), LocaleController.getString(R.string.KronoVaultOpenPrompt), () -> presentFragment(new KronoHiddenVaultActivity()));
            } else if (position == hiddenVaultLockMethodRow) {
                KronoHiddenLockHelper.showSetupLockDialog(this, () -> {
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                });
            } else if (position == hiddenDecoyPasscodeRow) {
                KronoHiddenLockHelper.showSetSecondaryPasscodeDialog(this, false, () -> {
                    if (listAdapter != null && hiddenDecoyPasscodeRow >= 0) {
                        listAdapter.notifyItemChanged(hiddenDecoyPasscodeRow);
                    }
                });
            } else if (position == hiddenPanicPasscodeRow) {
                KronoHiddenLockHelper.showSetSecondaryPasscodeDialog(this, true, () -> {
                    if (listAdapter != null && hiddenPanicPasscodeRow >= 0) {
                        listAdapter.notifyItemChanged(hiddenPanicPasscodeRow);
                    }
                });
            } else if (position == hiddenPanicActionRow) {
                if (getParentActivity() != null) {
                    Runnable pickAction = () -> {
                        String[] items = new String[]{
                                LocaleController.getString(R.string.KronoPanicActionWipeVault),
                                LocaleController.getString(R.string.KronoPanicActionWipeLocal),
                                LocaleController.getString(R.string.KronoPanicActionLogout)
                        };
                        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
                        builder.setTitle(LocaleController.getString(R.string.KronoVaultPanicActionRow));
                        builder.setItems(items, (d, which) -> {
                            KronoConfig.setHiddenPanicAction(which);
                            if (listAdapter != null && hiddenPanicActionRow >= 0) {
                                listAdapter.notifyItemChanged(hiddenPanicActionRow);
                            }
                        });
                        showDialog(builder.create());
                    };
                    if (KronoHiddenLockHelper.isProtectionConfigured(getParentActivity())) {
                        KronoHiddenLockHelper.authenticate(
                                this,
                                LocaleController.getString(R.string.KronoVaultTitle),
                                LocaleController.getString(R.string.KronoVaultPanicActionRow),
                                true,
                                pickAction,
                                null
                        );
                    } else {
                        pickAction.run();
                    }
                }
            } else if (position == hiddenVaultBiometricRow) {
                if (!KronoHiddenLockHelper.canUseBiometrics(getParentActivity())) {
                    BulletinFactory.of(this).createSimpleBulletin(R.drawable.fingerprint, LocaleController.getString(R.string.KronoVaultNoBioDevice)).show();
                } else {
                    Runnable toggleBio = () -> {
                        boolean newVal = !KronoConfig.hiddenUseBiometric;
                        KronoConfig.setHiddenUseBiometric(newVal);
                        if (newVal) {
                            KronoConfig.markHiddenBiometricConfirmed();
                        }
                        if (listAdapter != null) {
                            if (hiddenVaultBiometricRow >= 0) {
                                listAdapter.notifyItemChanged(hiddenVaultBiometricRow);
                            }
                            if (hiddenVaultLockMethodRow >= 0) {
                                listAdapter.notifyItemChanged(hiddenVaultLockMethodRow);
                            }
                        }
                    };
                    if (KronoHiddenLockHelper.isProtectionConfigured(getParentActivity())) {
                        KronoHiddenLockHelper.authenticate(
                                this,
                                LocaleController.getString(R.string.KronoVaultTitle),
                                LocaleController.getString(R.string.KronoVaultBiometric),
                                true,
                                toggleBio,
                                null
                        );
                    } else {
                        toggleBio.run();
                    }
                }
            } else if (position == hiddenVaultMuteNotifRow) {
                Runnable toggleMute = () -> {
                    KronoConfig.setHiddenMuteNotifications(!KronoConfig.hiddenMuteNotifications);
                    if (listAdapter != null && hiddenVaultMuteNotifRow >= 0) {
                        listAdapter.notifyItemChanged(hiddenVaultMuteNotifRow);
                    }
                };
                if (KronoHiddenLockHelper.isProtectionConfigured(getParentActivity())) {
                    KronoHiddenLockHelper.authenticate(
                            this,
                            LocaleController.getString(R.string.KronoVaultTitle),
                            LocaleController.getString(R.string.KronoVaultMuteNotif),
                            true,
                            toggleMute,
                            null
                    );
                } else {
                    toggleMute.run();
                }
            } else if (position == hiddenVaultHideFolderChatsRow) {
                Runnable toggleHideFolderChats = () -> {
                    KronoConfig.setHiddenHideFolderChatsEverywhere(!KronoConfig.hiddenHideFolderChatsEverywhere);
                    if (listAdapter != null && hiddenVaultHideFolderChatsRow >= 0) {
                        listAdapter.notifyItemChanged(hiddenVaultHideFolderChatsRow);
                    }
                    getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
                };
                if (KronoHiddenLockHelper.isProtectionConfigured(getParentActivity())) {
                    KronoHiddenLockHelper.authenticate(
                            this,
                            LocaleController.getString(R.string.KronoVaultTitle),
                            LocaleController.getString(R.string.KronoVaultHideFolderChats),
                            true,
                            toggleHideFolderChats,
                            null
                    );
                } else {
                    toggleHideFolderChats.run();
                }
            } else if (position == hiddenVaultAutoLockRow) {
                Runnable toggleAutoLock = () -> {
                    KronoConfig.setHiddenAutoLockOnBackground(!KronoConfig.hiddenAutoLockOnBackground);
                    if (listAdapter != null && hiddenVaultAutoLockRow >= 0) {
                        listAdapter.notifyItemChanged(hiddenVaultAutoLockRow);
                    }
                };
                if (KronoHiddenLockHelper.isProtectionConfigured(getParentActivity())) {
                    KronoHiddenLockHelper.authenticate(
                            this,
                            LocaleController.getString(R.string.KronoVaultTitle),
                            LocaleController.getString(R.string.KronoVaultAutoLock),
                            true,
                            toggleAutoLock,
                            null
                    );
                } else {
                    toggleAutoLock.run();
                }
            } else if (position == lockPrivacySettingsRow) {
                if (!KronoConfig.lockPrivacySettings) {
                    KronoHiddenLockHelper.ensureProtectionConfigured(this, () -> {
                        KronoConfig.setLockPrivacySettings(true);
                        if (listAdapter != null && lockPrivacySettingsRow >= 0) {
                            listAdapter.notifyItemChanged(lockPrivacySettingsRow);
                        }
                    });
                } else {
                    KronoHiddenLockHelper.authenticate(
                            this,
                            LocaleController.getString(R.string.KronoVaultTitle),
                            LocaleController.getString(R.string.KronoLockPrivacySettings),
                            true,
                            () -> {
                                KronoConfig.setLockPrivacySettings(false);
                                if (listAdapter != null && lockPrivacySettingsRow >= 0) {
                                    listAdapter.notifyItemChanged(lockPrivacySettingsRow);
                                }
                            },
                            null
                    );
                }
            } else if (position == publicPrivacyModeRow) {
                boolean newVal = !KronoConfig.publicPrivacyMode;
                KronoConfig.setPublicPrivacyMode(newVal);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(newVal);
                }
                if (getParentActivity() instanceof LaunchActivity) {
                    ((LaunchActivity) getParentActivity()).updateKronoPublicModeFlagSecure();
                }
            } else if (position == hidePhoneNumberRow) {
                KronoConfig.setHidePhoneNumber(!KronoConfig.hidePhoneNumber);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hidePhoneNumber);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.mainUserInfoChanged);
            } else if (position == hideChatListNamesRow) {
                KronoConfig.setHideChatListNamesAvatars(!KronoConfig.hideChatListNamesAvatars);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideChatListNamesAvatars);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            } else if (position == blockSecretChatsRow) {
                KronoConfig.setBlockSecretChats(!KronoConfig.blockSecretChats);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.blockSecretChats);
                }
            } else if (position == antiDeleteMessagesRow) {
                KronoConfig.setAntiDeleteMessages(!KronoConfig.antiDeleteMessages);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.antiDeleteMessages);
                }
                if (listAdapter != null) {
                    if (antiDeleteMediaPrefetchRow >= 0) {
                        listAdapter.notifyItemChanged(antiDeleteMediaPrefetchRow);
                    }
                    if (antiDeleteMediaPrefetchOptionsRow >= 0) {
                        listAdapter.notifyItemChanged(antiDeleteMediaPrefetchOptionsRow);
                    }
                }
            } else if (position == antiDeleteExcludeChannelsRow) {
                KronoConfig.setAntiDeleteExcludeChannels(!KronoConfig.antiDeleteExcludeChannels);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.antiDeleteExcludeChannels);
                }
            } else if (position == antiDeleteMediaPrefetchRow) {
                if (!KronoConfig.antiDeleteMessages) {
                    org.telegram.ui.Components.BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoAntiDeletePrefetchNeedAntiDelete))
                            .show();
                } else {
                    showAntiDeleteMediaPrefetchModeDialog();
                }
            } else if (position == antiDeleteMediaPrefetchOptionsRow) {
                if (!KronoConfig.antiDeleteMessages) {
                    org.telegram.ui.Components.BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoAntiDeletePrefetchNeedAntiDelete))
                            .show();
                } else if (KronoConfig.antiDeleteMediaPrefetchMode == KronoConfig.ANTI_DELETE_PREFETCH_OFF) {
                    org.telegram.ui.Components.BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.KronoAntiDeletePrefetchOffHint))
                            .show();
                } else {
                    showAntiDeleteMediaPrefetchOptionsDialog();
                }
            } else if (position == antiDeleteAutoCleanRow) {
                KronoDeletedMessagesActivity.showAutoCleanDialog(this, () -> {
                    if (listAdapter != null && antiDeleteAutoCleanRow >= 0) {
                        listAdapter.notifyItemChanged(antiDeleteAutoCleanRow);
                    }
                });
            } else if (position == antiDeleteArchiveRow) {
                presentFragment(new KronoDeletedMessagesActivity());
            } else if (position == saveEditHistoryRow) {
                KronoConfig.setSaveEditHistory(!KronoConfig.saveEditHistory);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.saveEditHistory);
                }
            } else if (position == confirmBeforeCallRow) {
                KronoConfig.setConfirmBeforeCall(!KronoConfig.confirmBeforeCall);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.confirmBeforeCall);
                }
            } else if (position == unlimitedViewOnceRow) {
                KronoConfig.setUnlimitedViewOnce(!KronoConfig.unlimitedViewOnce);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.unlimitedViewOnce);
                }
            } else if (position == viewOnceAllowSaveRow) {
                KronoConfig.setViewOnceAllowSaveAndScreenshots(!KronoConfig.viewOnceAllowSaveAndScreenshots);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.viewOnceAllowSaveAndScreenshots);
                }
            } else if (position == allowRestrictedContentBypassRow) {
                KronoConfig.setAllowRestrictedContentBypass(!KronoConfig.allowRestrictedContentBypass);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.allowRestrictedContentBypass);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, 0);
            } else if (position == zeroTelemetryRow) {
                boolean enableAll = !KronoConfig.areAllTelemetryBlockersEnabled();
                KronoConfig.setZeroTelemetry(enableAll);
                updateVisibleTelemetryActionRow();
                updateVisibleCheckCell(blockTelegramTelemetryRow, KronoConfig.isBlockTelegramTelemetry());
                updateVisibleCheckCell(disableFirebaseAnalyticsRow, KronoConfig.isDisableFirebaseAnalytics());
                updateVisibleCheckCell(blockSponsoredMessagesRow, KronoConfig.isBlockSponsoredMessages());
                updateVisibleCheckCell(stripUrlTrackersRow, KronoConfig.isStripUrlTrackers());
            } else if (position == blockTelegramTelemetryRow) {
                boolean newState = !KronoConfig.isBlockTelegramTelemetry();
                KronoConfig.setBlockTelegramTelemetry(newState);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(newState);
                } else {
                    updateVisibleCheckCell(blockTelegramTelemetryRow, newState);
                }
                updateVisibleTelemetryActionRow();
            } else if (position == disableFirebaseAnalyticsRow) {
                boolean newState = !KronoConfig.isDisableFirebaseAnalytics();
                KronoConfig.setDisableFirebaseAnalytics(newState);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(newState);
                } else {
                    updateVisibleCheckCell(disableFirebaseAnalyticsRow, newState);
                }
                updateVisibleTelemetryActionRow();
            } else if (position == blockSponsoredMessagesRow) {
                boolean newState = !KronoConfig.isBlockSponsoredMessages();
                KronoConfig.setBlockSponsoredMessages(newState);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(newState);
                } else {
                    updateVisibleCheckCell(blockSponsoredMessagesRow, newState);
                }
                updateVisibleTelemetryActionRow();
            } else if (position == stripUrlTrackersRow) {
                boolean newState = !KronoConfig.isStripUrlTrackers();
                KronoConfig.setStripUrlTrackers(newState);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(newState);
                } else {
                    updateVisibleCheckCell(stripUrlTrackersRow, newState);
                }
                updateVisibleTelemetryActionRow();
            } else if (position == disableFirebasePushRow) {
                KronoConfig.setDisableFirebasePush(!KronoConfig.disableFirebasePush);
                KronoConfig.applyFirebasePushPreference();
                org.telegram.messenger.ApplicationLoader.reinitPushServices();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.disableFirebasePush);
                }
                BulletinFactory.of(this).createSimpleBulletin(
                        R.drawable.msg_notifications,
                        LocaleController.getString(KronoConfig.disableFirebasePush
                                ? R.string.KronoFcmDisabledToast
                                : R.string.KronoFcmEnabledToast)
                ).show();
            } else if (position == openThemesRow) {
                presentFragment(new ThemeActivity(ThemeActivity.THEME_TYPE_THEMES_BROWSER));
            } else if (position == themeEditorRow) {
                presentFragment(new KronoThemeEditorActivity());
            } else if (position == monetThemeRow) {
                showMonetThemeSelectorDialog();
            } else if (position == monetCustomAccentRow) {
                boolean newState = !KronoConfig.isMonetCustomThemesAccent();
                KronoConfig.setMonetCustomThemesAccent(newState);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(newState);
                } else {
                    updateVisibleCheckCell(monetCustomAccentRow, newState);
                }
                Theme.refreshMonetThemeIfChanged(getParentActivity(), true);
                BulletinFactory.of(this).createSimpleBulletin(
                        R.drawable.msg_palette,
                        LocaleController.getString(newState
                                ? R.string.KronoMonetCustomAccentEnabled
                                : R.string.KronoMonetCustomAccentDisabled)
                ).show();
            } else if (position == uiStyleRow) {
                showUiStyleSelectorDialog();
            } else if (position == glassModeRow) {
                showGlassModeSelectorDialog();
            } else if (position == glassSettingsBarRow) {
                if (KronoConfig.isGlassOff()) {
                    return;
                }
                KronoConfig.setGlassOnSettingsBar(!KronoConfig.glassOnSettingsBar);
                applyGlassSettingsChange(view instanceof TextCheckCell ? (TextCheckCell) view : null, KronoConfig.glassOnSettingsBar);
            } else if (position == glassSearchBarsRow) {
                if (KronoConfig.isGlassOff()) {
                    return;
                }
                KronoConfig.setGlassOnSearchBars(!KronoConfig.glassOnSearchBars);
                applyGlassSettingsChange(view instanceof TextCheckCell ? (TextCheckCell) view : null, KronoConfig.glassOnSearchBars);
            } else if (position == glassBottomBarRow) {
                if (KronoConfig.isGlassOff()) {
                    return;
                }
                KronoConfig.setGlassOnBottomBar(!KronoConfig.glassOnBottomBar);
                applyGlassSettingsChange(view instanceof TextCheckCell ? (TextCheckCell) view : null, KronoConfig.glassOnBottomBar);
            } else if (position == glassChatBarsRow) {
                if (KronoConfig.isGlassOff()) {
                    return;
                }
                KronoConfig.setGlassOnChatBars(!KronoConfig.glassOnChatBars);
                applyGlassSettingsChange(view instanceof TextCheckCell ? (TextCheckCell) view : null, KronoConfig.glassOnChatBars);
            } else if (position == hideContactsTabRow) {
                KronoConfig.setHideContactsTab(!KronoConfig.hideContactsTab);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideContactsTab);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.contactsTabVisibleToggled);
            } else if (position == hideNewsTabRow) {
                KronoConfig.setHideNewsTab(!KronoConfig.hideNewsTab);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideNewsTab);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.newsTabVisibleToggled);
            } else if (position == hideStoriesRow) {
                KronoConfig.setHideStories(!KronoConfig.hideStories);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideStories);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            } else if (position == hideStoriesFabRow) {
                KronoConfig.setHideStoriesFab(!KronoConfig.hideStoriesFab);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideStoriesFab);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            } else if (position == hideComposeFabRow) {
                KronoConfig.setHideComposeFab(!KronoConfig.hideComposeFab);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideComposeFab);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            } else if (position == hideEmojiStatusesRow) {
                KronoConfig.setHideEmojiStatuses(!KronoConfig.hideEmojiStatuses);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideEmojiStatuses);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            } else if (position == showIdAndDcRow) {
                KronoConfig.setShowIdAndDc(!KronoConfig.showIdAndDc);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.showIdAndDc);
                }
            } else if (position == disableTitleMarqueeRow) {
                KronoConfig.setDisableTitleMarquee(!KronoConfig.disableTitleMarquee);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.disableTitleMarquee);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } else if (position == smoothSplashAnimationRow) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    return;
                }
                KronoConfig.setSmoothSplashAnimation(!KronoConfig.smoothSplashAnimation);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.smoothSplashAnimation);
                }
            } else if (position == performanceClassRow) {
                showPerformanceClassDialog();
            } else if (position == emojiPackRow) {
                showEmojiPackDialog();
            } else if (position == stickerSizeRow) {
                showStickerSizeDialog();
            } else if (position == quickShortcutsRow) {
                showQuickShortcutsDialog();
            } else if (position == chatInputButtonsRow) {
                showChatInputButtonsDialog();
            } else if (position == chatTypingActionButtonRow) {
                if (KronoConfig.hideChatAttachButton) {
                    BulletinFactory.of(this).createSimpleBulletin(
                            R.raw.info,
                            LocaleController.getString(R.string.KronoTypingBtnHiddenHint)
                    ).show();
                    return;
                }
                showChatTypingButtonModeDialog();
            } else if (position == messageSwipeActionRow) {
                showMessageSwipeActionDialog();
            } else if (position == messageDoubleTapActionRow) {
                showMessageDoubleTapActionDialog();
            } else if (position == doubleTapReactionEmojiRow) {
                presentFragment(new ReactionsDoubleTapManageActivity());
                if (KronoConfig.messageDoubleTapAction != KronoConfig.DOUBLE_TAP_ACTION_REACTION) {
                    BulletinFactory.of(this).createSimpleBulletin(
                            R.raw.info,
                            LocaleController.getString(R.string.KronoDoubleTapEmojiHintNotReaction)
                    ).show();
                }
            } else if (position == confirmSendStickersGifsRow) {
                KronoConfig.setConfirmSendStickersGifs(!KronoConfig.confirmSendStickersGifs);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.confirmSendStickersGifs);
                }
            } else if (position == confirmSendVoiceRow) {
                KronoConfig.setConfirmSendVoice(!KronoConfig.confirmSendVoice);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.confirmSendVoice);
                }
            } else if (position == confirmMarkFolderReadRow) {
                KronoConfig.setConfirmMarkFolderRead(!KronoConfig.confirmMarkFolderRead);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.confirmMarkFolderRead);
                }
            } else if (position == disableNextVoiceAutoplayRow) {
                KronoConfig.setDisableNextVoiceAutoplay(!KronoConfig.disableNextVoiceAutoplay);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.disableNextVoiceAutoplay);
                }
            } else if (position == disableProximitySensorRow) {
                KronoConfig.setDisableProximitySensor(!KronoConfig.disableProximitySensor);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.disableProximitySensor);
                }
            } else if (position == pauseVideoOnBackgroundRow) {
                KronoConfig.setPauseVideoOnBackground(!KronoConfig.pauseVideoOnBackground);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.pauseVideoOnBackground);
                }
            } else if (position == roundVideoCameraRow) {
                showRoundVideoCameraDialog();
            } else if (position == roundVideoFrontFlashRow) {
                showRoundVideoFrontFlashDialog();
            } else if (position == cameraPreferWideAngleRow) {
                KronoConfig.setCameraPreferWideAngle(!KronoConfig.cameraPreferWideAngle);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.cameraPreferWideAngle);
                }
            } else if (position == cameraVideoStabilizationRow) {
                KronoConfig.setCameraVideoStabilization(!KronoConfig.cameraVideoStabilization);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.cameraVideoStabilization);
                }
            } else if (position == photoCompressionRow) {
                showPhotoCompressionDialog();
            } else if (position == deleteForAllDefaultRow) {
                KronoConfig.setDeleteForAllByDefault(!KronoConfig.deleteForAllByDefault);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.deleteForAllByDefault);
                }
            } else if (position == showTimeWithSecondsRow) {
                KronoConfig.setShowTimeWithSeconds(!KronoConfig.showTimeWithSeconds);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.showTimeWithSeconds);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } else if (position == unlimitedPinnedChatsRow) {
                KronoConfig.setUnlimitedPinnedChats(!KronoConfig.unlimitedPinnedChats);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.unlimitedPinnedChats);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload, true);
            } else if (position == unlockMoreAccountsRow) {
                KronoConfig.setUnlockMoreAccounts(!KronoConfig.unlockMoreAccounts);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.unlockMoreAccounts);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            } else if (position == quickGoToMessageRow) {
                KronoConfig.setQuickGoToMessageInSearch(!KronoConfig.quickGoToMessageInSearch);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.quickGoToMessageInSearch);
                }
            } else if (position == longClickMediaMenuRow) {
                KronoConfig.setLongClickMediaShowsMenu(!KronoConfig.longClickMediaShowsMenu);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.longClickMediaShowsMenu);
                }
            } else if (position == disablePullToNextChannelRow) {
                KronoConfig.setDisablePullToNextChannel(!KronoConfig.disablePullToNextChannel);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.disablePullToNextChannel);
                }
            } else if (position == tabModeRow) {
                showTabModeDialog();
            } else if (position == tabStyleRow) {
                showTabStyleDialog();
            } else if (position == tabStyleStrokeRow) {
                KronoConfig.setTabStyleStroke(!KronoConfig.tabStyleStroke);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.tabStyleStroke);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            } else if (position == hideTabsCountersRow) {
                KronoConfig.setHideTabsCounters(!KronoConfig.hideTabsCounters);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideTabsCounters);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            } else if (position == folderNameInHeaderRow) {
                KronoConfig.setFolderNameInHeader(!KronoConfig.folderNameInHeader);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.folderNameInHeader);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            } else if (position == disableTabsSwipeRow) {
                KronoConfig.setDisableTabsSwipe(!KronoConfig.disableTabsSwipe);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.disableTabsSwipe);
                }
                if (listAdapter != null && infiniteFolderScrollRow >= 0) {
                    listAdapter.notifyItemChanged(infiniteFolderScrollRow);
                }
            } else if (position == infiniteFolderScrollRow) {
                if (KronoConfig.disableTabsSwipe) {
                    return;
                }
                KronoConfig.setInfiniteFolderScroll(!KronoConfig.infiniteFolderScroll);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.infiniteFolderScroll);
                }
            } else if (position == showFavoritesFolderRow) {
                KronoConfig.toggleShowFavoritesFolder();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.showFavoritesFolder);
                }
                getMessagesController().syncLocalFavoritesFilter(true);
            } else if (position == showUnreadFolderRow) {
                KronoConfig.toggleShowUnreadFolder();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.showUnreadFolder);
                }
                getMessagesController().syncLocalUnreadFilter(true);
            } else if (position == hideAllChatsTabRow) {
                KronoConfig.toggleHideAllChatsTab();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.hideAllChatsTab);
                }
                getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            } else if (position == sortUnreadFirstModeRow) {
                showSortUnreadFirstModeDialog();
            } else if (position == sortUnreadFirstScopeRow) {
                if (!KronoConfig.isSortUnreadFirstEnabled()) {
                    BulletinFactory.of(this).createSimpleBulletin(
                            R.drawable.msg_info,
                            LocaleController.getString(R.string.KronoSortUnreadFirstScopeHintOff)
                    ).show();
                    return;
                }
                showSortUnreadFirstScopeDialog();
            } else if (position == autoSendFolderLogsRow) {
                KronoConfig.setAutoSendFolderSyncLogs(!KronoConfig.autoSendFolderSyncLogs);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.autoSendFolderSyncLogs);
                }
            } else if (position == sendFolderLogsNowRow) {
                FolderSyncLogger.sendLogsToSavedMessages(
                        currentAccount,
                        true,
                        "MANUAL",
                        LocaleController.getString(R.string.KronoFolderLogsManualReason),
                        fileName -> {
                            if (listAdapter != null && sendFolderLogsNowRow >= 0) {
                                listAdapter.notifyItemChanged(sendFolderLogsNowRow);
                            }
                            BulletinFactory.of(this).createSimpleBulletin(
                                    R.drawable.msg_folders,
                                    LocaleController.getString(R.string.KronoFolderLogsSent)
                            ).show();
                        },
                        err -> BulletinFactory.of(this).createSimpleBulletin(
                                R.drawable.msg_info,
                                err
                        ).show()
                );
            } else if (position == forwardNoAuthorByDefaultRow) {
                KronoConfig.setForwardNoAuthorByDefault(!KronoConfig.forwardNoAuthorByDefault);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.forwardNoAuthorByDefault);
                }
            } else if (position == spoilerWordsToggleRow) {
                KronoConfig.setSpoilerWordsEnabled(!KronoConfig.spoilerWordsEnabled);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.spoilerWordsEnabled);
                }
            } else if (position == contentFilterModeRow) {
                showContentFilterModeDialog();
            } else if (position == contentFilterScopeRow) {
                showContentFilterScopeDialog();
            } else if (position == spoilerWordsEditRow) {
                showSpoilerWordsDialog();
            } else if (position == downloadSpeedBoostRow) {
                showDownloadSpeedBoostDialog();
            } else if (position == uploadSpeedBoostRow) {
                showUploadSpeedBoostDialog();
            } else if (position == keepOriginalFilenameRow) {
                KronoConfig.setKeepOriginalFilename(!KronoConfig.keepOriginalFilename);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.keepOriginalFilename);
                }
            } else if (position == saveSentMediaToGalleryRow) {
                KronoConfig.setSaveSentMediaToGallery(!KronoConfig.saveSentMediaToGallery);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.saveSentMediaToGallery);
                }
            } else if (position == clearCacheNowRow) {
                clearCacheWithConfirmation();
            } else if (position == openStorageUsageRow) {
                presentFragment(new CacheControlActivity());
            } else if (position == freeVoiceTranscriptionRow) {
                KronoConfig.setFreeVoiceTranscription(!KronoConfig.freeVoiceTranscription);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.freeVoiceTranscription);
                }
            } else if (position == voiceTranscriptionModeRow) {
                showVoiceTranscriptionModeDialog();
            } else if (position == voiceTranscriptionLanguageRow) {
                showVoiceTranscriptionLanguageDialog();
            } else if (position == voiceTranscriptionModelsRow) {
                showVoiceTranscriptionModelsDialog();
            } else if (position == autoTranscribeShortVoiceRow) {
                KronoConfig.setAutoTranscribeShortVoice(!KronoConfig.autoTranscribeShortVoice);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.autoTranscribeShortVoice);
                }
            } else if (position == voiceTranscriptCacheRow) {
                org.telegram.messenger.KronoVoiceTranscriber.clearTranscriptCache(() -> {
                    if (isFinishing() || getParentActivity() == null) {
                        return;
                    }
                    if (listAdapter != null && voiceTranscriptCacheRow >= 0) {
                        listAdapter.notifyItemChanged(voiceTranscriptCacheRow);
                    }
                    BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, LocaleController.getString(R.string.KronoVoiceCacheCleared)).show();
                });
            } else if (position == freeChatTranslationRow) {
                KronoConfig.setFreeChatTranslation(!KronoConfig.freeChatTranslation);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.freeChatTranslation);
                }
                getMessagesController().getTranslateController().reset();
                getNotificationCenter().postNotificationName(NotificationCenter.updateSearchSettings);
                getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, 0);
            } else if (position == translationProviderRow) {
                showTranslationProviderDialog();
            } else if (position == outgoingTranslateLangRow) {
                showDefaultOutgoingTranslateLangDialog();
            } else if (position == translationDualModeRow) {
                KronoConfig.setTranslationDualMode(!KronoConfig.translationDualMode);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.translationDualMode);
                }
                getMessagesController().getTranslateController().reset();
            } else if (position == translationGlossaryRow) {
                showTranslationGlossaryDialog();
            } else if (position == aiAssistantEnabledRow) {
                KronoConfig.setAiAssistantEnabled(!KronoConfig.aiAssistantEnabled);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.aiAssistantEnabled);
                }
            } else if (position == aiProviderRow) {
                showAiProviderDialog();
            } else if (position == aiApiKeyRow) {
                showAiApiKeyDialog();
            } else if (position == aiBaseUrlRow) {
                if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
                    showOnDeviceModelsManagerDialog();
                } else {
                    showAiBaseUrlDialog();
                }
            } else if (position == aiModelRow) {
                showAiModelDialog();
            } else if (position == aiTestConnectionRow) {
                runAiConnectionTest();
            } else if (position == aiUnreadDigestRow) {
                org.telegram.messenger.KronoAiDigestHelper.openUnreadDigest(this, currentAccount);
            } else if (position == aiResponseLanguageRow) {
                showAiResponseLanguageDialog();
            } else if (position == aiSummaryMaxMessagesRow) {
                showAiSummaryMaxMessagesDialog();
            } else if (position == aiTemperatureRow) {
                showAiTemperatureDialog();
            } else if (position == aiCustomPromptsRow) {
                presentFragment(new KronoAiPromptsActivity());
            } else if (position == aiBlockPrivateChatsRow) {
                KronoConfig.setAiBlockInPrivateChats(!KronoConfig.aiBlockInPrivateChats);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.aiBlockInPrivateChats);
                }
            } else if (position == aiAnonymizeSendersRow) {
                KronoConfig.setAiAnonymizeSenders(!KronoConfig.aiAnonymizeSenders);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(KronoConfig.aiAnonymizeSenders);
                }
            } else if (position == persistentForegroundServiceRow) {
                boolean enabled = !KronoConfig.isPersistentForegroundService();
                KronoConfig.setPersistentForegroundService(enabled);
                ApplicationLoader.startPushService();
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    if (UserConfig.getInstance(a).isClientActivated()) {
                        ConnectionsManager.getInstance(a).setPushConnectionEnabled(ConnectionsManager.getInstance(a).isPushConnectionEnabled());
                    }
                }
                if (listAdapter != null) {
                    listAdapter.notifyDataSetChanged();
                }
                BulletinFactory.of(this).createSimpleBulletin(
                        R.drawable.msg_notifications,
                        LocaleController.getString(enabled
                                ? R.string.KronoPersistentEnabled
                                : R.string.KronoPersistentDisabled)
                ).show();
            } else if (position == backgroundPushConnectionRow) {
                if (KronoConfig.isPersistentForegroundService()) {
                    return;
                }
                SharedPreferences globalPrefs = MessagesController.getGlobalNotificationsSettings();
                boolean current = globalPrefs.getBoolean("pushConnection", false);
                boolean next = !current;
                globalPrefs.edit().putBoolean("pushConnection", next).apply();
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    if (a == currentAccount || UserConfig.getInstance(a).isClientActivated()) {
                        ConnectionsManager.getInstance(a).setPushConnectionEnabled(next || KronoConfig.isPersistentForegroundService() || KronoConfig.isDisableFirebasePush());
                    }
                }
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(next);
                }
            } else if (position == smartBatteryOptimizationRow) {
                boolean next = !KronoConfig.isSmartBatteryOptimization();
                KronoConfig.setSmartBatteryOptimization(next);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(next);
                }
            } else if (position == diagFcmTokenRow || position == diagFcmStatusRow) {
                showPushDiagnosticDetailsDialog();
            } else if (position == diagNotifPermRow) {
                openAppNotificationSettings();
            } else if (position == diagBatteryOptRow) {
                requestIgnoreBatteryOptimizations();
            } else if (position == diagSystemBatteryRow) {
                openBatteryOptimizationSettings();
            } else if (position == diagDcMonitorRow) {
                presentFragment(new KronoDcMonitorActivity());
            } else if (position == diagRefreshPushRow) {
                forcePushTokenReregister();
            } else if (position == diagTestNotificationRow) {
                sendTestLocalNotification();
            }
        });

        searchAdapter = new ProfileActivity.SearchAdapter(this, context, true) {
            @Override
            public void notifyDataSetChanged() {
                super.notifyDataSetChanged();
                updateSearchEmptyVisibility();
            }
        };

        searchListView = new RecyclerListView(context);
        searchListView.setSections();
        searchListView.setSectionsDrawBackground(true);
        searchListView.setClipToPadding(false);
        searchListView.setPadding(0, AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight(), 0, AndroidUtilities.navigationBarHeight);
        searchListView.setVerticalScrollBarEnabled(false);
        searchListView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        searchListView.setAdapter(searchAdapter);
        searchListView.setVisibility(View.GONE);
        searchListView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    AndroidUtilities.hideKeyboard(fragmentView);
                }
            }
        });
        searchListView.setOnItemClickListener((view, position) -> {
            ProfileActivity.SearchAdapter.SearchResult result = searchAdapter.getKronoResultAt(position);
            if (result == null) {
                return;
            }
            AndroidUtilities.hideKeyboard(fragmentView);
            if (result.kronoSection == currentSection) {
                simpleActionBar.closeSearchField(true);
                if (!TextUtils.isEmpty(result.rowName)) {
                    scrollToRow(result.rowName);
                }
            } else {
                result.open(getParentLayout());
            }
        });
        frameLayout.addView(searchListView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));

        searchEmptyView = new TextView(context);
        searchEmptyView.setText(LocaleController.getString(R.string.SettingsNoResults));
        searchEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        searchEmptyView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        searchEmptyView.setGravity(Gravity.CENTER);
        searchEmptyView.setPadding(AndroidUtilities.dp(32), AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight(), AndroidUtilities.dp(32), 0);
        searchEmptyView.setVisibility(View.GONE);
        frameLayout.addView(searchEmptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER));

        if (privacySectionUnlocked && !TextUtils.isEmpty(pendingScrollRowKey)) {
            schedulePendingRowScroll(true);
        }

        return fragmentView;
    }

    private void showMonetThemeSelectorDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Theme.ThemeInfo current = Theme.getCurrentTheme();
        String currentName = current != null ? current.name : "";
        final String[] themeKeys = new String[]{"Monet Light", "Monet Dark", "Monet AMOLED"};
        final CharSequence[] items = new CharSequence[]{
                ("Monet Light".equals(currentName) ? "✓ " : "") + LocaleController.getString(R.string.KronoMonetLight),
                ("Monet Dark".equals(currentName) ? "✓ " : "") + LocaleController.getString(R.string.KronoMonetDark),
                ("Monet AMOLED".equals(currentName) ? "✓ " : "") + LocaleController.getString(R.string.KronoMonetAmoled)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoMonetTheme));
        builder.setItems(items, (dialog, which) -> {
            String key = themeKeys[which];
            Theme.ThemeInfo themeInfo = Theme.getTheme(key);
            if (themeInfo != null) {
                applyThemeAndPersist(themeInfo, true);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false, true);
                if (parentLayout != null) {
                    parentLayout.rebuildFragments(INavigationLayout.REBUILD_FLAG_REBUILD_LAST);
                }
                if (listAdapter != null && monetThemeRow >= 0) {
                    listAdapter.notifyItemChanged(monetThemeRow);
                }
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_theme, LocaleController.formatString(R.string.KronoThemeApplied, key)).show();
            } else {
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.formatString(R.string.KronoThemeLoadFailed, key)).show();
            }
            dialog.dismiss();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void applyThemeAndPersist(Theme.ThemeInfo themeInfo, boolean turnOffAutoNight) {
        if (themeInfo == null) {
            return;
        }
        SharedPreferences themeConfig = ApplicationLoader.applicationContext.getSharedPreferences("themeconfig", Activity.MODE_PRIVATE);
        themeConfig.edit()
                .putString(themeInfo.isDark() ? "lastDarkTheme" : "lastDayTheme", themeInfo.getKey())
                .commit();
        Theme.applyTheme(themeInfo, false);
        EmojiThemes.saveCustomTheme(themeInfo, themeInfo.currentAccentId);
        if (turnOffAutoNight) {
            Theme.turnOffAutoNight(this);
        } else if (themeInfo.isDark() && Theme.selectedAutoNightType != Theme.AUTO_NIGHT_TYPE_NONE) {
            Theme.setCurrentNightTheme(themeInfo);
            Theme.saveAutoNightThemeConfig();
        }
    }

    private void showUiStyleSelectorDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.uiStyle == 0 ? "✓ " : "") + LocaleController.getString(R.string.KronoUiStyleMaterial),
                (KronoConfig.uiStyle == 1 ? "✓ " : "") + LocaleController.getString(R.string.KronoUiStyleIos),
                (KronoConfig.uiStyle == 2 ? "✓ " : "") + LocaleController.getString(R.string.KronoUiStyleClassic)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoUiStyleDialogTitle));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setUiStyle(which);
            int recommendedRadius = KronoConfig.getRecommendedBubbleRadius();
            if (SharedConfig.bubbleRadius != recommendedRadius) {
                SharedConfig.bubbleRadius = recommendedRadius;
                SharedPreferences preferences = MessagesController.getGlobalMainSettings();
                preferences.edit().putInt("bubbleRadius", SharedConfig.bubbleRadius).apply();
            }

            Theme.refreshThemeColors();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false, true);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            if (listView != null) {
                listView.refreshSectionsStyle();
            }
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
            if (parentLayout != null) {
                parentLayout.rebuildAllFragmentViews(true, true);
            }
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_theme, LocaleController.formatString(R.string.KronoStyleApplied, KronoConfig.getUiStyleName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void applyGlassSettingsChange(TextCheckCell cell, boolean checked) {
        if (cell != null) {
            cell.setChecked(checked);
        }
        Theme.refreshThemeColors();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false, true);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
        if (simpleActionBar != null) {
            simpleActionBar.updateColors();
        }
        if (listView != null) {
            listView.refreshSectionsStyle();
        }
        if (parentLayout != null) {
            parentLayout.rebuildAllFragmentViews(true, true);
        }
    }

    private void showGlassModeSelectorDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.glassMode == KronoConfig.GLASS_MODE_LIQUID ? "✓ " : "")
                        + (Build.VERSION.SDK_INT >= 33
                                ? LocaleController.getString(R.string.KronoGlassLiquidDesc)
                                : LocaleController.getString(R.string.KronoGlassLiquidSpecular)),
                (KronoConfig.glassMode == KronoConfig.GLASS_MODE_FROSTED ? "✓ " : "") + LocaleController.getString(R.string.KronoGlassFrostedDesc),
                (KronoConfig.glassMode == KronoConfig.GLASS_MODE_OFF ? "✓ " : "") + LocaleController.getString(R.string.KronoGlassOff)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoGlassMode));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setGlassMode(which);
            applyGlassSettingsChange(null, false);
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_theme, LocaleController.formatString(R.string.KronoGlassApplied, KronoConfig.getGlassModeName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showVoiceTranscriptionModeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.voiceTranscriptionMode == KronoConfig.VOICE_TRANSCRIBE_MODE_AUTO ? "✓ " : "") + LocaleController.getString(R.string.KronoVoiceModeAuto),
                (KronoConfig.voiceTranscriptionMode == KronoConfig.VOICE_TRANSCRIBE_MODE_LOCAL_ONLY ? "✓ " : "") + LocaleController.getString(R.string.KronoVoiceModeLocal)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoVoiceModeDialogTitle));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setVoiceTranscriptionMode(which);
            if (listAdapter != null && voiceTranscriptionModeRow >= 0) {
                listAdapter.notifyItemChanged(voiceTranscriptionModeRow);
            }
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.formatString(R.string.KronoModeApplied, KronoConfig.getVoiceTranscriptionModeName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showVoiceTranscriptionLanguageDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final String[] codes = org.telegram.messenger.KronoVoiceTranscriber.getSelectableLanguageCodes();
        final CharSequence[] items = new CharSequence[codes.length];
        for (int i = 0; i < codes.length; i++) {
            boolean selected = codes[i].equalsIgnoreCase(KronoConfig.voiceTranscriptionLanguage);
            String label = org.telegram.messenger.KronoVoiceTranscriber.getLanguageDisplayName(codes[i]);
            if (!"auto".equals(codes[i])) {
                org.telegram.messenger.KronoVoiceTranscriber.LanguageModelSpec spec = org.telegram.messenger.KronoVoiceTranscriber.getModelSpec(codes[i]);
                if (spec != null) {
                    label += " (" + spec.approxSize + ")";
                }
            }
            items[i] = (selected ? "✓ " : "") + label;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoVoiceLang));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setVoiceTranscriptionLanguage(codes[which]);
            if (listAdapter != null && voiceTranscriptionLanguageRow >= 0) {
                listAdapter.notifyItemChanged(voiceTranscriptionLanguageRow);
            }
            refreshVoiceModelsStatus();
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.formatString(R.string.KronoVoiceLangApplied, KronoConfig.getVoiceTranscriptionLanguageName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showVoiceTranscriptionModelsDialog() {
        if (getParentActivity() == null) {
            return;
        }
        org.telegram.messenger.KronoVoiceTranscriber.LanguageModelSpec spec = org.telegram.messenger.KronoVoiceTranscriber.getModelSpec(KronoConfig.voiceTranscriptionLanguage);
        String activeName = spec != null ? (org.telegram.messenger.KronoVoiceTranscriber.getLanguageDisplayName(spec.code) + " (" + spec.approxSize + ")") : KronoConfig.getVoiceTranscriptionLanguageName();
        boolean isDownloaded = org.telegram.messenger.KronoVoiceTranscriber.isModelDownloaded(KronoConfig.voiceTranscriptionLanguage);

        final CharSequence[] items = new CharSequence[]{
                LocaleController.formatString(isDownloaded ? R.string.KronoVoiceModelCheck : R.string.KronoVoiceModelDownloadNow, activeName),
                LocaleController.formatString(R.string.KronoVoiceModelDelete, voiceModelsStatusText)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoVoiceModels));
        builder.setItems(items, (dialog, which) -> {
            dialog.dismiss();
            if (which == 0) {
                voiceModelsStatusText = LocaleController.getString(R.string.KronoDownloading);
                if (listAdapter != null && voiceTranscriptionModelsRow >= 0) {
                    listAdapter.notifyItemChanged(voiceTranscriptionModelsRow);
                }
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.formatString(R.string.KronoDownloadingModel, activeName)).show();
                org.telegram.messenger.KronoVoiceTranscriber.downloadModelAsync(KronoConfig.voiceTranscriptionLanguage, (ok, msg) -> {
                    if (isFinishing() || getParentActivity() == null || fragmentView == null) {
                        return;
                    }
                    refreshVoiceModelsStatus();
                    BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, msg).show();
                });
            } else {
                org.telegram.messenger.KronoVoiceTranscriber.deleteAllModels(() -> {
                    if (isFinishing() || getParentActivity() == null || fragmentView == null) {
                        return;
                    }
                    refreshVoiceModelsStatus();
                    BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, LocaleController.getString(R.string.KronoVoiceModelsDeleted)).show();
                });
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showTranslationProviderDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] providerValues = new int[]{
                KronoConfig.TRANSLATE_PROVIDER_TELEGRAM,
                KronoConfig.TRANSLATE_PROVIDER_GOOGLE,
                KronoConfig.TRANSLATE_PROVIDER_YANDEX,
                KronoConfig.TRANSLATE_PROVIDER_LINGVA
        };
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.translationProvider == KronoConfig.TRANSLATE_PROVIDER_TELEGRAM ? "✓ " : "") + LocaleController.getString(R.string.KronoProviderTelegram),
                (KronoConfig.translationProvider == KronoConfig.TRANSLATE_PROVIDER_GOOGLE ? "✓ " : "") + "Google Translate",
                (KronoConfig.translationProvider == KronoConfig.TRANSLATE_PROVIDER_YANDEX ? "✓ " : "") + "Yandex Translate",
                (KronoConfig.translationProvider == KronoConfig.TRANSLATE_PROVIDER_LINGVA ? "✓ " : "") + "Lingva Translate"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoTranslationProviderDialog));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setTranslationProvider(providerValues[which]);
            getMessagesController().getTranslateController().reset();
            getNotificationCenter().postNotificationName(NotificationCenter.updateSearchSettings);
            getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, 0);
            if (listAdapter != null && translationProviderRow >= 0) {
                listAdapter.notifyItemChanged(translationProviderRow);
            }
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_translate, LocaleController.formatString(R.string.KronoProviderApplied, KronoConfig.getTranslationProviderName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showDefaultOutgoingTranslateLangDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final String[] codes = org.telegram.messenger.KronoTranslateManager.OUTGOING_LANG_CODES;
        final CharSequence[] labels = new CharSequence[codes.length];
        for (int i = 0; i < codes.length; i++) {
            boolean selected = codes[i].equalsIgnoreCase(KronoConfig.outgoingTranslateLang);
            labels[i] = (selected ? "✓ " : "") + org.telegram.messenger.KronoTranslateManager.getOutgoingLanguageDisplayName(codes[i]);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoOutgoingTranslateLang));
        builder.setItems(labels, (dialog, which) -> {
            KronoConfig.setOutgoingTranslateLang(codes[which]);
            if (listAdapter != null && outgoingTranslateLangRow >= 0) {
                listAdapter.notifyItemChanged(outgoingTranslateLangRow);
            }
            dialog.dismiss();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showTranslationGlossaryDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final EditTextBoldCursor input = new EditTextBoldCursor(getParentActivity());
        input.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        input.setHint(LocaleController.getString(R.string.KronoTranslationGlossaryHint));
        input.setText(KronoConfig.translationGlossaryTerms != null ? KronoConfig.translationGlossaryTerms : "");
        input.setSingleLine(false);
        input.setMinLines(3);
        input.setMaxLines(6);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setBackgroundDrawable(Theme.createEditTextDrawable(getParentActivity(), true));
        input.setSelection(input.length());

        FrameLayout container = new FrameLayout(getParentActivity());
        container.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), 0);
        container.addView(input, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoTranslationGlossary));
        builder.setMessage(LocaleController.getString(R.string.KronoTranslationGlossaryDesc));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            KronoConfig.setTranslationGlossaryTerms(input.getText() != null ? input.getText().toString() : "");
            getMessagesController().getTranslateController().reset();
            if (listAdapter != null && translationGlossaryRow >= 0) {
                listAdapter.notifyItemChanged(translationGlossaryRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAiProviderDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] presets = new int[]{
                KronoConfig.AI_PROVIDER_GROQ,
                KronoConfig.AI_PROVIDER_GEMINI,
                KronoConfig.AI_PROVIDER_OPENROUTER,
                KronoConfig.AI_PROVIDER_MISTRAL,
                KronoConfig.AI_PROVIDER_ON_DEVICE,
                KronoConfig.AI_PROVIDER_LOCAL,
                KronoConfig.AI_PROVIDER_CUSTOM
        };
        final CharSequence[] items = new CharSequence[presets.length];
        for (int i = 0; i < presets.length; i++) {
            items[i] = (KronoConfig.aiProviderPreset == presets[i] ? "✓ " : "") + KronoConfig.getAiProviderName(presets[i]);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiProvider));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setAiProviderPreset(presets[which]);
            updateRows();
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
            dialog.dismiss();
            if (presets[which] == KronoConfig.AI_PROVIDER_ON_DEVICE && KronoLocalModelManager.resolveActiveModelFile() == null) {
                showOnDeviceModelsManagerDialog();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAiApiKeyDialog() {
        if (getParentActivity() == null) {
            return;
        }
        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(4));

        EditText editText = new EditText(getParentActivity());
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        editText.setHint(LocaleController.getString(R.string.KronoAiApiKeyHint));
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setSingleLine(true);
        editText.setText(KronoConfig.getAiApiKey());
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView note = new TextView(getParentActivity());
        note.setText(LocaleController.getString(R.string.KronoAiApiKeyBackupNote));
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        note.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        container.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiApiKey));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            boolean ok = KronoConfig.setAiApiKey(editText.getText().toString().trim());
            if (!ok && getParentActivity() != null && fragmentView != null && BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.KronoAiApiKeyEncryptError)).show();
            }
            if (listAdapter != null && aiApiKeyRow >= 0) {
                listAdapter.notifyItemChanged(aiApiKeyRow);
            }
        });
        builder.setNeutralButton(LocaleController.getString(R.string.Clear), (dialog, which) -> {
            KronoConfig.setAiApiKey("");
            if (listAdapter != null && aiApiKeyRow >= 0) {
                listAdapter.notifyItemChanged(aiApiKeyRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAiBaseUrlDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Context ctx = getParentActivity();
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(4));

        EditText editText = new EditText(ctx);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        editText.setHint(KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_LOCAL
                ? "http://127.0.0.1:11434/v1"
                : "https://api.example.com/v1");
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        editText.setSingleLine(true);
        editText.setText(KronoConfig.getEffectiveAiBaseUrl());
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_LOCAL) {
            TextView presetsLbl = new TextView(ctx);
            presetsLbl.setText(LocaleController.getString(R.string.KronoAiQuickPresetsLabel));
            presetsLbl.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            presetsLbl.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
            container.addView(presetsLbl, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 4));

            LinearLayout chipsRow = new LinearLayout(ctx);
            chipsRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] quickUrls = new String[][]{
                    {"Ollama :11434", "http://127.0.0.1:11434/v1"},
                    {"LM Studio :1234", "http://192.168.1.100:1234/v1"},
                    {"llama.cpp :8080", "http://127.0.0.1:8080/v1"}
            };
            for (int i = 0; i < quickUrls.length; i++) {
                final String targetUrl = quickUrls[i][1];
                TextView chip = new TextView(ctx);
                chip.setText(quickUrls[i][0]);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
                chip.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
                chip.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
                chip.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                        AndroidUtilities.dp(8),
                        Theme.getColor(Theme.key_windowBackgroundGray),
                        Theme.getColor(Theme.key_listSelector)
                ));
                chip.setOnClickListener(v -> {
                    editText.setText(targetUrl);
                    editText.setSelection(targetUrl.length());
                });
                chipsRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, i < quickUrls.length - 1 ? 6 : 0, 0));
            }
            container.addView(chipsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));
        }

        TextView note = new TextView(ctx);
        note.setText(LocaleController.getString(R.string.KronoAiBaseUrlHint));
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        note.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        container.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        AlertDialog.Builder builder = new AlertDialog.Builder(ctx);
        builder.setTitle(LocaleController.getString(R.string.KronoAiBaseUrl));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            String url = editText.getText().toString().trim();
            String err = KronoAiManager.validateEndpointUrl(url);
            if (err != null) {
                BulletinFactory.of(this).createErrorBulletin(err).show();
                return;
            }
            KronoConfig.setAiBaseUrl(url);
            if (listAdapter != null && aiBaseUrlRow >= 0) {
                listAdapter.notifyItemChanged(aiBaseUrlRow);
            }
        });
        if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_LOCAL) {
            builder.setNeutralButton(LocaleController.getString(R.string.KronoAiScanLanBtn), (dialog, which) -> scanLanForLocalServers());
        } else {
            builder.setNeutralButton(LocaleController.getString(R.string.KronoDefault), (dialog, which) -> {
                KronoConfig.setAiBaseUrl(KronoConfig.getDefaultAiBaseUrl(KronoConfig.aiProviderPreset));
                if (listAdapter != null && aiBaseUrlRow >= 0) {
                    listAdapter.notifyItemChanged(aiBaseUrlRow);
                }
            });
        }
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void scanLanForLocalServers() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setMessage(LocaleController.getString(R.string.KronoAiScanLanProgress));
        progress.setCanCancel(true);
        final java.util.concurrent.atomic.AtomicBoolean cancelFlag = KronoLocalAiDiscovery.discoverAsync(servers -> {
            try {
                progress.dismiss();
            } catch (Throwable ignore) {
            }
            if (getParentActivity() == null) {
                return;
            }
            if (servers == null || servers.isEmpty()) {
                AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
                b.setTitle(LocaleController.getString(R.string.KronoAiScanLanBtn));
                b.setMessage(LocaleController.getString(R.string.KronoAiScanLanNone));
                b.setNeutralButton(LocaleController.getString(R.string.KronoAiUseOfflineOption), (d, w) -> {
                    KronoConfig.setAiProviderPreset(KronoConfig.AI_PROVIDER_ON_DEVICE);
                    updateRows();
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                    if (KronoLocalModelManager.resolveActiveModelFile() == null) {
                        showOnDeviceModelsManagerDialog();
                    }
                });
                b.setPositiveButton(LocaleController.getString(R.string.OK), null);
                showDialog(b.create());
                return;
            }
            CharSequence[] items = new CharSequence[servers.size()];
            for (int i = 0; i < servers.size(); i++) {
                KronoLocalAiDiscovery.DiscoveredServer s = servers.get(i);
                items[i] = LocaleController.formatString(R.string.KronoAiScanLanServerItem, s.kind, (int) s.pingMs, s.models.size())
                        + "\n" + s.baseUrl;
            }
            AlertDialog.Builder pick = new AlertDialog.Builder(getParentActivity());
            pick.setTitle(LocaleController.getString(R.string.KronoAiScanLanPickTitle));
            pick.setItems(items, (d, idx) -> {
                KronoLocalAiDiscovery.DiscoveredServer chosen = servers.get(idx);
                KronoConfig.setAiBaseUrl(chosen.baseUrl);
                if (!chosen.models.isEmpty()) {
                    KronoConfig.setAiModel(chosen.models.get(0));
                }
                if (listAdapter != null) {
                    listAdapter.notifyDataSetChanged();
                }
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_check_s, chosen.baseUrl).show();
            });
            pick.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(pick.create());
        });
        progress.setOnCancelListener(d -> cancelFlag.set(true));
        progress.show();
    }

    private void showOnDeviceModelsManagerDialog() {
        if (getParentActivity() == null) {
            return;
        }
        java.util.List<KronoLocalModelManager.LocalModelSpec> catalog = KronoLocalModelManager.getCatalog();
        java.util.ArrayList<String> downloadedIds = KronoLocalModelManager.getDownloadedModelIds();
        String activeModel = KronoConfig.getEffectiveAiModel();

        java.util.ArrayList<CharSequence> labels = new java.util.ArrayList<>();
        java.util.ArrayList<String> actionTypes = new java.util.ArrayList<>();
        java.util.ArrayList<String> actionTargets = new java.util.ArrayList<>();

        for (KronoLocalModelManager.LocalModelSpec spec : catalog) {
            boolean ready = KronoLocalModelManager.isModelDownloaded(spec.id);
            boolean isActive = TextUtils.equals(activeModel, spec.id);
            StringBuilder sb = new StringBuilder();
            if (isActive && ready) {
                sb.append("✓ ");
            }
            sb.append(spec.title);
            if (ready) {
                java.io.File f = KronoLocalModelManager.getModelFile(spec.id);
                String size = f != null ? AndroidUtilities.formatFileSize(f.length()) : spec.approxSize;
                sb.append(" · ").append(LocaleController.formatString(R.string.KronoAiLocalDownloadedBadge, size));
            } else {
                sb.append(" · ").append(LocaleController.formatString(R.string.KronoAiLocalDownloadBtn, spec.approxSize));
            }
            labels.add(sb.toString());
            actionTypes.add(ready ? "select_or_delete" : "download");
            actionTargets.add(spec.id);
        }

        for (String id : downloadedIds) {
            if (KronoLocalModelManager.findCatalogSpec(id) == null) {
                java.io.File f = KronoLocalModelManager.getModelFile(id);
                String size = f != null ? AndroidUtilities.formatFileSize(f.length()) : "";
                boolean isActive = TextUtils.equals(activeModel, id);
                labels.add((isActive ? "✓ " : "") + id + (TextUtils.isEmpty(size) ? "" : " · " + size));
                actionTypes.add("select_or_delete");
                actionTargets.add(id);
            }
        }

        labels.add(LocaleController.getString(R.string.KronoAiLocalImportGguf));
        actionTypes.add("import");
        actionTargets.add("");

        if (!downloadedIds.isEmpty()) {
            labels.add(LocaleController.getString(R.string.KronoAiLocalDeleteAll));
            actionTypes.add("delete_all");
            actionTargets.add("");
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiLocalManageModels));
        builder.setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> {
            dialog.dismiss();
            String action = actionTypes.get(which);
            String target = actionTargets.get(which);
            if ("download".equals(action)) {
                KronoLocalModelManager.LocalModelSpec spec = KronoLocalModelManager.findCatalogSpec(target);
                if (spec != null) {
                    startCatalogModelDownload(spec, true);
                }
            } else if ("select_or_delete".equals(action)) {
                AlertDialog.Builder itemDlg = new AlertDialog.Builder(getParentActivity());
                itemDlg.setTitle(KronoLocalModelManager.getModelDisplayLabel(target));
                itemDlg.setPositiveButton(LocaleController.getString(R.string.KronoAiLocalActiveBadge), (d2, w2) -> {
                    KronoConfig.setAiModel(target);
                    updateRows();
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                    BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_check_s, LocaleController.formatString(R.string.KronoAiLocalModelReadyToast, KronoLocalModelManager.getModelDisplayLabel(target))).show();
                });
                itemDlg.setNeutralButton(LocaleController.getString(R.string.Delete), (d2, w2) -> {
                    KronoLocalModelManager.deleteModelAsync(target, () -> {
                        updateRows();
                        if (listAdapter != null) {
                            listAdapter.notifyDataSetChanged();
                        }
                    });
                });
                itemDlg.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                showDialog(itemDlg.create());
            } else if ("import".equals(action)) {
                try {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("*/*");
                    startActivityForResult(intent, REQ_IMPORT_GGUF);
                } catch (Throwable t) {
                    BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.KronoAiLocalErrInvalidGguf)).show();
                }
            } else if ("delete_all".equals(action)) {
                KronoLocalModelManager.deleteAllModelsAsync(() -> {
                    updateRows();
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                    BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.getString(R.string.KronoAiLocalModelsDeleted)).show();
                });
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        showDialog(builder.create());
    }

    private void startCatalogModelDownload(KronoLocalModelManager.LocalModelSpec spec, boolean selectWhenDone) {
        if (getParentActivity() == null || spec == null) {
            return;
        }
        AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_LOADING);
        progress.setTitle(LocaleController.getString(R.string.KronoAiLocalDownloadingTitle));
        progress.setMessage(spec.title + " (" + spec.approxSize + ")\n" + LocaleController.getString(R.string.KronoAiLocalDownloadHint));
        progress.setProgress(0);
        progress.setCanCancel(true);
        final KronoLocalModelManager.DownloadHandle[] handleRef = new KronoLocalModelManager.DownloadHandle[1];
        progress.setNegativeButton(LocaleController.getString(R.string.Cancel), (d, w) -> {
            if (handleRef[0] != null) {
                handleRef[0].cancel();
            }
        });
        progress.setOnCancelListener(d -> {
            if (handleRef[0] != null) {
                handleRef[0].cancel();
            }
        });
        progress.show();
        handleRef[0] = KronoLocalModelManager.downloadModelAsync(spec.id, new KronoLocalModelManager.DownloadListener() {
            @Override
            public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                if (percent >= 0) {
                    progress.setProgress(percent);
                }
                if (totalBytes > 0) {
                    progress.setMessage(spec.title + "\n"
                            + AndroidUtilities.formatFileSize(downloadedBytes) + " / " + AndroidUtilities.formatFileSize(totalBytes));
                }
            }

            @Override
            public void onComplete(boolean success, String modelId, String message) {
                try {
                    progress.dismiss();
                } catch (Throwable ignore) {
                }
                if (getParentActivity() == null) {
                    return;
                }
                if (success) {
                    if (selectWhenDone && !TextUtils.isEmpty(modelId)) {
                        KronoConfig.setAiModel(modelId);
                    }
                    updateRows();
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                    if (fragmentView != null && BulletinFactory.canShowBulletin(KronoSettingsActivity.this)) {
                        BulletinFactory.of(KronoSettingsActivity.this).createSimpleBulletin(R.drawable.msg_check_s, message).show();
                    }
                } else if (handleRef[0] == null || !handleRef[0].isCancelled()) {
                    AlertDialog.Builder err = new AlertDialog.Builder(getParentActivity());
                    err.setTitle(LocaleController.getString(R.string.KronoAiErrorTitle));
                    err.setMessage(!TextUtils.isEmpty(message) ? message : LocaleController.getString(R.string.KronoAiLocalErrDownloadFailed));
                    err.setPositiveButton(LocaleController.getString(R.string.OK), null);
                    showDialog(err.create());
                }
            }
        });
    }

    private void showAiModelDialog() {
        if (getParentActivity() == null) {
            return;
        }
        if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
            showOnDeviceModelsManagerDialog();
            return;
        }
        String[] suggested = KronoConfig.getPresetAiSuggestedModels(KronoConfig.aiProviderPreset);
        java.util.ArrayList<String> modelOptions = new java.util.ArrayList<>();
        String current = KronoConfig.getEffectiveAiModel();
        for (String m : suggested) {
            if (!modelOptions.contains(m)) {
                modelOptions.add(m);
            }
        }
        if (!TextUtils.isEmpty(current) && !modelOptions.contains(current)) {
            modelOptions.add(0, current);
        }
        CharSequence[] items = new CharSequence[modelOptions.size() + 2];
        for (int i = 0; i < modelOptions.size(); i++) {
            String m = modelOptions.get(i);
            items[i] = (TextUtils.equals(m, current) ? "✓ " : "") + m;
        }
        items[modelOptions.size()] = LocaleController.getString(R.string.KronoAiFetchModels);
        items[modelOptions.size() + 1] = LocaleController.getString(R.string.KronoAiCustomModel);

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiModel));
        builder.setItems(items, (dialog, which) -> {
            dialog.dismiss();
            if (which < modelOptions.size()) {
                KronoConfig.setAiModel(modelOptions.get(which));
                if (listAdapter != null && aiModelRow >= 0) {
                    listAdapter.notifyItemChanged(aiModelRow);
                }
            } else if (which == modelOptions.size()) {
                fetchAndShowRemoteModels();
            } else {
                showCustomAiModelInputDialog();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void fetchAndShowRemoteModels() {
        if (getParentActivity() == null) {
            return;
        }
        if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
            showOnDeviceModelsManagerDialog();
            return;
        }
        AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(true);
        progress.show();
        KronoAiManager.getActiveProvider().fetchModels((models, error) -> {
            try {
                progress.dismiss();
            } catch (Throwable ignore) {
            }
            if (getParentActivity() == null) {
                return;
            }
            if (!TextUtils.isEmpty(error)) {
                AlertDialog.Builder errDlg = new AlertDialog.Builder(getParentActivity());
                errDlg.setTitle(LocaleController.getString(R.string.KronoAiFetchRemoteModelsErrorTitle));
                errDlg.setMessage(error);
                if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_LOCAL) {
                    errDlg.setNeutralButton(LocaleController.getString(R.string.KronoAiScanLanBtn), (d, w) -> scanLanForLocalServers());
                    errDlg.setNegativeButton(LocaleController.getString(R.string.KronoAiUseOfflineOption), (d, w) -> {
                        KronoConfig.setAiProviderPreset(KronoConfig.AI_PROVIDER_ON_DEVICE);
                        updateRows();
                        if (listAdapter != null) {
                            listAdapter.notifyDataSetChanged();
                        }
                        if (KronoLocalModelManager.resolveActiveModelFile() == null) {
                            showOnDeviceModelsManagerDialog();
                        }
                    });
                } else {
                    errDlg.setNeutralButton(LocaleController.getString(R.string.KronoAiChangeUrlBtn), (d, w) -> showAiBaseUrlDialog());
                }
                errDlg.setPositiveButton(LocaleController.getString(R.string.OK), null);
                showDialog(errDlg.create());
                return;
            }
            if (models == null || models.isEmpty()) {
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.getString(R.string.KronoAiNoModelsFound)).show();
                return;
            }
            String current = KronoConfig.getEffectiveAiModel();
            CharSequence[] items = new CharSequence[models.size()];
            for (int i = 0; i < models.size(); i++) {
                String m = models.get(i);
                items[i] = (TextUtils.equals(m, current) ? "✓ " : "") + m;
            }
            AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
            b.setTitle(LocaleController.getString(R.string.KronoAiModel));
            b.setItems(items, (d, idx) -> {
                KronoConfig.setAiModel(models.get(idx));
                if (listAdapter != null && aiModelRow >= 0) {
                    listAdapter.notifyItemChanged(aiModelRow);
                }
            });
            b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            showDialog(b.create());
        });
    }

    private void showCustomAiModelInputDialog() {
        if (getParentActivity() == null) {
            return;
        }
        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(4));

        EditText editText = new EditText(getParentActivity());
        editText.setHint(LocaleController.getString(R.string.KronoAiModelHint));
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setSingleLine(true);
        editText.setText(KronoConfig.getEffectiveAiModel());
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiCustomModel));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            String model = editText.getText().toString().trim();
            if (!TextUtils.isEmpty(model)) {
                KronoConfig.setAiModel(model);
                if (listAdapter != null && aiModelRow >= 0) {
                    listAdapter.notifyItemChanged(aiModelRow);
                }
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void runAiConnectionTest() {
        if (aiConnectionTesting || getParentActivity() == null) {
            return;
        }
        aiConnectionTesting = true;
        if (listAdapter != null && aiTestConnectionRow >= 0) {
            listAdapter.notifyItemChanged(aiTestConnectionRow);
        }
        KronoAiManager.getActiveProvider().testConnection((ok, message, latencyMs) -> {
            aiConnectionTesting = false;
            if (listAdapter != null && aiTestConnectionRow >= 0) {
                listAdapter.notifyItemChanged(aiTestConnectionRow);
            }
            if (getParentActivity() == null) {
                return;
            }
            if (ok) {
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_check_s, message).show();
            } else {
                AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
                b.setTitle(LocaleController.getString(R.string.KronoAiErrorTitle));
                b.setMessage(message);
                String lower = message != null ? message.toLowerCase(Locale.US) : "";
                if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
                    b.setNeutralButton(LocaleController.getString(R.string.KronoAiLocalManageModels), (d, w) -> showOnDeviceModelsManagerDialog());
                } else if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_LOCAL && (lower.contains("connect") || lower.contains("timeout") || lower.contains("unreachable") || lower.contains("failed to"))) {
                    b.setNeutralButton(LocaleController.getString(R.string.KronoAiScanLanBtn), (d, w) -> scanLanForLocalServers());
                    b.setNegativeButton(LocaleController.getString(R.string.KronoAiUseOfflineOption), (d, w) -> {
                        KronoConfig.setAiProviderPreset(KronoConfig.AI_PROVIDER_ON_DEVICE);
                        updateRows();
                        if (listAdapter != null) {
                            listAdapter.notifyDataSetChanged();
                        }
                        if (KronoLocalModelManager.resolveActiveModelFile() == null) {
                            showOnDeviceModelsManagerDialog();
                        }
                    });
                } else if (lower.contains("400") || lower.contains("404") || lower.contains("model")
                        || lower.contains("decommissioned") || lower.contains("not found") || lower.contains("not exist") || lower.contains("disponibles") || lower.contains("installed")) {
                    b.setNeutralButton(LocaleController.getString(R.string.KronoAiModel), (d, w) -> fetchAndShowRemoteModels());
                }
                b.setPositiveButton(LocaleController.getString(R.string.OK), null);
                showDialog(b.create());
            }
        });
    }

    private void showAiResponseLanguageDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final String[] codes = new String[]{"auto", "es", "en", "fr", "de", "it", "pt", "ru", "uk", "ar", "tr", "nl", "ja", "ko", "zh"};
        final CharSequence[] items = new CharSequence[codes.length];
        for (int i = 0; i < codes.length; i++) {
            String label;
            if ("auto".equals(codes[i])) {
                label = LocaleController.getString(R.string.KronoAiLangAuto);
            } else {
                Locale appLocale = LocaleController.getInstance().getCurrentLocale();
                if (appLocale == null) {
                    appLocale = Locale.getDefault();
                }
                Locale loc = Locale.forLanguageTag(codes[i]);
                String d = loc.getDisplayLanguage(appLocale);
                label = !TextUtils.isEmpty(d) ? (d.substring(0, 1).toUpperCase(appLocale) + d.substring(1)) : codes[i].toUpperCase(Locale.US);
            }
            items[i] = (codes[i].equalsIgnoreCase(KronoConfig.aiResponseLanguage) ? "✓ " : "") + label;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiResponseLang));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setAiResponseLanguage(codes[which]);
            if (listAdapter != null && aiResponseLanguageRow >= 0) {
                listAdapter.notifyItemChanged(aiResponseLanguageRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAiSummaryMaxMessagesDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] vals = new int[]{20, 50, 100, KronoConfig.AI_SUMMARY_ALL_UNREAD};
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.aiSummaryMaxMessages == 20 ? "✓ " : "") + LocaleController.formatString(R.string.KronoAiSummaryCountValue, 20),
                (KronoConfig.aiSummaryMaxMessages == 50 ? "✓ " : "") + LocaleController.formatString(R.string.KronoAiSummaryCountValue, 50),
                (KronoConfig.aiSummaryMaxMessages == 100 ? "✓ " : "") + LocaleController.formatString(R.string.KronoAiSummaryCountValue, 100),
                (KronoConfig.aiSummaryMaxMessages == KronoConfig.AI_SUMMARY_ALL_UNREAD ? "✓ " : "") + LocaleController.getString(R.string.KronoAiSummaryAllUnreadUnlimited)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiSummaryMax));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setAiSummaryMaxMessages(vals[which]);
            if (listAdapter != null && aiSummaryMaxMessagesRow >= 0) {
                listAdapter.notifyItemChanged(aiSummaryMaxMessagesRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAiTemperatureDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.aiTemperatureMode == KronoConfig.AI_TEMP_PRECISE ? "✓ " : "") + LocaleController.getString(R.string.KronoAiTempPrecise),
                (KronoConfig.aiTemperatureMode == KronoConfig.AI_TEMP_BALANCED ? "✓ " : "") + LocaleController.getString(R.string.KronoAiTempBalanced),
                (KronoConfig.aiTemperatureMode == KronoConfig.AI_TEMP_CREATIVE ? "✓ " : "") + LocaleController.getString(R.string.KronoAiTempCreative)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAiTemperature));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setAiTemperatureMode(which);
            if (listAdapter != null && aiTemperatureRow >= 0) {
                listAdapter.notifyItemChanged(aiTemperatureRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showMessageSwipeActionDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.messageSwipeAction == 0 ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeReply),
                (KronoConfig.messageSwipeAction == 1 ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeEditReply),
                (KronoConfig.messageSwipeAction == 2 ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeSave),
                (KronoConfig.messageSwipeAction == 3 ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeTranslate),
                (KronoConfig.messageSwipeAction == 4 ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeForward),
                (KronoConfig.messageSwipeAction == 5 ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeCopy),
                (KronoConfig.messageSwipeAction == 6 ? "✓ " : "") + LocaleController.getString(R.string.KronoDisabled)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoMsgSwipeAction));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setMessageSwipeAction(which);
            if (listAdapter != null && messageSwipeActionRow >= 0) {
                listAdapter.notifyItemChanged(messageSwipeActionRow);
            }
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.menu_reply, LocaleController.formatString(R.string.KronoSwipeApplied, KronoConfig.getMessageSwipeActionName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showMessageDoubleTapActionDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_REACTION ? "✓ " : "") + LocaleController.getString(R.string.KronoDoubleTapReaction),
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_REPLY ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeReply),
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_EDIT_OR_REPLY ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeEditReply),
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_SAVE ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeSave),
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_TRANSLATE ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeTranslate),
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_FORWARD ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeForward),
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_COPY ? "✓ " : "") + LocaleController.getString(R.string.KronoMsgSwipeCopy),
                (KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_NONE ? "✓ " : "") + LocaleController.getString(R.string.KronoDisabled)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoDoubleTapAction));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setMessageDoubleTapAction(which);
            if (listAdapter != null) {
                if (messageDoubleTapActionRow >= 0) {
                    listAdapter.notifyItemChanged(messageDoubleTapActionRow);
                }
                if (doubleTapReactionEmojiRow >= 0) {
                    listAdapter.notifyItemChanged(doubleTapReactionEmojiRow);
                }
            }
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.menu_reply, LocaleController.formatString(R.string.KronoDoubleTapApplied, KronoConfig.getMessageDoubleTapActionName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showTabModeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.tabMode == KronoConfig.TAB_MODE_TEXT ? "✓ " : "") + LocaleController.getString(R.string.KronoTabModeTitleOnly),
                (KronoConfig.tabMode == KronoConfig.TAB_MODE_ICON_TEXT ? "✓ " : "") + LocaleController.getString(R.string.KronoTabModeIconTitle),
                (KronoConfig.tabMode == KronoConfig.TAB_MODE_ICON ? "✓ " : "") + LocaleController.getString(R.string.KronoTabModeIconOnly)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoTabMode));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setTabMode(which);
            if (listAdapter != null && tabModeRow >= 0) {
                listAdapter.notifyItemChanged(tabModeRow);
            }
            getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_folders, LocaleController.formatString(R.string.KronoTabsApplied, KronoConfig.getTabModeName())).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showTabStyleDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[]{
                (KronoConfig.tabStyle == KronoConfig.TAB_STYLE_DEFAULT ? "✓ " : "") + LocaleController.getString(R.string.KronoDefault),
                (KronoConfig.tabStyle == KronoConfig.TAB_STYLE_ROUNDED ? "✓ " : "") + LocaleController.getString(R.string.KronoTabStyleRounded),
                (KronoConfig.tabStyle == KronoConfig.TAB_STYLE_PILL ? "✓ " : "") + LocaleController.getString(R.string.KronoTabStylePill),
                (KronoConfig.tabStyle == KronoConfig.TAB_STYLE_VKUI ? "✓ " : "") + LocaleController.getString(R.string.KronoTabStyleVkui),
                (KronoConfig.tabStyle == KronoConfig.TAB_STYLE_TEXT_ONLY ? "✓ " : "") + LocaleController.getString(R.string.KronoTabStyleTextOnly)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoTabStyle));
        builder.setItems(items, (dialog, which) -> {
            KronoConfig.setTabStyle(which);
            if (listAdapter != null && tabStyleRow >= 0) {
                listAdapter.notifyItemChanged(tabStyleRow);
            }
            getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
            dialog.dismiss();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_theme, LocaleController.formatString(R.string.KronoTabStyleApplied, KronoConfig.getTabStyleName())).show();
        });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private String formatUpdateCheckIntervalLabel(int hours) {
        if (hours == 1) {
            return LocaleController.getString(R.string.KronoUpdaterEveryHour);
        }
        return LocaleController.formatString(R.string.KronoUpdaterEveryHours, hours);
    }

    private String formatUpdateCheckIntervalShort(int hours) {
        if (hours == 1) {
            return LocaleController.getString(R.string.KronoUpdaterEveryHourShort);
        }
        return LocaleController.formatString(R.string.KronoUpdaterEveryHoursShort, hours);
    }

    private void showUpdateCheckIntervalDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] hoursOptions = new int[]{1, 3, 6, 12, 24};
        final int currentHours = org.telegram.messenger.KronoUpdater.getAutoCheckIntervalHours();
        final CharSequence[] items = new CharSequence[hoursOptions.length];
        for (int i = 0; i < hoursOptions.length; i++) {
            int h = hoursOptions[i];
            items[i] = (currentHours == h ? "✓ " : "") + formatUpdateCheckIntervalLabel(h);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoCheckUpdatesInterval));
        builder.setItems(items, (dialog, which) -> {
            if (which >= 0 && which < hoursOptions.length) {
                KronoConfig.setAutoCheckUpdateIntervalHours(hoursOptions[which]);
                refreshUpdatesRows();
            }
            dialog.dismiss();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void refreshUpdatesRows() {
        if (listAdapter == null || currentSection != SECTION_MAIN) {
            return;
        }
        if (checkUpdatesNowRow >= 0) {
            listAdapter.notifyItemChanged(checkUpdatesNowRow);
        }
        if (autoCheckUpdatesRow >= 0) {
            listAdapter.notifyItemChanged(autoCheckUpdatesRow);
        }
        if (autoCheckIntervalRow >= 0) {
            listAdapter.notifyItemChanged(autoCheckIntervalRow);
        }
        if (updatesInfoRow >= 0) {
            listAdapter.notifyItemChanged(updatesInfoRow);
        }
    }

    private void requestUpdateNotificationPermissionIfNeeded() {
        Activity activity = getParentActivity();
        if (activity == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (org.telegram.ui.Components.PermissionRequest.canAskPermission(Manifest.permission.POST_NOTIFICATIONS)) {
                org.telegram.ui.Components.PermissionRequest.requestPermission(Manifest.permission.POST_NOTIFICATIONS, granted -> refreshUpdatesRows());
                return;
            }
        }
        openAppNotificationSettings();
    }

    private void applyUnreadFirstSortAcrossAccounts() {
        for (int acc = 0; acc < UserConfig.MAX_ACCOUNT_COUNT; acc++) {
            if (acc == currentAccount || UserConfig.getInstance(acc).isClientActivated()) {
                MessagesController.getInstance(acc).sortDialogs(null);
                NotificationCenter.getInstance(acc).postNotificationName(NotificationCenter.dialogsNeedReload, true);
            }
        }
    }

    private void showSortUnreadFirstModeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Context context = getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.KronoSortUnreadFirst));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));

        final int[] modes = new int[]{
                KronoConfig.UNREAD_FIRST_OFF,
                KronoConfig.UNREAD_FIRST_ALL,
                KronoConfig.UNREAD_FIRST_UNMUTED
        };
        final String[] titles = new String[]{
                LocaleController.getString(R.string.KronoDisabled),
                LocaleController.getString(R.string.KronoSortUnreadFirstAll),
                LocaleController.getString(R.string.KronoSortUnreadFirstUnmuted)
        };
        final String[] descs = new String[]{
                LocaleController.getString(R.string.KronoSortUnreadFirstOffDesc),
                LocaleController.getString(R.string.KronoSortUnreadFirstAllDesc),
                LocaleController.getString(R.string.KronoSortUnreadFirstUnmutedDesc)
        };

        final int currentMode = KronoConfig.sortUnreadFirstMode;
        final AlertDialog[] dialogRef = new AlertDialog[1];

        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Theme.getSelectorDrawable(false));
            row.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(10));

            TextView titleView = new TextView(context);
            titleView.setText((currentMode == mode ? "✓ " : "") + titles[i]);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTypeface(currentMode == mode ? AndroidUtilities.bold() : android.graphics.Typeface.DEFAULT);
            titleView.setTextColor(Theme.getColor(currentMode == mode ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_dialogTextBlack));
            row.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextView descView = new TextView(context);
            descView.setText(descs[i]);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            descView.setMaxLines(3);
            descView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
            row.addView(descView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            row.setOnClickListener(v -> {
                KronoConfig.setSortUnreadFirstMode(mode);
                applyUnreadFirstSortAcrossAccounts();
                if (listAdapter != null) {
                    if (sortUnreadFirstModeRow >= 0) {
                        listAdapter.notifyItemChanged(sortUnreadFirstModeRow);
                    }
                    if (sortUnreadFirstScopeRow >= 0) {
                        listAdapter.notifyItemChanged(sortUnreadFirstScopeRow);
                    }
                }
                if (dialogRef[0] != null) {
                    dialogRef[0].dismiss();
                }
            });
            container.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        builder.setView(container);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog dialog = builder.create();
        dialogRef[0] = dialog;
        showDialog(dialog);
    }

    private void showSortUnreadFirstScopeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Context context = getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.KronoSortUnreadFirstScope));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));

        final int[] scopes = new int[]{
                KronoConfig.UNREAD_FIRST_SCOPE_FOLDERS,
                KronoConfig.UNREAD_FIRST_SCOPE_ALL_AND_FOLDERS
        };
        final String[] titles = new String[]{
                LocaleController.getString(R.string.KronoSortUnreadFirstScopeFolders),
                LocaleController.getString(R.string.KronoSortUnreadFirstScopeAllAndFolders)
        };
        final String[] descs = new String[]{
                LocaleController.getString(R.string.KronoSortUnreadFirstScopeFoldersDesc),
                LocaleController.getString(R.string.KronoSortUnreadFirstScopeAllAndFoldersDesc)
        };

        final int currentScope = KronoConfig.sortUnreadFirstScope;
        final AlertDialog[] dialogRef = new AlertDialog[1];

        for (int i = 0; i < scopes.length; i++) {
            final int scope = scopes[i];
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Theme.getSelectorDrawable(false));
            row.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(10));

            TextView titleView = new TextView(context);
            titleView.setText((currentScope == scope ? "✓ " : "") + titles[i]);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTypeface(currentScope == scope ? AndroidUtilities.bold() : android.graphics.Typeface.DEFAULT);
            titleView.setTextColor(Theme.getColor(currentScope == scope ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_dialogTextBlack));
            row.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextView descView = new TextView(context);
            descView.setText(descs[i]);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            descView.setMaxLines(3);
            descView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
            row.addView(descView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            row.setOnClickListener(v -> {
                KronoConfig.setSortUnreadFirstScope(scope);
                applyUnreadFirstSortAcrossAccounts();
                if (listAdapter != null && sortUnreadFirstScopeRow >= 0) {
                    listAdapter.notifyItemChanged(sortUnreadFirstScopeRow);
                }
                if (dialogRef[0] != null) {
                    dialogRef[0].dismiss();
                }
            });
            container.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        builder.setView(container);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog dialog = builder.create();
        dialogRef[0] = dialog;
        showDialog(dialog);
    }

    private void showDownloadSpeedBoostDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Context context = getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.KronoDownloadSpeedBoost));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));

        final int[] modes = new int[]{
                KronoConfig.DOWNLOAD_SPEED_BOOST_OFF,
                KronoConfig.DOWNLOAD_SPEED_BOOST_FAST,
                KronoConfig.DOWNLOAD_SPEED_BOOST_EXTREME
        };
        final String[] titles = new String[]{
                LocaleController.getString(R.string.KronoDisabled),
                LocaleController.getString(R.string.KronoDownloadSpeedBoostFast),
                LocaleController.getString(R.string.KronoDownloadSpeedBoostExtreme)
        };
        final String[] descs = new String[]{
                LocaleController.getString(R.string.KronoDownloadSpeedBoostOffDesc),
                LocaleController.getString(R.string.KronoDownloadSpeedBoostFastDesc),
                LocaleController.getString(R.string.KronoDownloadSpeedBoostExtremeDesc)
        };

        final int currentMode = KronoConfig.getDownloadSpeedBoost();
        final AlertDialog[] dialogRef = new AlertDialog[1];

        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Theme.getSelectorDrawable(false));
            row.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(10));

            android.widget.TextView titleView = new android.widget.TextView(context);
            titleView.setText((currentMode == mode ? "✓ " : "") + titles[i]);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTypeface(currentMode == mode ? AndroidUtilities.bold() : android.graphics.Typeface.DEFAULT);
            titleView.setTextColor(Theme.getColor(currentMode == mode ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_dialogTextBlack));
            row.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            android.widget.TextView descView = new android.widget.TextView(context);
            descView.setText(descs[i]);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            descView.setMaxLines(3);
            descView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
            row.addView(descView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            row.setOnClickListener(v -> {
                KronoConfig.setDownloadSpeedBoost(mode);
                if (listAdapter != null && downloadSpeedBoostRow >= 0) {
                    listAdapter.notifyItemChanged(downloadSpeedBoostRow);
                }
                if (dialogRef[0] != null) {
                    dialogRef[0].dismiss();
                }
                BulletinFactory.of(this).createSimpleBulletin(
                        R.drawable.msg_download,
                        LocaleController.formatString(R.string.KronoDownloadSpeedBoostApplied, KronoConfig.getDownloadSpeedBoostName())
                ).show();
            });
            container.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        builder.setView(container);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        dialogRef[0] = builder.create();
        showDialog(dialogRef[0]);
    }

    private void showUploadSpeedBoostDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Context context = getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.KronoUploadSpeedBoost));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));

        final int[] modes = new int[]{
                KronoConfig.UPLOAD_SPEED_BOOST_OFF,
                KronoConfig.UPLOAD_SPEED_BOOST_FAST,
                KronoConfig.UPLOAD_SPEED_BOOST_EXTREME
        };
        final String[] titles = new String[]{
                LocaleController.getString(R.string.KronoDisabled),
                LocaleController.getString(R.string.KronoDownloadSpeedBoostFast),
                LocaleController.getString(R.string.KronoDownloadSpeedBoostExtreme)
        };
        final String[] descs = new String[]{
                LocaleController.getString(R.string.KronoUploadSpeedBoostOffDesc),
                LocaleController.getString(R.string.KronoUploadSpeedBoostFastDesc),
                LocaleController.getString(R.string.KronoUploadSpeedBoostExtremeDesc)
        };

        final int currentMode = KronoConfig.getUploadSpeedBoost();
        final AlertDialog[] dialogRef = new AlertDialog[1];

        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Theme.getSelectorDrawable(false));
            row.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(10));

            android.widget.TextView titleView = new android.widget.TextView(context);
            titleView.setText((currentMode == mode ? "✓ " : "") + titles[i]);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTypeface(currentMode == mode ? AndroidUtilities.bold() : android.graphics.Typeface.DEFAULT);
            titleView.setTextColor(Theme.getColor(currentMode == mode ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_dialogTextBlack));
            row.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            android.widget.TextView descView = new android.widget.TextView(context);
            descView.setText(descs[i]);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            descView.setMaxLines(3);
            descView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
            row.addView(descView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            row.setOnClickListener(v -> {
                KronoConfig.setUploadSpeedBoost(mode);
                if (listAdapter != null && uploadSpeedBoostRow >= 0) {
                    listAdapter.notifyItemChanged(uploadSpeedBoostRow);
                }
                if (dialogRef[0] != null) {
                    dialogRef[0].dismiss();
                }
                BulletinFactory.of(this).createSimpleBulletin(
                        R.drawable.msg_send,
                        LocaleController.formatString(R.string.KronoUploadSpeedBoostApplied, KronoConfig.getUploadSpeedBoostName())
                ).show();
            });
            container.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        builder.setView(container);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        dialogRef[0] = builder.create();
        showDialog(dialogRef[0]);
    }

    private void showPerformanceClassDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Context context = getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.KronoPerfClassTitle));

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));

        int measured = SharedConfig.getMeasuredDevicePerformanceClass();
        final int[] classes = new int[]{
                KronoConfig.PERF_CLASS_AUTO,
                SharedConfig.PERFORMANCE_CLASS_LOW,
                SharedConfig.PERFORMANCE_CLASS_AVERAGE,
                SharedConfig.PERFORMANCE_CLASS_HIGH
        };
        final String[] titles = new String[]{
                LocaleController.formatString(R.string.KronoPerfClassAutoValue, KronoConfig.getPerformanceClassLabel(measured)),
                LocaleController.getString(R.string.KronoPerfClassLow),
                LocaleController.getString(R.string.KronoPerfClassAverage),
                LocaleController.getString(R.string.KronoPerfClassHigh)
        };
        final String[] descs = new String[]{
                LocaleController.getString(R.string.KronoPerfClassAutoDesc),
                LocaleController.getString(R.string.KronoPerfClassLowDesc),
                LocaleController.getString(R.string.KronoPerfClassAverageDesc),
                LocaleController.getString(R.string.KronoPerfClassHighDesc)
        };

        final int currentOverride = KronoConfig.getDevicePerformanceClassOverride();
        final AlertDialog[] dialogRef = new AlertDialog[1];

        for (int i = 0; i < classes.length; i++) {
            final int perfClass = classes[i];
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Theme.getSelectorDrawable(false));
            row.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(10));

            android.widget.TextView titleView = new android.widget.TextView(context);
            titleView.setText((currentOverride == perfClass ? "✓ " : "") + titles[i]);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTypeface(currentOverride == perfClass ? AndroidUtilities.bold() : android.graphics.Typeface.DEFAULT);
            titleView.setTextColor(Theme.getColor(currentOverride == perfClass ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_dialogTextBlack));
            row.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            android.widget.TextView descView = new android.widget.TextView(context);
            descView.setText(descs[i]);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            descView.setMaxLines(3);
            descView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
            row.addView(descView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            row.setOnClickListener(v -> {
                KronoConfig.setDevicePerformanceClassOverride(perfClass);
                if (listAdapter != null && performanceClassRow >= 0) {
                    listAdapter.notifyItemChanged(performanceClassRow);
                }
                if (dialogRef[0] != null) {
                    dialogRef[0].dismiss();
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
                BulletinFactory.of(this).createSimpleBulletin(
                        R.drawable.msg_speed,
                        LocaleController.formatString(R.string.KronoPerfClassApplied, KronoConfig.getPerformanceClassLabel(perfClass))
                ).show();
            });
            container.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        builder.setView(container);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        dialogRef[0] = builder.create();
        showDialog(dialogRef[0]);
    }

    private void showContentFilterModeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        String[] options = new String[]{
                LocaleController.getString(R.string.KronoFilterModeSpoiler),
                LocaleController.getString(R.string.KronoFilterModeCollapse),
                LocaleController.getString(R.string.KronoFilterModeHide)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoContentFilterMode));
        builder.setItems(options, (dialog, which) -> {
            KronoConfig.setContentFilterMode(which);
            if (listAdapter != null && contentFilterModeRow >= 0) {
                listAdapter.notifyItemChanged(contentFilterModeRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showContentFilterScopeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        String[] options = new String[]{
                LocaleController.getString(R.string.KronoFilterScopeAll),
                LocaleController.getString(R.string.KronoFilterScopeChannels)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoContentFilterScope));
        builder.setItems(options, (dialog, which) -> {
            KronoConfig.setContentFilterScope(which);
            if (listAdapter != null && contentFilterScopeRow >= 0) {
                listAdapter.notifyItemChanged(contentFilterScopeRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showSpoilerWordsDialog() {
        if (getParentActivity() == null) {
            return;
        }
        Context context = getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(R.string.KronoSpoilerWordsDialogTitle));

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(24);
        layout.setPadding(pad, AndroidUtilities.dp(10), pad, AndroidUtilities.dp(4));

        TextView syntaxHint = new TextView(context);
        syntaxHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        syntaxHint.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        int matchHits = org.telegram.messenger.KronoContentFilterManager.getSessionMatchCount();
        String hintStr = LocaleController.getString(R.string.KronoContentFilterSyntaxHint);
        if (matchHits > 0) {
            hintStr += "\n" + LocaleController.formatString(R.string.KronoFilterHitsSummary, matchHits);
        }
        syntaxHint.setText(hintStr);
        layout.addView(syntaxHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        final EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setHintColor(Theme.getColor(Theme.key_dialogTextHint));
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        editText.setBackground(Theme.createEditTextDrawable(context, true));
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        editText.setMinLines(2);
        editText.setMaxLines(6);
        editText.setHint(LocaleController.getString(R.string.KronoSpoilerWordsHint));
        editText.setText(KronoConfig.spoilerWordsRaw);
        editText.setSelection(editText.getText().length());
        editText.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        editText.setCursorSize(AndroidUtilities.dp(20));
        editText.setCursorWidth(1.5f);
        layout.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        LinearLayout toolsRow = new LinearLayout(context);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);

        TextView presetsBtn = new TextView(context);
        presetsBtn.setText(LocaleController.getString(R.string.KronoFilterPresetsBtn));
        presetsBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        presetsBtn.setTypeface(AndroidUtilities.bold());
        presetsBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        presetsBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
        presetsBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), Theme.getColor(Theme.key_windowBackgroundGray)));
        presetsBtn.setOnClickListener(v -> {
            String[] presetLabels = new String[]{
                    LocaleController.getString(R.string.KronoFilterPresetCrypto),
                    LocaleController.getString(R.string.KronoFilterPresetPromo),
                    LocaleController.getString(R.string.KronoFilterPresetPhones),
                    LocaleController.getString(R.string.KronoFilterPresetCaps)
            };
            String[] presetPatterns = new String[]{
                    org.telegram.messenger.KronoContentFilterManager.PRESET_CRYPTO_SPAM,
                    org.telegram.messenger.KronoContentFilterManager.PRESET_PROMO_LINKS,
                    org.telegram.messenger.KronoContentFilterManager.PRESET_PHONE_INVITES,
                    org.telegram.messenger.KronoContentFilterManager.PRESET_ALL_CAPS
            };
            AlertDialog.Builder pb = new AlertDialog.Builder(context);
            pb.setTitle(LocaleController.getString(R.string.KronoFilterPresetsBtn));
            pb.setItems(presetLabels, (pd, pWhich) -> {
                if (pWhich >= 0 && pWhich < presetPatterns.length) {
                    String updated = org.telegram.messenger.KronoContentFilterManager.appendRuleLine(editText.getText().toString(), presetPatterns[pWhich]);
                    editText.setText(updated);
                    editText.setSelection(updated.length());
                }
            });
            showDialog(pb.create());
        });
        toolsRow.addView(presetsBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));

        TextView exportBtn = new TextView(context);
        exportBtn.setText(LocaleController.getString(R.string.KronoFilterExportBtn));
        exportBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        exportBtn.setTypeface(AndroidUtilities.bold());
        exportBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        exportBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
        exportBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), Theme.getColor(Theme.key_windowBackgroundGray)));
        exportBtn.setOnClickListener(v -> {
            String content = editText.getText().toString().trim();
            if (!content.isEmpty()) {
                AndroidUtilities.addToClipboard(content);
                if (BulletinFactory.canShowBulletin(this)) {
                    BulletinFactory.of(this).createCopyBulletin(LocaleController.getString(R.string.KronoFilterExported)).show();
                }
            }
        });
        toolsRow.addView(exportBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));

        TextView importBtn = new TextView(context);
        importBtn.setText(LocaleController.getString(R.string.KronoFilterImportBtn));
        importBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        importBtn.setTypeface(AndroidUtilities.bold());
        importBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        importBtn.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
        importBtn.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), Theme.getColor(Theme.key_windowBackgroundGray)));
        importBtn.setOnClickListener(v -> {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(context);
                    if (!TextUtils.isEmpty(clip)) {
                        String merged = org.telegram.messenger.KronoContentFilterManager.mergeImportedRules(editText.getText().toString(), clip.toString());
                        editText.setText(merged);
                        editText.setSelection(merged.length());
                    }
                }
            } catch (Throwable ignore) {
            }
        });
        toolsRow.addView(importBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        layout.addView(toolsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        final EditTextBoldCursor testInput = new EditTextBoldCursor(context);
        testInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        testInput.setHintColor(Theme.getColor(Theme.key_dialogTextHint));
        testInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        testInput.setBackground(Theme.createEditTextDrawable(context, true));
        testInput.setInputType(InputType.TYPE_CLASS_TEXT);
        testInput.setHint(LocaleController.getString(R.string.KronoContentFilterTestHint));
        testInput.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        testInput.setCursorSize(AndroidUtilities.dp(18));
        testInput.setCursorWidth(1.5f);
        layout.addView(testInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        final TextView testResultView = new TextView(context);
        testResultView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        testResultView.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        layout.addView(testResultView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 2));

        builder.setView(layout);
        builder.setNeutralButton(LocaleController.getString(R.string.KronoContentFilterTestButton), null);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), null);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog alertDialog = builder.create();
        alertDialog.setOnShowListener(d -> {
            View neutralBtn = alertDialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (neutralBtn != null) {
                neutralBtn.setOnClickListener(v -> {
                    String rulesRaw = editText.getText().toString().trim();
                    org.telegram.messenger.KronoContentFilterManager.ValidationResult vr = org.telegram.messenger.KronoContentFilterManager.validateRules(rulesRaw);
                    if (vr != null && vr.errors != null && !vr.errors.isEmpty()) {
                        testResultView.setTextColor(Theme.getColor(Theme.key_text_RedRegular));
                        testResultView.setText(LocaleController.formatString(R.string.KronoContentFilterInvalidRegex, vr.errors.get(0)));
                        return;
                    }
                    String sample = testInput.getText().toString();
                    boolean matched = org.telegram.messenger.KronoContentFilterManager.testSampleText(rulesRaw, sample);
                    testResultView.setTextColor(Theme.getColor(matched ? Theme.key_windowBackgroundWhiteBlueText : Theme.key_dialogTextGray3));
                    testResultView.setText(LocaleController.getString(matched ? R.string.KronoContentFilterTestMatch : R.string.KronoContentFilterTestNoMatch));
                });
            }
            View posBtn = alertDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (posBtn != null) {
                posBtn.setOnClickListener(v -> {
                    String raw = editText.getText().toString().trim();
                    org.telegram.messenger.KronoContentFilterManager.ValidationResult vr = org.telegram.messenger.KronoContentFilterManager.validateRules(raw);
                    if (vr != null && vr.errors != null && !vr.errors.isEmpty()) {
                        testResultView.setTextColor(Theme.getColor(Theme.key_text_RedRegular));
                        testResultView.setText(LocaleController.formatString(R.string.KronoContentFilterInvalidRegex, vr.errors.get(0)));
                        return;
                    }
                    KronoConfig.setSpoilerWordsRaw(raw);
                    alertDialog.dismiss();
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                    if (!raw.isEmpty() && !KronoConfig.spoilerWordsEnabled) {
                        BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.getString(R.string.KronoSpoilerWordsSaved)).show();
                    }
                });
            }
        });
        showDialog(alertDialog);
    }

    private void clearCacheWithConfirmation() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoClearCacheDialogTitle));
        builder.setMessage(LocaleController.formatString(R.string.KronoClearCacheDialogMsg, cacheSizeText));
        builder.setPositiveButton(LocaleController.getString(R.string.Clear), (dialog, which) -> {
            cacheSizeText = LocaleController.getString(R.string.KronoClearing);
            if (listAdapter != null && clearCacheNowRow >= 0) {
                listAdapter.notifyItemChanged(clearCacheNowRow);
            }
            Utilities.globalQueue.postRunnable(() -> {
                long freed = KronoConfig.clearCacheFilesSync();
                long remaining = KronoConfig.calculateCacheSize();
                final String freedStr = AndroidUtilities.formatFileSize(freed);
                final String remainingStr = AndroidUtilities.formatFileSize(remaining);
                AndroidUtilities.runOnUIThread(() -> {
                    if (isFinishing() || getParentActivity() == null || fragmentView == null) {
                        return;
                    }
                    cacheSizeText = remainingStr;
                    if (listAdapter != null && clearCacheNowRow >= 0) {
                        listAdapter.notifyItemChanged(clearCacheNowRow);
                    }
                    BulletinFactory.of(KronoSettingsActivity.this)
                            .createSimpleBulletin(R.drawable.msg_delete, LocaleController.formatString(R.string.KronoCacheCleared, freedStr))
                            .show();
                });
            });
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private boolean isBatteryOptimizationIgnored() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || getParentActivity() == null) {
            return true;
        }
        try {
            PowerManager pm = (PowerManager) getParentActivity().getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isIgnoringBatteryOptimizations(getParentActivity().getPackageName());
        } catch (Throwable ignore) {
            return false;
        }
    }

    private boolean hasNotificationPermission() {
        if (getParentActivity() == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(getParentActivity(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return NotificationManagerCompat.from(getParentActivity()).areNotificationsEnabled();
    }

    private void requestIgnoreBatteryOptimizations() {
        if (getParentActivity() == null) {
            return;
        }
        if (KronoConfig.isPlayBuild()) {
            openBatteryOptimizationSettings();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getParentActivity().getPackageName()));
                getParentActivity().startActivity(intent);
                return;
            } catch (Throwable ignore) {
            }
        }
        openBatteryOptimizationSettings();
    }

    private void openBatteryOptimizationSettings() {
        if (getParentActivity() == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                getParentActivity().startActivity(intent);
                return;
            } catch (Throwable ignore) {
            }
        }
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getParentActivity().getPackageName()));
            getParentActivity().startActivity(intent);
        } catch (Throwable ignore) {
        }
    }

    private void openAppNotificationSettings() {
        if (getParentActivity() == null) {
            return;
        }
        try {
            Intent intent = new Intent();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                intent.setAction(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                intent.putExtra(Settings.EXTRA_APP_PACKAGE, getParentActivity().getPackageName());
            } else {
                intent.setAction(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(Uri.parse("package:" + getParentActivity().getPackageName()));
            }
            getParentActivity().startActivity(intent);
        } catch (Throwable ignore) {
        }
    }

    private void updateVisibleCheckCell(int position, boolean checked) {
        if (position < 0 || listView == null) {
            return;
        }
        RecyclerView.ViewHolder holder = listView.findViewHolderForAdapterPosition(position);
        if (holder != null && holder.itemView instanceof TextCheckCell) {
            ((TextCheckCell) holder.itemView).setChecked(checked);
        } else if (listAdapter != null) {
            listAdapter.notifyItemChanged(position);
        }
    }

    private void updateVisibleGhostRows() {
        updateVisibleCheckCell(ghostMasterRow, KronoConfig.ghostMode);
        updateVisibleCheckCell(ghostDontReadMessagesRow, KronoConfig.isGhostDontReadMessages());
        updateVisibleCheckCell(ghostDontReadStoriesRow, KronoConfig.isGhostDontReadStories());
        updateVisibleCheckCell(ghostDontSendTypingRow, KronoConfig.isGhostDontSendTyping());
        updateVisibleCheckCell(ghostDontSendOnlineRow, KronoConfig.isGhostDontSendOnline());
    }

    private void updateVisibleTelemetryActionRow() {
        if (zeroTelemetryRow < 0 || listView == null) {
            return;
        }
        String actionText = LocaleController.getString(KronoConfig.areAllTelemetryBlockersEnabled()
                ? R.string.KronoZeroTelemetryDisableAll
                : R.string.KronoZeroTelemetryEnableAll);
        RecyclerView.ViewHolder holder = listView.findViewHolderForAdapterPosition(zeroTelemetryRow);
        if (holder != null && holder.itemView instanceof TextSettingsCell) {
            ((TextSettingsCell) holder.itemView).setTextAndValue(
                    LocaleController.getString(R.string.KronoZeroTelemetry),
                    actionText,
                    true
            );
        } else if (listAdapter != null) {
            listAdapter.notifyItemChanged(zeroTelemetryRow);
        }
    }

    private void forcePushTokenReregister() {
        if (KronoConfig.isDisableFirebasePush()) {
            BulletinFactory.of(this).createSimpleBulletin(
                    R.drawable.msg_info,
                    LocaleController.getString(R.string.KronoDiagFcmDisabledMsg)
            ).show();
            return;
        }
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            UserConfig uc = UserConfig.getInstance(a);
            if (uc.isClientActivated()) {
                uc.registeredForPush = false;
                uc.saveConfig(false);
            }
        }
        SharedConfig.pushString = "";
        SharedConfig.pushStringStatus = "__REFRESHING_TOKEN__";
        PushListenerController.lastTokenError = "";
        ApplicationLoader.reinitPushServices();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
        BulletinFactory.of(this).createSimpleBulletin(
                R.drawable.msg_notifications,
                LocaleController.getString(R.string.KronoDiagRefreshingFcm)
        ).show();
        AndroidUtilities.runOnUIThread(() -> {
            if (!isFinishing() && fragmentView != null && listAdapter != null && currentSection == SECTION_NOTIFICATIONS) {
                listAdapter.notifyDataSetChanged();
            }
        }, 2500);
    }

    private void sendTestLocalNotification() {
        if (getParentActivity() == null) {
            return;
        }
        if (!hasNotificationPermission()) {
            BulletinFactory.of(this).createSimpleBulletin(
                    R.drawable.msg_info,
                    LocaleController.getString(R.string.KronoDiagNeedNotifPerm)
            ).show();
            openAppNotificationSettings();
            return;
        }
        try {
            NotificationsController.checkOtherNotificationsChannel();
            String channelId = NotificationsController.OTHER_NOTIFICATIONS_CHANNEL;
            if (TextUtils.isEmpty(channelId)) {
                channelId = "kronogram_test_channel";
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getParentActivity().getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(channelId) == null) {
                    NotificationChannel ch = new NotificationChannel(channelId, LocaleController.getString(R.string.KronoDiagTestChannel), NotificationManager.IMPORTANCE_HIGH);
                    nm.createNotificationChannel(ch);
                }
            }
            Intent launchIntent = new Intent(getParentActivity(), LaunchActivity.class);
            launchIntent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int pFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                pFlags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getActivity(getParentActivity(), 0, launchIntent, pFlags);
            NotificationCompat.Builder builder = new NotificationCompat.Builder(getParentActivity(), channelId)
                    .setSmallIcon(R.drawable.notification)
                    .setContentTitle(LocaleController.getString(R.string.KronoDiagTestTitle))
                    .setContentText(LocaleController.getString(R.string.KronoDiagTestBody))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            NotificationManagerCompat.from(getParentActivity()).notify(49199, builder.build());
            BulletinFactory.of(this).createSimpleBulletin(
                    R.drawable.msg_notifications,
                    LocaleController.getString(R.string.KronoDiagTestSent)
            ).show();
        } catch (Throwable e) {
            BulletinFactory.of(this).createSimpleBulletin(
                    R.drawable.msg_info,
                    LocaleController.formatString(R.string.KronoDiagTestError, e.getMessage() != null ? e.getMessage() : "")
            ).show();
        }
    }

    private void showPushDiagnosticDetailsDialog() {
        if (getParentActivity() == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        boolean hasGms = ApplicationLoader.getPushProvider().hasServices();
        sb.append("• ").append(LocaleController.getString(R.string.KronoDiagPlayServices)).append(": ").append(LocaleController.getString(hasGms ? R.string.KronoAvailable : R.string.KronoUnavailable)).append("\n");
        sb.append("• ").append(LocaleController.getString(R.string.KronoDiagFcm)).append(": ").append(LocaleController.getString(KronoConfig.isDisableFirebasePush() ? R.string.KronoDiagDetailDisabledByUser : R.string.KronoDiagDetailEnabled)).append("\n");
        sb.append(LocaleController.formatString(R.string.KronoDiagFcmTokenLine, TextUtils.isEmpty(SharedConfig.pushString) ? LocaleController.getString(R.string.KronoDiagDetailNotGenerated) : SharedConfig.pushString)).append("\n");
        sb.append("• ").append(LocaleController.getString(R.string.KronoDiagDetailInternalStatus)).append(": ").append(TextUtils.isEmpty(SharedConfig.pushStringStatus) ? "OK" : SharedConfig.pushStringStatus).append("\n");
        if (!TextUtils.isEmpty(PushListenerController.lastTokenError)) {
            sb.append("• ").append(LocaleController.getString(R.string.KronoDiagDetailLastFcmError)).append(": ").append(PushListenerController.lastTokenError).append("\n");
        }
        sb.append("• ").append(LocaleController.getString(R.string.KronoDiagDetailAccountRegistered)).append(": ").append(LocaleController.getString(UserConfig.getInstance(currentAccount).registeredForPush ? R.string.KronoYes : R.string.KronoNo)).append("\n");
        sb.append("• ").append(LocaleController.getString(R.string.KronoDiagDetailMtprotoPush)).append(": ").append(LocaleController.getString(ConnectionsManager.getInstance(currentAccount).isPushConnectionEnabled() ? R.string.KronoActive : R.string.KronoInactive)).append("\n");
        sb.append("• ").append(LocaleController.getString(R.string.KronoDiagServiceRunning)).append(": ").append(LocaleController.getString(NotificationsService.isRunningInForeground ? R.string.KronoRunningFg : R.string.KronoInactive)).append("\n");
        sb.append("• ").append(LocaleController.getString(R.string.KronoDiagDetailBatteryUnrestricted)).append(": ").append(LocaleController.getString(isBatteryOptimizationIgnored() ? R.string.KronoYes : R.string.KronoDiagDetailNoOptimized)).append("\n");
        if (PushListenerController.lastPushReceiveTime > 0) {
            Locale appLoc = LocaleController.getInstance().getCurrentLocale();
            String ts = new SimpleDateFormat("HH:mm:ss", appLoc != null ? appLoc : Locale.getDefault()).format(new Date(PushListenerController.lastPushReceiveTime));
            sb.append("• ").append(LocaleController.getString(R.string.KronoDiagLastPush)).append(": ").append(PushListenerController.lastPushType).append(" · ").append(ts);
        } else {
            sb.append("• ").append(LocaleController.getString(R.string.KronoDiagLastPush)).append(": ").append(LocaleController.getString(R.string.KronoDiagDetailNoneThisSession));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoDiagDetailTitle));
        builder.setMessage(sb.toString());
        if (!TextUtils.isEmpty(SharedConfig.pushString)) {
            builder.setNeutralButton(LocaleController.getString(R.string.KronoCopyToken), (d, w) -> {
                AndroidUtilities.addToClipboard(SharedConfig.pushString);
                BulletinFactory.of(KronoSettingsActivity.this).createSimpleBulletin(R.drawable.msg_copy, LocaleController.getString(R.string.KronoTokenCopied)).show();
            });
        }
        builder.setPositiveButton(LocaleController.getString(R.string.KronoReRegister), (d, w) -> forcePushTokenReregister());
        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        showDialog(builder.create());
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        public ListAdapter(Context context) {
            mContext = context;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int position = holder.getAdapterPosition();
            if (position == diagPlayServicesRow || position == diagServiceRunningRow || position == diagLastPushRow) {
                return false;
            }
            if (position == hiddenVaultBiometricRow && !KronoHiddenLockHelper.canUseBiometrics(mContext)) {
                return false;
            }
            if (position == infiniteFolderScrollRow && KronoConfig.disableTabsSwipe) {
                return false;
            }
            if (position == backgroundPushConnectionRow && KronoConfig.isPersistentForegroundService()) {
                return false;
            }
            if ((position == glassSettingsBarRow || position == glassSearchBarsRow
                    || position == glassBottomBarRow || position == glassChatBarsRow) && KronoConfig.isGlassOff()) {
                return false;
            }
            if (position == smoothSplashAnimationRow && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return false;
            }
            int type = holder.getItemViewType();
            return type == 1 || type == 2 || type == 3 || type == 6;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == categoriesHeaderRow || position == updatesHeaderRow || position == ghostHeaderRow || position == hiddenVaultHeaderRow || position == privacyExtraHeaderRow || position == telemetryHeaderRow ||
                position == themeHeaderRow || position == tabsHeaderRow || position == chatsHeaderRow || position == storageHeaderRow || position == aiHeaderRow || position == aiAssistantHeaderRow ||
                position == notifServiceHeaderRow || position == diagHeaderRow) {
                return 0; // HeaderCell
            } else if (position == highDrainAlertRow || position == privacyCategoryRow || position == appearanceCategoryRow ||
                       position == chatsCategoryRow || position == aiCategoryRow ||
                       position == notificationsCategoryRow || position == shieldCategoryRow ||
                       position == performanceAdvisorCategoryRow ||
                       position == rulesCategoryRow || position == backupCategoryRow) {
                return 1; // TextCell with icon
            } else if (position == autoCheckUpdatesRow ||
                       position == ghostMasterRow || position == ghostDontReadMessagesRow ||
                       position == ghostDontReadStoriesRow || position == ghostDontSendTypingRow ||
                       position == ghostDontSendOnlineRow || position == ghostBlockReadMediaContentsRow ||
                       position == ghostReadOnReplyRow || position == ghostForceOfflineAfterSendRow ||
                       position == hiddenVaultBiometricRow ||
                       position == hiddenVaultMuteNotifRow || position == hiddenVaultHideFolderChatsRow ||
                       position == hiddenVaultAutoLockRow || position == lockPrivacySettingsRow ||
                       position == publicPrivacyModeRow || position == hidePhoneNumberRow ||
                       position == hideChatListNamesRow || position == blockSecretChatsRow ||
                       position == antiDeleteMessagesRow || position == antiDeleteExcludeChannelsRow ||
                       position == saveEditHistoryRow || position == confirmBeforeCallRow ||
                       position == unlimitedViewOnceRow || position == viewOnceAllowSaveRow || position == allowRestrictedContentBypassRow ||
                       position == blockTelegramTelemetryRow ||
                       position == disableFirebaseAnalyticsRow || position == blockSponsoredMessagesRow ||
                       position == stripUrlTrackersRow || position == disableFirebasePushRow ||
                       position == tabStyleStrokeRow || position == hideTabsCountersRow ||
                       position == folderNameInHeaderRow || position == disableTabsSwipeRow ||
                       position == infiniteFolderScrollRow ||
                       position == confirmSendStickersGifsRow || position == confirmSendVoiceRow || position == confirmMarkFolderReadRow ||
                       position == disableNextVoiceAutoplayRow || position == disableProximitySensorRow ||
                       position == pauseVideoOnBackgroundRow || position == cameraPreferWideAngleRow || position == cameraVideoStabilizationRow ||
                       position == deleteForAllDefaultRow || position == forwardNoAuthorByDefaultRow || position == showTimeWithSecondsRow ||
                       position == unlimitedPinnedChatsRow || position == unlockMoreAccountsRow || position == quickGoToMessageRow ||
                       position == longClickMediaMenuRow || disablePullToNextChannelRow == position ||
                       position == showFavoritesFolderRow || position == showUnreadFolderRow || position == hideAllChatsTabRow || position == autoSendFolderLogsRow || position == spoilerWordsToggleRow ||
                       position == keepOriginalFilenameRow || position == saveSentMediaToGalleryRow || position == freeVoiceTranscriptionRow || position == autoTranscribeShortVoiceRow || position == freeChatTranslationRow || position == translationDualModeRow ||
                       position == aiAssistantEnabledRow || position == aiBlockPrivateChatsRow || position == aiAnonymizeSendersRow ||
                       position == persistentForegroundServiceRow || position == backgroundPushConnectionRow ||
                       position == smartBatteryOptimizationRow ||
                       position == monetCustomAccentRow ||
                       position == glassSettingsBarRow || position == glassSearchBarsRow ||
                       position == glassBottomBarRow || position == glassChatBarsRow ||
                       position == hideContactsTabRow || position == hideNewsTabRow || position == hideStoriesRow ||
                       position == hideStoriesFabRow || position == hideComposeFabRow ||
                       position == hideEmojiStatusesRow || position == showIdAndDcRow ||
                       position == disableTitleMarqueeRow || position == smoothSplashAnimationRow) {
                return 2; // TextCheckCell
            } else if (position == checkUpdatesNowRow || position == autoCheckIntervalRow || position == privacyPolicyRow ||
                       position == ghostExceptionsModeRow || position == ghostExceptionsManageRow ||
                       position == hiddenVaultOpenRow || position == hiddenVaultLockMethodRow ||
                       position == hiddenDecoyPasscodeRow || position == hiddenPanicPasscodeRow ||
                       position == hiddenPanicActionRow || position == antiDeleteMediaPrefetchRow ||
                       position == antiDeleteMediaPrefetchOptionsRow || position == antiDeleteAutoCleanRow || position == antiDeleteArchiveRow ||
                       position == zeroTelemetryRow ||
                       position == openThemesRow || position == themeEditorRow || position == monetThemeRow || position == uiStyleRow ||
                       position == glassModeRow || position == performanceClassRow ||
                       position == emojiPackRow || position == stickerSizeRow || position == quickShortcutsRow || position == chatInputButtonsRow ||
                       position == chatTypingActionButtonRow ||
                       position == roundVideoCameraRow || position == roundVideoFrontFlashRow || position == photoCompressionRow ||
                       position == tabModeRow || position == tabStyleRow ||
                       position == sortUnreadFirstModeRow || position == sortUnreadFirstScopeRow ||
                       position == sendFolderLogsNowRow ||
                       position == messageSwipeActionRow || position == messageDoubleTapActionRow ||
                       position == contentFilterModeRow || position == contentFilterScopeRow ||
                       position == spoilerWordsEditRow || position == downloadSpeedBoostRow || position == uploadSpeedBoostRow || position == clearCacheNowRow ||
                       position == openStorageUsageRow || position == voiceTranscriptionModeRow ||
                       position == voiceTranscriptionLanguageRow || position == voiceTranscriptionModelsRow || position == voiceTranscriptCacheRow ||
                       position == translationProviderRow || position == outgoingTranslateLangRow || position == translationGlossaryRow ||
                       position == aiProviderRow || position == aiApiKeyRow || position == aiBaseUrlRow ||
                       position == aiModelRow || position == aiTestConnectionRow || position == aiUnreadDigestRow || position == aiResponseLanguageRow ||
                       position == aiSummaryMaxMessagesRow || position == aiTemperatureRow || position == aiCustomPromptsRow ||
                       position == diagPlayServicesRow || position == diagFcmStatusRow ||
                       position == diagFcmTokenRow || position == diagNotifPermRow ||
                       position == diagBatteryOptRow || position == diagServiceRunningRow ||
                       position == diagLastPushRow || position == diagRefreshPushRow ||
                       position == diagTestNotificationRow || position == diagSystemBatteryRow ||
                       position == diagDcMonitorRow) {
                return 3; // TextSettingsCell
            } else if (position == doubleTapReactionEmojiRow) {
                return 6; // Dedicated TextSettingsCell with quick-reaction emoji BackupImageView
            } else if (position == highDrainAlertDividerRow || position == updatesDividerRow || position == tabsDividerRow || position == chatsDividerRow || position == aiAssistantDividerRow || position == notifDividerRow) {
                return 5; // ShadowSectionCell
            }
            return 4; // TextInfoPrivacyCell
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            final boolean flatClassic = KronoConfig.isTelegramXStyle();
            switch (viewType) {
                case 0:
                    view = new HeaderCell(mContext);
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
                case 1:
                    view = new SettingsActivity.SettingCell(mContext, getResourceProvider());
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
                case 2:
                    view = new TextCheckCell(mContext);
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
                case 3:
                case 6:
                    view = new TextSettingsCell(mContext);
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
                case 5:
                    view = new ShadowSectionCell(mContext);
                    break;
                case 4:
                default:
                    view = new TextInfoPrivacyCell(mContext);
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            int type = holder.getItemViewType();
            if (type == 0) {
                HeaderCell headerCell = (HeaderCell) holder.itemView;
                if (position == categoriesHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderSettings));
                } else if (position == updatesHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderUpdates));
                } else if (position == ghostHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderGhost));
                } else if (position == hiddenVaultHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderHiddenVault));
                } else if (position == privacyExtraHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderPrivacyExtra));
                } else if (position == telemetryHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderTelemetry));
                } else if (position == themeHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderThemes));
                } else if (position == tabsHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderTabs));
                } else if (position == chatsHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderChats));
                } else if (position == storageHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderStorage));
                } else if (position == aiHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderAi));
                } else if (position == aiAssistantHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderAiAssistant));
                } else if (position == notifServiceHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderNotifService));
                } else if (position == diagHeaderRow) {
                    headerCell.setText(LocaleController.getString(R.string.KronoHeaderDiag));
                }
            } else if (type == 1) {
                SettingsActivity.SettingCell settingCell = (SettingsActivity.SettingCell) holder.itemView;
                if (position == highDrainAlertRow) {
                    String alertSub = org.telegram.messenger.KronoPerformanceAdvisor.formatHighDrainBannerSubtitle(mainPerfReport);
                    settingCell.set(0xFFFF8F00, 0xFFE65100, R.drawable.settings_power, LocaleController.getString(R.string.KronoPerfAlertTitle), alertSub, null);
                } else if (position == privacyCategoryRow) {
                    settingCell.set(0xFF28B9F2, 0xFF0A98E6, R.drawable.settings_privacy, LocaleController.getString(R.string.KronoSectionPrivacyTitle), LocaleController.getString(R.string.KronoSectionPrivacySubtitle), null);
                } else if (position == appearanceCategoryRow) {
                    settingCell.set(0xFFF34A71, 0xFFDC284E, R.drawable.settings_chat, LocaleController.getString(R.string.KronoSectionAppearanceShort), LocaleController.getString(R.string.KronoSectionAppearanceSubtitle), null);
                } else if (position == chatsCategoryRow) {
                    settingCell.set(0xFFF39C27, 0xFFE37810, R.drawable.settings_folders, LocaleController.getString(R.string.KronoSectionChatsShort), LocaleController.getString(R.string.KronoSectionChatsSubtitle), null);
                } else if (position == aiCategoryRow) {
                    settingCell.set(0xFF9663FA, 0xFF7244E6, R.drawable.settings_language, LocaleController.getString(R.string.KronoSectionAiTitle), LocaleController.getString(R.string.KronoSectionAiSubtitle), null);
                } else if (position == notificationsCategoryRow) {
                    settingCell.set(0xFFFA5858, 0xFFE3324B, R.drawable.settings_sounds, LocaleController.getString(R.string.KronoSectionNotifTitle), LocaleController.getString(R.string.KronoSectionNotifSubtitle), null);
                } else if (position == shieldCategoryRow) {
                    String shieldSub = LocaleController.getString(R.string.KronoShieldSubtitle) + " · " + org.telegram.messenger.KronoPrivacyShieldStats.computePrivacyScore() + "%";
                    settingCell.set(0xFF2ECC71, 0xFF1A9E56, R.drawable.settings_privacy, LocaleController.getString(R.string.KronoShieldTitle), shieldSub, null);
                } else if (position == performanceAdvisorCategoryRow) {
                    int perfScore = mainPerfReport != null ? mainPerfReport.score : 100;
                    String perfSub = LocaleController.getString(R.string.KronoPerfSubtitle) + " · " + perfScore + "%";
                    settingCell.set(0xFF00C2A8, 0xFF008F7A, R.drawable.settings_power, LocaleController.getString(R.string.KronoPerfTitle), perfSub, null);
                } else if (position == rulesCategoryRow) {
                    int activeRules = org.telegram.messenger.KronoRulesManager.getActiveRuleCount();
                    String rulesSub = LocaleController.getString(R.string.KronoRulesSubtitle) + (activeRules > 0 ? (" · " + activeRules) : "");
                    settingCell.set(0xFF7B61FF, 0xFF5538E6, R.drawable.settings_folders, LocaleController.getString(R.string.KronoRulesTitle), rulesSub, null);
                } else if (position == backupCategoryRow) {
                    settingCell.set(0xFF19B5C9, 0xFF0E88A6, R.drawable.settings_data, LocaleController.getString(R.string.KronoSectionBackupTitle), LocaleController.getString(R.string.KronoSectionBackupSubtitle), null);
                }
            } else if (type == 2) {
                TextCheckCell checkCell = (TextCheckCell) holder.itemView;
                checkCell.setAlpha(1.0f);
                if (position == autoCheckUpdatesRow) {
                    int hours = org.telegram.messenger.KronoUpdater.getAutoCheckIntervalHours();
                    String desc = LocaleController.formatString(R.string.KronoAutoCheckUpdatesDescInterval, formatUpdateCheckIntervalShort(hours));
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAutoCheckUpdates), desc, KronoConfig.autoCheckUpdates, true, true);
                } else if (position == ghostMasterRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGhostMaster), LocaleController.getString(R.string.KronoGhostMasterDesc), KronoConfig.ghostMode, true, true);
                } else if (position == ghostDontReadMessagesRow) {
                    checkCell.setTextAndCheck(LocaleController.getString(R.string.KronoGhostDontReadMsg), KronoConfig.isGhostDontReadMessages(), true);
                } else if (position == ghostDontReadStoriesRow) {
                    checkCell.setTextAndCheck(LocaleController.getString(R.string.KronoGhostDontReadStories), KronoConfig.isGhostDontReadStories(), true);
                } else if (position == ghostDontSendTypingRow) {
                    checkCell.setTextAndCheck(LocaleController.getString(R.string.KronoGhostDontSendTyping), KronoConfig.isGhostDontSendTyping(), true);
                } else if (position == ghostDontSendOnlineRow) {
                    checkCell.setTextAndCheck(LocaleController.getString(R.string.KronoGhostDontSendOnline), KronoConfig.isGhostDontSendOnline(), true);
                } else if (position == ghostBlockReadMediaContentsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGhostBlockMediaContents), LocaleController.getString(R.string.KronoGhostBlockMediaContentsDesc), KronoConfig.ghostBlockReadMediaContents, true, true);
                } else if (position == ghostReadOnReplyRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGhostReadOnReply), LocaleController.getString(R.string.KronoGhostReadOnReplyDesc), KronoConfig.ghostReadOnReply, true, true);
                } else if (position == ghostForceOfflineAfterSendRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGhostForceOffline), LocaleController.getString(R.string.KronoGhostForceOfflineDesc), KronoConfig.ghostForceOfflineAfterSend, true, true);
                } else if (position == hiddenVaultBiometricRow) {
                    boolean bioReady = KronoHiddenLockHelper.canUseBiometrics(mContext);
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoVaultBiometric), LocaleController.getString(R.string.KronoVaultBiometricDesc), bioReady && KronoConfig.hiddenUseBiometric, true, true);
                    checkCell.setEnabled(bioReady, null);
                } else if (position == hiddenVaultMuteNotifRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoVaultMuteNotif), LocaleController.getString(R.string.KronoVaultMuteNotifDesc), KronoConfig.hiddenMuteNotifications, true, true);
                } else if (position == hiddenVaultHideFolderChatsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoVaultHideFolderChats), LocaleController.getString(R.string.KronoVaultHideFolderChatsDesc), KronoConfig.hiddenHideFolderChatsEverywhere, true, true);
                } else if (position == hiddenVaultAutoLockRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoVaultAutoLock), LocaleController.getString(R.string.KronoVaultAutoLockDesc), KronoConfig.hiddenAutoLockOnBackground, true, true);
                } else if (position == lockPrivacySettingsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoLockPrivacySettings), LocaleController.getString(R.string.KronoLockPrivacySettingsDesc), KronoConfig.lockPrivacySettings, true, false);
                } else if (position == publicPrivacyModeRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoPublicModeTitle), LocaleController.getString(R.string.KronoPublicModeDesc), KronoConfig.publicPrivacyMode, true, true);
                } else if (position == hidePhoneNumberRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHidePhone), LocaleController.getString(R.string.KronoHidePhoneDesc), KronoConfig.hidePhoneNumber, true, true);
                } else if (position == hideChatListNamesRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideChatNames), LocaleController.getString(R.string.KronoHideChatNamesDesc), KronoConfig.hideChatListNamesAvatars, true, true);
                } else if (position == blockSecretChatsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoBlockSecretChats), LocaleController.getString(R.string.KronoBlockSecretChatsDesc), KronoConfig.blockSecretChats, true, true);
                } else if (position == antiDeleteMessagesRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAntiDelete), LocaleController.getString(R.string.KronoAntiDeleteDesc), KronoConfig.antiDeleteMessages, true, true);
                } else if (position == antiDeleteExcludeChannelsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAntiDeleteNoChannels), LocaleController.getString(R.string.KronoAntiDeleteNoChannelsDesc), KronoConfig.antiDeleteExcludeChannels, true, true);
                } else if (position == saveEditHistoryRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoSaveEditHistory), LocaleController.getString(R.string.KronoSaveEditHistoryDesc), KronoConfig.saveEditHistory, true, true);
                } else if (position == confirmBeforeCallRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoConfirmBeforeCall), LocaleController.getString(R.string.KronoConfirmBeforeCallDesc), KronoConfig.confirmBeforeCall, true, !KronoConfig.isPlayBuild());
                } else if (position == unlimitedViewOnceRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoUnlimitedViewOnce), LocaleController.getString(R.string.KronoUnlimitedViewOnceDesc), KronoConfig.unlimitedViewOnce, true, true);
                } else if (position == viewOnceAllowSaveRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoViewOnceSave), LocaleController.getString(R.string.KronoViewOnceSaveDesc), KronoConfig.viewOnceAllowSaveAndScreenshots, true, true);
                } else if (position == allowRestrictedContentBypassRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoBypassRestricted), LocaleController.getString(R.string.KronoBypassRestrictedDesc), KronoConfig.allowRestrictedContentBypass, true, false);
                } else if (position == blockTelegramTelemetryRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoBlockTgTelemetry), LocaleController.getString(R.string.KronoBlockTgTelemetryDesc), KronoConfig.isBlockTelegramTelemetry(), true, true);
                } else if (position == disableFirebaseAnalyticsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDisableFirebaseAnalytics), LocaleController.getString(R.string.KronoDisableFirebaseAnalyticsDesc), KronoConfig.isDisableFirebaseAnalytics(), true, true);
                } else if (position == blockSponsoredMessagesRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoBlockSponsored), LocaleController.getString(R.string.KronoBlockSponsoredDesc), KronoConfig.isBlockSponsoredMessages(), true, true);
                } else if (position == stripUrlTrackersRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoStripUrlTrackers), LocaleController.getString(R.string.KronoStripUrlTrackersDesc), KronoConfig.isStripUrlTrackers(), true, true);
                } else if (position == disableFirebasePushRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDisableFcm), LocaleController.getString(R.string.KronoDisableFcmDesc), KronoConfig.isDisableFirebasePush(), true, false);
                } else if (position == tabStyleStrokeRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoTabStroke), LocaleController.getString(R.string.KronoTabStrokeDesc), KronoConfig.tabStyleStroke, true, true);
                } else if (position == hideTabsCountersRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideTabCounters), LocaleController.getString(R.string.KronoHideTabCountersDesc), KronoConfig.hideTabsCounters, true, true);
                } else if (position == folderNameInHeaderRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoFolderNameHeader), LocaleController.getString(R.string.KronoFolderNameHeaderDesc), KronoConfig.folderNameInHeader, true, true);
                } else if (position == disableTabsSwipeRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDisableTabSwipe), LocaleController.getString(R.string.KronoDisableTabSwipeDesc), KronoConfig.disableTabsSwipe, true, true);
                } else if (position == infiniteFolderScrollRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoInfiniteFolderScroll), LocaleController.getString(R.string.KronoInfiniteFolderScrollDesc), KronoConfig.infiniteFolderScroll, true, true);
                    checkCell.setEnabled(!KronoConfig.disableTabsSwipe, null);
                } else if (position == confirmSendStickersGifsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoConfirmSendStickersGifs), LocaleController.getString(R.string.KronoConfirmSendStickersGifsDesc), KronoConfig.confirmSendStickersGifs, true, true);
                } else if (position == confirmSendVoiceRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoConfirmSendVoice), LocaleController.getString(R.string.KronoConfirmSendVoiceDesc), KronoConfig.confirmSendVoice, true, true);
                } else if (position == confirmMarkFolderReadRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoConfirmMarkFolderRead), LocaleController.getString(R.string.KronoConfirmMarkFolderReadDesc), KronoConfig.confirmMarkFolderRead, true, true);
                } else if (position == disableNextVoiceAutoplayRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDisableNextVoiceAutoplay), LocaleController.getString(R.string.KronoDisableNextVoiceAutoplayDesc), KronoConfig.disableNextVoiceAutoplay, true, true);
                } else if (position == disableProximitySensorRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDisableProximitySensor), LocaleController.getString(R.string.KronoDisableProximitySensorDesc), KronoConfig.disableProximitySensor, true, true);
                } else if (position == pauseVideoOnBackgroundRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoPauseVideoOnBackground), LocaleController.getString(R.string.KronoPauseVideoOnBackgroundDesc), KronoConfig.pauseVideoOnBackground, true, true);
                } else if (position == cameraPreferWideAngleRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoCameraWideAngle), LocaleController.getString(R.string.KronoCameraWideAngleDesc), KronoConfig.cameraPreferWideAngle, true, true);
                } else if (position == cameraVideoStabilizationRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoCameraStabilization), LocaleController.getString(R.string.KronoCameraStabilizationDesc), KronoConfig.cameraVideoStabilization, true, true);
                } else if (position == deleteForAllDefaultRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDeleteForAll), LocaleController.getString(R.string.KronoDeleteForAllDesc), KronoConfig.deleteForAllByDefault, true, true);
                } else if (position == forwardNoAuthorByDefaultRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoForwardNoAuthorDefault), LocaleController.getString(R.string.KronoForwardNoAuthorDefaultDesc), KronoConfig.forwardNoAuthorByDefault, true, true);
                } else if (position == showTimeWithSecondsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoTimeWithSeconds), LocaleController.getString(R.string.KronoTimeWithSecondsDesc), KronoConfig.showTimeWithSeconds, true, true);
                } else if (position == unlimitedPinnedChatsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoUnlimitedPins), LocaleController.getString(R.string.KronoUnlimitedPinsDesc), KronoConfig.unlimitedPinnedChats, true, true);
                } else if (position == unlockMoreAccountsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoUnlockMoreAccounts), LocaleController.getString(R.string.KronoUnlockMoreAccountsDesc), KronoConfig.unlockMoreAccounts, true, true);
                } else if (position == quickGoToMessageRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoQuickGoToMessage), LocaleController.getString(R.string.KronoQuickGoToMessageDesc), KronoConfig.quickGoToMessageInSearch, true, true);
                } else if (position == longClickMediaMenuRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoLongClickMediaMenu), LocaleController.getString(R.string.KronoLongClickMediaMenuDesc), KronoConfig.longClickMediaShowsMenu, true, true);
                } else if (position == disablePullToNextChannelRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDisableNextChannel), LocaleController.getString(R.string.KronoDisableNextChannelDesc), KronoConfig.disablePullToNextChannel, true, true);
                } else if (position == showFavoritesFolderRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoShowFavorites), LocaleController.getString(R.string.KronoShowFavoritesDesc), KronoConfig.showFavoritesFolder, true, true);
                } else if (position == showUnreadFolderRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoShowUnreadFolder), LocaleController.getString(R.string.KronoShowUnreadFolderDesc), KronoConfig.showUnreadFolder, true, true);
                } else if (position == hideAllChatsTabRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideAllChatsTab), LocaleController.getString(R.string.KronoHideAllChatsTabDesc), KronoConfig.hideAllChatsTab, true, true);
                } else if (position == autoSendFolderLogsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAutoSendFolderLogs), LocaleController.getString(R.string.KronoAutoSendFolderLogsDesc), KronoConfig.autoSendFolderSyncLogs, true, true);
                } else if (position == spoilerWordsToggleRow) {
                    checkCell.setTextAndCheck(LocaleController.getString(R.string.KronoSpoilerWordsToggle), KronoConfig.spoilerWordsEnabled, true);
                } else if (position == keepOriginalFilenameRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoKeepOriginalFilename), LocaleController.getString(R.string.KronoKeepOriginalFilenameDesc), KronoConfig.keepOriginalFilename, true, true);
                } else if (position == saveSentMediaToGalleryRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoSaveSentMediaToGallery), LocaleController.getString(R.string.KronoSaveSentMediaToGalleryDesc), KronoConfig.saveSentMediaToGallery, true, true);
                } else if (position == freeVoiceTranscriptionRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoFreeVoice), LocaleController.getString(R.string.KronoFreeVoiceDesc), KronoConfig.freeVoiceTranscription, true, true);
                } else if (position == autoTranscribeShortVoiceRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAutoTranscribeShort), LocaleController.getString(R.string.KronoAutoTranscribeShortDesc), KronoConfig.autoTranscribeShortVoice, true, true);
                } else if (position == freeChatTranslationRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoFreeChatTranslation), LocaleController.getString(R.string.KronoFreeChatTranslationDesc), KronoConfig.freeChatTranslation, true, true);
                } else if (position == translationDualModeRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoTranslationDualMode), LocaleController.getString(R.string.KronoTranslationDualModeDesc), KronoConfig.translationDualMode, true, true);
                } else if (position == aiAssistantEnabledRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAiEnable), LocaleController.getString(R.string.KronoAiEnableDesc), KronoConfig.aiAssistantEnabled, true, true);
                } else if (position == aiBlockPrivateChatsRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAiBlockPrivate), LocaleController.getString(R.string.KronoAiBlockPrivateDesc), KronoConfig.aiBlockInPrivateChats, true, true);
                } else if (position == aiAnonymizeSendersRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoAiAnonymize), LocaleController.getString(R.string.KronoAiAnonymizeDesc), KronoConfig.aiAnonymizeSenders, true, false);
                } else if (position == persistentForegroundServiceRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoPersistentService), LocaleController.getString(R.string.KronoPersistentServiceDesc), KronoConfig.isPersistentForegroundService(), true, true);
                } else if (position == backgroundPushConnectionRow) {
                    boolean persistent = KronoConfig.isPersistentForegroundService();
                    boolean bgConn = persistent || MessagesController.getGlobalNotificationsSettings().getBoolean("pushConnection", false);
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoBgTcp), LocaleController.getString(R.string.KronoBgTcpDesc), bgConn, true, true);
                    checkCell.setEnabled(!persistent, null);
                } else if (position == smartBatteryOptimizationRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoSmartBatteryOpt), LocaleController.getString(R.string.KronoSmartBatteryOptDesc), KronoConfig.isSmartBatteryOptimization(), true, false);
                } else if (position == monetCustomAccentRow) {
                    checkCell.setTextAndValueAndCheck(
                            LocaleController.getString(R.string.KronoMonetCustomAccent),
                            LocaleController.getString(R.string.KronoMonetCustomAccentDesc),
                            KronoConfig.isMonetCustomThemesAccent(),
                            true,
                            true
                    );
                } else if (position == glassSettingsBarRow) {
                    final boolean glassMasterOn = !KronoConfig.isGlassOff();
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGlassSettingsBar), LocaleController.getString(R.string.KronoGlassSettingsBarDesc), glassMasterOn && KronoConfig.glassOnSettingsBar, true, true);
                    checkCell.setEnabled(glassMasterOn, null);
                } else if (position == glassSearchBarsRow) {
                    final boolean glassMasterOn = !KronoConfig.isGlassOff();
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGlassSearchBars), LocaleController.getString(R.string.KronoGlassSearchBarsDesc), glassMasterOn && KronoConfig.glassOnSearchBars, true, true);
                    checkCell.setEnabled(glassMasterOn, null);
                } else if (position == glassBottomBarRow) {
                    final boolean glassMasterOn = !KronoConfig.isGlassOff();
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGlassBottomBar), LocaleController.getString(R.string.KronoGlassBottomBarDesc), glassMasterOn && KronoConfig.glassOnBottomBar, true, true);
                    checkCell.setEnabled(glassMasterOn, null);
                } else if (position == glassChatBarsRow) {
                    final boolean glassMasterOn = !KronoConfig.isGlassOff();
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoGlassChatBars), LocaleController.getString(R.string.KronoGlassChatBarsDesc), glassMasterOn && KronoConfig.glassOnChatBars, true, true);
                    checkCell.setEnabled(glassMasterOn, null);
                } else if (position == hideContactsTabRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideContactsTab), LocaleController.getString(R.string.KronoHideContactsTabDesc), KronoConfig.hideContactsTab, true, true);
                } else if (position == hideNewsTabRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideNewsTab), LocaleController.getString(R.string.KronoHideNewsTabDesc), KronoConfig.hideNewsTab, true, true);
                } else if (position == hideStoriesRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideStories), LocaleController.getString(R.string.KronoHideStoriesDesc), KronoConfig.hideStories, true, true);
                } else if (position == hideStoriesFabRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideStoriesFab), LocaleController.getString(R.string.KronoHideStoriesFabDesc), KronoConfig.hideStoriesFab, true, true);
                } else if (position == hideComposeFabRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideComposeFab), LocaleController.getString(R.string.KronoHideComposeFabDesc), KronoConfig.hideComposeFab, true, true);
                } else if (position == hideEmojiStatusesRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoHideEmojiStatuses), LocaleController.getString(R.string.KronoHideEmojiStatusesDesc), KronoConfig.hideEmojiStatuses, true, true);
                } else if (position == showIdAndDcRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoShowIdAndDc), LocaleController.getString(R.string.KronoShowIdAndDcDesc), KronoConfig.showIdAndDc, true, true);
                } else if (position == disableTitleMarqueeRow) {
                    checkCell.setTextAndValueAndCheck(LocaleController.getString(R.string.KronoDisableMarquee), LocaleController.getString(R.string.KronoDisableMarqueeDesc), KronoConfig.disableTitleMarquee, true, true);
                } else if (position == smoothSplashAnimationRow) {
                    final boolean splashSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
                    checkCell.setTextAndValueAndCheck(
                            LocaleController.getString(R.string.KronoSmoothSplashAnimation),
                            LocaleController.getString(R.string.KronoSmoothSplashAnimationDesc),
                            splashSupported && KronoConfig.smoothSplashAnimation,
                            true,
                            true
                    );
                    checkCell.setEnabled(splashSupported, null);
                }
            } else if (type == 3) {
                TextSettingsCell settingsCell = (TextSettingsCell) holder.itemView;
                settingsCell.setAlpha(1.0f);
                if (position == checkUpdatesNowRow) {
                    org.telegram.messenger.KronoUpdater.ReleaseInfo cachedUpdate = org.telegram.messenger.KronoUpdater.getCachedAvailableRelease(getParentActivity());
                    String badge = cachedUpdate != null
                            ? LocaleController.formatString(R.string.KronoUpdaterNewVersionBadge, cachedUpdate.tagName)
                            : ("v" + org.telegram.messenger.BuildConfig.BUILD_VERSION_STRING_KRONO);
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoCheckUpdatesNow), badge, true);
                } else if (position == autoCheckIntervalRow) {
                    int hours = org.telegram.messenger.KronoUpdater.getAutoCheckIntervalHours();
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoCheckUpdatesInterval), formatUpdateCheckIntervalLabel(hours), true);
                    settingsCell.setAlpha(KronoConfig.autoCheckUpdates ? 1.0f : 0.5f);
                } else if (position == privacyPolicyRow) {
                    settingsCell.setText(LocaleController.getString(R.string.KronoPrivacyPolicy), false);
                } else if (position == ghostExceptionsModeRow) {
                    String modeLabel = LocaleController.getString(KronoConfig.ghostExceptionsMode == KronoConfig.GHOST_EXCEPTIONS_WHITELIST
                            ? R.string.KronoGhostExceptionsWhitelist
                            : R.string.KronoGhostExceptionsBlacklist);
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoGhostExceptionsMode), modeLabel, true);
                } else if (position == ghostExceptionsManageRow) {
                    int exCount = KronoConfig.getGhostExceptionDialogs(currentAccount).size();
                    String val = exCount == 0
                            ? LocaleController.getString(R.string.KronoNotConfigured)
                            : LocaleController.formatString(R.string.KronoGhostExceptionsCount, exCount);
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoGhostExceptionsManage), val, false);
                } else if (position == hiddenVaultOpenRow) {
                    int chatsCount = KronoConfig.getHiddenDialogs(currentAccount).size();
                    int foldersCount = KronoConfig.getHiddenFilterIds(currentAccount).size();
                    String summary = (chatsCount == 0 && foldersCount == 0)
                            ? LocaleController.getString(R.string.KronoVaultEmpty)
                            : LocaleController.formatString(R.string.KronoVaultSummary, chatsCount, foldersCount);
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoVaultOpen), summary, true);
                } else if (position == hiddenVaultLockMethodRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoVaultLockMethod), KronoConfig.getHiddenLockSummary(KronoHiddenLockHelper.canUseBiometrics(mContext)), true);
                } else if (position == hiddenDecoyPasscodeRow) {
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoVaultDecoyRow),
                            LocaleController.getString(KronoConfig.hasHiddenDecoyPasscode() ? R.string.KronoConfigured : R.string.KronoNotConfigured),
                            true
                    );
                } else if (position == hiddenPanicPasscodeRow) {
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoVaultPanicRow),
                            LocaleController.getString(KronoConfig.hasHiddenPanicPasscode() ? R.string.KronoConfigured : R.string.KronoNotConfigured),
                            true
                    );
                } else if (position == hiddenPanicActionRow) {
                    int actRes = R.string.KronoPanicActionWipeVault;
                    if (KronoConfig.hiddenPanicAction == KronoConfig.PANIC_ACTION_WIPE_LOCAL) {
                        actRes = R.string.KronoPanicActionWipeLocal;
                    } else if (KronoConfig.hiddenPanicAction == KronoConfig.PANIC_ACTION_LOGOUT) {
                        actRes = R.string.KronoPanicActionLogout;
                    }
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoVaultPanicActionRow), LocaleController.getString(actRes), true);
                } else if (position == antiDeleteMediaPrefetchRow) {
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoAntiDeletePrefetchTitle),
                            KronoConfig.getAntiDeleteMediaPrefetchModeName(),
                            true
                    );
                } else if (position == antiDeleteMediaPrefetchOptionsRow) {
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoAntiDeletePrefetchOptionsTitle),
                            KronoConfig.getAntiDeleteMediaPrefetchOptionsSummary(),
                            true
                    );
                } else if (position == antiDeleteAutoCleanRow) {
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoAntiDeleteAutoCleanTitle),
                            KronoConfig.getAntiDeleteAutoCleanSummary(),
                            true
                    );
                } else if (position == antiDeleteArchiveRow) {
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoDeletedArchiveTitle),
                            LocaleController.getString(R.string.KronoOpen),
                            true
                    );
                } else if (position == zeroTelemetryRow) {
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoZeroTelemetry),
                            LocaleController.getString(KronoConfig.areAllTelemetryBlockersEnabled()
                                    ? R.string.KronoZeroTelemetryDisableAll
                                    : R.string.KronoZeroTelemetryEnableAll),
                            true
                    );
                } else if (position == openThemesRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoHeaderThemes), LocaleController.getString(R.string.BrowseThemes), true);
                } else if (position == themeEditorRow) {
                    Theme.ThemeInfo cur = Theme.getActiveTheme();
                    if (cur == null) cur = Theme.getCurrentTheme();
                    String curName = cur != null && !android.text.TextUtils.isEmpty(cur.name) ? cur.name : LocaleController.getString(R.string.KronoDefault);
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoThemeEditorTitle), curName, true);
                } else if (position == monetThemeRow) {
                    Theme.ThemeInfo cur = Theme.getCurrentTheme();
                    String curName = cur != null && !android.text.TextUtils.isEmpty(cur.name) ? cur.name : LocaleController.getString(R.string.KronoDefault);
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoMonetTheme), curName, true);
                } else if (position == uiStyleRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoUiStyle), KronoConfig.getUiStyleName(), true);
                } else if (position == glassModeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoGlassMode), KronoConfig.getGlassModeName(), true);
                } else if (position == performanceClassRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoPerfClassTitle), KronoConfig.getPerformanceClassLabel(KronoConfig.getDevicePerformanceClassOverride()), true);
                } else if (position == emojiPackRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoEmojiPackTitle), org.telegram.messenger.KronoEmojiManager.getPackDisplayName(KronoConfig.emojiPackStyle), true);
                } else if (position == stickerSizeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoStickerSizeTitle), KronoConfig.stickerSizeScale + "%", true);
                } else if (position == quickShortcutsRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoQuickShortcutsTitle), KronoConfig.getEnabledQuickShortcutsCount() + "/5", true);
                } else if (position == chatInputButtonsRow) {
                    int hiddenCount = KronoConfig.getHiddenChatButtonsCount();
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoChatBarButtonsTitle),
                            hiddenCount == 0 ? LocaleController.getString(R.string.KronoAllVisible) : LocaleController.formatString(R.string.KronoHiddenCountValue, hiddenCount),
                            true);
                } else if (position == chatTypingActionButtonRow) {
                    boolean attachAvailable = !KronoConfig.hideChatAttachButton;
                    settingsCell.setTextAndValue(
                            LocaleController.getString(R.string.KronoTypingBtnModeTitle),
                            KronoConfig.getChatTypingActionButtonModeName(),
                            false
                    );
                    settingsCell.setAlpha(attachAvailable ? 1.0f : 0.5f);
                } else if (position == roundVideoCameraRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoCameraDefaultTitle), KronoConfig.getRoundVideoDefaultCameraName(), true);
                } else if (position == roundVideoFrontFlashRow) {
                    String intensityLabel = KronoConfig.roundVideoFrontFlashIntensity <= 0
                            ? LocaleController.getString(R.string.KronoFrontFlashIntensitySoft)
                            : (KronoConfig.roundVideoFrontFlashIntensity == 1
                            ? LocaleController.getString(R.string.KronoFrontFlashIntensityBalanced)
                            : LocaleController.getString(R.string.KronoFrontFlashIntensityMax));
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoFrontFlashRow), KronoConfig.getRoundVideoFrontFlashModeName() + " · " + intensityLabel, true);
                } else if (position == photoCompressionRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoPhotoQualityTitle), KronoConfig.getPhotoCompressionPresetName(), true);
                } else if (position == tabModeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoTabMode), KronoConfig.getTabModeName(), true);
                } else if (position == tabStyleRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoTabStyle), KronoConfig.getTabStyleName(), true);
                } else if (position == sortUnreadFirstModeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoSortUnreadFirst), KronoConfig.getSortUnreadFirstModeName(), true);
                } else if (position == sortUnreadFirstScopeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoSortUnreadFirstScope), KronoConfig.getSortUnreadFirstScopeName(), true);
                    settingsCell.setAlpha(KronoConfig.isSortUnreadFirstEnabled() ? 1.0f : 0.5f);
                } else if (position == sendFolderLogsNowRow) {
                    String lastFail = FolderSyncLogger.getLastFailureSummary(currentAccount);
                    int events = FolderSyncLogger.getBufferedEventCount();
                    String summary = lastFail != null
                            ? LocaleController.formatString(R.string.KronoFolderLogsFailure, lastFail)
                            : (events > 0 ? LocaleController.formatString(R.string.KronoFolderLogsEvents, events) : LocaleController.getString(R.string.KronoSendNow));
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoSendFolderLogsNow), summary, false);
                } else if (position == messageSwipeActionRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoMsgSwipeAction), KronoConfig.getMessageSwipeActionName(), true);
                } else if (position == messageDoubleTapActionRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDoubleTapAction), KronoConfig.getMessageDoubleTapActionName(), true);
                } else if (position == contentFilterModeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoContentFilterMode), KronoConfig.getContentFilterModeName(), true);
                } else if (position == contentFilterScopeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoContentFilterScope), KronoConfig.getContentFilterScopeName(), true);
                } else if (position == spoilerWordsEditRow) {
                    int count = KronoConfig.getSpoilerWordsList().size();
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoSpoilerWordsEdit), count == 0 ? LocaleController.getString(R.string.KronoSpoilerWordsNone) : LocaleController.formatString(R.string.KronoSpoilerWordsCount, count), false);
                } else if (position == downloadSpeedBoostRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDownloadSpeedBoost), KronoConfig.getDownloadSpeedBoostName(), true);
                } else if (position == uploadSpeedBoostRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoUploadSpeedBoost), KronoConfig.getUploadSpeedBoostName(), true);
                } else if (position == clearCacheNowRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoClearCacheNow), cacheSizeText, true);
                } else if (position == openStorageUsageRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoOpenStorageUsage), LocaleController.getString(R.string.KronoOpen), false);
                } else if (position == voiceTranscriptionModeRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoVoiceMode), KronoConfig.getVoiceTranscriptionModeName(), true);
                } else if (position == voiceTranscriptionLanguageRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoVoiceLang), KronoConfig.getVoiceTranscriptionLanguageName(), true);
                } else if (position == voiceTranscriptionModelsRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoVoiceModels), voiceModelsStatusText, true);
                } else if (position == voiceTranscriptCacheRow) {
                    int cachedCount = org.telegram.messenger.KronoVoiceTranscriber.getCachedTranscriptCount();
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoVoiceCacheClear), LocaleController.formatString(R.string.KronoVoiceCacheCount, cachedCount), true);
                } else if (position == translationProviderRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoTranslationProvider), KronoConfig.getTranslationProviderName(), true);
                } else if (position == outgoingTranslateLangRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoOutgoingTranslateLang), org.telegram.messenger.KronoTranslateManager.getOutgoingLanguageDisplayName(KronoConfig.outgoingTranslateLang), true);
                } else if (position == translationGlossaryRow) {
                    String g = KronoConfig.translationGlossaryTerms != null ? KronoConfig.translationGlossaryTerms.trim() : "";
                    int termCount = TextUtils.isEmpty(g) ? 0 : g.split("[,;\\n\\r]+").length;
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoTranslationGlossary), termCount == 0 ? LocaleController.getString(R.string.KronoSpoilerWordsNone) : String.valueOf(termCount), false);
                } else if (position == aiProviderRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiProvider), KronoConfig.getAiProviderName(), true);
                } else if (position == aiApiKeyRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiApiKey), KronoConfig.getMaskedAiApiKey(), true);
                } else if (position == aiBaseUrlRow) {
                    if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
                        java.util.ArrayList<String> installed = KronoLocalModelManager.getDownloadedModelIds();
                        long bytes = KronoLocalModelManager.getTotalDownloadedSizeBytes();
                        String sub = installed.isEmpty()
                                ? LocaleController.getString(R.string.KronoAiLocalNoneInstalled)
                                : LocaleController.formatString(R.string.KronoAiLocalModelsSummary, installed.size(), AndroidUtilities.formatFileSize(bytes));
                        settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiLocalManageModels), sub, true);
                    } else {
                        String url = KronoConfig.getEffectiveAiBaseUrl();
                        settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiBaseUrl), TextUtils.isEmpty(url) ? LocaleController.getString(R.string.KronoAiApiKeyNotSet) : url, true);
                    }
                } else if (position == aiModelRow) {
                    String model = KronoConfig.getEffectiveAiModel();
                    String val;
                    if (KronoConfig.aiProviderPreset == KronoConfig.AI_PROVIDER_ON_DEVICE) {
                        String label = KronoLocalModelManager.getModelDisplayLabel(model);
                        val = KronoLocalModelManager.isModelDownloaded(model)
                                ? label
                                : label + " (" + LocaleController.getString(R.string.KronoNotDownloaded) + ")";
                    } else {
                        val = TextUtils.isEmpty(model) ? LocaleController.getString(R.string.KronoAiApiKeyNotSet) : model;
                    }
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiModel), val, true);
                } else if (position == aiTestConnectionRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiTestConnection), LocaleController.getString(aiConnectionTesting ? R.string.KronoAiTesting : R.string.KronoTest), true);
                } else if (position == aiUnreadDigestRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiDigestMenu), LocaleController.getString(R.string.KronoOpen), true);
                } else if (position == aiResponseLanguageRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiResponseLang), KronoConfig.getAiResponseLanguageName(), true);
                } else if (position == aiSummaryMaxMessagesRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiSummaryMax), KronoConfig.getAiSummaryMaxMessagesLabel(), true);
                } else if (position == aiTemperatureRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiTemperature), KronoConfig.getAiTemperatureModeName(), true);
                } else if (position == aiCustomPromptsRow) {
                    int count = KronoConfig.getAiCustomPrompts().size();
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoAiCustomPrompts), count == 0 ? LocaleController.getString(R.string.KronoAiPromptsEmpty) : String.valueOf(count), true);
                } else if (position == diagPlayServicesRow) {
                    boolean hasGms = ApplicationLoader.getPushProvider().hasServices();
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagPlayServices), LocaleController.getString(hasGms ? R.string.KronoAvailable : R.string.KronoUnavailable), true);
                } else if (position == diagFcmStatusRow) {
                    String fcmState;
                    if (KronoConfig.isDisableFirebasePush()) {
                        fcmState = LocaleController.getString(R.string.KronoDisabled);
                    } else if (!TextUtils.isEmpty(PushListenerController.lastTokenError) || "__FIREBASE_FAILED__".equals(SharedConfig.pushStringStatus)) {
                        fcmState = LocaleController.getString(R.string.KronoErrorDetails);
                    } else {
                        fcmState = LocaleController.getString(R.string.KronoActive);
                    }
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagFcm), fcmState, true);
                } else if (position == diagFcmTokenRow) {
                    String tokenSummary;
                    if (KronoConfig.isDisableFirebasePush()) {
                        tokenSummary = LocaleController.getString(R.string.KronoDisabled);
                    } else if (TextUtils.isEmpty(SharedConfig.pushString)) {
                        tokenSummary = LocaleController.getString("__FIREBASE_FAILED__".equals(SharedConfig.pushStringStatus) ? R.string.KronoTokenFetchErr : R.string.KronoTokenPending);
                    } else {
                        String tail = SharedConfig.pushString.length() > 6
                                ? SharedConfig.pushString.substring(SharedConfig.pushString.length() - 6)
                                : SharedConfig.pushString;
                        boolean reg = UserConfig.getInstance(currentAccount).registeredForPush;
                        tokenSummary = LocaleController.formatString(reg ? R.string.KronoTokenRegistered : R.string.KronoTokenUnregistered, tail);
                    }
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagFcmToken), tokenSummary, true);
                } else if (position == diagNotifPermRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagNotifPerm), LocaleController.getString(hasNotificationPermission() ? R.string.KronoGranted : R.string.KronoDeniedOpen), true);
                } else if (position == diagBatteryOptRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagBatteryOpt), LocaleController.getString(isBatteryOptimizationIgnored() ? R.string.KronoUnrestricted : R.string.KronoOptimizedDisable), true);
                } else if (position == diagServiceRunningRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagServiceRunning), LocaleController.getString(NotificationsService.isRunningInForeground ? R.string.KronoRunningFg : R.string.KronoInactive), true);
                } else if (position == diagLastPushRow) {
                    String lastPush;
                    if (PushListenerController.lastPushReceiveTime > 0) {
                        Locale appLoc = LocaleController.getInstance().getCurrentLocale();
                        String ts = new SimpleDateFormat("HH:mm:ss", appLoc != null ? appLoc : Locale.getDefault()).format(new Date(PushListenerController.lastPushReceiveTime));
                        lastPush = PushListenerController.lastPushType + " · " + ts;
                    } else {
                        lastPush = LocaleController.getString(R.string.KronoNoneSession);
                    }
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagLastPush), lastPush, true);
                } else if (position == diagRefreshPushRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagRefreshPush), LocaleController.getString(R.string.KronoRun), true);
                } else if (position == diagTestNotificationRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagTestNotif), LocaleController.getString(R.string.KronoTest), true);
                } else if (position == diagSystemBatteryRow) {
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDiagSystemBattery), LocaleController.getString(R.string.KronoOpen), true);
                } else if (position == diagDcMonitorRow) {
                    int dc = org.telegram.tgnet.ConnectionsManager.getInstance(currentAccount).getCurrentDatacenterId();
                    settingsCell.setTextAndValue(LocaleController.getString(R.string.KronoDcMonitorTitle), "DC " + dc, false);
                }
            } else if (type == 6) {
                TextSettingsCell settingsCell = (TextSettingsCell) holder.itemView;
                bindDoubleTapReactionEmojiCell(settingsCell);
            } else if (type == 4) {
                TextInfoPrivacyCell infoCell = (TextInfoPrivacyCell) holder.itemView;
                if (position == updatesInfoRow) {
                    if (KronoConfig.isPlayBuild()) {
                        infoCell.setText(LocaleController.getString(R.string.KronoUpdatesInfoPlay));
                    } else {
                        StringBuilder info = new StringBuilder();
                        info.append(LocaleController.getString(R.string.KronoUpdatesInfo));
                        long lastCheckMs = org.telegram.messenger.KronoUpdater.getLastCheckMs(getParentActivity());
                        String lastCheckText = lastCheckMs > 0L
                                ? LocaleController.formatDateTime(lastCheckMs / 1000L, true)
                                : LocaleController.getString(R.string.KronoUpdaterLastCheckNever);
                        info.append("\n").append(LocaleController.formatString(R.string.KronoUpdaterLastCheck, lastCheckText));
                        if (KronoConfig.autoCheckUpdates && !org.telegram.messenger.KronoUpdater.hasUpdateNotificationPermission(getParentActivity())) {
                            info.append("\n").append(LocaleController.getString(R.string.KronoUpdaterNotifPermWarning));
                        }
                        infoCell.setText(info.toString());
                    }
                } else if (position == ghostInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoGhostInfo));
                } else if (position == hiddenVaultInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoVaultInfo));
                } else if (position == privacyExtraInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoPrivacyExtraInfo));
                } else if (position == telemetryInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoTelemetryInfo));
                } else if (position == themeInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoThemeInfo));
                } else if (position == storageInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoStorageInfo));
                } else if (position == aiInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoAiInfo));
                } else if (position == aiAssistantInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoAiAssistantInfo));
                } else if (position == notifServiceInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoNotifServiceInfo));
                } else if (position == diagInfoRow) {
                    infoCell.setText(LocaleController.getString(R.string.KronoDiagInfo));
                }
            }
        }
    }

    private void bindDoubleTapReactionEmojiCell(TextSettingsCell cell) {
        if (cell == null) {
            return;
        }
        final String title = LocaleController.getString(R.string.KronoDoubleTapReactionEmoji);
        final boolean isReactionMode = KronoConfig.messageDoubleTapAction == KronoConfig.DOUBLE_TAP_ACTION_REACTION;
        cell.setAlpha(isReactionMode ? 1.0f : 0.6f);

        final BackupImageView imageView = cell.getValueBackupImageView();
        if (imageView.getImageReceiver() != null && imageView.getImageReceiver().getDrawable() instanceof AnimatedEmojiDrawable) {
            ((AnimatedEmojiDrawable) imageView.getImageReceiver().getDrawable()).removeView(imageView);
        }

        final MediaDataController mediaDataController = MediaDataController.getInstance(currentAccount);
        String reaction = mediaDataController.getDoubleTapReaction();
        if (TextUtils.isEmpty(reaction)) {
            reaction = MessagesController.getEmojiSettings(currentAccount).getString("reaction_on_double_tap", null);
        }

        if (!TextUtils.isEmpty(reaction)) {
            if (reaction.startsWith("animated_")) {
                try {
                    final long documentId = Long.parseLong(reaction.substring(9));
                    cell.setText(title, true);
                    final AnimatedEmojiDrawable drawable = AnimatedEmojiDrawable.make(currentAccount, AnimatedEmojiDrawable.CACHE_TYPE_KEYBOARD, documentId);
                    drawable.addView(imageView);
                    imageView.setVisibility(View.VISIBLE);
                    imageView.setImageDrawable(drawable);
                    return;
                } catch (Exception ignore) {
                }
            } else {
                final TLGen_AvailableReaction availableReaction = mediaDataController.getReactionsMap().get(reaction);
                if (availableReaction != null && availableReaction.static_icon != null && availableReaction.center_icon != null) {
                    cell.setText(title, true);
                    final SvgHelper.SvgDrawable svgThumb = DocumentObject.getSvgThumb(availableReaction.static_icon.thumbs, Theme.key_windowBackgroundGray, 1.0f);
                    imageView.setVisibility(View.VISIBLE);
                    imageView.getImageReceiver().setImage(
                            ImageLocation.getForDocument(availableReaction.center_icon),
                            "100_100_lastreactframe",
                            svgThumb,
                            "webp",
                            availableReaction,
                            1
                    );
                    return;
                }
            }
        }

        imageView.clearImage();
        imageView.setVisibility(View.GONE);
        String fallbackValue = (!TextUtils.isEmpty(reaction) && !reaction.startsWith("animated_"))
                ? reaction
                : LocaleController.getString(R.string.KronoDefault);
        cell.setTextAndValue(title, fallbackValue, true);
    }

    private void showEmojiPackDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] packIds = new int[] {
                org.telegram.messenger.KronoEmojiManager.PACK_DEFAULT,
                org.telegram.messenger.KronoEmojiManager.PACK_SYSTEM,
                org.telegram.messenger.KronoEmojiManager.PACK_BLOBMOJI,
                org.telegram.messenger.KronoEmojiManager.PACK_TWEMOJI,
                org.telegram.messenger.KronoEmojiManager.PACK_OPENMOJI
        };
        final String previewSamples = "\uD83D\uDE00 \uD83D\uDE02 \uD83D\uDE0D \uD83D\uDD25 \u2764\uFE0F \uD83D\uDC4D \uD83C\uDF89 \uD83D\uDE80";

        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);

        TextView previewView = new TextView(getParentActivity());
        previewView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        previewView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        previewView.setGravity(Gravity.CENTER);
        previewView.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        previewView.setBackground(Theme.createRoundRectDrawable(
                AndroidUtilities.dp(12),
                Theme.multAlpha(Theme.getColor(Theme.key_dialogTextBlack), 0.06f)
        ));
        container.addView(previewView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 18, 6, 18, 10));

        final org.telegram.ui.Cells.RadioColorCell[] cells = new org.telegram.ui.Cells.RadioColorCell[packIds.length];
        final Runnable refreshDialogUi = () -> {
            previewView.setText(org.telegram.messenger.Emoji.replaceEmoji(previewSamples, previewView.getPaint().getFontMetricsInt(), true));
            previewView.invalidate();
            for (int i = 0; i < packIds.length; i++) {
                if (cells[i] == null) {
                    continue;
                }
                int id = packIds[i];
                String name = org.telegram.messenger.KronoEmojiManager.getPackDisplayName(id);
                boolean checked = KronoConfig.emojiPackStyle == id;
                if (org.telegram.messenger.KronoEmojiManager.isDownloadablePack(id)) {
                    String subtitle;
                    if (org.telegram.messenger.KronoEmojiManager.isPackInstalled(id)) {
                        String size = AndroidUtilities.formatFileSize(org.telegram.messenger.KronoEmojiManager.getPackFileSize(id));
                        subtitle = LocaleController.getString(R.string.KronoInstalled) + " \u00B7 " + size;
                    } else {
                        subtitle = LocaleController.getString(R.string.KronoDownloadPack);
                    }
                    cells[i].setTextAndText2AndValue(name, subtitle, checked);
                } else {
                    cells[i].setTextAndValue(name, checked);
                }
            }
        };

        boolean hasDownloaded = false;
        for (int i = 0; i < packIds.length; i++) {
            final int packId = packIds[i];
            if (org.telegram.messenger.KronoEmojiManager.isDownloadablePack(packId)
                    && org.telegram.messenger.KronoEmojiManager.isPackInstalled(packId)) {
                hasDownloaded = true;
            }
            org.telegram.ui.Cells.RadioColorCell cell = new org.telegram.ui.Cells.RadioColorCell(getParentActivity());
            cell.setBackground(Theme.getSelectorDrawable(false));
            cell.setOnClickListener(v -> {
                if (!org.telegram.messenger.KronoEmojiManager.isDownloadablePack(packId)
                        || org.telegram.messenger.KronoEmojiManager.isPackInstalled(packId)) {
                    org.telegram.messenger.KronoEmojiManager.selectPack(packId);
                    if (listAdapter != null && emojiPackRow >= 0) {
                        listAdapter.notifyItemChanged(emojiPackRow);
                    }
                    refreshDialogUi.run();
                } else {
                    startEmojiPackDownload(packId, refreshDialogUi);
                }
            });
            cells[i] = cell;
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        refreshDialogUi.run();

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoEmojiPackTitle));
        builder.setView(container);
        if (hasDownloaded) {
            builder.setNeutralButton(LocaleController.getString(R.string.KronoEmojiDeletePacks), (d, w) -> {
                org.telegram.messenger.KronoEmojiManager.deletePack(org.telegram.messenger.KronoEmojiManager.PACK_BLOBMOJI);
                org.telegram.messenger.KronoEmojiManager.deletePack(org.telegram.messenger.KronoEmojiManager.PACK_TWEMOJI);
                org.telegram.messenger.KronoEmojiManager.deletePack(org.telegram.messenger.KronoEmojiManager.PACK_OPENMOJI);
                if (listAdapter != null && emojiPackRow >= 0) {
                    listAdapter.notifyItemChanged(emojiPackRow);
                }
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_delete, LocaleController.getString(R.string.KronoEmojiPacksDeleted)).show();
            });
        }
        builder.setPositiveButton(LocaleController.getString(R.string.OK), null);

        AlertDialog dialog = builder.create();
        final NotificationCenter.NotificationCenterDelegate emojiObserver = (id, account, args) -> {
            if (id == NotificationCenter.emojiLoaded) {
                refreshDialogUi.run();
            }
        };
        NotificationCenter.getGlobalInstance().addObserver(emojiObserver, NotificationCenter.emojiLoaded);
        dialog.setOnDismissListener(d -> NotificationCenter.getGlobalInstance().removeObserver(emojiObserver, NotificationCenter.emojiLoaded));
        showDialog(dialog);
    }

    private void startEmojiPackDownload(int packId, Runnable onDownloadSuccess) {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog progressDialog = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progressDialog.setMessage(LocaleController.formatString(R.string.KronoEmojiDownloadingPct, 0));
        progressDialog.setCanCancel(false);
        progressDialog.show();
        org.telegram.messenger.KronoEmojiManager.downloadPack(packId, new org.telegram.messenger.KronoEmojiManager.DownloadCallback() {
            @Override
            public void onProgress(int percent) {
                try {
                    progressDialog.setMessage(LocaleController.formatString(R.string.KronoEmojiDownloadingPct, percent));
                } catch (Throwable ignore) {
                }
            }

            @Override
            public void onComplete(boolean success, String errorMessage) {
                try {
                    progressDialog.dismiss();
                } catch (Throwable ignore) {
                }
                if (listAdapter != null && emojiPackRow >= 0) {
                    listAdapter.notifyItemChanged(emojiPackRow);
                }
                if (getParentActivity() == null) {
                    return;
                }
                if (success) {
                    if (onDownloadSuccess != null) {
                        onDownloadSuccess.run();
                    }
                    BulletinFactory.of(KronoSettingsActivity.this).createSimpleBulletin(
                            R.drawable.msg_palette,
                            LocaleController.formatString(R.string.KronoEmojiPackApplied, org.telegram.messenger.KronoEmojiManager.getPackDisplayName(packId))
                    ).show();
                } else {
                    String err = TextUtils.isEmpty(errorMessage)
                            ? LocaleController.getString(R.string.KronoEmojiDownloadFailed)
                            : LocaleController.getString(R.string.KronoEmojiDownloadFailed) + ": " + errorMessage;
                    BulletinFactory.of(KronoSettingsActivity.this).createErrorBulletin(err).show();
                }
            }
        });
    }

    private void showStickerSizeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] selected = new int[] { KronoConfig.stickerSizeScale };
        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(12), AndroidUtilities.dp(22), AndroidUtilities.dp(6));

        TextView valueLabel = new TextView(getParentActivity());
        valueLabel.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        valueLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        valueLabel.setGravity(Gravity.CENTER_HORIZONTAL);
        valueLabel.setText(selected[0] + "%");
        container.addView(valueLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        android.widget.SeekBar seekBar = new android.widget.SeekBar(getParentActivity());
        seekBar.setMax(10);
        seekBar.setProgress(Math.max(0, Math.min(10, (selected[0] - 50) / 5)));
        seekBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                selected[0] = 50 + progress * 5;
                valueLabel.setText(selected[0] + "%");
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
            }
        });
        container.addView(seekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        TextView hint = new TextView(getParentActivity());
        hint.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        hint.setText(LocaleController.getString(R.string.KronoStickerSizeDesc));
        container.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoStickerSizeTitle));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            KronoConfig.setStickerSizeScale(selected[0]);
            if (listAdapter != null && stickerSizeRow >= 0) {
                listAdapter.notifyItemChanged(stickerSizeRow);
            }
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showQuickShortcutsDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final boolean[] states = new boolean[] {
                KronoConfig.quickShortcutGhost,
                KronoConfig.quickShortcutVault,
                KronoConfig.quickShortcutDownloads,
                KronoConfig.quickShortcutProxy,
                KronoConfig.quickShortcutSettings
        };
        final String[] names = new String[] {
                LocaleController.getString(R.string.KronoHeaderGhost),
                LocaleController.getString(R.string.KronoVaultTitle),
                LocaleController.getString(R.string.DownloadsTabs),
                LocaleController.getString(R.string.ProxySettings),
                LocaleController.getString(R.string.KronoSettingsTitle)
        };
        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            org.telegram.ui.Cells.CheckBoxCell cell = new org.telegram.ui.Cells.CheckBoxCell(getParentActivity(), 1);
            cell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
            cell.setMultiline(true);
            cell.setMinimumHeight(AndroidUtilities.dp(48));
            cell.setPadding(cell.getPaddingLeft(), AndroidUtilities.dp(8), cell.getPaddingRight(), AndroidUtilities.dp(8));
            cell.setText(names[i], "", states[i], i < names.length - 1);
            cell.setOnClickListener(v -> {
                states[idx] = !states[idx];
                cell.setChecked(states[idx], true);
            });
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoQuickShortcutsTitle));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            KronoConfig.setQuickShortcuts(states[0], states[1], states[2], states[3], states[4]);
            if (listAdapter != null && quickShortcutsRow >= 0) {
                listAdapter.notifyItemChanged(quickShortcutsRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showChatInputButtonsDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final boolean[] states = new boolean[] {
                KronoConfig.hideChatGiftButton,
                KronoConfig.hideChatBotButton,
                KronoConfig.hideChatEmojiButton,
                KronoConfig.hideChatAttachButton,
                KronoConfig.hideChatVoiceVideoButton
        };
        final String[] names = new String[] {
                LocaleController.getString(R.string.KronoHideChatGiftBtn),
                LocaleController.getString(R.string.KronoHideChatBotBtn),
                LocaleController.getString(R.string.KronoHideChatEmojiBtn),
                LocaleController.getString(R.string.KronoHideChatAttachBtn),
                LocaleController.getString(R.string.KronoHideChatVoiceBtn)
        };
        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            org.telegram.ui.Cells.CheckBoxCell cell = new org.telegram.ui.Cells.CheckBoxCell(getParentActivity(), 1);
            cell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
            cell.setMultiline(true);
            cell.setMinimumHeight(AndroidUtilities.dp(48));
            cell.setPadding(cell.getPaddingLeft(), AndroidUtilities.dp(8), cell.getPaddingRight(), AndroidUtilities.dp(8));
            cell.setText(names[i], "", states[i], i < names.length - 1);
            cell.setOnClickListener(v -> {
                states[idx] = !states[idx];
                cell.setChecked(states[idx], true);
            });
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoChatBarButtonsTitle));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            KronoConfig.setHiddenChatButtons(states[0], states[1], states[2], states[3], states[4]);
            if (listAdapter != null && chatInputButtonsRow >= 0) {
                listAdapter.notifyItemChanged(chatInputButtonsRow);
            }
            if (listAdapter != null && chatTypingActionButtonRow >= 0) {
                listAdapter.notifyItemChanged(chatTypingActionButtonRow);
            }
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showChatTypingButtonModeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] modes = new int[] {
                KronoConfig.CHAT_TYPING_BTN_MENU,
                KronoConfig.CHAT_TYPING_BTN_ATTACH,
                KronoConfig.CHAT_TYPING_BTN_HIDE
        };
        final CharSequence[] items = new CharSequence[] {
                (KronoConfig.chatTypingActionButtonMode == KronoConfig.CHAT_TYPING_BTN_MENU ? "✓ " : "") + LocaleController.getString(R.string.KronoTypingBtnModeMenu),
                (KronoConfig.chatTypingActionButtonMode == KronoConfig.CHAT_TYPING_BTN_ATTACH ? "✓ " : "") + LocaleController.getString(R.string.KronoTypingBtnModeAttach),
                (KronoConfig.chatTypingActionButtonMode == KronoConfig.CHAT_TYPING_BTN_HIDE ? "✓ " : "") + LocaleController.getString(R.string.KronoTypingBtnModeHide)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoTypingBtnModeTitle));
        builder.setItems(items, (d, which) -> {
            if (which >= 0 && which < modes.length) {
                KronoConfig.setChatTypingActionButtonMode(modes[which]);
                if (listAdapter != null && chatTypingActionButtonRow >= 0) {
                    listAdapter.notifyItemChanged(chatTypingActionButtonRow);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAntiDeleteMediaPrefetchModeDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] modes = new int[] {
                KronoConfig.ANTI_DELETE_PREFETCH_WIFI,
                KronoConfig.ANTI_DELETE_PREFETCH_ALL,
                KronoConfig.ANTI_DELETE_PREFETCH_OFF
        };
        final CharSequence[] items = new CharSequence[] {
                (KronoConfig.antiDeleteMediaPrefetchMode == KronoConfig.ANTI_DELETE_PREFETCH_WIFI ? "✓ " : "") + LocaleController.getString(R.string.KronoAntiDeletePrefetchWifi),
                (KronoConfig.antiDeleteMediaPrefetchMode == KronoConfig.ANTI_DELETE_PREFETCH_ALL ? "✓ " : "") + LocaleController.getString(R.string.KronoAntiDeletePrefetchAll),
                (KronoConfig.antiDeleteMediaPrefetchMode == KronoConfig.ANTI_DELETE_PREFETCH_OFF ? "✓ " : "") + LocaleController.getString(R.string.KronoAntiDeletePrefetchOff)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoAntiDeletePrefetchTitle));
        builder.setItems(items, (d, which) -> {
            if (which >= 0 && which < modes.length) {
                KronoConfig.setAntiDeleteMediaPrefetchMode(modes[which]);
                if (listAdapter != null) {
                    if (antiDeleteMediaPrefetchRow >= 0) {
                        listAdapter.notifyItemChanged(antiDeleteMediaPrefetchRow);
                    }
                    if (antiDeleteMediaPrefetchOptionsRow >= 0) {
                        listAdapter.notifyItemChanged(antiDeleteMediaPrefetchOptionsRow);
                    }
                }
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAntiDeleteMediaPrefetchOptionsDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] chatFlags = new int[] {
                KronoConfig.ANTI_DELETE_PREFETCH_CHAT_PRIVATE,
                KronoConfig.ANTI_DELETE_PREFETCH_CHAT_GROUPS,
                KronoConfig.ANTI_DELETE_PREFETCH_CHAT_CHANNELS,
                KronoConfig.ANTI_DELETE_PREFETCH_CHAT_BOTS
        };
        final String[] chatNames = new String[] {
                LocaleController.getString(R.string.KronoAntiDeletePrefetchChatPrivate),
                LocaleController.getString(R.string.KronoAntiDeletePrefetchChatGroups),
                LocaleController.getString(R.string.KronoAntiDeletePrefetchChatChannels),
                LocaleController.getString(R.string.KronoAntiDeletePrefetchChatBots)
        };
        final boolean[] chatStates = new boolean[chatFlags.length];
        for (int i = 0; i < chatFlags.length; i++) {
            chatStates[i] = (KronoConfig.antiDeleteMediaPrefetchChats & chatFlags[i]) != 0;
        }

        final int[] mediaFlags = new int[] {
                KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_PHOTOS,
                KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_VOICE,
                KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_VIDEO,
                KronoConfig.ANTI_DELETE_PREFETCH_MEDIA_DOCS
        };
        final String[] mediaNames = new String[] {
                LocaleController.getString(R.string.KronoAntiDeletePrefetchMediaPhotos),
                LocaleController.getString(R.string.KronoAntiDeletePrefetchMediaVoice),
                LocaleController.getString(R.string.KronoAntiDeletePrefetchMediaVideo),
                LocaleController.getString(R.string.KronoAntiDeletePrefetchMediaDocs)
        };
        final boolean[] mediaStates = new boolean[mediaFlags.length];
        for (int i = 0; i < mediaFlags.length; i++) {
            mediaStates[i] = (KronoConfig.antiDeleteMediaPrefetchTypes & mediaFlags[i]) != 0;
        }

        final int[] sizeOptionsMb = new int[] { 5, 10, 15, 25, 50 };
        final int[] selectedSizeMb = new int[] { KronoConfig.antiDeleteMediaMaxSizeMb };
        final boolean[] unlimitedWifi = new boolean[] { KronoConfig.antiDeleteMediaUnlimitedOnWifi };

        final Theme.ResourcesProvider rp = getResourceProvider();
        LinearLayout container = new LinearLayout(getParentActivity());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(4));

        org.telegram.ui.Cells.HeaderCell chatsHeader = new org.telegram.ui.Cells.HeaderCell(getParentActivity(), rp);
        chatsHeader.setText(LocaleController.getString(R.string.KronoAntiDeletePrefetchChatsHeader));
        container.addView(chatsHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        for (int i = 0; i < chatNames.length; i++) {
            final int idx = i;
            org.telegram.ui.Cells.CheckBoxCell cell = new org.telegram.ui.Cells.CheckBoxCell(getParentActivity(), 1, rp);
            cell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
            cell.setMultiline(true);
            cell.setMinimumHeight(AndroidUtilities.dp(48));
            cell.setPadding(cell.getPaddingLeft(), AndroidUtilities.dp(8), cell.getPaddingRight(), AndroidUtilities.dp(8));
            cell.setText(chatNames[i], "", chatStates[i], i < chatNames.length - 1);
            cell.setOnClickListener(v -> {
                chatStates[idx] = !chatStates[idx];
                cell.setChecked(chatStates[idx], true);
            });
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        if (KronoConfig.antiDeleteExcludeChannels) {
            android.widget.TextView hintView = new android.widget.TextView(getParentActivity());
            hintView.setText(LocaleController.getString(R.string.KronoAntiDeletePrefetchChannelsExcludedHint));
            hintView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12);
            hintView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText4, rp));
            hintView.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(4), AndroidUtilities.dp(22), AndroidUtilities.dp(6));
            container.addView(hintView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        org.telegram.ui.Cells.HeaderCell mediaHeader = new org.telegram.ui.Cells.HeaderCell(getParentActivity(), rp);
        mediaHeader.setText(LocaleController.getString(R.string.KronoAntiDeletePrefetchMediaHeader));
        container.addView(mediaHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        for (int i = 0; i < mediaNames.length; i++) {
            final int idx = i;
            org.telegram.ui.Cells.CheckBoxCell cell = new org.telegram.ui.Cells.CheckBoxCell(getParentActivity(), 1, rp);
            cell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
            cell.setMultiline(true);
            cell.setMinimumHeight(AndroidUtilities.dp(48));
            cell.setPadding(cell.getPaddingLeft(), AndroidUtilities.dp(8), cell.getPaddingRight(), AndroidUtilities.dp(8));
            cell.setText(mediaNames[i], "", mediaStates[i], i < mediaNames.length - 1);
            cell.setOnClickListener(v -> {
                mediaStates[idx] = !mediaStates[idx];
                cell.setChecked(mediaStates[idx], true);
            });
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        org.telegram.ui.Cells.HeaderCell sizeHeader = new org.telegram.ui.Cells.HeaderCell(getParentActivity(), rp);
        sizeHeader.setText(LocaleController.getString(R.string.KronoAntiDeletePrefetchMaxSizeHeader));
        container.addView(sizeHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final org.telegram.ui.Cells.RadioCell[] radioCells = new org.telegram.ui.Cells.RadioCell[sizeOptionsMb.length];
        for (int i = 0; i < sizeOptionsMb.length; i++) {
            final int idx = i;
            final int mb = sizeOptionsMb[i];
            org.telegram.ui.Cells.RadioCell cell = new org.telegram.ui.Cells.RadioCell(getParentActivity(), true, 21, rp);
            cell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
            cell.setMultiline(true);
            cell.setText(mb + " MB", selectedSizeMb[0] == mb, true);
            cell.setOnClickListener(v -> {
                selectedSizeMb[0] = mb;
                for (int j = 0; j < radioCells.length; j++) {
                    if (radioCells[j] != null) {
                        radioCells[j].setChecked(j == idx, true);
                    }
                }
            });
            radioCells[i] = cell;
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        org.telegram.ui.Cells.CheckBoxCell unlimitedWifiCell = new org.telegram.ui.Cells.CheckBoxCell(getParentActivity(), 1, rp);
        unlimitedWifiCell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
        unlimitedWifiCell.setMultiline(true);
        unlimitedWifiCell.setMinimumHeight(AndroidUtilities.dp(48));
        unlimitedWifiCell.setPadding(unlimitedWifiCell.getPaddingLeft(), AndroidUtilities.dp(8), unlimitedWifiCell.getPaddingRight(), AndroidUtilities.dp(8));
        unlimitedWifiCell.setText(LocaleController.getString(R.string.KronoAntiDeletePrefetchUnlimitedWifi), "", unlimitedWifi[0], false);
        unlimitedWifiCell.setOnClickListener(v -> {
            unlimitedWifi[0] = !unlimitedWifi[0];
            unlimitedWifiCell.setChecked(unlimitedWifi[0], true);
        });
        container.addView(unlimitedWifiCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        android.widget.TextView unlimitedHintView = new android.widget.TextView(getParentActivity());
        unlimitedHintView.setText(LocaleController.getString(R.string.KronoAntiDeletePrefetchUnlimitedWifiDesc));
        unlimitedHintView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12);
        unlimitedHintView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText4, rp));
        unlimitedHintView.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(2), AndroidUtilities.dp(22), AndroidUtilities.dp(10));
        container.addView(unlimitedHintView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), rp);
        builder.setTitle(LocaleController.getString(R.string.KronoAntiDeletePrefetchOptionsTitle));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            int newChatsMask = 0;
            for (int i = 0; i < chatFlags.length; i++) {
                if (chatStates[i]) {
                    newChatsMask |= chatFlags[i];
                }
            }
            int newMediaMask = 0;
            for (int i = 0; i < mediaFlags.length; i++) {
                if (mediaStates[i]) {
                    newMediaMask |= mediaFlags[i];
                }
            }
            KronoConfig.setAntiDeleteMediaPrefetchOptions(newChatsMask, newMediaMask, selectedSizeMb[0], unlimitedWifi[0]);
            if (listAdapter != null && antiDeleteMediaPrefetchOptionsRow >= 0) {
                listAdapter.notifyItemChanged(antiDeleteMediaPrefetchOptionsRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showRoundVideoCameraDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[] {
                (KronoConfig.roundVideoDefaultCamera == KronoConfig.ROUND_CAMERA_FRONT ? "✓ " : "") + LocaleController.getString(R.string.KronoCameraDefaultFront),
                (KronoConfig.roundVideoDefaultCamera == KronoConfig.ROUND_CAMERA_REAR ? "✓ " : "") + LocaleController.getString(R.string.KronoCameraDefaultRear),
                (KronoConfig.roundVideoDefaultCamera == KronoConfig.ROUND_CAMERA_REMEMBER ? "✓ " : "") + LocaleController.getString(R.string.KronoCameraDefaultRemember)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoCameraDefaultTitle));
        builder.setItems(items, (d, which) -> {
            KronoConfig.setRoundVideoDefaultCamera(which);
            if (listAdapter != null && roundVideoCameraRow >= 0) {
                listAdapter.notifyItemChanged(roundVideoCameraRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showRoundVideoFrontFlashDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[] {
                (KronoConfig.roundVideoFrontFlashMode == KronoConfig.ROUND_FRONT_FLASH_MANUAL ? "✓ " : "") + LocaleController.getString(R.string.KronoFrontFlashManual),
                (KronoConfig.roundVideoFrontFlashMode == KronoConfig.ROUND_FRONT_FLASH_AUTO_WARM ? "✓ " : "") + LocaleController.getString(R.string.KronoFrontFlashAutoWarm),
                (KronoConfig.roundVideoFrontFlashMode == KronoConfig.ROUND_FRONT_FLASH_AUTO_BRIGHT ? "✓ " : "") + LocaleController.getString(R.string.KronoFrontFlashAutoBright),
                "— " + LocaleController.getString(R.string.KronoFrontFlashIntensitySoft),
                "— " + LocaleController.getString(R.string.KronoFrontFlashIntensityBalanced),
                "— " + LocaleController.getString(R.string.KronoFrontFlashIntensityMax)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoFrontFlashRow));
        builder.setItems(items, (d, which) -> {
            if (which <= 2) {
                KronoConfig.setRoundVideoFrontFlashMode(which);
            } else {
                KronoConfig.setRoundVideoFrontFlashIntensity(which - 3);
            }
            if (listAdapter != null && roundVideoFrontFlashRow >= 0) {
                listAdapter.notifyItemChanged(roundVideoFrontFlashRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showPhotoCompressionDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[] {
                (KronoConfig.photoCompressionPreset == KronoConfig.PHOTO_QUALITY_STANDARD ? "✓ " : "") + LocaleController.getString(R.string.KronoPhotoQualityStandard),
                (KronoConfig.photoCompressionPreset == KronoConfig.PHOTO_QUALITY_HIGH ? "✓ " : "") + LocaleController.getString(R.string.KronoPhotoQualityHigh),
                (KronoConfig.photoCompressionPreset == KronoConfig.PHOTO_QUALITY_MAX ? "✓ " : "") + LocaleController.getString(R.string.KronoPhotoQualityMax)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.KronoPhotoQualityTitle));
        builder.setItems(items, (d, which) -> {
            KronoConfig.setPhotoCompressionPreset(which);
            if (listAdapter != null && photoCompressionRow >= 0) {
                listAdapter.notifyItemChanged(photoCompressionRow);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }
}
