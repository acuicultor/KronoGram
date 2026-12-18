package org.telegram.ui;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FolderSyncLogger;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.KronoTranslateManager;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.utils.proxy.ProxySettings;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Live Telegram Datacenter Latency & Connection Monitor for KronoGram.
 * Measures real TCP connect latency to Telegram DC1-DC5 and active proxy (if any).
 */
public class KronoDcMonitorActivity extends BaseFragment {

    private static final int MENU_REFRESH = 1;

    private static final class DcInfo {
        final int id;
        final String region;
        final String host;
        final int port;
        volatile long latencyMs = -2; // -2 = pending, -1 = timeout/unreachable

        DcInfo(int id, String region, String host, int port) {
            this.id = id;
            this.region = region;
            this.host = host;
            this.port = port;
        }
    }

    private final DcInfo[] datacenters = new DcInfo[]{
            new DcInfo(1, "Miami, US", "149.154.175.53", 443),
            new DcInfo(2, "Amsterdam, NL", "149.154.167.51", 443),
            new DcInfo(3, "Miami, US", "149.154.175.100", 443),
            new DcInfo(4, "Amsterdam, NL", "149.154.167.91", 443),
            new DcInfo(5, "Singapore, SG", "91.108.56.130", 443)
    };

    private volatile long proxyLatencyMs = -2;
    private final AtomicInteger pingGeneration = new AtomicInteger(0);
    private final ExecutorService pingExecutor = Executors.newFixedThreadPool(6, r -> {
        Thread t = new Thread(r, "KronoDcPing");
        t.setDaemon(true);
        return t;
    });

    private RecyclerListView listView;
    private ListAdapter listAdapter;

    private int rowCount;
    private int statusHeaderRow;
    private int currentDcRow;
    private int connStateRow;
    private int networkTypeRow;
    private int proxyStatusRow;
    private int statusInfoRow;
    private int dcHeaderRow;
    private int dcStartRow;
    private int dcEndRow;
    private int dcInfoRow;
    private int actionsHeaderRow;
    private int retestRow;
    private int openProxySettingsRow;
    private int actionsInfoRow;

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
        simpleActionBar.setTitle(LocaleController.getString(R.string.KronoDcMonitorTitle));
        SimpleActionBarMenu menu = simpleActionBar.createMenu();
        menu.addItem(MENU_REFRESH, R.drawable.msg_retry);
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_REFRESH) {
                    startPings();
                }
            }
        });

        updateRows();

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
        listView.setOnItemClickListener((view, position) -> {
            if (position == retestRow) {
                startPings();
            } else if (position == openProxySettingsRow || position == proxyStatusRow) {
                presentFragment(new ProxyListActivity());
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));

        startPings();
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        pingGeneration.incrementAndGet();
        pingExecutor.shutdownNow();
    }

    private void updateRows() {
        rowCount = 0;
        statusHeaderRow = rowCount++;
        currentDcRow = rowCount++;
        connStateRow = rowCount++;
        networkTypeRow = rowCount++;
        proxyStatusRow = rowCount++;
        statusInfoRow = rowCount++;

        dcHeaderRow = rowCount++;
        dcStartRow = rowCount;
        rowCount += datacenters.length;
        dcEndRow = rowCount;
        dcInfoRow = rowCount++;

        actionsHeaderRow = rowCount++;
        retestRow = rowCount++;
        openProxySettingsRow = rowCount++;
        actionsInfoRow = rowCount++;
    }

    private void startPings() {
        if (pingExecutor.isShutdown()) {
            return;
        }
        final int gen = pingGeneration.incrementAndGet();
        for (DcInfo dc : datacenters) {
            dc.latencyMs = -2;
        }
        proxyLatencyMs = -2;
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }

        for (int i = 0; i < datacenters.length; i++) {
            final int index = i;
            final DcInfo dc = datacenters[i];
            pingExecutor.execute(() -> {
                long ms = tcpPing(dc.host, dc.port, 2500, true);
                if (pingGeneration.get() != gen) {
                    return;
                }
                dc.latencyMs = ms;
                AndroidUtilities.runOnUIThread(() -> {
                    if (listAdapter != null && pingGeneration.get() == gen) {
                        listAdapter.notifyItemChanged(dcStartRow + index);
                    }
                });
            });
        }

        final SharedConfig.ProxyInfo proxy = SharedConfig.isProxyEnabled() ? SharedConfig.currentProxy : null;
        if (proxy != null && proxy.settings != null && !TextUtils.isEmpty(proxy.settings.getAddress()) && proxy.settings.getPort() > 0) {
            final String proxyHost = proxy.settings.getAddress();
            final int proxyPort = proxy.settings.getPort();
            pingExecutor.execute(() -> {
                long ms = tcpPing(proxyHost, proxyPort, 2500, false);
                if (pingGeneration.get() != gen) {
                    return;
                }
                proxyLatencyMs = ms;
                AndroidUtilities.runOnUIThread(() -> {
                    if (listAdapter != null && pingGeneration.get() == gen) {
                        listAdapter.notifyItemChanged(proxyStatusRow);
                    }
                });
            });
        }
    }

    private static long tcpPing(String host, int port, int timeoutMs, boolean allowSocks5Proxy) {
        long start = SystemClock.elapsedRealtime();
        Proxy socksProxy = null;
        if (allowSocks5Proxy && SharedConfig.isProxyEnabled()) {
            SharedConfig.ProxyInfo info = SharedConfig.currentProxy;
            if (info != null && info.settings != null
                    && info.settings.getType() == ProxySettings.Type.SOCKS5
                    && info.settings.isValid()) {
                if (!TextUtils.isEmpty(info.settings.getUser()) || !TextUtils.isEmpty(info.settings.getPassword())) {
                    KronoTranslateManager.ensureSocksAuthenticatorInstalled();
                }
                socksProxy = new Proxy(
                        Proxy.Type.SOCKS,
                        InetSocketAddress.createUnresolved(info.settings.getAddress(), info.settings.getPort())
                );
            }
        }
        try (Socket socket = socksProxy != null ? new Socket(socksProxy) : new Socket()) {
            InetSocketAddress target = socksProxy != null
                    ? InetSocketAddress.createUnresolved(host, port)
                    : new InetSocketAddress(host, port);
            socket.connect(target, timeoutMs);
            return Math.max(1L, SystemClock.elapsedRealtime() - start);
        } catch (Throwable t) {
            return -1L;
        }
    }

    private static String getNetworkSummary() {
        try {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null) {
                return "?";
            }
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return "?";
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network active = cm.getActiveNetwork();
                NetworkCapabilities caps = active != null ? cm.getNetworkCapabilities(active) : null;
                if (caps == null) {
                    return LocaleController.getString(R.string.KronoDcNetOffline);
                }
                StringBuilder sb = new StringBuilder();
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    sb.append(LocaleController.getString(R.string.KronoDcNetWifi));
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    sb.append(LocaleController.getString(R.string.KronoDcNetCellular));
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                    sb.append(LocaleController.getString(R.string.KronoDcNetEthernet));
                } else {
                    sb.append(LocaleController.getString(R.string.KronoDcNetOnline));
                }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    sb.append(' ').append(LocaleController.getString(R.string.KronoDcNetVpnSuffix));
                }
                return sb.toString();
            }
        } catch (Throwable ignore) {
        }
        return LocaleController.getString(R.string.KronoDcNetOnline);
    }

    private String formatLatency(long ms) {
        if (ms == -2L) {
            return LocaleController.getString(R.string.KronoDcPinging);
        }
        if (ms < 0L) {
            return LocaleController.getString(R.string.KronoDcUnreachable);
        }
        return ms + " ms";
    }

    private int colorForLatency(long ms) {
        if (ms == -2L) {
            return Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        }
        if (ms < 0L || ms > 260L) {
            return Theme.getColor(Theme.key_text_RedRegular);
        }
        if (ms <= 110L) {
            return 0xFF27AE60;
        }
        return 0xFFE67E22;
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        ListAdapter(Context context) {
            this.mContext = context;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int pos = holder.getAdapterPosition();
            return pos == retestRow || pos == openProxySettingsRow || pos == proxyStatusRow;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == statusHeaderRow || position == dcHeaderRow || position == actionsHeaderRow) {
                return 0;
            }
            if (position == statusInfoRow || position == dcInfoRow || position == actionsInfoRow) {
                return 2;
            }
            return 1;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            if (viewType == 0) {
                view = new HeaderCell(mContext);
                if (KronoConfig.isTelegramXStyle()) {
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                }
            } else if (viewType == 2) {
                view = new TextInfoPrivacyCell(mContext);
            } else {
                view = new TextSettingsCell(mContext);
                if (KronoConfig.isTelegramXStyle()) {
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                }
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            int type = holder.getItemViewType();
            if (type == 0) {
                HeaderCell cell = (HeaderCell) holder.itemView;
                if (position == statusHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoDcStatusHeader));
                } else if (position == dcHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoDcLatencyHeader));
                } else if (position == actionsHeaderRow) {
                    cell.setText(LocaleController.getString(R.string.KronoShieldActionsHeader));
                }
            } else if (type == 2) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                if (position == statusInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoDcStatusInfo));
                } else if (position == dcInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoDcLatencyInfo));
                } else if (position == actionsInfoRow) {
                    cell.setText(LocaleController.getString(R.string.KronoDcActionsInfo));
                }
            } else {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                cell.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                cell.getValueTextView().setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteValueText));

                int activeDc = ConnectionsManager.getInstance(currentAccount).getCurrentDatacenterId();

                if (position == currentDcRow) {
                    String region = "";
                    for (DcInfo dc : datacenters) {
                        if (dc.id == activeDc) {
                            region = " · " + dc.region;
                            break;
                        }
                    }
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoDcActiveRow), "DC " + activeDc + region, true);
                } else if (position == connStateRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoDcConnStateRow), FolderSyncLogger.getConnectionStateName(currentAccount), true);
                } else if (position == networkTypeRow) {
                    cell.setTextAndValue(LocaleController.getString(R.string.KronoDcNetworkRow), getNetworkSummary(), true);
                } else if (position == proxyStatusRow) {
                    SharedConfig.ProxyInfo p = SharedConfig.isProxyEnabled() ? SharedConfig.currentProxy : null;
                    if (p != null && p.settings != null && !TextUtils.isEmpty(p.settings.getAddress())) {
                        String kind = p.settings.getType().name();
                        String hostPort = p.settings.getPort() > 0
                                ? (p.settings.getAddress() + ":" + p.settings.getPort())
                                : p.settings.getAddress();
                        String val = kind + " (" + hostPort + ") · " + formatLatency(proxyLatencyMs);
                        cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldProxyRow), val, false);
                        cell.getValueTextView().setTextColor(colorForLatency(proxyLatencyMs));
                    } else {
                        cell.setTextAndValue(LocaleController.getString(R.string.KronoShieldProxyRow), LocaleController.getString(R.string.KronoShieldProxyDirect), false);
                    }
                } else if (position >= dcStartRow && position < dcEndRow) {
                    int idx = position - dcStartRow;
                    DcInfo dc = datacenters[idx];
                    String label = String.format(Locale.US, "DC %d · %s%s", dc.id, dc.region, dc.id == activeDc ? " ★" : "");
                    boolean divider = idx < datacenters.length - 1;
                    cell.setTextAndValue(label, formatLatency(dc.latencyMs), divider);
                    cell.getValueTextView().setTextColor(colorForLatency(dc.latencyMs));
                } else if (position == retestRow) {
                    cell.setText(LocaleController.getString(R.string.KronoDcRetestBtn), true);
                    cell.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
                } else if (position == openProxySettingsRow) {
                    cell.setText(LocaleController.getString(R.string.KronoDcOpenProxyBtn), false);
                }
            }
        }
    }
}
