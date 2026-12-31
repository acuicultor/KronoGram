package org.telegram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.KronoPrivacyShieldStats;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Auditable Privacy Shield dashboard displaying real blocked trackers, telemetry events,
 * sponsored content blocks, and live network/proxy routing posture.
 */
public class KronoShieldActivity extends BaseFragment {

    private RecyclerListView listView;
    private ListAdapter listAdapter;

    private int rowCount;
    private int overviewHeaderRow;
    private int scoreRow;
    private int zeroTelemetryToggleRow;
    private int overviewInfoRow;

    private int metricsHeaderRow;
    private int urlsCleanedRow;
    private int trackerParamsRow;
    private int telemetryBlockedRow;
    private int sponsoredBlockedRow;
    private int fallbackBlockedRow;
    private int monitoringSinceRow;
    private int metricsDividerRow;

    private int networkHeaderRow;
    private int proxyStatusRow;
    private int osmRoutingRow;
    private int translateRoutingRow;
    private int aiRoutingRow;
    private int networkInfoRow;

    private int actionsHeaderRow;
    private int openPrivacySettingsRow;
    private int resetStatsRow;
    private int actionsInfoRow;

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        updateRows();
        return true;
    }

    private void updateRows() {
        rowCount = 0;
        overviewHeaderRow = rowCount++;
        scoreRow = rowCount++;
        zeroTelemetryToggleRow = rowCount++;
        overviewInfoRow = rowCount++;

        metricsHeaderRow = rowCount++;
        urlsCleanedRow = rowCount++;
        trackerParamsRow = rowCount++;
        telemetryBlockedRow = rowCount++;
        sponsoredBlockedRow = rowCount++;
        fallbackBlockedRow = rowCount++;
        monitoringSinceRow = rowCount++;
        metricsDividerRow = rowCount++;

        networkHeaderRow = rowCount++;
        proxyStatusRow = rowCount++;
        osmRoutingRow = rowCount++;
        translateRoutingRow = rowCount++;
        aiRoutingRow = rowCount++;
        networkInfoRow = rowCount++;

        actionsHeaderRow = rowCount++;
        openPrivacySettingsRow = rowCount++;
        resetStatsRow = rowCount++;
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
        simpleActionBar.setTitle(LocaleController.getString(R.string.KronoShieldTitle));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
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
            if (position == zeroTelemetryToggleRow) {
                boolean next = !KronoConfig.areAllTelemetryBlockersEnabled();
                KronoConfig.setZeroTelemetry(next);
                if (listAdapter != null) {
                    listAdapter.notifyDataSetChanged();
                }
            } else if (position == proxyStatusRow) {
                presentFragment(new ProxyListActivity());
            } else if (position == openPrivacySettingsRow) {
                presentFragment(new KronoSettingsActivity(KronoSettingsActivity.SECTION_PRIVACY));
            } else if (position == resetStatsRow) {
                confirmResetStats();
            }
        });

        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    private void confirmResetStats() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoShieldResetTitle));
        builder.setMessage(LocaleController.getString(R.string.KronoShieldResetConfirm));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.setPositiveButton(LocaleController.getString(R.string.Reset), (d, w) -> {
            KronoPrivacyShieldStats.resetAll();
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
            if (BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, LocaleController.getString(R.string.KronoShieldResetDone)).show();
            }
        });
        showDialog(builder.create());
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
            return pos == zeroTelemetryToggleRow
                    || pos == proxyStatusRow
                    || pos == openPrivacySettingsRow
                    || pos == resetStatsRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == overviewHeaderRow || position == metricsHeaderRow
                    || position == networkHeaderRow || position == actionsHeaderRow) {
                return 0; // HeaderCell
            } else if (position == zeroTelemetryToggleRow) {
                return 1; // TextCheckCell
            } else if (position == overviewInfoRow || position == networkInfoRow || position == actionsInfoRow) {
                return 2; // TextInfoPrivacyCell
            } else if (position == metricsDividerRow) {
                return 3; // ShadowSectionCell
            } else if (position == openPrivacySettingsRow || position == resetStatsRow) {
                return 4; // TextCell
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
                    view = new ShadowSectionCell(mContext);
                    break;
                case 4:
                    TextCell textCell = new TextCell(mContext);
                    textCell.setMultilineText(true);
                    view = textCell;
                    if (flatClassic) {
                        view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    }
                    break;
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
                    cell.setText(LocaleController.getString(R.string.KronoShieldOverviewHeader));
                } else if (position == metricsHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoShieldMetricsHeader));
                } else if (position == networkHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoShieldNetworkHeader));
                } else if (position == actionsHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoShieldActionsHeader));
                }
            } else if (type == 1) {
                TextCheckCell cell = (TextCheckCell) holder.itemView;
                if (position == zeroTelemetryToggleRow) {
                    cell.setTextAndValueAndCheck(
                            LocaleController.getString(R.string.KronoZeroTelemetry),
                            LocaleController.getString(R.string.KronoZeroTelemetryDesc),
                            KronoConfig.areAllTelemetryBlockersEnabled(),
                            true,
                            false
                    );
                }
            } else if (type == 2) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                if (position == overviewInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoShieldOverviewInfo));
                } else if (position == networkInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoShieldNetworkInfo));
                } else if (position == actionsInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoShieldActionsInfo));
                }
            } else if (type == 4) {
                TextCell cell = (TextCell) holder.itemView;
                if (position == openPrivacySettingsRow) {
                    cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                    cell.setTextAndIcon(LocaleController.getString(R.string.KronoShieldOpenPrivacy), R.drawable.msg_secret, true);
                } else if (position == resetStatsRow) {
                    cell.setColors(Theme.key_text_RedRegular, Theme.key_text_RedRegular);
                    cell.setTextAndIcon(LocaleController.getString(R.string.KronoShieldResetTitle), R.drawable.msg_delete, false);
                }
            } else if (type == 5) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                if (position == scoreRow) {
                    int score = KronoPrivacyShieldStats.computePrivacyScore();
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldScore), score + "%", true);
                } else if (position == urlsCleanedRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldUrlsCleaned), String.valueOf(KronoPrivacyShieldStats.getUrlsCleaned()), true);
                } else if (position == trackerParamsRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldParamsStripped), String.valueOf(KronoPrivacyShieldStats.getTrackerParamsStripped()), true);
                } else if (position == telemetryBlockedRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldTelemetryBlocked), String.valueOf(KronoPrivacyShieldStats.getTelemetryBlocked()), true);
                } else if (position == sponsoredBlockedRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldSponsoredBlocked), String.valueOf(KronoPrivacyShieldStats.getSponsoredBlocked()), true);
                } else if (position == fallbackBlockedRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldFallbacksBlocked), String.valueOf(KronoPrivacyShieldStats.getPrivateFallbackBlocked()), true);
                } else if (position == monitoringSinceRow) {
                    Locale appLoc = LocaleController.getInstance().getCurrentLocale();
                    SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", appLoc != null ? appLoc : Locale.getDefault());
                    String dateStr = fmt.format(new Date(KronoPrivacyShieldStats.getSinceTimestampMs()));
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldSince), dateStr, false);
                } else if (position == proxyStatusRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldProxyRow), KronoPrivacyShieldStats.getProxyStatusSummary(), true);
                } else if (position == osmRoutingRow) {
                    String val = KronoPrivacyShieldStats.isSocks5ProxyActive()
                            ? LocaleController.getString(R.string.KronoShieldViaSocks5)
                            : LocaleController.getString(R.string.KronoShieldDirectHttps);
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldOsmRow), val, true);
                } else if (position == translateRoutingRow) {
                    String val = KronoPrivacyShieldStats.isSocks5ProxyActive()
                            ? LocaleController.getString(R.string.KronoShieldViaSocks5)
                            : LocaleController.getString(R.string.KronoShieldDirectHttps);
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldTranslateRow), val, true);
                } else if (position == aiRoutingRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldAiRow), KronoPrivacyShieldStats.getAiEndpointPrivacySummary(), false);
                }
            }
        }
    }
}
