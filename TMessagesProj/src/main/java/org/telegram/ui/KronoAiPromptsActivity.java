package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.DialogInterface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.KronoAiPrompt;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextDetailSettingsCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

public class KronoAiPromptsActivity extends BaseFragment {

    private RecyclerListView listView;
    private ListAdapter listAdapter;
    private ArrayList<KronoAiPrompt> prompts = new ArrayList<>();

    private int addPromptRow;
    private int headerRow;
    private int promptsStartRow;
    private int promptsEndRow;
    private int infoRow;
    private int rowCount;

    @Override
    public boolean onFragmentCreate() {
        reloadPrompts();
        return super.onFragmentCreate();
    }

    private void reloadPrompts() {
        prompts = KronoConfig.getAiCustomPrompts();
        rowCount = 0;
        addPromptRow = rowCount++;
        if (!prompts.isEmpty()) {
            headerRow = rowCount++;
            promptsStartRow = rowCount;
            rowCount += prompts.size();
            promptsEndRow = rowCount;
        } else {
            headerRow = -1;
            promptsStartRow = -1;
            promptsEndRow = -1;
        }
        infoRow = rowCount++;
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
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
        simpleActionBar.setTitle(LocaleController.getString(R.string.KronoAiCustomPrompts));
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
        listAdapter = new ListAdapter(context);
        listView.setAdapter(listAdapter);
        listView.setOnItemClickListener((view, position) -> {
            if (position == addPromptRow) {
                showPromptEditorDialog(null, -1);
            } else if (promptsStartRow >= 0 && position >= promptsStartRow && position < promptsEndRow) {
                int idx = position - promptsStartRow;
                if (idx >= 0 && idx < prompts.size()) {
                    showPromptEditorDialog(prompts.get(idx), idx);
                }
            }
        });

        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    private void showPromptEditorDialog(KronoAiPrompt existing, int index) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(20), dp(12), dp(20), dp(4));

        EditText titleEdit = new EditText(context);
        titleEdit.setHint(LocaleController.getString(R.string.KronoAiPromptTitleHint));
        titleEdit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        titleEdit.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        titleEdit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        titleEdit.setSingleLine(true);
        if (existing != null) {
            titleEdit.setText(existing.title);
        }
        container.addView(titleEdit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        EditText instrEdit = new EditText(context);
        instrEdit.setHint(LocaleController.getString(R.string.KronoAiPromptInstrHint));
        instrEdit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        instrEdit.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        instrEdit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        instrEdit.setMinLines(3);
        instrEdit.setMaxLines(6);
        instrEdit.setGravity(Gravity.TOP | Gravity.LEFT);
        if (existing != null) {
            instrEdit.setText(existing.instruction);
        }
        container.addView(instrEdit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        TextView scopeLabel = new TextView(context);
        scopeLabel.setText(LocaleController.getString(R.string.KronoAiPromptScopeLabel));
        scopeLabel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        scopeLabel.setTypeface(AndroidUtilities.bold());
        scopeLabel.setTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        container.addView(scopeLabel, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        RadioGroup scopeGroup = new RadioGroup(context);
        scopeGroup.setOrientation(RadioGroup.VERTICAL);

        RadioButton rbBoth = new RadioButton(context);
        rbBoth.setId(View.generateViewId());
        rbBoth.setText(LocaleController.getString(R.string.KronoAiPromptScopeBoth));
        rbBoth.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        scopeGroup.addView(rbBoth);

        RadioButton rbMsg = new RadioButton(context);
        rbMsg.setId(View.generateViewId());
        rbMsg.setText(LocaleController.getString(R.string.KronoAiPromptScopeMessage));
        rbMsg.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        scopeGroup.addView(rbMsg);

        RadioButton rbDraft = new RadioButton(context);
        rbDraft.setId(View.generateViewId());
        rbDraft.setText(LocaleController.getString(R.string.KronoAiPromptScopeDraft));
        rbDraft.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        scopeGroup.addView(rbDraft);

        int currentScope = existing != null ? existing.scope : KronoAiPrompt.SCOPE_BOTH;
        if (currentScope == KronoAiPrompt.SCOPE_MESSAGE) {
            scopeGroup.check(rbMsg.getId());
        } else if (currentScope == KronoAiPrompt.SCOPE_DRAFT) {
            scopeGroup.check(rbDraft.getId());
        } else {
            scopeGroup.check(rbBoth.getId());
        }
        container.addView(scopeGroup, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(LocaleController.getString(existing == null ? R.string.KronoAiPromptAdd : R.string.KronoAiPromptEdit));
        builder.setView(container);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), null);
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        if (existing != null && index >= 0 && index < prompts.size()) {
            builder.setNeutralButton(LocaleController.getString(R.string.Delete), (dialog, which) -> {
                prompts.remove(index);
                KronoConfig.saveAiCustomPrompts(prompts);
                reloadPrompts();
            });
        }
        AlertDialog dialog = builder.create();
        showDialog(dialog);
        View posBtn = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (posBtn != null) {
            posBtn.setOnClickListener(v -> {
                String title = titleEdit.getText().toString().trim();
                String instr = instrEdit.getText().toString().trim();
                if (TextUtils.isEmpty(title)) {
                    AndroidUtilities.shakeView(titleEdit);
                    titleEdit.requestFocus();
                    return;
                }
                if (TextUtils.isEmpty(instr)) {
                    AndroidUtilities.shakeView(instrEdit);
                    instrEdit.requestFocus();
                    return;
                }
                int checkedId = scopeGroup.getCheckedRadioButtonId();
                int scope = KronoAiPrompt.SCOPE_BOTH;
                if (checkedId == rbMsg.getId()) {
                    scope = KronoAiPrompt.SCOPE_MESSAGE;
                } else if (checkedId == rbDraft.getId()) {
                    scope = KronoAiPrompt.SCOPE_DRAFT;
                }
                if (existing != null && index >= 0 && index < prompts.size()) {
                    prompts.set(index, new KronoAiPrompt(existing.id, title, instr, scope));
                } else {
                    prompts.add(new KronoAiPrompt(null, title, instr, scope));
                }
                KronoConfig.saveAiCustomPrompts(prompts);
                reloadPrompts();
                dialog.dismiss();
            });
        }
    }

    private String getScopeLabel(int scope) {
        if (scope == KronoAiPrompt.SCOPE_MESSAGE) {
            return LocaleController.getString(R.string.KronoAiPromptScopeMessage);
        } else if (scope == KronoAiPrompt.SCOPE_DRAFT) {
            return LocaleController.getString(R.string.KronoAiPromptScopeDraft);
        }
        return LocaleController.getString(R.string.KronoAiPromptScopeBoth);
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        ListAdapter(Context context) {
            mContext = context;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int type = holder.getItemViewType();
            return type == 1 || type == 2;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == addPromptRow) {
                return 1;
            } else if (position == headerRow) {
                return 0;
            } else if (position == infoRow) {
                return 3;
            }
            return 2;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case 0:
                    view = new HeaderCell(mContext);
                    break;
                case 1:
                    TextCell textCell = new TextCell(mContext);
                    textCell.setMultilineText(true);
                    view = textCell;
                    break;
                case 2:
                    view = new TextDetailSettingsCell(mContext);
                    break;
                case 3:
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
                ((HeaderCell) holder.itemView).setText(LocaleController.getString(R.string.KronoAiCustomPrompts));
            } else if (type == 1) {
                TextCell cell = (TextCell) holder.itemView;
                cell.setTextAndIcon(LocaleController.getString(R.string.KronoAiPromptAdd), R.drawable.msg_add, false);
                cell.setColors(Theme.key_windowBackgroundWhiteBlueIcon, Theme.key_windowBackgroundWhiteBlueButton);
            } else if (type == 2) {
                TextDetailSettingsCell cell = (TextDetailSettingsCell) holder.itemView;
                cell.setMultilineDetail(true);
                int idx = position - promptsStartRow;
                if (idx >= 0 && idx < prompts.size()) {
                    KronoAiPrompt p = prompts.get(idx);
                    cell.setTextAndValue(p.title, getScopeLabel(p.scope) + " · " + p.instruction, idx < prompts.size() - 1);
                }
            } else if (type == 3) {
                ((TextInfoPrivacyCell) holder.itemView).setText(LocaleController.getString(R.string.KronoAiCustomPromptsInfo));
            }
        }
    }
}
