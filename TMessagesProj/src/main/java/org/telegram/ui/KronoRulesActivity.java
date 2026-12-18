package org.telegram.ui;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.KronoRulesManager;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.Switch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * UI screen for managing local Krono Rules (keyword/regex chat &amp; notification automations),
 * complete with inline Edit/Delete buttons, Switch toggle, live pattern tester, and an inline
 * "Recently applied rules" log section.
 */
public class KronoRulesActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private RecyclerListView listView;
    private ListAdapter listAdapter;

    private final ArrayList<KronoRulesManager.KronoRule> rules = new ArrayList<>();
    private final ArrayList<KronoRulesManager.MatchLogEntry> recentLogs = new ArrayList<>();

    private int actionsHeaderRow;
    private int addRuleRow;
    private int templatesRow;
    private int deleteAllRulesRow;
    private int actionsInfoRow;
    private int rulesHeaderRow;
    private int rulesStartRow;
    private int rulesEndRow;
    private int emptyRow;
    private int rulesInfoRow;
    private int recentDividerRow;
    private int recentHeaderRow;
    private int recentEmptyRow;
    private int recentStartRow;
    private int recentEndRow;
    private int clearLogRow;
    private int rowCount;

    @Override
    public boolean onFragmentCreate() {
        getNotificationCenter().addObserver(this, NotificationCenter.kronoRulesUpdated);
        reloadData();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        getNotificationCenter().removeObserver(this, NotificationCenter.kronoRulesUpdated);
    }

    @Override
    public void onResume() {
        super.onResume();
        reloadData();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.kronoRulesUpdated) {
            reloadData();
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

    private void reloadData() {
        rules.clear();
        rules.addAll(KronoRulesManager.getRules());
        recentLogs.clear();
        recentLogs.addAll(KronoRulesManager.getRecentMatches());
        updateRows();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    private void updateRows() {
        rowCount = 0;
        actionsHeaderRow = rowCount++;
        addRuleRow = rowCount++;
        templatesRow = rowCount++;
        deleteAllRulesRow = rules.isEmpty() ? -1 : rowCount++;
        actionsInfoRow = rowCount++;

        rulesHeaderRow = rowCount++;
        if (rules.isEmpty()) {
            rulesStartRow = -1;
            rulesEndRow = -1;
            emptyRow = rowCount++;
        } else {
            emptyRow = -1;
            rulesStartRow = rowCount;
            rowCount += rules.size();
            rulesEndRow = rowCount;
        }
        rulesInfoRow = rowCount++;

        recentDividerRow = rowCount++;
        recentHeaderRow = rowCount++;
        if (recentLogs.isEmpty()) {
            recentStartRow = -1;
            recentEndRow = -1;
            clearLogRow = -1;
            recentEmptyRow = rowCount++;
        } else {
            recentEmptyRow = -1;
            recentStartRow = rowCount;
            rowCount += recentLogs.size();
            recentEndRow = rowCount;
            clearLogRow = rowCount++;
        }
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(LocaleController.getString(R.string.KronoRulesTitle));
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
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        listView.setOnItemClickListener((view, position) -> {
            if (position == addRuleRow) {
                showEditRuleDialog(null);
            } else if (position == templatesRow) {
                showTemplatesDialog();
            } else if (position == deleteAllRulesRow) {
                confirmDeleteAllRules();
            } else if (position == clearLogRow) {
                KronoRulesManager.clearRecentMatches();
                reloadData();
            } else if (rulesStartRow >= 0 && position >= rulesStartRow && position < rulesEndRow) {
                int idx = position - rulesStartRow;
                if (idx >= 0 && idx < rules.size()) {
                    showEditRuleDialog(rules.get(idx));
                }
            }
        });

        return fragmentView;
    }

    private void confirmDeleteAllRules() {
        if (getParentActivity() == null || rules.isEmpty()) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(LocaleController.getString(R.string.KronoRulesDeleteAllRow));
        b.setMessage(LocaleController.formatString(R.string.KronoRulesDeleteAllConfirm, rules.size()));
        b.setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) -> {
            KronoRulesManager.deleteAllRules();
            reloadData();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.getString(R.string.KronoRulesDeletedAllToast)).show();
        });
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(b.create());
    }

    private void confirmDeleteSingleRule(KronoRulesManager.KronoRule rule) {
        if (getParentActivity() == null || rule == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(LocaleController.getString(R.string.Delete));
        b.setMessage(rule.name + " (\"" + rule.pattern + "\")");
        b.setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) -> {
            KronoRulesManager.deleteRule(rule.id);
            reloadData();
        });
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(b.create());
    }

    private void showTemplatesDialog() {
        if (getParentActivity() == null) {
            return;
        }
        CharSequence[] items = new CharSequence[]{
                LocaleController.getString(R.string.KronoRulesTemplatePromoName),
                LocaleController.getString(R.string.KronoRulesTemplateUrgentName),
                LocaleController.getString(R.string.KronoRulesTemplateDigestName)
        };
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(LocaleController.getString(R.string.KronoRulesTemplatesRow));
        b.setItems(items, (dialog, which) -> {
            dialog.dismiss();
            KronoRulesManager.addTemplateRule(which);
            reloadData();
            BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.getString(R.string.KronoRulesSavedToast)).show();
        });
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(b.create());
    }

    private void showEditRuleDialog(KronoRulesManager.KronoRule existing) {
        if (getParentActivity() == null) {
            return;
        }
        Context ctx = getParentActivity();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(8), AndroidUtilities.dp(22), 0);

        final EditTextBoldCursor nameInput = new EditTextBoldCursor(ctx);
        nameInput.setHint(LocaleController.getString(R.string.KronoRulesNameHint));
        nameInput.setText(existing != null ? existing.name : "");
        nameInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        nameInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        nameInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        nameInput.setSingleLine(true);
        nameInput.setBackgroundDrawable(Theme.createEditTextDrawable(ctx, true));
        box.addView(nameInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 0, 0, 0, 10));

        final EditTextBoldCursor patternInput = new EditTextBoldCursor(ctx);
        patternInput.setHint(LocaleController.getString(R.string.KronoRulesPatternHint));
        patternInput.setText(existing != null ? existing.pattern : "");
        patternInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        patternInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        patternInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        patternInput.setSingleLine(true);
        patternInput.setBackgroundDrawable(Theme.createEditTextDrawable(ctx, true));
        box.addView(patternInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 0, 0, 0, 10));

        final EditTextBoldCursor testInput = new EditTextBoldCursor(ctx);
        testInput.setHint(LocaleController.getString(R.string.KronoRulesTestPatternHint));
        testInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        testInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        testInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        testInput.setSingleLine(true);
        testInput.setBackgroundDrawable(Theme.createEditTextDrawable(ctx, true));
        box.addView(testInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, 0, 0, 0, 4));

        final TextView testStatus = new TextView(ctx);
        testStatus.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        testStatus.setVisibility(View.GONE);
        box.addView(testStatus, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        Runnable refreshTestStatus = () -> {
            String pat = patternInput.getText() != null ? patternInput.getText().toString().trim() : "";
            String sample = testInput.getText() != null ? testInput.getText().toString() : "";
            if (TextUtils.isEmpty(sample)) {
                testStatus.setVisibility(View.GONE);
                return;
            }
            testStatus.setVisibility(View.VISIBLE);
            boolean matched = KronoRulesManager.testPattern(pat, sample);
            testStatus.setText(LocaleController.getString(matched ? R.string.KronoRulesTestMatchYes : R.string.KronoRulesTestMatchNo));
            testStatus.setTextColor(Theme.getColor(matched ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_dialogTextGray3));
        };
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                refreshTestStatus.run();
            }
        };
        patternInput.addTextChangedListener(watcher);
        testInput.addTextChangedListener(watcher);

        final int[] selectedScope = new int[]{existing != null ? existing.scope : KronoRulesManager.SCOPE_ALL};
        final int[] selectedAction = new int[]{existing != null ? existing.action : KronoRulesManager.ACTION_MUTE_NOTIFICATION};

        final TextView scopeBtn = new TextView(ctx);
        scopeBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        scopeBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
        scopeBtn.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        scopeBtn.setText(LocaleController.formatString(R.string.KronoRulesScopePick, KronoRulesManager.getScopeLabel(selectedScope[0])));
        scopeBtn.setOnClickListener(v -> {
            selectedScope[0] = (selectedScope[0] + 1) % 4;
            scopeBtn.setText(LocaleController.formatString(R.string.KronoRulesScopePick, KronoRulesManager.getScopeLabel(selectedScope[0])));
        });
        box.addView(scopeBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final TextView actionBtn = new TextView(ctx);
        actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        actionBtn.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
        actionBtn.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(4));
        actionBtn.setText(LocaleController.formatString(R.string.KronoRulesActionPick, KronoRulesManager.getActionLabel(selectedAction[0])));
        actionBtn.setOnClickListener(v -> {
            selectedAction[0] = (selectedAction[0] + 1) % 3;
            actionBtn.setText(LocaleController.formatString(R.string.KronoRulesActionPick, KronoRulesManager.getActionLabel(selectedAction[0])));
        });
        box.addView(actionBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder b = new AlertDialog.Builder(ctx);
        b.setTitle(LocaleController.getString(existing == null ? R.string.KronoRulesAddRow : R.string.KronoRulesEditTitle));
        b.setView(box);
        b.setPositiveButton(LocaleController.getString(R.string.Save), null);
        if (existing != null) {
            b.setNeutralButton(LocaleController.getString(R.string.Delete), (dialog, which) -> {
                KronoRulesManager.deleteRule(existing.id);
                reloadData();
            });
        }
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        final AlertDialog dialog = b.create();
        showDialog(dialog);
        final View positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positiveBtn != null) {
            positiveBtn.setOnClickListener(v -> {
                String pat = patternInput.getText() != null ? patternInput.getText().toString().trim() : "";
                String err = KronoRulesManager.validatePattern(pat);
                if (err != null) {
                    patternInput.setError(err);
                    patternInput.requestFocus();
                    return;
                }
                patternInput.setError(null);
                String nm = nameInput.getText() != null ? nameInput.getText().toString().trim() : "";
                if (TextUtils.isEmpty(nm)) {
                    nm = pat;
                }
                KronoRulesManager.KronoRule updated = new KronoRulesManager.KronoRule(
                        existing != null ? existing.id : null,
                        nm,
                        existing == null || existing.enabled,
                        selectedScope[0],
                        pat,
                        selectedAction[0],
                        existing != null ? existing.matchCount : 0
                );
                KronoRulesManager.addOrUpdateRule(updated);
                reloadData();
                dialog.dismiss();
                BulletinFactory.of(this).createSimpleBulletin(R.drawable.msg_info, LocaleController.getString(R.string.KronoRulesSavedToast)).show();
            });
        }
    }

    private static final class RuleCell extends LinearLayout {
        private final TextView titleView;
        private final TextView badgeView;
        private final TextView subtitleView;
        private final ImageView editBtn;
        private final ImageView deleteBtn;
        private final FrameLayout switchContainer;
        private final Switch switchView;

        RuleCell(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10));
            setMinimumHeight(AndroidUtilities.dp(62));

            LinearLayout textCol = new LinearLayout(context);
            textCol.setOrientation(VERTICAL);

            LinearLayout topRow = new LinearLayout(context);
            topRow.setOrientation(HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setMaxLines(2);
            topRow.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            badgeView = new TextView(context);
            badgeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            badgeView.setTypeface(AndroidUtilities.bold());
            badgeView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
            badgeView.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(2), AndroidUtilities.dp(6), AndroidUtilities.dp(2));
            badgeView.setBackground(Theme.createRoundRectDrawable(
                    AndroidUtilities.dp(6),
                    Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4), 0.14f)
            ));
            topRow.addView(badgeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 6, 0, 0, 0));

            textCol.addView(topRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            subtitleView = new TextView(context);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            subtitleView.setMaxLines(3);
            textCol.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 4, 0));

            editBtn = new ImageView(context);
            editBtn.setScaleType(ImageView.ScaleType.CENTER);
            editBtn.setImageResource(R.drawable.msg_edit);
            editBtn.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.MULTIPLY));
            editBtn.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
            editBtn.setContentDescription(LocaleController.getString(R.string.KronoRulesEditCd));
            addView(editBtn, LayoutHelper.createLinear(48, 48));

            deleteBtn = new ImageView(context);
            deleteBtn.setScaleType(ImageView.ScaleType.CENTER);
            deleteBtn.setImageResource(R.drawable.msg_delete);
            deleteBtn.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_text_RedBold), PorterDuff.Mode.MULTIPLY));
            deleteBtn.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
            deleteBtn.setContentDescription(LocaleController.getString(R.string.KronoRulesDeleteCd));
            addView(deleteBtn, LayoutHelper.createLinear(48, 48));

            switchContainer = new FrameLayout(context);
            switchContainer.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
            switchView = new Switch(context);
            switchView.setColors(Theme.key_switchTrack, Theme.key_switchTrackChecked, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite);
            switchContainer.addView(switchView, LayoutHelper.createFrame(48, 30, Gravity.CENTER));
            addView(switchContainer, LayoutHelper.createLinear(52, 48));
        }

        void bind(KronoRulesManager.KronoRule rule, View.OnClickListener onEdit, View.OnClickListener onDelete, View.OnClickListener onToggle) {
            titleView.setText(rule.name);
            if (rule.matchCount > 0) {
                badgeView.setVisibility(VISIBLE);
                badgeView.setText(LocaleController.formatString(R.string.KronoRulesMatchesCount, rule.matchCount));
            } else {
                badgeView.setVisibility(GONE);
            }
            String sub = KronoRulesManager.getScopeLabel(rule.scope)
                    + " · " + KronoRulesManager.getActionLabel(rule.action)
                    + "\n\"" + rule.pattern + "\"";
            subtitleView.setText(sub);
            switchView.setChecked(rule.enabled, false);
            editBtn.setOnClickListener(onEdit);
            deleteBtn.setOnClickListener(onDelete);
            switchContainer.setOnClickListener(onToggle);
        }
    }

    private static final class MatchLogCell extends LinearLayout {
        private final TextView headerView;
        private final TextView detailView;

        MatchLogCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(10), AndroidUtilities.dp(18), AndroidUtilities.dp(10));

            headerView = new TextView(context);
            headerView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            headerView.setTypeface(AndroidUtilities.bold());
            headerView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            headerView.setMaxLines(2);
            addView(headerView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            detailView = new TextView(context);
            detailView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            detailView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            detailView.setMaxLines(3);
            addView(detailView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        }

        void bind(KronoRulesManager.MatchLogEntry e, SimpleDateFormat fmt) {
            headerView.setText("[" + fmt.format(new Date(e.timestampMs)) + "] " + e.ruleName + " · " + KronoRulesManager.getActionLabel(e.action));
            detailView.setText(e.chatTitle + ": " + e.snippet);
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;
        private final SimpleDateFormat timeFmt;

        ListAdapter(Context context) {
            this.mContext = context;
            Locale loc = LocaleController.getInstance().getCurrentLocale();
            this.timeFmt = new SimpleDateFormat("dd/MM HH:mm:ss", loc != null ? loc : Locale.getDefault());
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int pos = holder.getAdapterPosition();
            return pos == addRuleRow || pos == templatesRow || pos == deleteAllRulesRow || pos == clearLogRow
                    || (rulesStartRow >= 0 && pos >= rulesStartRow && pos < rulesEndRow);
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == actionsHeaderRow || position == rulesHeaderRow || position == recentHeaderRow) {
                return 0;
            }
            if (position == actionsInfoRow || position == rulesInfoRow) {
                return 2;
            }
            if (rulesStartRow >= 0 && position >= rulesStartRow && position < rulesEndRow) {
                return 3;
            }
            if (position == recentDividerRow) {
                return 4;
            }
            if (recentStartRow >= 0 && position >= recentStartRow && position < recentEndRow) {
                return 5;
            }
            return 1;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            final boolean flatClassic = org.telegram.messenger.KronoConfig.isTelegramXStyle();
            if (viewType == 0) {
                view = new HeaderCell(mContext);
                if (flatClassic) {
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                }
            } else if (viewType == 2) {
                view = new TextInfoPrivacyCell(mContext);
            } else if (viewType == 3) {
                view = new RuleCell(mContext);
                if (flatClassic) {
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                }
            } else if (viewType == 4) {
                view = new ShadowSectionCell(mContext);
            } else if (viewType == 5) {
                view = new MatchLogCell(mContext);
                if (flatClassic) {
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                }
            } else {
                view = new TextSettingsCell(mContext);
                if (flatClassic) {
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
                HeaderCell header = (HeaderCell) holder.itemView;
                if (position == actionsHeaderRow) {
                    header.setText(LocaleController.getString(R.string.KronoRulesActionsHeader));
                } else if (position == rulesHeaderRow) {
                    header.setText(LocaleController.getString(R.string.KronoRulesActiveHeader));
                } else {
                    header.setText(LocaleController.getString(R.string.KronoRulesRecentHeader));
                }
            } else if (type == 2) {
                TextInfoPrivacyCell info = (TextInfoPrivacyCell) holder.itemView;
                if (position == actionsInfoRow) {
                    info.setText(LocaleController.getString(R.string.KronoRulesActionsInfo));
                } else {
                    info.setText(LocaleController.getString(R.string.KronoRulesFooterInfo));
                }
            } else if (type == 3) {
                RuleCell cell = (RuleCell) holder.itemView;
                int idx = position - rulesStartRow;
                final KronoRulesManager.KronoRule rule = rules.get(idx);
                cell.bind(
                        rule,
                        v -> showEditRuleDialog(rule),
                        v -> confirmDeleteSingleRule(rule),
                        v -> {
                            rule.enabled = !rule.enabled;
                            KronoRulesManager.addOrUpdateRule(rule);
                            reloadData();
                        }
                );
            } else if (type == 5) {
                MatchLogCell cell = (MatchLogCell) holder.itemView;
                int idx = position - recentStartRow;
                if (idx >= 0 && idx < recentLogs.size()) {
                    cell.bind(recentLogs.get(idx), timeFmt);
                }
            } else if (type == 1) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                cell.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                if (position == addRuleRow) {
                    cell.setText(LocaleController.getString(R.string.KronoRulesAddRow), true);
                    cell.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
                } else if (position == templatesRow) {
                    cell.setText(LocaleController.getString(R.string.KronoRulesTemplatesRow), deleteAllRulesRow >= 0);
                } else if (position == deleteAllRulesRow) {
                    cell.setText(LocaleController.getString(R.string.KronoRulesDeleteAllRow), false);
                    cell.setTextColor(Theme.getColor(Theme.key_text_RedBold));
                } else if (position == emptyRow) {
                    cell.setText(LocaleController.getString(R.string.KronoRulesEmptyState), false);
                    cell.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
                } else if (position == recentEmptyRow) {
                    cell.setText(LocaleController.getString(R.string.KronoRulesRecentEmpty), false);
                    cell.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
                } else if (position == clearLogRow) {
                    cell.setText(LocaleController.getString(R.string.KronoRulesClearLogRow), false);
                    cell.setTextColor(Theme.getColor(Theme.key_text_RedBold));
                }
            }
        }
    }
}
