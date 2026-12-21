package org.telegram.ui;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.KronoPerformanceAdvisor;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextDetailSettingsCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

/**
 * Guided Battery & Performance Advisor for KronoGram.
 * Inspects real device hardware, battery, and thermal signals alongside Glass, media autoplay,
 * animations, and speed boosts, offering 1-tap guided profiles, per-item fixes, undo restore,
 * and optional subtle high-drain alerts.
 */
public class KronoPerformanceAdvisorActivity extends BaseFragment {

    private static final int MENU_REFRESH = 1;

    private RecyclerListView listView;
    private ListAdapter listAdapter;
    private KronoPerformanceAdvisor.AdvisorReport report;

    private int rowCount;

    // Overview section
    private int overviewHeaderRow = -1;
    private int scoreRow = -1;
    private int deviceRow = -1;
    private int batteryRow = -1;
    private int thermalRow = -1;
    private int glassRow = -1;
    private int overviewInfoRow = -1;

    // Guided profiles section
    private int profilesHeaderRow = -1;
    private int recommendedProfileRow = -1;
    private int profileMaxBatteryRow = -1;
    private int profileBalancedRow = -1;
    private int profileVisualRow = -1;
    private int undoRow = -1;
    private int profilesInfoRow = -1;

    // Recommendations / Findings section
    private int findingsHeaderRow = -1;
    private int fixAllRow = -1;
    private int findingsStartRow = -1;
    private int findingsEndRow = -1;
    private int allClearRow = -1;
    private int findingsInfoRow = -1;

    // Alerts & Shortcuts section
    private int actionsHeaderRow = -1;
    private int alertsToggleRow = -1;
    private int snoozeAlertRow = -1;
    private int openAppearanceRow = -1;
    private int openChatsRow = -1;
    private int openTelegramPowerRow = -1;
    private int actionsInfoRow = -1;

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        refreshReportAndRows(false);
        return true;
    }

    private void refreshReportAndRows(boolean notifyAdapter) {
        Context ctx = getParentActivity() != null ? getParentActivity() : getContext();
        report = KronoPerformanceAdvisor.evaluate(ctx);
        updateRows();
        if (notifyAdapter && listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    private void updateRows() {
        rowCount = 0;
        overviewHeaderRow = -1;
        scoreRow = -1;
        deviceRow = -1;
        batteryRow = -1;
        thermalRow = -1;
        glassRow = -1;
        overviewInfoRow = -1;

        profilesHeaderRow = -1;
        recommendedProfileRow = -1;
        profileMaxBatteryRow = -1;
        profileBalancedRow = -1;
        profileVisualRow = -1;
        undoRow = -1;
        profilesInfoRow = -1;

        findingsHeaderRow = -1;
        fixAllRow = -1;
        findingsStartRow = -1;
        findingsEndRow = -1;
        allClearRow = -1;
        findingsInfoRow = -1;

        actionsHeaderRow = -1;
        alertsToggleRow = -1;
        snoozeAlertRow = -1;
        openAppearanceRow = -1;
        openChatsRow = -1;
        openTelegramPowerRow = -1;
        actionsInfoRow = -1;

        overviewHeaderRow = rowCount++;
        scoreRow = rowCount++;
        deviceRow = rowCount++;
        batteryRow = rowCount++;
        thermalRow = rowCount++;
        glassRow = rowCount++;
        overviewInfoRow = rowCount++;

        profilesHeaderRow = rowCount++;
        recommendedProfileRow = rowCount++;
        profileMaxBatteryRow = rowCount++;
        profileBalancedRow = rowCount++;
        profileVisualRow = rowCount++;
        if (KronoPerformanceAdvisor.hasUndoSnapshot()) {
            undoRow = rowCount++;
        }
        profilesInfoRow = rowCount++;

        findingsHeaderRow = rowCount++;
        if (report == null || report.findings.isEmpty()) {
            allClearRow = rowCount++;
        } else {
            if (report.findings.size() >= 2) {
                fixAllRow = rowCount++;
            }
            findingsStartRow = rowCount;
            rowCount += report.findings.size();
            findingsEndRow = rowCount;
        }
        findingsInfoRow = rowCount++;

        actionsHeaderRow = rowCount++;
        alertsToggleRow = rowCount++;
        Context ctx = getParentActivity() != null ? getParentActivity() : getContext();
        if (KronoPerformanceAdvisor.shouldShowHighDrainAlert(ctx, report)) {
            snoozeAlertRow = rowCount++;
        }
        openAppearanceRow = rowCount++;
        openChatsRow = rowCount++;
        openTelegramPowerRow = rowCount++;
        actionsInfoRow = rowCount++;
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
        simpleActionBar.setTitle(LocaleController.getString(R.string.KronoPerfTitle));
        SimpleActionBarMenu menu = simpleActionBar.createMenu();
        menu.addItem(MENU_REFRESH, R.drawable.msg_retry).setContentDescription(LocaleController.getString(R.string.KronoPerfRefresh));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_REFRESH) {
                    refreshReportAndRows(true);
                    if (BulletinFactory.canShowBulletin(KronoPerformanceAdvisorActivity.this)) {
                        BulletinFactory.of(KronoPerformanceAdvisorActivity.this)
                                .createSimpleBulletin(R.drawable.msg_check_s, LocaleController.getString(R.string.KronoPerfRefreshed))
                                .show();
                    }
                }
            }
        });

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        fragmentView = frameLayout;

        listView = new RecyclerListView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.setClipToPadding(false);
        listView.setPadding(0, AndroidUtilities.statusBarHeight + ActionBar.getCurrentActionBarHeight(), 0, AndroidUtilities.navigationBarHeight);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listAdapter = new ListAdapter(context);
        listView.setAdapter(listAdapter);
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));

        listView.setOnItemClickListener((view, position) -> {
            if (position == recommendedProfileRow && report != null) {
                applyProfileWithUndoBulletin(report.recommendedProfileId);
            } else if (position == profileMaxBatteryRow) {
                applyProfileWithUndoBulletin(KronoPerformanceAdvisor.PROFILE_MAX_BATTERY);
            } else if (position == profileBalancedRow) {
                applyProfileWithUndoBulletin(KronoPerformanceAdvisor.PROFILE_BALANCED);
            } else if (position == profileVisualRow) {
                applyProfileWithUndoBulletin(KronoPerformanceAdvisor.PROFILE_VISUAL_QUALITY);
            } else if (position == undoRow) {
                performUndo();
            } else if (position == fixAllRow) {
                int fixed = KronoPerformanceAdvisor.applyAllFixes(getParentActivity());
                refreshReportAndRows(true);
                if (fixed > 0 && BulletinFactory.canShowBulletin(this)) {
                    String msg = LocaleController.formatString(R.string.KronoPerfFixAllApplied, fixed);
                    BulletinFactory.of(this).createUndoBulletin(msg, this::performUndo, null).show();
                }
            } else if (report != null && findingsStartRow >= 0 && position >= findingsStartRow && position < findingsEndRow) {
                int idx = position - findingsStartRow;
                if (idx >= 0 && idx < report.findings.size()) {
                    KronoPerformanceAdvisor.AdvisorFinding finding = report.findings.get(idx);
                    if (KronoPerformanceAdvisor.applyFindingFix(getParentActivity(), finding)) {
                        refreshReportAndRows(true);
                        if (BulletinFactory.canShowBulletin(this)) {
                            String msg = LocaleController.formatString(R.string.KronoPerfFindingFixed, finding.title);
                            BulletinFactory.of(this).createUndoBulletin(msg, this::performUndo, null).show();
                        }
                    }
                }
            } else if (position == alertsToggleRow) {
                boolean next = !KronoConfig.isPerformanceAdvisorAlerts();
                KronoConfig.setPerformanceAdvisorAlerts(next);
                if (next) {
                    KronoPerformanceAdvisor.clearHighDrainAlertSnooze(getParentActivity());
                }
                refreshReportAndRows(true);
            } else if (position == snoozeAlertRow) {
                KronoPerformanceAdvisor.snoozeHighDrainAlert(getParentActivity());
                refreshReportAndRows(true);
                if (BulletinFactory.canShowBulletin(this)) {
                    BulletinFactory.of(this)
                            .createSimpleBulletin(R.drawable.msg_check_s, LocaleController.getString(R.string.KronoPerfAlertSnoozed))
                            .show();
                }
            } else if (position == openAppearanceRow) {
                presentFragment(new KronoSettingsActivity(KronoSettingsActivity.SECTION_APPEARANCE));
            } else if (position == openChatsRow) {
                presentFragment(new KronoSettingsActivity(KronoSettingsActivity.SECTION_CHATS));
            } else if (position == openTelegramPowerRow) {
                presentFragment(new LiteModeSettingsActivity());
            }
        });

        return fragmentView;
    }

    private void applyProfileWithUndoBulletin(int profileId) {
        KronoPerformanceAdvisor.applyProfile(profileId);
        refreshReportAndRows(true);
        if (BulletinFactory.canShowBulletin(this)) {
            String msg = LocaleController.formatString(R.string.KronoPerfProfileApplied, KronoPerformanceAdvisor.getProfileName(profileId));
            BulletinFactory.of(this).createUndoBulletin(msg, this::performUndo, null).show();
        }
    }

    private void performUndo() {
        if (KronoPerformanceAdvisor.undoLastChange()) {
            refreshReportAndRows(true);
            if (BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this)
                        .createSimpleBulletin(R.drawable.msg_reset, LocaleController.getString(R.string.KronoPerfUndoDone))
                        .show();
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshReportAndRows(true);
    }

    private String formatProfileTitle(int profileId) {
        String name = KronoPerformanceAdvisor.getProfileName(profileId);
        if (report != null && report.activeProfileId == profileId) {
            return name + " · " + LocaleController.getString(R.string.KronoPerfProfileActiveTag);
        }
        return name;
    }

    private String formatSeverityPrefix(int severity) {
        if (severity == KronoPerformanceAdvisor.SEVERITY_HIGH) {
            return "[" + LocaleController.getString(R.string.KronoPerfImpactHigh) + "] ";
        } else if (severity == KronoPerformanceAdvisor.SEVERITY_MEDIUM) {
            return "[" + LocaleController.getString(R.string.KronoPerfImpactMedium) + "] ";
        }
        return "[" + LocaleController.getString(R.string.KronoPerfImpactLow) + "] ";
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {

        private final Context mContext;

        ListAdapter(Context context) {
            this.mContext = context;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int pos = holder.getAdapterPosition();
            if (pos == recommendedProfileRow
                    || pos == profileMaxBatteryRow
                    || pos == profileBalancedRow
                    || pos == profileVisualRow
                    || pos == undoRow
                    || pos == fixAllRow
                    || pos == alertsToggleRow
                    || pos == snoozeAlertRow
                    || pos == openAppearanceRow
                    || pos == openChatsRow
                    || pos == openTelegramPowerRow) {
                return true;
            }
            return findingsStartRow >= 0 && pos >= findingsStartRow && pos < findingsEndRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == overviewHeaderRow || position == profilesHeaderRow
                    || position == findingsHeaderRow || position == actionsHeaderRow) {
                return 0; // HeaderCell
            } else if (position == alertsToggleRow) {
                return 1; // TextCheckCell
            } else if (position == overviewInfoRow || position == profilesInfoRow
                    || position == findingsInfoRow || position == actionsInfoRow) {
                return 2; // TextInfoPrivacyCell
            } else if (position == undoRow || position == fixAllRow || position == allClearRow
                    || position == snoozeAlertRow || position == openAppearanceRow
                    || position == openChatsRow || position == openTelegramPowerRow) {
                return 3; // TextCell
            } else if (position == recommendedProfileRow || position == profileMaxBatteryRow
                    || position == profileBalancedRow || position == profileVisualRow
                    || (findingsStartRow >= 0 && position >= findingsStartRow && position < findingsEndRow)) {
                return 4; // TextDetailSettingsCell
            }
            return 5; // TextSettingsCell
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
                    view = new TextCheckCell(mContext);
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
                case 2:
                    view = new TextInfoPrivacyCell(mContext);
                    break;
                case 3:
                    view = new TextSettingsCell(mContext);
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
                case 4: {
                    TextDetailSettingsCell detailCell = new TextDetailSettingsCell(mContext);
                    detailCell.setMultilineDetail(true);
                    detailCell.setMultilineTitle(true);
                    if (flatClassic) {
                        detailCell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    view = detailCell;
                    break;
                }
                case 5:
                default:
                    view = new TextSettingsCell(mContext);
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            int type = holder.getItemViewType();
            if (type == 0) {
                HeaderCell cell = (HeaderCell) holder.itemView;
                if (position == overviewHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoPerfOverviewHeader));
                } else if (position == profilesHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoPerfProfilesHeader));
                } else if (position == findingsHeaderRow) {
                    if (report != null && !report.findings.isEmpty()) {
                        cell.setText(LocaleController.formatString(R.string.KronoPerfFindingsHeaderCount, report.findings.size()));
                    } else {
                        cell.setText(LocaleController.getString(R.string.KronoPerfFindingsHeader));
                    }
                } else if (position == actionsHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoPerfActionsHeader));
                }
            } else if (type == 1) {
                TextCheckCell cell = (TextCheckCell) holder.itemView;
                if (position == alertsToggleRow) {
                    cell.setTextAndValueAndCheck(
                            LocaleController.getString(R.string.KronoPerfAlertsToggle),
                            LocaleController.getString(R.string.KronoPerfAlertsToggleDesc),
                            KronoConfig.isPerformanceAdvisorAlerts(),
                            true,
                            true
                    );
                }
            } else if (type == 2) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                if (position == overviewInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoPerfOverviewInfo));
                } else if (position == profilesInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoPerfProfilesInfo));
                } else if (position == findingsInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoPerfFindingsInfo));
                } else if (position == actionsInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoPerfActionsInfo));
                }
            } else if (type == 3) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                if (position == undoRow) {
                    String undoLabel = KronoPerformanceAdvisor.getUndoLabel();
                    String title = !TextUtils.isEmpty(undoLabel)
                            ? LocaleController.formatString(R.string.KronoPerfUndoWithLabel, undoLabel)
                            : LocaleController.getString(R.string.KronoPerfUndoTitle);
                    cell.setIcon(R.drawable.msg_reset);
                    cell.setIconAndTextColors(Theme.key_windowBackgroundWhiteBlueText4, Theme.key_windowBackgroundWhiteBlueText4);
                    cell.setText(title, false);
                } else if (position == fixAllRow) {
                    int count = report != null ? report.findings.size() : 0;
                    cell.setIcon(R.drawable.msg_speed);
                    cell.setIconAndTextColors(Theme.key_windowBackgroundWhiteBlueText4, Theme.key_windowBackgroundWhiteBlueText4);
                    cell.setText(LocaleController.formatString(R.string.KronoPerfFixAllRow, count), true);
                } else if (position == allClearRow) {
                    cell.setIcon(R.drawable.msg_check_s);
                    cell.setIconAndTextColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                    cell.setText(LocaleController.getString(R.string.KronoPerfAllClear), false);
                } else if (position == snoozeAlertRow) {
                    cell.setIcon(R.drawable.msg_info);
                    cell.setIconAndTextColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                    cell.setText(LocaleController.getString(R.string.KronoPerfSnoozeAlert), true);
                } else if (position == openAppearanceRow) {
                    cell.setIcon(R.drawable.msg_photo_settings);
                    cell.setIconAndTextColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                    cell.setText(LocaleController.getString(R.string.KronoPerfOpenGlassSettings), true);
                } else if (position == openChatsRow) {
                    cell.setIcon(R.drawable.msg_speed);
                    cell.setIconAndTextColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                    cell.setText(LocaleController.getString(R.string.KronoPerfOpenSpeedSettings), true);
                } else if (position == openTelegramPowerRow) {
                    cell.setIcon(R.drawable.msg_settings);
                    cell.setIconAndTextColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                    cell.setText(LocaleController.getString(R.string.KronoPerfOpenPowerSaving), false);
                }
            } else if (type == 4) {
                TextDetailSettingsCell cell = (TextDetailSettingsCell) holder.itemView;
                cell.getTextView().setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                if (position == recommendedProfileRow && report != null) {
                    String recName = KronoPerformanceAdvisor.getProfileName(report.recommendedProfileId);
                    cell.getTextView().setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
                    cell.setTextAndValue(
                            LocaleController.formatString(R.string.KronoPerfRecommendedApply, recName),
                            report.recommendationReason,
                            true
                    );
                } else if (position == profileMaxBatteryRow) {
                    cell.setTextAndValue(
                            formatProfileTitle(KronoPerformanceAdvisor.PROFILE_MAX_BATTERY),
                            LocaleController.getString(R.string.KronoPerfProfileMaxBatteryDesc),
                            true
                    );
                } else if (position == profileBalancedRow) {
                    cell.setTextAndValue(
                            formatProfileTitle(KronoPerformanceAdvisor.PROFILE_BALANCED),
                            LocaleController.getString(R.string.KronoPerfProfileBalancedDesc),
                            true
                    );
                } else if (position == profileVisualRow) {
                    cell.setTextAndValue(
                            formatProfileTitle(KronoPerformanceAdvisor.PROFILE_VISUAL_QUALITY),
                            LocaleController.getString(R.string.KronoPerfProfileVisualDesc),
                            undoRow >= 0
                    );
                } else if (report != null && findingsStartRow >= 0 && position >= findingsStartRow && position < findingsEndRow) {
                    int idx = position - findingsStartRow;
                    if (idx >= 0 && idx < report.findings.size()) {
                        KronoPerformanceAdvisor.AdvisorFinding finding = report.findings.get(idx);
                        boolean divider = position < findingsEndRow - 1;
                        if (finding.severity == KronoPerformanceAdvisor.SEVERITY_HIGH) {
                            cell.getTextView().setTextColor(Theme.getColor(Theme.key_text_RedRegular));
                        }
                        cell.setTextAndValue(
                                formatSeverityPrefix(finding.severity) + finding.title,
                                finding.description,
                                divider
                        );
                    }
                }
            } else if (type == 5) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                if (report == null) {
                    return;
                }
                if (position == scoreRow) {
                    String val = report.score + "% · " + KronoPerformanceAdvisor.getScoreLevelLabel(report.scoreLevel);
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoPerfScoreRow), val, true);
                } else if (position == deviceRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoPerfDeviceRow), KronoPerformanceAdvisor.formatDeviceSummary(report.device), true);
                } else if (position == batteryRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoPerfBatteryRow), KronoPerformanceAdvisor.formatBatterySummary(report.device), true);
                } else if (position == thermalRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoPerfThermalRow), KronoPerformanceAdvisor.formatThermalSummary(report.device), true);
                } else if (position == glassRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoPerfGlassRow), KronoPerformanceAdvisor.formatGlassSummary(), false);
                }
            }
        }
    }
}
