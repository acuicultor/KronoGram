package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.MimeTypeMap;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.FlagSecureReason;
import org.telegram.messenger.KronoAntiDeleteStore;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.RadioCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;

/**
 * Persistent Anti-Delete archive viewer.
 * Shows deleted messages either globally (dialogId == 0) or for a specific chat.
 */
public class KronoDeletedMessagesActivity extends BaseFragment {

    private static final int MENU_CLEAR_ALL = 1;
    private static final int MENU_AUTO_CLEAN = 2;

    private final long filterDialogId;
    private final String filterChatTitle;
    private final ArrayList<KronoAntiDeleteStore.DeletedEntry> entries = new ArrayList<>();
    private final HashSet<Long> existingMediaEntryIds = new HashSet<>();
    private SimpleDateFormat dateFormat;

    private RecyclerListView listView;
    private ListAdapter listAdapter;
    private TextView emptyView;
    private FlagSecureReason flagSecure;

    private void attachFlagSecureIfNeeded() {
        Activity activity = getParentActivity();
        if (activity != null) {
            Window window = activity.getWindow();
            if (window != null) {
                if (flagSecure == null) {
                    flagSecure = new FlagSecureReason(window, () -> KronoConfig.publicPrivacyMode || KronoConfig.lockPrivacySettings);
                }
                flagSecure.attach();
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        attachFlagSecureIfNeeded();
    }

    @Override
    public void onBecomeFullyHidden() {
        if (flagSecure != null) {
            flagSecure.detach();
        }
        super.onBecomeFullyHidden();
    }

    @Override
    public void onFragmentDestroy() {
        if (flagSecure != null) {
            flagSecure.detach();
            flagSecure = null;
        }
        super.onFragmentDestroy();
    }

    private SimpleDateFormat getDateFormat() {
        if (dateFormat == null) {
            Locale loc = LocaleController.getInstance().getCurrentLocale();
            dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", loc != null ? loc : Locale.getDefault());
        }
        return dateFormat;
    }

    public KronoDeletedMessagesActivity() {
        this(0L, null);
    }

    public KronoDeletedMessagesActivity(long dialogId, String chatTitle) {
        this.filterDialogId = dialogId;
        this.filterChatTitle = chatTitle;
    }

    @Override
    public View createView(Context context) {
        attachFlagSecureIfNeeded();
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.KronoDeletedArchiveTitle));
        if (filterDialogId != 0 && !TextUtils.isEmpty(filterChatTitle)) {
            actionBar.setSubtitle(filterChatTitle);
        }
        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_AUTO_CLEAN, R.drawable.msg_autodelete);
        menu.addItem(MENU_CLEAR_ALL, R.drawable.msg_delete);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_AUTO_CLEAN) {
                    showAutoCleanDialog(KronoDeletedMessagesActivity.this, KronoDeletedMessagesActivity.this::loadEntries);
                } else if (id == MENU_CLEAR_ALL) {
                    confirmClearAll();
                }
            }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        fragmentView = root;

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setClipToPadding(false);
        listView.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(24) + AndroidUtilities.navigationBarHeight);
        listAdapter = new ListAdapter(context);
        listView.setAdapter(listAdapter);
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= entries.size()) {
                return;
            }
            showEntryActions(entries.get(position));
        });
        root.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        emptyView = new TextView(context);
        emptyView.setText(LocaleController.getString(R.string.KronoDeletedArchiveEmpty));
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        emptyView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(AndroidUtilities.dp(32), AndroidUtilities.dp(32), AndroidUtilities.dp(32), AndroidUtilities.dp(32));
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        loadEntries();
        return fragmentView;
    }

    private void loadEntries() {
        Utilities.globalQueue.postRunnable(() -> {
            KronoAntiDeleteStore.pruneExpiredEntriesSync();
            ArrayList<KronoAntiDeleteStore.DeletedEntry> loaded = KronoAntiDeleteStore.getDeletedMessages(currentAccount, filterDialogId, 500);
            HashSet<Long> mediaPresentIds = new HashSet<>();
            for (int i = 0; i < loaded.size(); i++) {
                KronoAntiDeleteStore.DeletedEntry e = loaded.get(i);
                if (!TextUtils.isEmpty(e.mediaPath) && new File(e.mediaPath).exists()) {
                    mediaPresentIds.add(e.id);
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                entries.clear();
                entries.addAll(loaded);
                existingMediaEntryIds.clear();
                existingMediaEntryIds.addAll(mediaPresentIds);
                if (listAdapter != null) {
                    listAdapter.notifyDataSetChanged();
                }
                if (emptyView != null) {
                    emptyView.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
                }
            });
        });
    }

    private void confirmClearAll() {
        if (getParentActivity() == null || entries.isEmpty()) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.KronoDeletedArchiveClearTitle));
        builder.setMessage(LocaleController.getString(R.string.KronoDeletedArchiveClearMsg));
        builder.setPositiveButton(LocaleController.getString(R.string.Clear), (d, w) -> {
            KronoAntiDeleteStore.clearForDialog(currentAccount, filterDialogId, () -> {
                loadEntries();
                if (getParentActivity() != null && getFragmentView() != null && BulletinFactory.canShowBulletin(this)) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, LocaleController.getString(R.string.KronoDeletedArchiveCleared)).show();
                }
            });
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    public static void showAutoCleanDialog(BaseFragment fragment, Runnable onSaved) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Context context = fragment.getParentActivity();
        final int[] periodValues = new int[] {
                KronoConfig.ANTI_DELETE_AUTOCLEAN_NEVER,
                KronoConfig.ANTI_DELETE_AUTOCLEAN_1D,
                KronoConfig.ANTI_DELETE_AUTOCLEAN_3D,
                KronoConfig.ANTI_DELETE_AUTOCLEAN_1W,
                KronoConfig.ANTI_DELETE_AUTOCLEAN_2W,
                KronoConfig.ANTI_DELETE_AUTOCLEAN_1M,
                KronoConfig.ANTI_DELETE_AUTOCLEAN_3M
        };
        final int[] selectedPeriod = new int[] { KronoConfig.antiDeleteAutoCleanPeriod };
        final int[] scopeValues = new int[] {
                KronoConfig.ANTI_DELETE_AUTOCLEAN_SCOPE_ALL,
                KronoConfig.ANTI_DELETE_AUTOCLEAN_SCOPE_MEDIA_ONLY
        };
        final String[] scopeNames = new String[] {
                LocaleController.getString(R.string.KronoAntiDeleteAutoCleanScopeAll),
                LocaleController.getString(R.string.KronoAntiDeleteAutoCleanScopeMediaOnly)
        };
        final int[] selectedScope = new int[] { KronoConfig.antiDeleteAutoCleanScope };

        final Theme.ResourcesProvider rp = fragment.getResourceProvider();

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(4));

        HeaderCell periodHeader = new HeaderCell(context, rp);
        periodHeader.setText(LocaleController.getString(R.string.KronoAntiDeleteAutoCleanPeriodHeader));
        container.addView(periodHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final RadioCell[] periodCells = new RadioCell[periodValues.length];
        final HeaderCell scopeHeader = new HeaderCell(context, rp);
        final RadioCell[] scopeCells = new RadioCell[scopeValues.length];

        Runnable updateScopeEnabled = () -> {
            boolean enabled = selectedPeriod[0] != KronoConfig.ANTI_DELETE_AUTOCLEAN_NEVER;
            float alpha = enabled ? 1.0f : 0.45f;
            scopeHeader.setAlpha(alpha);
            for (RadioCell sc : scopeCells) {
                if (sc != null) {
                    sc.setEnabled(enabled);
                    sc.setAlpha(alpha);
                }
            }
        };

        for (int i = 0; i < periodValues.length; i++) {
            final int idx = i;
            final int days = periodValues[i];
            RadioCell cell = new RadioCell(context, true, 21, rp);
            cell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
            cell.setMultiline(true);
            cell.setText(KronoConfig.getAntiDeleteAutoCleanPeriodName(days), selectedPeriod[0] == days, i < periodValues.length - 1);
            cell.setOnClickListener(v -> {
                selectedPeriod[0] = days;
                for (int j = 0; j < periodCells.length; j++) {
                    if (periodCells[j] != null) {
                        periodCells[j].setChecked(j == idx, true);
                    }
                }
                updateScopeEnabled.run();
            });
            periodCells[i] = cell;
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        scopeHeader.setText(LocaleController.getString(R.string.KronoAntiDeleteAutoCleanScopeHeader));
        container.addView(scopeHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        for (int i = 0; i < scopeValues.length; i++) {
            final int idx = i;
            final int scopeVal = scopeValues[i];
            RadioCell cell = new RadioCell(context, true, 21, rp);
            cell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
            cell.setMultiline(true);
            cell.setText(scopeNames[i], selectedScope[0] == scopeVal, i < scopeValues.length - 1);
            cell.setOnClickListener(v -> {
                if (selectedPeriod[0] == KronoConfig.ANTI_DELETE_AUTOCLEAN_NEVER) {
                    return;
                }
                selectedScope[0] = scopeVal;
                for (int j = 0; j < scopeCells.length; j++) {
                    if (scopeCells[j] != null) {
                        scopeCells[j].setChecked(j == idx, true);
                    }
                }
            });
            scopeCells[i] = cell;
            container.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        updateScopeEnabled.run();

        AlertDialog.Builder builder = new AlertDialog.Builder(context, rp);
        builder.setTitle(LocaleController.getString(R.string.KronoAntiDeleteAutoCleanTitle));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (d, w) -> {
            KronoConfig.setAntiDeleteAutoClean(selectedPeriod[0], selectedScope[0]);
            if (selectedPeriod[0] != KronoConfig.ANTI_DELETE_AUTOCLEAN_NEVER) {
                KronoAntiDeleteStore.runAutoCleanNow(onSaved);
            } else if (onSaved != null) {
                onSaved.run();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(builder.create());
    }

    private void showEntryActions(KronoAntiDeleteStore.DeletedEntry entry) {
        if (getParentActivity() == null || entry == null) {
            return;
        }
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();

        if (!TextUtils.isEmpty(entry.text)) {
            labels.add(LocaleController.getString(R.string.Copy));
            actions.add(() -> {
                AndroidUtilities.addToClipboard(entry.text);
                if (BulletinFactory.canShowBulletin(this)) {
                    BulletinFactory.of(this).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
                }
            });
        }
        File preservedFile = !TextUtils.isEmpty(entry.mediaPath) ? new File(entry.mediaPath) : null;
        if (preservedFile != null && preservedFile.exists()) {
            labels.add(LocaleController.getString(R.string.KronoDeletedOpenMedia));
            actions.add(() -> openPreservedMedia(preservedFile));
        }
        labels.add(LocaleController.getString(R.string.Delete));
        actions.add(() -> {
            KronoAntiDeleteStore.deleteEntry(entry.id);
            entries.remove(entry);
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
            if (emptyView != null) {
                emptyView.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
            }
        });

        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
            if (which >= 0 && which < actions.size()) {
                actions.get(which).run();
            }
        });
        showDialog(builder.create());
    }

    private void openPreservedMedia(File file) {
        if (getParentActivity() == null || file == null || !file.exists()) {
            return;
        }
        try {
            String ext = "";
            String name = file.getName();
            int dot = name.lastIndexOf('.');
            if (dot >= 0 && dot < name.length() - 1) {
                ext = name.substring(dot + 1).toLowerCase(Locale.US);
            }
            if ("apk".equals(ext) || "apks".equals(ext) || "xapk".equals(ext)
                    || "dex".equals(ext) || "jar".equals(ext) || "so".equals(ext) || "sh".equals(ext)) {
                if (BulletinFactory.canShowBulletin(this)) {
                    BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.KronoDeletedBlockedExecutableMedia)).show();
                }
                return;
            }
            Uri uri = FileProvider.getUriForFile(getParentActivity(), ApplicationLoader.getApplicationId() + ".provider", file);
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (TextUtils.isEmpty(mime) || "application/vnd.android.package-archive".equalsIgnoreCase(mime)) {
                mime = "application/octet-stream";
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(Intent.createChooser(intent, LocaleController.getString(R.string.KronoDeletedOpenMedia)));
        } catch (Throwable t) {
            FileLog.e(t);
            if (BulletinFactory.canShowBulletin(this)) {
                BulletinFactory.of(this).createErrorBulletin(LocaleController.getString(R.string.ErrorOccurred)).show();
            }
        }
    }

    private static final class EntryHolder extends RecyclerListView.Holder {
        final TextView titleView;
        final TextView metaView;
        final TextView bodyView;

        EntryHolder(View itemView, TextView titleView, TextView metaView, TextView bodyView) {
            super(itemView);
            this.titleView = titleView;
            this.metaView = metaView;
            this.bodyView = bodyView;
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        ListAdapter(Context context) {
            this.mContext = context;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @Override
        public int getItemCount() {
            return entries.size();
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout card = new LinearLayout(mContext);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12), Theme.getColor(Theme.key_windowBackgroundWhite)));
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = AndroidUtilities.dp(10);
            card.setLayoutParams(lp);

            TextView titleView = new TextView(mContext);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            card.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextView metaView = new TextView(mContext);
            metaView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            metaView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            card.addView(metaView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));

            TextView bodyView = new TextView(mContext);
            bodyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            bodyView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            card.addView(bodyView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            return new EntryHolder(card, titleView, metaView, bodyView);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            KronoAntiDeleteStore.DeletedEntry item = entries.get(position);
            EntryHolder eh = (EntryHolder) holder;
            TextView titleView = eh.titleView;
            TextView metaView = eh.metaView;
            TextView bodyView = eh.bodyView;

            String chatName = KronoAntiDeleteStore.resolveDialogTitle(currentAccount, item.dialogId);
            String sender = !TextUtils.isEmpty(item.senderName) ? item.senderName : chatName;
            if (filterDialogId == 0 && !TextUtils.equals(sender, chatName)) {
                titleView.setText(chatName + " · " + sender);
            } else {
                titleView.setText(sender);
            }

            SimpleDateFormat fmt = getDateFormat();
            String sentStr = item.msgDate > 0 ? fmt.format(new Date(item.msgDate * 1000L)) : "?";
            String delStr = item.deletedAt > 0 ? fmt.format(new Date(item.deletedAt)) : "?";
            String mediaLabel = KronoAntiDeleteStore.getLocalizedMediaLabel(item.mediaType);
            StringBuilder meta = new StringBuilder();
            meta.append(LocaleController.formatString(R.string.KronoDeletedMetaLine, sentStr, delStr));
            if (!TextUtils.isEmpty(mediaLabel)) {
                meta.append(" · [").append(mediaLabel);
                if (existingMediaEntryIds.contains(item.id)) {
                    meta.append(" ✓");
                }
                meta.append("]");
            }
            metaView.setText(meta.toString());

            if (!TextUtils.isEmpty(item.text)) {
                bodyView.setText(item.text);
            } else if (!TextUtils.isEmpty(mediaLabel)) {
                bodyView.setText("[" + mediaLabel + "]");
            } else {
                bodyView.setText("—");
            }
        }
    }
}
