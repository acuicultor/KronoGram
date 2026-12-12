package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.core.widget.TextViewCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.KronoAiManager;
import org.telegram.messenger.KronoAiPrompt;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;

import java.util.ArrayList;

public class KronoAiBottomSheet extends BottomSheet {

    public static final int MODE_MESSAGE = 0;
    public static final int MODE_CHAT_SUMMARY = 1;
    public static final int MODE_COMPOSER = 2;
    public static final int MODE_IMAGE = 3;
    public static final int MODE_DOCUMENT = 4;

    private static class ChipAction {
        final String key;
        final String label;
        final String customInstruction;

        ChipAction(String key, String label, String customInstruction) {
            this.key = key;
            this.label = label;
            this.customInstruction = customInstruction;
        }
    }

    private final int mode;
    private String sourceContent;
    private String imageDataUrl;
    private ArrayList<String> sourceChunks;
    private final Utilities.Callback<String> onInsertCallback;

    private final ArrayList<ChipAction> chipActions = new ArrayList<>();
    private final ArrayList<TextView> chipViews = new ArrayList<>();

    private TextView titleView;
    private TextView subtitleView;
    private TextView statusView;
    private RadialProgressView progressView;
    private TextView resultTextView;
    private NestedScrollView resultScrollView;
    private EditText composeInput;
    private LinearLayout followUpRow;
    private EditText followUpInput;
    private TextView followUpSendBtn;
    private TextView stopButton;
    private TextView copyButton;
    private TextView insertButton;
    private TextView regenerateButton;

    private String currentActionKey;
    private String currentCustomInstruction;
    private String lastCompletedText = "";
    private String committedTranscript = "";
    private String lastInitialSystemPrompt = "";
    private final ArrayList<KronoAiManager.ChatTurn> conversationTurns = new ArrayList<>();
    private boolean isStreaming = false;
    private boolean isLoadingExternal = false;
    private Runnable onCancelDeferredLoad;
    private boolean userScrolledUp = false;
    private boolean dismissed = false;
    private boolean sensitiveContent = false;
    private long lastUiRenderMs = 0L;
    private long lastAutoScrollMs = 0L;
    private KronoAiManager.RequestHandle activeHandle;

    public KronoAiBottomSheet setSensitiveContent(boolean sensitive) {
        this.sensitiveContent = sensitive;
        return this;
    }

    public KronoAiBottomSheet(
            Context context,
            Theme.ResourcesProvider resourcesProvider,
            int mode,
            String headerTitle,
            String sourceContent,
            String initialActionKey,
            String initialCustomInstruction,
            Utilities.Callback<String> onInsertCallback
    ) {
        this(context, resourcesProvider, mode, headerTitle, sourceContent, null, initialActionKey, initialCustomInstruction, false, null, null, onInsertCallback);
    }

    public KronoAiBottomSheet(
            Context context,
            Theme.ResourcesProvider resourcesProvider,
            String headerTitle,
            ArrayList<String> sourceChunks,
            String initialActionKey,
            String initialCustomInstruction,
            Utilities.Callback<String> onInsertCallback
    ) {
        this(context, resourcesProvider, MODE_CHAT_SUMMARY, headerTitle, "", sourceChunks, initialActionKey, initialCustomInstruction, false, null, null, onInsertCallback);
    }

    public KronoAiBottomSheet(
            Context context,
            Theme.ResourcesProvider resourcesProvider,
            String headerTitle,
            String initialLoadingStatus,
            Runnable onCancelDeferredLoad,
            Utilities.Callback<String> onInsertCallback
    ) {
        this(context, resourcesProvider, MODE_CHAT_SUMMARY, headerTitle, "", null, "summarize_chat", null, true, initialLoadingStatus, onCancelDeferredLoad, onInsertCallback);
    }

    public KronoAiBottomSheet(
            Context context,
            Theme.ResourcesProvider resourcesProvider,
            int mode,
            String headerTitle,
            String initialActionKey,
            String initialCustomInstruction,
            String initialLoadingStatus,
            Runnable onCancelDeferredLoad,
            Utilities.Callback<String> onInsertCallback
    ) {
        this(context, resourcesProvider, mode, headerTitle, "", null, initialActionKey, initialCustomInstruction, true, initialLoadingStatus, onCancelDeferredLoad, onInsertCallback);
    }

    private KronoAiBottomSheet(
            Context context,
            Theme.ResourcesProvider resourcesProvider,
            int mode,
            String headerTitle,
            String sourceContent,
            ArrayList<String> sourceChunks,
            String initialActionKey,
            String initialCustomInstruction,
            boolean deferStart,
            String initialLoadingStatus,
            Runnable onCancelDeferredLoad,
            Utilities.Callback<String> onInsertCallback
    ) {
        super(context, true, resourcesProvider);
        this.mode = mode;
        this.sourceContent = sourceContent != null ? sourceContent : "";
        this.imageDataUrl = null;
        this.sourceChunks = sourceChunks != null ? new ArrayList<>(sourceChunks) : null;
        this.onCancelDeferredLoad = onCancelDeferredLoad;
        this.onInsertCallback = onInsertCallback;
        this.currentActionKey = initialActionKey;
        this.currentCustomInstruction = initialCustomInstruction;

        setApplyTopPadding(false);
        setApplyBottomPadding(true);
        setCanDismissWithSwipe(false);
        allowNestedScroll = true;
        fixNavigationBar();

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(14));

        // Top handle
        View handle = new View(context);
        handle.setBackground(Theme.createRoundRectDrawable(dp(2), getThemedColor(Theme.key_sheet_scrollUp)));
        root.addView(handle, LayoutHelper.createLinear(36, 4, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 12));

        // Header row
        LinearLayout headerRow = new LinearLayout(context);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        titleView.setText(!TextUtils.isEmpty(headerTitle) ? headerTitle : LocaleController.getString(R.string.KronoAiTitle));
        titleCol.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        subtitleView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
        String modelLabel = KronoConfig.getEffectiveAiModel();
        subtitleView.setText(KronoConfig.getAiProviderName() + (!TextUtils.isEmpty(modelLabel) ? " · " + modelLabel : ""));
        subtitleView.setSingleLine(false);
        subtitleView.setMaxLines(2);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        headerRow.addView(titleCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        progressView = new RadialProgressView(context, resourcesProvider);
        progressView.setSize(dp(20));
        progressView.setProgressColor(getThemedColor(Theme.key_featuredStickers_addButton));
        progressView.setVisibility(View.GONE);
        headerRow.addView(progressView, LayoutHelper.createLinear(26, 26, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));

        root.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // Action chips bar
        buildChipActions();
        if (!chipActions.isEmpty()) {
            HorizontalScrollView chipScroll = new HorizontalScrollView(context);
            chipScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout chipRow = new LinearLayout(context);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < chipActions.size(); i++) {
                final int idx = i;
                final ChipAction chip = chipActions.get(i);
                TextView tv = new TextView(context);
                tv.setText(chip.label);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                tv.setTypeface(AndroidUtilities.bold());
                tv.setPadding(dp(12), dp(7), dp(12), dp(7));
                tv.setSingleLine(true);
                tv.setOnClickListener(v -> {
                    if (isLoadingExternal) {
                        return;
                    }
                    currentActionKey = chip.key;
                    currentCustomInstruction = chip.customInstruction;
                    updateChipSelection(idx);
                    if (("compose".equals(chip.key) || "image_ask".equals(chip.key)) && composeInput != null) {
                        composeInput.requestFocus();
                        if (!TextUtils.isEmpty(composeInput.getText().toString().trim())) {
                            runCurrentRequest();
                        } else {
                            AndroidUtilities.showKeyboard(composeInput);
                        }
                    } else {
                        runCurrentRequest();
                    }
                });
                chipViews.add(tv);
                chipRow.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
            }
            chipScroll.addView(chipRow);
            root.addView(chipScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        }

        // Compose / custom instruction input box (shown in composer mode when empty/compose, or in image vision mode)
        boolean showComposeRow = (mode == MODE_COMPOSER && (TextUtils.isEmpty(sourceContent.trim()) || "compose".equals(initialActionKey)))
                || mode == MODE_IMAGE;
        if (showComposeRow) {
            LinearLayout composeRow = new LinearLayout(context);
            composeRow.setOrientation(LinearLayout.HORIZONTAL);
            composeRow.setGravity(Gravity.CENTER_VERTICAL);

            composeInput = new EditText(context);
            composeInput.setHint(LocaleController.getString(mode == MODE_IMAGE ? R.string.KronoAiImageAskHint : R.string.KronoAiComposeHint));
            if (mode == MODE_IMAGE && !TextUtils.isEmpty(initialCustomInstruction)) {
                composeInput.setText(initialCustomInstruction);
            }
            composeInput.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
            composeInput.setHintTextColor(getThemedColor(Theme.key_dialogTextGray3));
            composeInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            composeInput.setBackground(Theme.createRoundRectDrawable(dp(10), getThemedColor(Theme.key_windowBackgroundGray)));
            composeInput.setPadding(dp(12), dp(10), dp(12), dp(10));
            composeInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            composeInput.setHorizontallyScrolling(false);
            composeInput.setMaxLines(3);
            composeInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
            composeInput.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEND
                        || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                        && event.getAction() == android.view.KeyEvent.ACTION_DOWN)) {
                    triggerComposeRun();
                    return true;
                }
                return false;
            });
            composeRow.addView(composeInput, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

            TextView goBtn = createPillButton(context, LocaleController.getString(R.string.KronoAiGenerate), true);
            goBtn.setMinWidth(dp(72));
            goBtn.setMaxWidth(dp(120));
            goBtn.setPadding(dp(12), 0, dp(12), 0);
            goBtn.setOnClickListener(v -> triggerComposeRun());
            composeRow.addView(goBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 40));

            root.addView(composeRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
        }

        // Status label
        statusView = new TextView(context);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
        statusView.setVisibility(View.GONE);
        root.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        // Result box with native NestedScrollView (smooth scroll + no accidental sheet dismiss)
        FrameLayout resultCard = new FrameLayout(context);
        resultCard.setBackground(Theme.createRoundRectDrawable(dp(12), getThemedColor(Theme.key_windowBackgroundGray)));
        resultCard.setPadding(dp(14), dp(12), dp(14), dp(12));

        resultScrollView = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = Math.min(dp(340), (int) (AndroidUtilities.displaySize.y * 0.46f));
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        resultScrollView.setVerticalScrollBarEnabled(true);
        resultScrollView.setSmoothScrollingEnabled(true);
        resultScrollView.setNestedScrollingEnabled(true);
        resultScrollView.setFillViewport(false);
        resultScrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        resultScrollView.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            View child = v.getChildAt(0);
            if (child != null) {
                int distanceFromBottom = child.getHeight() - (scrollY + v.getHeight());
                userScrolledUp = distanceFromBottom > dp(32);
            }
        });

        resultTextView = new TextView(context);
        resultTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        resultTextView.setLineSpacing(dp(3), 1.0f);
        resultTextView.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        resultTextView.setTextIsSelectable(true);
        resultTextView.setMinHeight(dp(96));
        resultScrollView.addView(resultTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        resultCard.addView(resultScrollView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout.LayoutParams cardLp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10);
        root.addView(resultCard, cardLp);

        // Multi-turn follow-up input row (shown once an initial answer completes)
        followUpRow = new LinearLayout(context);
        followUpRow.setOrientation(LinearLayout.HORIZONTAL);
        followUpRow.setGravity(Gravity.CENTER_VERTICAL);
        followUpRow.setVisibility(View.GONE);

        followUpInput = new EditText(context);
        followUpInput.setHint(LocaleController.getString(R.string.KronoAiFollowUpHint));
        followUpInput.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        followUpInput.setHintTextColor(getThemedColor(Theme.key_dialogTextGray3));
        followUpInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        followUpInput.setBackground(Theme.createRoundRectDrawable(dp(10), getThemedColor(Theme.key_windowBackgroundGray)));
        followUpInput.setPadding(dp(12), dp(9), dp(12), dp(9));
        followUpInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        followUpInput.setHorizontallyScrolling(false);
        followUpInput.setMaxLines(2);
        followUpInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        followUpInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN)) {
                sendFollowUpQuestion();
                return true;
            }
            return false;
        });
        followUpRow.addView(followUpInput, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));

        followUpSendBtn = createPillButton(context, LocaleController.getString(R.string.KronoAiFollowUpSend), true);
        followUpSendBtn.setMinWidth(dp(64));
        followUpSendBtn.setPadding(dp(12), 0, dp(12), 0);
        followUpSendBtn.setOnClickListener(v -> sendFollowUpQuestion());
        followUpRow.addView(followUpSendBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 38));

        root.addView(followUpRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // Footer buttons
        LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        stopButton = createPillButton(context, LocaleController.getString(R.string.KronoAiStop), false);
        stopButton.setTextColor(getThemedColor(Theme.key_text_RedRegular));
        stopButton.setOnClickListener(v -> cancelActiveStream());
        stopButton.setVisibility(View.GONE);
        actionsRow.addView(stopButton, LayoutHelper.createLinear(0, 44, 1f, 0, 0, 6, 0));

        copyButton = createPillButton(context, LocaleController.getString(R.string.Copy), false);
        copyButton.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(lastCompletedText)) {
                ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    ClipData clip = ClipData.newPlainText("KronoGram AI", lastCompletedText);
                    if (sensitiveContent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        PersistableBundle extras = new PersistableBundle();
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                        } else {
                            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                        }
                        clip.getDescription().setExtras(extras);
                    }
                    cm.setPrimaryClip(clip);
                    Toast.makeText(context, LocaleController.getString(R.string.TextCopied), Toast.LENGTH_SHORT).show();
                }
            }
        });
        actionsRow.addView(copyButton, LayoutHelper.createLinear(0, 44, 0.92f, 0, 0, 6, 0));

        regenerateButton = createPillButton(context, LocaleController.getString(R.string.KronoAiRegenerate), false);
        regenerateButton.setOnClickListener(v -> runCurrentRequest());
        actionsRow.addView(regenerateButton, LayoutHelper.createLinear(0, 44, 1.18f, 0, 0, onInsertCallback != null ? 6 : 0, 0));

        if (onInsertCallback != null) {
            insertButton = createPillButton(context, LocaleController.getString(R.string.KronoAiInsert), true);
            insertButton.setOnClickListener(v -> {
                if (!TextUtils.isEmpty(lastCompletedText)) {
                    onInsertCallback.run(lastCompletedText);
                    dismiss();
                }
            });
            actionsRow.addView(insertButton, LayoutHelper.createLinear(0, 44, 1.05f));
        }

        root.addView(actionsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        setCustomView(root);

        selectInitialChip();
        if (deferStart) {
            isLoadingExternal = true;
            resultTextView.setText("");
            statusView.setText(!TextUtils.isEmpty(initialLoadingStatus) ? initialLoadingStatus : LocaleController.getString(R.string.KronoAiFetchingUnreadStart));
            statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
            statusView.setVisibility(View.VISIBLE);
            progressView.setVisibility(View.VISIBLE);
            updateFooterState(true);
        } else if (composeInput != null && TextUtils.isEmpty(sourceContent.trim()) && TextUtils.isEmpty(currentCustomInstruction)) {
            resultTextView.setText(LocaleController.getString(R.string.KronoAiComposePlaceholder));
            updateFooterState(false);
        } else {
            runCurrentRequest();
        }
    }

    public boolean isDismissedOrCancelled() {
        return dismissed || !isLoadingExternal;
    }

    public void updateLoadingStatus(String status) {
        if (dismissed || !isLoadingExternal || statusView == null) {
            return;
        }
        statusView.setText(status);
        statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
        statusView.setVisibility(View.VISIBLE);
    }

    public void startWithChunks(String updatedTitle, ArrayList<String> chunks) {
        if (dismissed || !isLoadingExternal) {
            return;
        }
        isLoadingExternal = false;
        onCancelDeferredLoad = null;
        sourceChunks = chunks != null ? new ArrayList<>(chunks) : new ArrayList<>();
        if (!TextUtils.isEmpty(updatedTitle) && titleView != null) {
            titleView.setText(updatedTitle);
        }
        runCurrentRequest();
    }

    public void startWithSourceContent(String updatedTitle, String newSourceContent, String newImageDataUrl) {
        if (dismissed || !isLoadingExternal) {
            return;
        }
        isLoadingExternal = false;
        onCancelDeferredLoad = null;
        sourceContent = newSourceContent != null ? newSourceContent : "";
        imageDataUrl = !TextUtils.isEmpty(newImageDataUrl) ? newImageDataUrl : null;
        if (!TextUtils.isEmpty(updatedTitle) && titleView != null) {
            titleView.setText(updatedTitle);
        }
        if (mode == MODE_IMAGE && "image_ask".equals(currentActionKey)
                && TextUtils.isEmpty(currentCustomInstruction)
                && (composeInput == null || TextUtils.isEmpty(composeInput.getText().toString().trim()))) {
            if (progressView != null) {
                progressView.setVisibility(View.GONE);
            }
            if (statusView != null) {
                statusView.setVisibility(View.GONE);
            }
            if (resultTextView != null) {
                resultTextView.setText(LocaleController.getString(R.string.KronoAiImageAskHint));
            }
            updateFooterState(false);
            if (composeInput != null) {
                composeInput.requestFocus();
                AndroidUtilities.showKeyboard(composeInput);
            }
            return;
        }
        runCurrentRequest();
    }

    public void showDeferredError(String message) {
        if (dismissed) {
            return;
        }
        isLoadingExternal = false;
        onCancelDeferredLoad = null;
        if (progressView != null) {
            progressView.setVisibility(View.GONE);
        }
        if (statusView != null) {
            statusView.setText(LocaleController.getString(R.string.KronoAiErrorTitle));
            statusView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
            statusView.setVisibility(View.VISIBLE);
        }
        if (resultTextView != null) {
            resultTextView.setText(!TextUtils.isEmpty(message) ? message : LocaleController.getString(R.string.KronoAiNoReadableMessages));
        }
        updateFooterState(false);
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return false;
    }

    private void triggerComposeRun() {
        if (composeInput == null || isLoadingExternal) {
            return;
        }
        String instruction = composeInput.getText().toString().trim();
        if (TextUtils.isEmpty(instruction)) {
            return;
        }
        AndroidUtilities.hideKeyboard(composeInput);
        if (mode == MODE_IMAGE) {
            currentActionKey = "image_ask";
            currentCustomInstruction = instruction;
            selectInitialChip();
            runCurrentRequest();
        } else {
            currentActionKey = "compose";
            currentCustomInstruction = instruction;
            runCurrentRequest();
        }
    }

    private void buildChipActions() {
        chipActions.clear();
        ArrayList<KronoAiPrompt> customPrompts = KronoConfig.getAiCustomPrompts();
        if (mode == MODE_MESSAGE) {
            chipActions.add(new ChipAction("summarize", LocaleController.getString(R.string.KronoAiActionSummarize), null));
            chipActions.add(new ChipAction("explain", LocaleController.getString(R.string.KronoAiActionExplain), null));
            chipActions.add(new ChipAction("reply", LocaleController.getString(R.string.KronoAiActionReply), null));
            chipActions.add(new ChipAction("translate", LocaleController.getString(R.string.KronoAiActionTranslate), null));
            for (int i = 0; i < customPrompts.size(); i++) {
                KronoAiPrompt p = customPrompts.get(i);
                if (p != null && p.appliesToMessage()) {
                    chipActions.add(new ChipAction("custom", p.title, p.instruction));
                }
            }
        } else if (mode == MODE_CHAT_SUMMARY) {
            chipActions.add(new ChipAction("summarize_chat", LocaleController.getString(R.string.KronoAiActionSummarizeChat), null));
            chipActions.add(new ChipAction("explain", LocaleController.getString(R.string.KronoAiActionKeyPoints), null));
            chipActions.add(new ChipAction("reply", LocaleController.getString(R.string.KronoAiActionReply), null));
            for (int i = 0; i < customPrompts.size(); i++) {
                KronoAiPrompt p = customPrompts.get(i);
                if (p != null && p.appliesToMessage()) {
                    chipActions.add(new ChipAction("custom", p.title, p.instruction));
                }
            }
        } else if (mode == MODE_IMAGE) {
            chipActions.add(new ChipAction("image_describe", LocaleController.getString(R.string.KronoAiImageDescribe), null));
            chipActions.add(new ChipAction("image_ocr_translate", LocaleController.getString(R.string.KronoAiImageOcrTranslate), null));
            chipActions.add(new ChipAction("image_ask", LocaleController.getString(R.string.KronoAiImageAsk), null));
        } else if (mode == MODE_DOCUMENT) {
            chipActions.add(new ChipAction("doc_summarize", LocaleController.getString(R.string.KronoAiDocSummarize), null));
            chipActions.add(new ChipAction("doc_key_points", LocaleController.getString(R.string.KronoAiDocKeyPoints), null));
            chipActions.add(new ChipAction("doc_translate", LocaleController.getString(R.string.KronoAiDocTranslate), null));
            for (int i = 0; i < customPrompts.size(); i++) {
                KronoAiPrompt p = customPrompts.get(i);
                if (p != null && p.appliesToMessage()) {
                    chipActions.add(new ChipAction("custom", p.title, p.instruction));
                }
            }
        } else if (mode == MODE_COMPOSER) {
            if (!TextUtils.isEmpty(sourceContent.trim())) {
                chipActions.add(new ChipAction("proofread", LocaleController.getString(R.string.KronoAiActionProofread), null));
                chipActions.add(new ChipAction("tone_formal", LocaleController.getString(R.string.KronoAiToneFormal), null));
                chipActions.add(new ChipAction("tone_casual", LocaleController.getString(R.string.KronoAiToneCasual), null));
                chipActions.add(new ChipAction("tone_concise", LocaleController.getString(R.string.KronoAiToneConcise), null));
                chipActions.add(new ChipAction("tone_professional", LocaleController.getString(R.string.KronoAiToneProfessional), null));
                chipActions.add(new ChipAction("translate", LocaleController.getString(R.string.KronoAiActionTranslate), null));
            } else {
                chipActions.add(new ChipAction("compose", LocaleController.getString(R.string.KronoAiActionCompose), null));
            }
            for (int i = 0; i < customPrompts.size(); i++) {
                KronoAiPrompt p = customPrompts.get(i);
                if (p != null && p.appliesToDraft()) {
                    chipActions.add(new ChipAction("custom", p.title, p.instruction));
                }
            }
        }
    }

    private void selectInitialChip() {
        int found = 0;
        for (int i = 0; i < chipActions.size(); i++) {
            ChipAction c = chipActions.get(i);
            if (TextUtils.equals(c.key, currentActionKey)) {
                if (!"custom".equals(c.key) || TextUtils.equals(c.customInstruction, currentCustomInstruction)) {
                    found = i;
                    break;
                }
            }
        }
        if (!chipActions.isEmpty()) {
            updateChipSelection(found);
        }
    }

    private void updateChipSelection(int selectedIndex) {
        int activeBg = getThemedColor(Theme.key_featuredStickers_addButton);
        int activeText = getThemedColor(Theme.key_featuredStickers_buttonText);
        int idleBg = getThemedColor(Theme.key_windowBackgroundGray);
        int idleText = getThemedColor(Theme.key_dialogTextBlack);
        for (int i = 0; i < chipViews.size(); i++) {
            TextView tv = chipViews.get(i);
            boolean sel = i == selectedIndex;
            tv.setBackground(Theme.createRoundRectDrawable(dp(16), sel ? activeBg : idleBg));
            tv.setTextColor(sel ? activeText : idleText);
        }
    }

    private TextView createPillButton(Context context, String text, boolean primary) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        btn.setTypeface(AndroidUtilities.bold());
        btn.setSingleLine(true);
        btn.setMaxLines(1);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setPadding(dp(6), 0, dp(6), 0);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(btn, 10, 13, 1, TypedValue.COMPLEX_UNIT_DIP);
        int bg = primary ? getThemedColor(Theme.key_featuredStickers_addButton) : getThemedColor(Theme.key_windowBackgroundGray);
        int fg = primary ? getThemedColor(Theme.key_featuredStickers_buttonText) : getThemedColor(Theme.key_dialogTextBlack);
        btn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(10), bg, Theme.blendOver(bg, 0x20000000)));
        btn.setTextColor(fg);
        return btn;
    }

    private boolean hasChatSummarySource() {
        return (sourceChunks != null && !sourceChunks.isEmpty()) || !TextUtils.isEmpty(sourceContent.trim());
    }

    private boolean hasReadySource() {
        if (mode == MODE_CHAT_SUMMARY) {
            return hasChatSummarySource();
        }
        if (mode == MODE_IMAGE) {
            return !TextUtils.isEmpty(imageDataUrl);
        }
        if (mode == MODE_DOCUMENT) {
            return !TextUtils.isEmpty(sourceContent.trim());
        }
        if (mode == MODE_MESSAGE) {
            return !TextUtils.isEmpty(sourceContent.trim());
        }
        return true;
    }

    private void runCurrentRequest() {
        if (isLoadingExternal) {
            return;
        }
        if (!hasReadySource()) {
            return;
        }
        cancelActiveStream();
        if (TextUtils.isEmpty(currentActionKey)) {
            if (mode == MODE_COMPOSER) {
                currentActionKey = "proofread";
            } else if (mode == MODE_IMAGE) {
                currentActionKey = "image_describe";
            } else if (mode == MODE_DOCUMENT) {
                currentActionKey = "doc_summarize";
            } else {
                currentActionKey = "summarize";
            }
        }
        String instruction = currentCustomInstruction;
        if (("compose".equals(currentActionKey) || "image_ask".equals(currentActionKey)) && composeInput != null) {
            String typed = composeInput.getText().toString().trim();
            if (!TextUtils.isEmpty(typed)) {
                instruction = typed;
            }
        }
        lastCompletedText = "";
        committedTranscript = "";
        conversationTurns.clear();
        isStreaming = true;
        userScrolledUp = false;
        lastUiRenderMs = 0L;
        lastAutoScrollMs = 0L;
        resultTextView.setText("");
        resultScrollView.scrollTo(0, 0);
        statusView.setText(LocaleController.getString(R.string.KronoAiGenerating));
        statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
        statusView.setVisibility(View.VISIBLE);
        progressView.setVisibility(View.VISIBLE);
        updateFooterState(true);

        if (sourceChunks != null && !sourceChunks.isEmpty()) {
            activeHandle = KronoAiManager.streamConversationAction(sourceChunks, currentActionKey, instruction, new KronoAiManager.ChunkedStreamCallback() {
                @Override
                public void onStatus(String statusMessage) {
                    if (dismissed || !isShowing() || TextUtils.isEmpty(statusMessage)) {
                        return;
                    }
                    statusView.setText(statusMessage);
                    statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
                    statusView.setVisibility(View.VISIBLE);
                }

                @Override
                public void onDelta(String chunk, String fullText) {
                    if (dismissed || !isShowing()) {
                        return;
                    }
                    lastCompletedText = fullText;
                    long now = SystemClock.uptimeMillis();
                    if (now - lastUiRenderMs >= 60L) {
                        lastUiRenderMs = now;
                        resultTextView.setText(formatMarkdownForDisplay(fullText));
                        maybeScrollToBottom(now);
                    }
                }

                @Override
                public void onComplete(String fullText) {
                    isStreaming = false;
                    activeHandle = null;
                    if (dismissed || !isShowing()) {
                        return;
                    }
                    lastCompletedText = fullText;
                    committedTranscript = fullText;
                    lastInitialSystemPrompt = "You are a helpful messaging assistant continuing a conversation based on a chat/digest analysis. " + KronoAiManager.getResponseLanguageDirective();
                    conversationTurns.clear();
                    String ctxSeed = (sourceChunks != null && !sourceChunks.isEmpty()) ? sourceChunks.get(0) : sourceContent;
                    if (!TextUtils.isEmpty(ctxSeed)) {
                        if (ctxSeed.length() > 10000) {
                            ctxSeed = ctxSeed.substring(0, 10000) + "...";
                        }
                        conversationTurns.add(new KronoAiManager.ChatTurn("user", "Context:\n" + ctxSeed));
                    }
                    conversationTurns.add(new KronoAiManager.ChatTurn("assistant", fullText));
                    resultTextView.setText(formatMarkdownForDisplay(fullText));
                    progressView.setVisibility(View.GONE);
                    statusView.setText(LocaleController.getString(R.string.KronoAiDone));
                    statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
                    updateFooterState(false);
                }

                @Override
                public void onError(String message) {
                    isStreaming = false;
                    activeHandle = null;
                    if (dismissed || !isShowing()) {
                        return;
                    }
                    progressView.setVisibility(View.GONE);
                    statusView.setText(LocaleController.getString(R.string.KronoAiErrorTitle));
                    statusView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                    statusView.setVisibility(View.VISIBLE);
                    resultTextView.setText(!TextUtils.isEmpty(message) ? message : LocaleController.getString(R.string.KronoAiErrEmptyResponse));
                    updateFooterState(false);
                }
            });
            return;
        }

        KronoAiManager.AiRequest req = KronoAiManager.buildMessageActionRequest(currentActionKey, sourceContent, instruction, imageDataUrl);
        activeHandle = KronoAiManager.getActiveProvider().streamCompletion(req, new KronoAiManager.StreamCallback() {
            @Override
            public void onDelta(String chunk, String fullText) {
                if (dismissed || !isShowing()) {
                    return;
                }
                lastCompletedText = fullText;
                long now = SystemClock.uptimeMillis();
                if (now - lastUiRenderMs >= 60L) {
                    lastUiRenderMs = now;
                    resultTextView.setText(formatMarkdownForDisplay(fullText));
                    maybeScrollToBottom(now);
                }
            }

            @Override
            public void onComplete(String fullText) {
                isStreaming = false;
                activeHandle = null;
                if (dismissed || !isShowing()) {
                    return;
                }
                    lastCompletedText = fullText;
                    committedTranscript = fullText;
                    lastInitialSystemPrompt = !TextUtils.isEmpty(req.systemPrompt)
                            ? req.systemPrompt
                            : ("You are a helpful messaging assistant. " + KronoAiManager.getResponseLanguageDirective());
                    conversationTurns.clear();
                    if (!TextUtils.isEmpty(req.userPrompt)) {
                        String seed = req.userPrompt.length() > 10000 ? req.userPrompt.substring(0, 10000) + "..." : req.userPrompt;
                        conversationTurns.add(new KronoAiManager.ChatTurn("user", seed));
                    }
                    conversationTurns.add(new KronoAiManager.ChatTurn("assistant", fullText));
                    resultTextView.setText(formatMarkdownForDisplay(fullText));
                    progressView.setVisibility(View.GONE);
                    statusView.setText(LocaleController.getString(R.string.KronoAiDone));
                    statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
                    updateFooterState(false);
            }

            @Override
            public void onError(String message) {
                isStreaming = false;
                activeHandle = null;
                if (dismissed || !isShowing()) {
                    return;
                }
                progressView.setVisibility(View.GONE);
                statusView.setText(LocaleController.getString(R.string.KronoAiErrorTitle));
                statusView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                statusView.setVisibility(View.VISIBLE);
                resultTextView.setText(!TextUtils.isEmpty(message) ? message : LocaleController.getString(R.string.KronoAiErrEmptyResponse));
                updateFooterState(false);
            }
        });
    }

    private void sendFollowUpQuestion() {
        if (followUpInput == null || isStreaming || isLoadingExternal) {
            return;
        }
        final String question = followUpInput.getText().toString().trim();
        if (TextUtils.isEmpty(question)) {
            return;
        }
        followUpInput.setText("");
        AndroidUtilities.hideKeyboard(followUpInput);

        final String youLabel = LocaleController.getString(R.string.KronoAiSenderYou);
        final String prefix = (!TextUtils.isEmpty(committedTranscript) ? committedTranscript + "\n\n───\n" : "")
                + "**" + youLabel + ":** " + question + "\n\n";

        isStreaming = true;
        userScrolledUp = false;
        lastUiRenderMs = 0L;
        lastAutoScrollMs = 0L;
        resultTextView.setText(formatMarkdownForDisplay(prefix + "…"));
        maybeScrollToBottom(SystemClock.uptimeMillis());
        statusView.setText(LocaleController.getString(R.string.KronoAiGenerating));
        statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
        statusView.setVisibility(View.VISIBLE);
        progressView.setVisibility(View.VISIBLE);
        updateFooterState(true);

        // Keep conversation history bounded to the last 10 turns
        ArrayList<KronoAiManager.ChatTurn> hist = new ArrayList<>();
        int startIdx = Math.max(0, conversationTurns.size() - 10);
        for (int i = startIdx; i < conversationTurns.size(); i++) {
            hist.add(conversationTurns.get(i));
        }

        String sysPrompt = !TextUtils.isEmpty(lastInitialSystemPrompt)
                ? lastInitialSystemPrompt
                : ("You are a helpful messaging assistant. " + KronoAiManager.getResponseLanguageDirective());
        KronoAiManager.AiRequest req = new KronoAiManager.AiRequest(
                sysPrompt,
                question,
                KronoConfig.getAiTemperatureValue(),
                null,
                hist
        );

        activeHandle = KronoAiManager.getActiveProvider().streamCompletion(req, new KronoAiManager.StreamCallback() {
            @Override
            public void onDelta(String chunk, String fullText) {
                if (dismissed || !isShowing()) {
                    return;
                }
                lastCompletedText = fullText;
                long now = SystemClock.uptimeMillis();
                if (now - lastUiRenderMs >= 60L) {
                    lastUiRenderMs = now;
                    resultTextView.setText(formatMarkdownForDisplay(prefix + fullText));
                    maybeScrollToBottom(now);
                }
            }

            @Override
            public void onComplete(String fullText) {
                isStreaming = false;
                activeHandle = null;
                if (dismissed || !isShowing()) {
                    return;
                }
                lastCompletedText = fullText;
                committedTranscript = prefix + fullText;
                conversationTurns.add(new KronoAiManager.ChatTurn("user", question));
                conversationTurns.add(new KronoAiManager.ChatTurn("assistant", fullText));
                resultTextView.setText(formatMarkdownForDisplay(committedTranscript));
                maybeScrollToBottom(SystemClock.uptimeMillis() + 200L);
                progressView.setVisibility(View.GONE);
                statusView.setText(LocaleController.getString(R.string.KronoAiDone));
                statusView.setTextColor(getThemedColor(Theme.key_dialogTextGray3));
                updateFooterState(false);
            }

            @Override
            public void onError(String message) {
                isStreaming = false;
                activeHandle = null;
                if (dismissed || !isShowing()) {
                    return;
                }
                progressView.setVisibility(View.GONE);
                statusView.setText(LocaleController.getString(R.string.KronoAiErrorTitle));
                statusView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                statusView.setVisibility(View.VISIBLE);
                String err = !TextUtils.isEmpty(message) ? message : LocaleController.getString(R.string.KronoAiErrEmptyResponse);
                resultTextView.setText(formatMarkdownForDisplay(prefix + err));
                updateFooterState(false);
            }
        });
    }

    private void maybeScrollToBottom(long now) {
        if (dismissed || userScrolledUp || resultScrollView == null || now - lastAutoScrollMs < 120L) {
            return;
        }
        lastAutoScrollMs = now;
        resultScrollView.post(() -> {
            if (dismissed || !isShowing() || userScrolledUp || resultScrollView == null) {
                return;
            }
            View child = resultScrollView.getChildAt(0);
            if (child != null) {
                int targetY = Math.max(0, child.getHeight() - resultScrollView.getHeight());
                if (targetY > resultScrollView.getScrollY()) {
                    resultScrollView.scrollTo(0, targetY);
                }
            }
        });
    }

    private CharSequence formatMarkdownForDisplay(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return "";
        }
        SpannableStringBuilder out = new SpannableStringBuilder();
        int codeBg = ColorUtils.setAlphaComponent(getThemedColor(Theme.key_dialogTextBlack), 24);
        String[] lines = raw.split("\n", -1);
        for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
            if (lineIdx > 0) {
                out.append('\n');
            }
            String line = lines[lineIdx];
            String trimmedStart = line;
            int leadingSpaces = 0;
            while (leadingSpaces < line.length() && line.charAt(leadingSpaces) == ' ') {
                leadingSpaces++;
            }
            trimmedStart = line.substring(leadingSpaces);

            boolean isHeading = false;
            if (trimmedStart.startsWith("### ") || trimmedStart.startsWith("## ") || trimmedStart.startsWith("# ")) {
                int spaceIdx = trimmedStart.indexOf(' ');
                line = trimmedStart.substring(spaceIdx + 1);
                isHeading = true;
            } else if (trimmedStart.startsWith("- ") || trimmedStart.startsWith("* ")) {
                String indent = leadingSpaces > 0 ? line.substring(0, Math.min(leadingSpaces, 4)) : "";
                line = indent + "• " + trimmedStart.substring(2);
            }

            int lineStart = out.length();
            appendInlineMarkdown(out, line, codeBg);
            if (isHeading && out.length() > lineStart) {
                out.setSpan(new StyleSpan(Typeface.BOLD), lineStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out;
    }

    private static void appendInlineMarkdown(SpannableStringBuilder out, String text, int codeBg) {
        int len = text.length();
        int i = 0;
        while (i < len) {
            if (i + 1 < len && text.charAt(i) == '*' && text.charAt(i + 1) == '*') {
                int end = text.indexOf("**", i + 2);
                if (end > i + 2) {
                    int startSpan = out.length();
                    out.append(text, i + 2, end);
                    out.setSpan(new StyleSpan(Typeface.BOLD), startSpan, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            if (i + 1 < len && text.charAt(i) == '_' && text.charAt(i + 1) == '_') {
                int end = text.indexOf("__", i + 2);
                if (end > i + 2) {
                    int startSpan = out.length();
                    out.append(text, i + 2, end);
                    out.setSpan(new StyleSpan(Typeface.BOLD), startSpan, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            if (text.charAt(i) == '`') {
                int end = text.indexOf('`', i + 1);
                if (end > i + 1) {
                    int startSpan = out.length();
                    out.append(text, i + 1, end);
                    out.setSpan(new TypefaceSpan("monospace"), startSpan, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new BackgroundColorSpan(codeBg), startSpan, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            if (text.charAt(i) == '*' && (i + 1 >= len || text.charAt(i + 1) != ' ')) {
                int end = text.indexOf('*', i + 1);
                if (end > i + 1 && text.charAt(end - 1) != ' ') {
                    int startSpan = out.length();
                    out.append(text, i + 1, end);
                    out.setSpan(new StyleSpan(Typeface.ITALIC), startSpan, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            out.append(text.charAt(i));
            i++;
        }
    }

    private void cancelActiveStream() {
        if (isLoadingExternal) {
            isLoadingExternal = false;
            Runnable cancelTask = onCancelDeferredLoad;
            onCancelDeferredLoad = null;
            if (cancelTask != null) {
                cancelTask.run();
            }
            if (progressView != null) {
                progressView.setVisibility(View.GONE);
            }
            if (statusView != null) {
                statusView.setText(LocaleController.getString(R.string.KronoAiStopped));
            }
            updateFooterState(false);
        }
        if (activeHandle != null) {
            activeHandle.cancel();
            activeHandle = null;
        }
        if (isStreaming) {
            isStreaming = false;
            progressView.setVisibility(View.GONE);
            statusView.setText(LocaleController.getString(R.string.KronoAiStopped));
            updateFooterState(false);
        }
    }

    private void updateFooterState(boolean streaming) {
        stopButton.setVisibility(streaming ? View.VISIBLE : View.GONE);
        copyButton.setVisibility(streaming ? View.GONE : View.VISIBLE);
        regenerateButton.setVisibility(streaming ? View.GONE : View.VISIBLE);
        boolean hasText = !TextUtils.isEmpty(lastCompletedText);
        boolean canRegenerate = hasReadySource();
        copyButton.setEnabled(hasText);
        copyButton.setAlpha(hasText ? 1f : 0.45f);
        regenerateButton.setEnabled(canRegenerate);
        regenerateButton.setAlpha(canRegenerate ? 1f : 0.45f);
        if (insertButton != null) {
            insertButton.setVisibility(streaming ? View.GONE : View.VISIBLE);
            insertButton.setEnabled(hasText);
            insertButton.setAlpha(hasText ? 1f : 0.45f);
        }
        if (followUpRow != null) {
            boolean showFollowUp = !streaming && !isLoadingExternal && hasText && !conversationTurns.isEmpty();
            followUpRow.setVisibility(showFollowUp ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public void dismiss() {
        dismissed = true;
        cancelActiveStream();
        super.dismiss();
    }
}
