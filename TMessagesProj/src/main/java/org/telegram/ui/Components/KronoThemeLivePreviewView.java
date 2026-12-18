package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

import java.util.Locale;

/**
 * Hardware-accelerated live contextual preview renderer for KronoGram Theme Studio
 * and KronoThemeColorPickerSheet.
 *
 * Renders realistic miniature Telegram UI components matching the exact color key or category
 * currently being edited, always respecting the active Light/Dark theme and safely avoiding
 * Telegram's internal 0xFFFF0000 missing-color debug sentinel.
 */
public class KronoThemeLivePreviewView extends View {

    public static final int SCENE_CHAT = 0;
    public static final int SCENE_CHAT_LIST = 1;
    public static final int SCENE_ACTION_BAR = 2;
    public static final int SCENE_WINDOW_SETTINGS = 3;
    public static final int SCENE_CONTROLS = 4;
    public static final int SCENE_DIALOG = 5;
    public static final int SCENE_FILES = 6;
    public static final int SCENE_AVATAR_PROFILE = 7;
    public static final int SCENE_MEDIA_PLAYER = 8;
    public static final int SCENE_CALLS_STORIES = 9;
    public static final int SCENE_ACCENT_HARMONY = 10;
    public static final int SCENE_GENERIC_KEY = 11;

    private static final int TELEGRAM_MISSING_RED = 0xFFFF0000;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint boldPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF clipRect = new RectF();
    private final RectF tempRect = new RectF();
    private final RectF tempRect2 = new RectF();
    private final Path clipPath = new Path();
    private final Path iconPath = new Path();

    private int scene = SCENE_CHAT;
    private int overrideKey = -1;
    private String overrideRawName = "";
    private int overrideColor = 0;
    private int beforeColor = 0;
    private boolean hasOverride = false;
    private boolean enableHoldCompare = false;
    private boolean showingBefore = false;
    private boolean showHeaderInChat = true;
    private int desiredHeightDp = 128;

    private final LinearGradient[] storyRingGradients = new LinearGradient[3];
    private boolean storyGradValid = false;
    private int storyGradW = -1, storyGradH = -1, storyGradC1 = 0, storyGradC2 = 0;

    public KronoThemeLivePreviewView(Context context) {
        super(context);
        strokePaint.setStyle(Paint.Style.STROKE);
        boldPaint.setTypeface(AndroidUtilities.bold());
    }

    public void setDesiredHeightDp(int dp) {
        this.desiredHeightDp = dp;
        requestLayout();
    }

    public void setShowHeaderInChat(boolean show) {
        this.showHeaderInChat = show;
        invalidate();
    }

    public void setScene(int scene) {
        this.scene = scene;
        this.overrideKey = -1;
        this.overrideRawName = "";
        this.hasOverride = false;
        this.enableHoldCompare = false;
        this.showingBefore = false;
        invalidate();
    }

    public void setKeyPreview(int key, String rawName, int initialColor, int currentColor, boolean enableHoldCompare) {
        this.overrideKey = key;
        this.overrideRawName = rawName != null ? rawName : "";
        this.beforeColor = initialColor;
        this.overrideColor = currentColor;
        this.hasOverride = true;
        this.enableHoldCompare = enableHoldCompare;
        this.showingBefore = false;
        this.scene = resolveSceneForKey(key, this.overrideRawName);
        invalidate();
    }

    public void setAccentHarmonyPreview(int initialColor, int currentColor, boolean enableHoldCompare) {
        this.overrideKey = -1;
        this.overrideRawName = "accent_harmony";
        this.beforeColor = initialColor;
        this.overrideColor = currentColor;
        this.hasOverride = true;
        this.enableHoldCompare = enableHoldCompare;
        this.showingBefore = false;
        this.scene = SCENE_ACCENT_HARMONY;
        invalidate();
    }

    public void updatePreviewColor(int newColor) {
        this.overrideColor = newColor;
        this.hasOverride = true;
        invalidate();
    }

    public int getScene() {
        return scene;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int hMode = MeasureSpec.getMode(heightMeasureSpec);
        int hSize = MeasureSpec.getSize(heightMeasureSpec);
        int desiredH = AndroidUtilities.dp(desiredHeightDp);
        int h = hMode == MeasureSpec.EXACTLY ? hSize : (hMode == MeasureSpec.AT_MOST ? Math.min(desiredH, hSize) : desiredH);
        setMeasuredDimension(w, h);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!enableHoldCompare || !hasOverride) {
            return super.onTouchEvent(event);
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            showingBefore = true;
            invalidate();
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (showingBefore) {
                showingBefore = false;
                invalidate();
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    private int activeOverrideColor() {
        return showingBefore ? beforeColor : overrideColor;
    }

    // --- Public Scene & Safe Color Resolution Helpers ---

    public static int resolveSceneForCategory(int category) {
        switch (category) {
            case KronoThemeColorPickerSheet.CAT_ACTION_BAR:
                return SCENE_ACTION_BAR;
            case KronoThemeColorPickerSheet.CAT_WINDOW:
                return SCENE_WINDOW_SETTINGS;
            case KronoThemeColorPickerSheet.CAT_CHATS:
                return SCENE_CHAT;
            case KronoThemeColorPickerSheet.CAT_DIALOGS:
                return SCENE_DIALOG;
            case KronoThemeColorPickerSheet.CAT_CONTROLS:
                return SCENE_CONTROLS;
            case KronoThemeColorPickerSheet.CAT_PROFILE:
                return SCENE_AVATAR_PROFILE;
            case KronoThemeColorPickerSheet.CAT_MEDIA:
                return SCENE_MEDIA_PLAYER;
            case KronoThemeColorPickerSheet.CAT_CALLS:
                return SCENE_CALLS_STORIES;
            default:
                return SCENE_CHAT;
        }
    }

    public static int resolveSceneForKey(int key, String rawName) {
        if (TextUtils.isEmpty(rawName)) {
            return SCENE_GENERIC_KEY;
        }
        String k = rawName.toLowerCase(Locale.ROOT);
        if (k.startsWith("files_") || k.contains("fileicon") || k.contains("foldericon") || (k.startsWith("chat_") && k.contains("file"))) {
            return SCENE_FILES;
        }
        if (k.startsWith("avatar_") || k.startsWith("profile_") || k.startsWith("sharedmedia_") || k.startsWith("groupcreate_")) {
            return SCENE_AVATAR_PROFILE;
        }
        if (k.startsWith("chats_")) {
            return SCENE_CHAT_LIST;
        }
        if (k.startsWith("chat_")) {
            return SCENE_CHAT;
        }
        if (k.startsWith("actionbar") || k.startsWith("actionmode") || k.startsWith("contextprogress")) {
            return SCENE_ACTION_BAR;
        }
        if (k.startsWith("dialog") || k.startsWith("undo_") || k.startsWith("tooltip") || k.startsWith("sheet") || k.startsWith("menu")) {
            return SCENE_DIALOG;
        }
        if (k.startsWith("switch") || k.startsWith("checkbox") || k.startsWith("radio")
                || k.startsWith("featuredstickers_") || k.startsWith("progress")
                || k.startsWith("button") || k.startsWith("text_")) {
            return SCENE_CONTROLS;
        }
        if (k.startsWith("windowbackground") || k.startsWith("divider") || k.startsWith("listselector")
                || k.startsWith("graysection") || k.startsWith("empty") || k.startsWith("fastscroll")) {
            return SCENE_WINDOW_SETTINGS;
        }
        if (k.startsWith("player_") || k.startsWith("music") || k.startsWith("video")
                || k.startsWith("photo") || k.startsWith("media") || k.startsWith("picker_")
                || k.startsWith("location_")) {
            return SCENE_MEDIA_PLAYER;
        }
        if (k.startsWith("voip") || k.startsWith("calls_") || k.startsWith("stories_") || k.startsWith("story_")) {
            return SCENE_CALLS_STORIES;
        }
        return SCENE_GENERIC_KEY;
    }

    /**
     * Returns a clean, theme-aware color for any Theme key, strictly filtering out
     * Telegram's internal 0xFFFF0000 missing-color debug fallback.
     */
    public static int safeThemeColor(int key, int fallback) {
        if (key < 0 || key >= Theme.colorsCount) {
            return fallback;
        }
        int c = Theme.getColor(key);
        if (c == TELEGRAM_MISSING_RED && !Theme.hasThemeKey(key)) {
            return fallback;
        }
        return c;
    }

    /**
     * Resolves a safe chat canvas background color that matches the current Light/Dark theme
     * and NEVER returns Telegram's bright red 0xFFFF0000 sentinel.
     */
    public static int resolveSafeChatCanvasColor() {
        boolean dark = Theme.isCurrentThemeDark();
        int fallbackSurface = dark ? 0xFF14181F : 0xFFE9EFF5;

        if (Theme.hasThemeKey(Theme.key_chat_wallpaper)) {
            int wp = Theme.getColor(Theme.key_chat_wallpaper);
            if (wp != 0 && wp != TELEGRAM_MISSING_RED) {
                return wp | 0xFF000000;
            }
        }
        Drawable cachedWp = Theme.getCachedWallpaperNonBlocking();
        if (cachedWp instanceof ColorDrawable) {
            int c = ((ColorDrawable) cachedWp).getColor();
            if (c != 0 && c != TELEGRAM_MISSING_RED && Color.alpha(c) > 0x80) {
                return c | 0xFF000000;
            }
        }
        int gray = safeThemeColor(Theme.key_windowBackgroundGray, fallbackSurface);
        int white = safeThemeColor(Theme.key_windowBackgroundWhite, dark ? 0xFF1C2128 : 0xFFFFFFFF);
        if (dark) {
            // Subtle dark chat slate distinct from dark bubbles
            int base = ColorUtils.blendARGB(gray | 0xFF000000, 0xFF0D1117, 0.35f);
            if (ColorUtils.calculateLuminance(base) > 0.25) {
                return fallbackSurface;
            }
            return base;
        } else {
            int base = ColorUtils.blendARGB(gray | 0xFF000000, white | 0xFF000000, 0.25f);
            if (ColorUtils.calculateLuminance(base) < 0.55) {
                return fallbackSurface;
            }
            return base;
        }
    }

    /**
     * Returns the true paired surface (or foreground text when editing a surface itself)
     * so the WCAG contrast badge reflects real legibility for the exact key being edited.
     */
    public static int getPairedContrastColor(int key, String rawName) {
        boolean dark = Theme.isCurrentThemeDark();
        int windowBg = safeThemeColor(Theme.key_windowBackgroundWhite, dark ? 0xFF1C2128 : 0xFFFFFFFF) | 0xFF000000;
        int windowText = safeThemeColor(Theme.key_windowBackgroundWhiteBlackText, dark ? 0xFFFFFFFF : 0xFF111111) | 0xFF000000;
        if (TextUtils.isEmpty(rawName)) {
            return windowBg;
        }
        String k = rawName.toLowerCase(Locale.ROOT);
        if (key == Theme.key_windowBackgroundWhite || key == Theme.key_windowBackgroundGray) {
            return windowText;
        }
        if (key == Theme.key_actionBarDefault || key == Theme.key_actionBarDefaultArchived) {
            return safeThemeColor(Theme.key_actionBarDefaultTitle, 0xFFFFFFFF) | 0xFF000000;
        }
        if (k.startsWith("actionbar")) {
            if (k.contains("submenu") && !k.contains("background")) {
                return safeThemeColor(Theme.key_actionBarDefaultSubmenuBackground, windowBg) | 0xFF000000;
            }
            return safeThemeColor(Theme.key_actionBarDefault, windowBg) | 0xFF000000;
        }
        if (key == Theme.key_chat_outBubble || key == Theme.key_chat_outBubbleSelected) {
            return safeThemeColor(Theme.key_chat_messageTextOut, windowText) | 0xFF000000;
        }
        if (key == Theme.key_chat_inBubble || key == Theme.key_chat_inBubbleSelected) {
            return safeThemeColor(Theme.key_chat_messageTextIn, windowText) | 0xFF000000;
        }
        if (k.startsWith("chat_out") || k.equals("chat_messagetextout") || k.equals("chat_messagelinkout") || (k.startsWith("chat_") && k.contains("out") && !k.contains("bubble"))) {
            return safeThemeColor(Theme.key_chat_outBubble, windowBg) | 0xFF000000;
        }
        if (k.startsWith("chat_in") || k.equals("chat_messagetextin") || k.equals("chat_messagelinkin") || (k.startsWith("chat_") && k.contains("in") && !k.contains("bubble"))) {
            return safeThemeColor(Theme.key_chat_inBubble, windowBg) | 0xFF000000;
        }
        if (k.startsWith("chat_messagepanel") && !k.contains("background")) {
            return safeThemeColor(Theme.key_chat_messagePanelBackground, windowBg) | 0xFF000000;
        }
        if (k.startsWith("chat_service") && !k.contains("background")) {
            return safeThemeColor(Theme.key_chat_serviceBackground, dark ? 0xFF2B313B : 0xFF748494) | 0xFF000000;
        }
        if (key == Theme.key_files_folderIconBackground) {
            return safeThemeColor(Theme.key_files_folderIcon, 0xFFFFFFFF) | 0xFF000000;
        }
        if (key == Theme.key_files_folderIcon || key == Theme.key_files_iconText) {
            return safeThemeColor(Theme.key_files_folderIconBackground, dark ? 0xFF28303D : 0xFF5CA5E8) | 0xFF000000;
        }
        if (key == Theme.key_dialogBackground) {
            return safeThemeColor(Theme.key_dialogTextBlack, windowText) | 0xFF000000;
        }
        if (k.startsWith("dialog")) {
            return safeThemeColor(Theme.key_dialogBackground, windowBg) | 0xFF000000;
        }
        if (key == Theme.key_chats_unreadCounterText) {
            return safeThemeColor(Theme.key_chats_unreadCounter, 0xFF4ECC5E) | 0xFF000000;
        }
        if (key == Theme.key_chats_actionIcon) {
            return safeThemeColor(Theme.key_chats_actionBackground, 0xFF5294CF) | 0xFF000000;
        }
        if (key == Theme.key_featuredStickers_buttonText) {
            return safeThemeColor(Theme.key_featuredStickers_addButton, 0xFF5294CF) | 0xFF000000;
        }
        if (key == Theme.key_avatar_text) {
            return safeThemeColor(Theme.key_avatar_backgroundBlue, 0xFF5294CF) | 0xFF000000;
        }
        if (k.startsWith("player_") && !k.contains("background")) {
            return safeThemeColor(Theme.key_player_background, windowBg) | 0xFF000000;
        }
        return windowBg;
    }

    private int colorFor(int key, int fallback) {
        if (hasOverride && overrideKey == key) {
            return activeOverrideColor();
        }
        return safeThemeColor(key, fallback);
    }

    private int defaultWindowBg() {
        return colorFor(Theme.key_windowBackgroundWhite, Theme.isCurrentThemeDark() ? 0xFF1C2128 : 0xFFFFFFFF);
    }

    private int defaultWindowGray() {
        return colorFor(Theme.key_windowBackgroundGray, Theme.isCurrentThemeDark() ? 0xFF12161C : 0xFFF0F2F5);
    }

    private int defaultPrimaryText() {
        return colorFor(Theme.key_windowBackgroundWhiteBlackText, Theme.isCurrentThemeDark() ? 0xFFF2F4F8 : 0xFF1A1D21);
    }

    private int defaultSubText() {
        return colorFor(Theme.key_windowBackgroundWhiteGrayText2, Theme.isCurrentThemeDark() ? 0xFF9AA3AF : 0xFF707579);
    }

    private int defaultDivider() {
        return colorFor(Theme.key_divider, Theme.isCurrentThemeDark() ? 0x22FFFFFF : 0x1A000000);
    }

    private int defaultAccent() {
        return colorFor(Theme.key_featuredStickers_addButton, 0xFF3390EC);
    }

    // --- Drawing ---

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        float radius = AndroidUtilities.dp(14);
        clipRect.set(0, 0, w, h);
        clipPath.reset();
        clipPath.addRoundRect(clipRect, radius, radius, Path.Direction.CW);

        int save = canvas.save();
        canvas.clipPath(clipPath);

        switch (scene) {
            case SCENE_CHAT:
                drawChatScene(canvas, w, h);
                break;
            case SCENE_CHAT_LIST:
                drawChatListScene(canvas, w, h);
                break;
            case SCENE_ACTION_BAR:
                drawActionBarScene(canvas, w, h);
                break;
            case SCENE_WINDOW_SETTINGS:
                drawWindowSettingsScene(canvas, w, h);
                break;
            case SCENE_CONTROLS:
                drawControlsScene(canvas, w, h);
                break;
            case SCENE_DIALOG:
                drawDialogScene(canvas, w, h);
                break;
            case SCENE_FILES:
                drawFilesScene(canvas, w, h);
                break;
            case SCENE_AVATAR_PROFILE:
                drawAvatarProfileScene(canvas, w, h);
                break;
            case SCENE_MEDIA_PLAYER:
                drawMediaPlayerScene(canvas, w, h);
                break;
            case SCENE_CALLS_STORIES:
                drawCallsStoriesScene(canvas, w, h);
                break;
            case SCENE_ACCENT_HARMONY:
                drawAccentHarmonyScene(canvas, w, h);
                break;
            default:
                drawGenericKeyScene(canvas, w, h);
                break;
        }

        if (enableHoldCompare && hasOverride) {
            drawCompareHintBadge(canvas, w, h);
        }

        canvas.restoreToCount(save);

        // Crisp outer border matching active light/dark theme
        strokePaint.setStrokeWidth(AndroidUtilities.dp(1));
        strokePaint.setColor(Theme.isCurrentThemeDark() ? 0x26FFFFFF : 0x1F000000);
        tempRect.set(AndroidUtilities.dp(0.5f), AndroidUtilities.dp(0.5f), w - AndroidUtilities.dp(0.5f), h - AndroidUtilities.dp(0.5f));
        canvas.drawRoundRect(tempRect, radius, radius, strokePaint);
    }

    private void drawCompareHintBadge(Canvas canvas, int w, int h) {
        String label = showingBefore
                ? LocaleController.getString(R.string.KronoThemeEditorBefore)
                : LocaleController.getString(R.string.KronoThemeEditorHoldToCompare);
        boldPaint.setTextSize(AndroidUtilities.dp(10));
        float padH = AndroidUtilities.dp(7);
        float maxTextW = Math.max(AndroidUtilities.dp(24), w - AndroidUtilities.dp(16) - padH * 2);
        String clipped = TextUtils.ellipsize(label != null ? label : "", boldPaint, maxTextW, TextUtils.TruncateAt.END).toString();
        float tw = boldPaint.measureText(clipped);
        float bh = AndroidUtilities.dp(18);
        float bw = tw + padH * 2;
        float right = w - AndroidUtilities.dp(8);
        float top = AndroidUtilities.dp(6);
        tempRect.set(right - bw, top, right, top + bh);
        paint.setColor(showingBefore ? 0xD9E53935 : (Theme.isCurrentThemeDark() ? 0xB3000000 : 0xB320242A));
        canvas.drawRoundRect(tempRect, bh / 2f, bh / 2f, paint);
        boldPaint.setColor(0xFFFFFFFF);
        float baseline = tempRect.centerY() - (boldPaint.descent() + boldPaint.ascent()) / 2f;
        canvas.drawText(clipped, tempRect.left + padH, baseline, boldPaint);
    }

    private void drawSubtleChatBackdrop(Canvas canvas, float left, float top, float right, float bottom) {
        int bgColor;
        if (hasOverride && overrideKey == Theme.key_chat_wallpaper) {
            bgColor = activeOverrideColor() | 0xFF000000;
        } else {
            bgColor = resolveSafeChatCanvasColor();
        }
        paint.setColor(bgColor);
        canvas.drawRect(left, top, right, bottom, paint);

        // Subtle Telegram-like ambient pattern dots so it feels like a real chat canvas
        boolean darkBg = ColorUtils.calculateLuminance(bgColor) < 0.45;
        paint.setColor(darkBg ? 0x0CFFFFFF : 0x0D000000);
        float step = AndroidUtilities.dp(22);
        float r = AndroidUtilities.dp(1.4f);
        int row = 0;
        for (float y = top + AndroidUtilities.dp(10); y < bottom; y += step) {
            float offset = (row % 2 == 0) ? 0 : step / 2f;
            for (float x = left + AndroidUtilities.dp(12) + offset; x < right; x += step) {
                canvas.drawCircle(x, y, r, paint);
            }
            row++;
        }
    }

    // 1. CHAT SCENE (adapts automatically to bubbles, replies, inline buttons, audio, input panel, service)
    private void drawChatScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        boolean isPanelKey = k.contains("messagepanel") || k.contains("emojipanel") || k.contains("attach") || k.contains("record");
        boolean isReplyKey = k.contains("reply");
        boolean isButtonKey = k.contains("button");
        boolean isAudioKey = k.contains("audio") || k.contains("voice");
        boolean isServiceKey = k.contains("service");

        float contentTop = 0;
        if (showHeaderInChat && !isPanelKey && !isReplyKey && !isButtonKey && !isAudioKey) {
            float barH = AndroidUtilities.dp(34);
            paint.setColor(colorFor(Theme.key_actionBarDefault, Theme.isCurrentThemeDark() ? 0xFF1F242C : 0xFF517DA2));
            canvas.drawRect(0, 0, w, barH, paint);

            int iconColor = colorFor(Theme.key_actionBarDefaultIcon, 0xFFFFFFFF);
            drawBackArrow(canvas, AndroidUtilities.dp(16), barH / 2f, AndroidUtilities.dp(6), iconColor);

            float avR = AndroidUtilities.dp(11);
            paint.setColor(colorFor(Theme.key_avatar_backgroundBlue, 0xFF4EA4F6));
            canvas.drawCircle(AndroidUtilities.dp(38), barH / 2f, avR, paint);
            boldPaint.setTextSize(AndroidUtilities.dp(9.5f));
            boldPaint.setColor(colorFor(Theme.key_avatar_text, 0xFFFFFFFF));
            drawCenteredText(canvas, "K", AndroidUtilities.dp(38), barH / 2f, boldPaint);

            float headerTextMaxW = Math.max(AndroidUtilities.dp(40), w - AndroidUtilities.dp(68));
            boldPaint.setTextSize(AndroidUtilities.dp(12));
            boldPaint.setColor(colorFor(Theme.key_actionBarDefaultTitle, 0xFFFFFFFF));
            drawEllipsizedText(canvas, "KronoGram", AndroidUtilities.dp(56), AndroidUtilities.dp(15), headerTextMaxW, boldPaint);

            textPaint.setTextSize(AndroidUtilities.dp(9.5f));
            textPaint.setColor(colorFor(Theme.key_actionBarDefaultSubtitle, 0xCCFFFFFF));
            drawEllipsizedText(canvas, LocaleController.getString(R.string.Online), AndroidUtilities.dp(56), AndroidUtilities.dp(27), headerTextMaxW, textPaint);
            contentTop = barH;
        }

        float bottomArea = isPanelKey ? AndroidUtilities.dp(40) : 0;
        drawSubtleChatBackdrop(canvas, 0, contentTop, w, h - bottomArea);

        int inBubble = colorFor(Theme.key_chat_inBubble, Theme.isCurrentThemeDark() ? 0xFF212832 : 0xFFFFFFFF);
        int outBubble = colorFor(Theme.key_chat_outBubble, Theme.isCurrentThemeDark() ? 0xFF2B5278 : 0xFFEEFFDE);
        int inText = colorFor(Theme.key_chat_messageTextIn, Theme.isCurrentThemeDark() ? 0xFFF2F4F8 : 0xFF111111);
        int outText = colorFor(Theme.key_chat_messageTextOut, Theme.isCurrentThemeDark() ? 0xFFF2F4F8 : 0xFF111111);
        int inLink = colorFor(Theme.key_chat_messageLinkIn, 0xFF4EA4F6);
        int outLink = colorFor(Theme.key_chat_messageLinkOut, 0xFF4EA4F6);
        int inTime = colorFor(Theme.key_chat_inTimeText, Theme.isCurrentThemeDark() ? 0x99FFFFFF : 0x88666666);
        int outTime = colorFor(Theme.key_chat_outTimeText, Theme.isCurrentThemeDark() ? 0x99FFFFFF : 0x884E8A42);
        int checkCol = colorFor(Theme.key_chat_outSentCheck, outTime);

        // Apply specialized sub-key overrides directly so EVERY chat_* key visibly updates!
        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.contains("inbubble") && k.contains("selected")) inBubble = ov;
            else if (k.contains("outbubble") && (k.contains("selected") || k.contains("gradient"))) outBubble = ov;
            else if (k.contains("intime")) inTime = ov;
            else if (k.contains("outtime")) outTime = ov;
            else if (k.contains("check")) checkCol = ov;
            else if (k.contains("link") && k.contains("in")) inLink = ov;
            else if (k.contains("link") && k.contains("out")) outLink = ov;
        }

        float pad = AndroidUtilities.dp(12);
        float availH = h - contentTop - bottomArea;

        if (isServiceKey) {
            int svcBg = colorFor(Theme.key_chat_serviceBackground, Theme.isCurrentThemeDark() ? 0x88242B35 : 0x774F6378);
            int svcText = colorFor(Theme.key_chat_serviceText, 0xFFFFFFFF);
            if (hasOverride && k.contains("service") && k.contains("background")) svcBg = activeOverrideColor();
            if (hasOverride && k.contains("service") && (k.contains("text") || k.contains("link") || k.contains("icon"))) svcText = activeOverrideColor();

            String pillLabel = "12:45 · KronoGram";
            boldPaint.setTextSize(AndroidUtilities.dp(11));
            float pw = Math.min(boldPaint.measureText(pillLabel) + AndroidUtilities.dp(20), w - AndroidUtilities.dp(24));
            float ph = AndroidUtilities.dp(24);
            tempRect.set((w - pw) / 2f, contentTop + AndroidUtilities.dp(10), (w + pw) / 2f, contentTop + AndroidUtilities.dp(10) + ph);
            paint.setColor(svcBg);
            canvas.drawRoundRect(tempRect, ph / 2f, ph / 2f, paint);
            boldPaint.setColor(svcText);
            drawCenteredText(canvas, pillLabel, tempRect.centerX(), tempRect.centerY(), pw - AndroidUtilities.dp(16), boldPaint);

            // Small bubble below for context
            float bw = Math.min(w * 0.62f, AndroidUtilities.dp(210));
            float bh = AndroidUtilities.dp(34);
            tempRect.set(w - pad - bw, contentTop + AndroidUtilities.dp(44), w - pad, contentTop + AndroidUtilities.dp(44) + bh);
            paint.setColor(outBubble);
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);
            textPaint.setTextSize(AndroidUtilities.dp(12));
            textPaint.setColor(outText);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewOutgoing), tempRect.left + AndroidUtilities.dp(10), tempRect.centerY() + AndroidUtilities.dp(4), bw - AndroidUtilities.dp(20), textPaint);
            return;
        }

        if (isReplyKey) {
            boolean outSide = k.contains("out");
            int bubBg = outSide ? outBubble : inBubble;
            int msgText = outSide ? outText : inText;
            int replyLine = outSide
                    ? colorFor(Theme.key_chat_outReplyLine, defaultAccent())
                    : colorFor(Theme.key_chat_inReplyLine, defaultAccent());
            int replyName = outSide
                    ? colorFor(Theme.key_chat_outReplyNameText, replyLine)
                    : colorFor(Theme.key_chat_inReplyNameText, replyLine);
            int replyMsg = outSide
                    ? colorFor(Theme.key_chat_outReplyMessageText, msgText)
                    : colorFor(Theme.key_chat_inReplyMessageText, msgText);
            if (hasOverride) {
                if (k.contains("line")) replyLine = activeOverrideColor();
                else if (k.contains("name")) replyName = activeOverrideColor();
                else replyMsg = activeOverrideColor();
            }

            float bw = Math.min(w - pad * 2, AndroidUtilities.dp(250));
            float bh = AndroidUtilities.dp(74);
            float bl = outSide ? (w - pad - bw) : pad;
            float bt = contentTop + (availH - bh) / 2f;
            tempRect.set(bl, bt, bl + bw, bt + bh);
            paint.setColor(bubBg);
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(14), AndroidUtilities.dp(14), paint);

            // Reply tinted background box
            tempRect2.set(bl + AndroidUtilities.dp(10), bt + AndroidUtilities.dp(8), bl + bw - AndroidUtilities.dp(10), bt + AndroidUtilities.dp(40));
            paint.setColor(ColorUtils.setAlphaComponent(replyLine | 0xFF000000, 0x22));
            canvas.drawRoundRect(tempRect2, AndroidUtilities.dp(6), AndroidUtilities.dp(6), paint);
            // Reply vertical line
            paint.setColor(replyLine);
            canvas.drawRoundRect(tempRect2.left, tempRect2.top, tempRect2.left + AndroidUtilities.dp(3), tempRect2.bottom, AndroidUtilities.dp(2), AndroidUtilities.dp(2), paint);

            boldPaint.setTextSize(AndroidUtilities.dp(11));
            boldPaint.setColor(replyName);
            drawEllipsizedText(canvas, "KronoGram", tempRect2.left + AndroidUtilities.dp(9), tempRect2.top + AndroidUtilities.dp(13), tempRect2.width() - AndroidUtilities.dp(16), boldPaint);

            textPaint.setTextSize(AndroidUtilities.dp(10.5f));
            textPaint.setColor(replyMsg);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewIncoming), tempRect2.left + AndroidUtilities.dp(9), tempRect2.top + AndroidUtilities.dp(26), tempRect2.width() - AndroidUtilities.dp(16), textPaint);

            textPaint.setTextSize(AndroidUtilities.dp(12.5f));
            textPaint.setColor(msgText);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewOutgoing), bl + AndroidUtilities.dp(10), bt + AndroidUtilities.dp(60), bw - AndroidUtilities.dp(20), textPaint);
            return;
        }

        if (isButtonKey) {
            boolean outSide = k.contains("out");
            int bubBg = outSide ? outBubble : inBubble;
            int msgText = outSide ? outText : inText;
            int btnBg = ColorUtils.setAlphaComponent(defaultAccent() | 0xFF000000, 0x33);
            int btnText = defaultAccent();
            if (hasOverride) {
                if (k.contains("text")) {
                    btnText = activeOverrideColor();
                    btnBg = Theme.isCurrentThemeDark() ? 0x33FFFFFF : 0x1A000000;
                } else {
                    btnBg = activeOverrideColor();
                    btnText = ColorUtils.calculateLuminance(ColorUtils.compositeColors(btnBg, bubBg | 0xFF000000)) > 0.55 ? 0xFF111111 : 0xFFFFFFFF;
                }
            }
            float bw = Math.min(w - pad * 2, AndroidUtilities.dp(240));
            float bl = outSide ? (w - pad - bw) : pad;
            float bt = contentTop + AndroidUtilities.dp(14);
            float msgH = AndroidUtilities.dp(42);
            tempRect.set(bl, bt, bl + bw, bt + msgH);
            paint.setColor(bubBg);
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);
            textPaint.setTextSize(AndroidUtilities.dp(12));
            textPaint.setColor(msgText);
            drawEllipsizedText(canvas, outSide ? LocaleController.getString(R.string.KronoThemeEditorPreviewOutgoing)
                    : LocaleController.getString(R.string.KronoThemeEditorPreviewIncoming), bl + AndroidUtilities.dp(12), bt + AndroidUtilities.dp(25), bw - AndroidUtilities.dp(24), textPaint);

            // Inline / IV button directly attached below bubble
            float btnTop = bt + msgH + AndroidUtilities.dp(6);
            float btnH = AndroidUtilities.dp(34);
            tempRect.set(bl, btnTop, bl + bw, btnTop + btnH);
            paint.setColor(btnBg);
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), paint);
            boldPaint.setTextSize(AndroidUtilities.dp(12));
            boldPaint.setColor(btnText);
            drawCenteredText(canvas, LocaleController.getString(R.string.KronoPreviewInstantViewBot), tempRect.centerX(), tempRect.centerY(), bw - AndroidUtilities.dp(16), boldPaint);
            return;
        }

        if (isAudioKey) {
            boolean outSide = k.contains("out");
            int bubBg = outSide ? outBubble : inBubble;
            int playBg = outSide
                    ? colorFor(Theme.key_chat_outAudioSeekbarFill, defaultAccent())
                    : colorFor(Theme.key_chat_inAudioSeekbarFill, defaultAccent());
            int barBg = outSide
                    ? colorFor(Theme.key_chat_outAudioSeekbar, ColorUtils.setAlphaComponent(playBg, 0x55))
                    : colorFor(Theme.key_chat_inAudioSeekbar, ColorUtils.setAlphaComponent(playBg, 0x55));
            int durCol = outSide
                    ? colorFor(Theme.key_chat_outAudioDurationText, outTime)
                    : colorFor(Theme.key_chat_inAudioDurationText, inTime);
            int titleCol = outSide
                    ? colorFor(Theme.key_chat_outAudioTitleText, outText)
                    : colorFor(Theme.key_chat_inAudioTitleText, inText);
            if (hasOverride) {
                if (k.contains("seekbar") && !k.contains("fill")) barBg = activeOverrideColor();
                else if (k.contains("duration") || k.contains("performer")) durCol = activeOverrideColor();
                else if (k.contains("title")) titleCol = activeOverrideColor();
                else playBg = activeOverrideColor();
            }

            float bw = Math.min(w - pad * 2, AndroidUtilities.dp(248));
            float bh = AndroidUtilities.dp(58);
            float bl = outSide ? (w - pad - bw) : pad;
            float bt = contentTop + (availH - bh) / 2f;
            tempRect.set(bl, bt, bl + bw, bt + bh);
            paint.setColor(bubBg);
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(14), AndroidUtilities.dp(14), paint);

            float cx = bl + AndroidUtilities.dp(26);
            float cy = bt + bh / 2f;
            paint.setColor(playBg);
            canvas.drawCircle(cx, cy, AndroidUtilities.dp(16), paint);
            // Play triangle
            drawPlayTriangle(canvas, cx + AndroidUtilities.dp(1.5f), cy, AndroidUtilities.dp(6), 0xFFFFFFFF);

            // Waveform bars
            float waveX = bl + AndroidUtilities.dp(52);
            float[] heights = {0.35f, 0.7f, 0.95f, 0.5f, 0.85f, 0.6f, 1f, 0.45f, 0.75f, 0.55f, 0.9f, 0.4f, 0.65f, 0.35f, 0.5f};
            for (int i = 0; i < heights.length; i++) {
                float barH = AndroidUtilities.dp(16) * heights[i];
                float bx = waveX + i * AndroidUtilities.dp(7.5f);
                paint.setColor(i < 7 ? playBg : barBg);
                canvas.drawRoundRect(bx, bt + AndroidUtilities.dp(14) + (AndroidUtilities.dp(16) - barH) / 2f,
                        bx + AndroidUtilities.dp(3.5f), bt + AndroidUtilities.dp(14) + (AndroidUtilities.dp(16) + barH) / 2f,
                        AndroidUtilities.dp(2), AndroidUtilities.dp(2), paint);
            }

            boldPaint.setTextSize(AndroidUtilities.dp(10.5f));
            boldPaint.setColor(titleCol);
            canvas.drawText("0:18", waveX, bt + AndroidUtilities.dp(46), boldPaint);

            textPaint.setTextSize(AndroidUtilities.dp(10));
            textPaint.setColor(durCol);
            canvas.drawText("· 12:45", waveX + AndroidUtilities.dp(28), bt + AndroidUtilities.dp(46), textPaint);
            return;
        }

        // Standard incoming + outgoing chat bubbles
        float inW = Math.min(w * 0.68f, AndroidUtilities.dp(230));
        float bubH = isPanelKey ? AndroidUtilities.dp(30) : AndroidUtilities.dp(34);
        float inTop = contentTop + (isPanelKey ? AndroidUtilities.dp(8) : AndroidUtilities.dp(10));
        tempRect.set(pad, inTop, pad + inW, inTop + bubH);
        paint.setColor(inBubble);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(13), AndroidUtilities.dp(13), paint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(inText);
        String inMsg = LocaleController.getString(R.string.KronoThemeEditorPreviewIncoming);
        String inClipped = TextUtils.ellipsize(inMsg, textPaint, inW - AndroidUtilities.dp(50), TextUtils.TruncateAt.END).toString();
        canvas.drawText(inClipped, tempRect.left + AndroidUtilities.dp(10), tempRect.centerY() + AndroidUtilities.dp(4), textPaint);

        textPaint.setTextSize(AndroidUtilities.dp(9.5f));
        textPaint.setColor(inTime);
        canvas.drawText("12:44", tempRect.right - AndroidUtilities.dp(33), tempRect.bottom - AndroidUtilities.dp(6), textPaint);

        // Outgoing bubble
        float outW = Math.min(w * 0.72f, AndroidUtilities.dp(242));
        float outTop = inTop + bubH + AndroidUtilities.dp(8);
        tempRect.set(w - pad - outW, outTop, w - pad, outTop + bubH);
        paint.setColor(outBubble);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(13), AndroidUtilities.dp(13), paint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        boolean showLinkSample = k.contains("link");
        if (showLinkSample) {
            textPaint.setColor(k.contains("in") ? inLink : outLink);
            drawEllipsizedText(canvas, "https://t.me/KronoGram", tempRect.left + AndroidUtilities.dp(10), tempRect.centerY() + AndroidUtilities.dp(4), outW - AndroidUtilities.dp(62), textPaint);
        } else {
            textPaint.setColor(outText);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewOutgoing), tempRect.left + AndroidUtilities.dp(10), tempRect.centerY() + AndroidUtilities.dp(4), outW - AndroidUtilities.dp(62), textPaint);
        }

        textPaint.setTextSize(AndroidUtilities.dp(9.5f));
        textPaint.setColor(outTime);
        canvas.drawText("12:45", tempRect.right - AndroidUtilities.dp(46), tempRect.bottom - AndroidUtilities.dp(6), textPaint);
        drawDoubleCheck(canvas, tempRect.right - AndroidUtilities.dp(19), tempRect.bottom - AndroidUtilities.dp(10), checkCol);

        // Composer input panel when editing messagePanel* / emojiPanel* keys
        if (isPanelKey) {
            float pTop = h - bottomArea;
            int panelBg = colorFor(Theme.key_chat_messagePanelBackground, defaultWindowBg());
            int panelIcons = colorFor(Theme.key_chat_messagePanelIcons, defaultSubText());
            int panelHint = colorFor(Theme.key_chat_messagePanelHint, defaultSubText());
            int panelText = colorFor(Theme.key_chat_messagePanelText, defaultPrimaryText());
            int panelSend = colorFor(Theme.key_chat_messagePanelSend, defaultAccent());
            if (hasOverride) {
                if (k.contains("background")) panelBg = activeOverrideColor();
                else if (k.contains("send")) panelSend = activeOverrideColor();
                else if (k.contains("hint")) panelHint = activeOverrideColor();
                else if (k.contains("text")) panelText = activeOverrideColor();
                else panelIcons = activeOverrideColor();
            }
            paint.setColor(panelBg);
            canvas.drawRect(0, pTop, w, h, paint);
            paint.setColor(defaultDivider());
            canvas.drawRect(0, pTop, w, pTop + AndroidUtilities.dp(1), paint);

            // Emoji circle icon
            strokePaint.setStrokeWidth(AndroidUtilities.dp(1.8f));
            strokePaint.setColor(panelIcons);
            canvas.drawCircle(AndroidUtilities.dp(22), pTop + bottomArea / 2f, AndroidUtilities.dp(8), strokePaint);

            // Input text or hint
            textPaint.setTextSize(AndroidUtilities.dp(13));
            boolean showHint = k.contains("hint");
            textPaint.setColor(showHint ? panelHint : panelText);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.Message), AndroidUtilities.dp(40), pTop + bottomArea / 2f + AndroidUtilities.dp(4.5f), w - AndroidUtilities.dp(78), textPaint);

            // Send arrow triangle
            drawPlayTriangle(canvas, w - AndroidUtilities.dp(22), pTop + bottomArea / 2f, AndroidUtilities.dp(7.5f), panelSend);
        }
    }

    // 2. FILES & FOLDERS SCENE (files_folderIconBackground, files_folderIcon, files_iconText, chat_*File*)
    private void drawFilesScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        int bg = defaultWindowBg();
        paint.setColor(bg);
        canvas.drawRect(0, 0, w, h, paint);

        int folderCircleBg = colorFor(Theme.key_files_folderIconBackground, Theme.isCurrentThemeDark() ? 0xFF283240 : 0xFF4EA4F6);
        int folderGlyph = colorFor(Theme.key_files_folderIcon, 0xFFFFFFFF);
        int extText = colorFor(Theme.key_files_iconText, 0xFFFFFFFF);
        if (hasOverride) {
            if (k.contains("background") || k.contains("circle")) folderCircleBg = activeOverrideColor();
            else if (k.contains("text")) extText = activeOverrideColor();
            else if (k.contains("icon")) folderGlyph = activeOverrideColor();
        }

        float pad = AndroidUtilities.dp(16);
        float row1Y = h * 0.30f;
        float row2Y = h * 0.72f;
        float r = AndroidUtilities.dp(20);

        // Row 1: Folder icon circle + folder glyph
        float cx = pad + r;
        paint.setColor(folderCircleBg);
        canvas.drawCircle(cx, row1Y, r, paint);
        drawFolderGlyph(canvas, cx, row1Y, AndroidUtilities.dp(18), folderGlyph);

        float fileTextX = cx + r + AndroidUtilities.dp(14);
        float fileMaxW = Math.max(AndroidUtilities.dp(40), w - fileTextX - pad);
        boldPaint.setTextSize(AndroidUtilities.dp(13.5f));
        boldPaint.setColor(defaultPrimaryText());
        drawEllipsizedText(canvas, LocaleController.getString(R.string.Files), fileTextX, row1Y - AndroidUtilities.dp(2), fileMaxW, boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(defaultSubText());
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoPreviewItemsCount), fileTextX, row1Y + AndroidUtilities.dp(13), fileMaxW, textPaint);

        // Divider
        paint.setColor(defaultDivider());
        canvas.drawRect(fileTextX, h * 0.51f, w - pad, h * 0.51f + AndroidUtilities.dp(1), paint);

        // Row 2: File extension icon (shows files_iconText clearly!)
        paint.setColor(folderCircleBg);
        canvas.drawCircle(cx, row2Y, r, paint);
        boldPaint.setTextSize(AndroidUtilities.dp(11));
        boldPaint.setColor(extText);
        drawCenteredText(canvas, "PDF", cx, row2Y, boldPaint);

        boldPaint.setTextSize(AndroidUtilities.dp(13.5f));
        boldPaint.setColor(defaultPrimaryText());
        drawEllipsizedText(canvas, "KronoTheme.attheme", fileTextX, row2Y - AndroidUtilities.dp(2), fileMaxW, boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(defaultSubText());
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoPreviewFileMeta), fileTextX, row2Y + AndroidUtilities.dp(13), fileMaxW, textPaint);
    }

    // 3. AVATAR & PROFILE SCENE (avatar_*, profile_*, sharedmedia_*)
    private void drawAvatarProfileScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        int bg = defaultWindowBg();
        paint.setColor(bg);
        canvas.drawRect(0, 0, w, h, paint);

        // Pick matching avatar color family by suffix
        int avatarBgKey = Theme.key_avatar_backgroundBlue;
        if (k.contains("red")) avatarBgKey = Theme.key_avatar_backgroundRed;
        else if (k.contains("orange")) avatarBgKey = Theme.key_avatar_backgroundOrange;
        else if (k.contains("violet")) avatarBgKey = Theme.key_avatar_backgroundViolet;
        else if (k.contains("green")) avatarBgKey = Theme.key_avatar_backgroundGreen;
        else if (k.contains("cyan")) avatarBgKey = Theme.key_avatar_backgroundCyan;
        else if (k.contains("pink")) avatarBgKey = Theme.key_avatar_backgroundPink;
        else if (k.contains("saved")) avatarBgKey = Theme.key_avatar_backgroundSaved;
        else if (k.contains("archived")) avatarBgKey = Theme.key_avatar_backgroundArchived;

        int barBg = colorFor(Theme.key_actionBarDefault, Theme.isCurrentThemeDark() ? 0xFF1F242C : 0xFF517DA2);
        int barIcon = colorFor(Theme.key_actionBarDefaultIcon, 0xFFFFFFFF);
        int barSelector = colorFor(Theme.key_actionBarDefaultSelector, 0x33FFFFFF);
        int avatarBg = colorFor(avatarBgKey, 0xFF4EA4F6);
        int avatarText = colorFor(Theme.key_avatar_text, 0xFFFFFFFF);
        int titleCol = colorFor(Theme.key_actionBarDefaultTitle, 0xFFFFFFFF);
        int subCol = colorFor(Theme.key_actionBarDefaultSubtitle, 0xCCFFFFFF);

        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.contains("actionbaricon")) barIcon = ov;
            else if (k.contains("actionbarselector")) barSelector = ov;
            else if (k.contains("backgroundactionbar")) barBg = ov;
            else if (k.contains("background")) avatarBg = ov;
            else if (k.contains("subtitle") || k.contains("status")) subCol = ov;
            else if (k.contains("title") || k.contains("name")) titleCol = ov;
            else if (k.contains("text")) avatarText = ov;
            else if (k.contains("icon")) barIcon = ov;
            else barBg = ov;
        }

        // Top profile header band
        float headerH = h * 0.64f;
        paint.setColor(barBg);
        canvas.drawRect(0, 0, w, headerH, paint);

        // Action bar selector ripple behind top-right action icon so avatar_actionBarSelector* is crystal clear!
        float iconY = AndroidUtilities.dp(22);
        drawBackArrow(canvas, AndroidUtilities.dp(18), iconY, AndroidUtilities.dp(6.5f), barIcon);

        float rightIconX = w - AndroidUtilities.dp(26);
        paint.setColor(barSelector);
        canvas.drawCircle(rightIconX, iconY, AndroidUtilities.dp(16), paint);
        // 3 vertical dots icon
        paint.setColor(barIcon);
        canvas.drawCircle(rightIconX, iconY - AndroidUtilities.dp(5), AndroidUtilities.dp(1.8f), paint);
        canvas.drawCircle(rightIconX, iconY, AndroidUtilities.dp(1.8f), paint);
        canvas.drawCircle(rightIconX, iconY + AndroidUtilities.dp(5), AndroidUtilities.dp(1.8f), paint);

        // Avatar circle + name + status
        float avR = AndroidUtilities.dp(22);
        float avX = AndroidUtilities.dp(38);
        float avY = headerH - AndroidUtilities.dp(26);
        paint.setColor(avatarBg);
        canvas.drawCircle(avX, avY, avR, paint);
        boldPaint.setTextSize(AndroidUtilities.dp(15));
        boldPaint.setColor(avatarText);
        drawCenteredText(canvas, "KG", avX, avY, boldPaint);

        float profTextX = avX + avR + AndroidUtilities.dp(12);
        float profMaxW = Math.max(AndroidUtilities.dp(40), w - profTextX - AndroidUtilities.dp(16));
        boldPaint.setTextSize(AndroidUtilities.dp(15));
        boldPaint.setColor(titleCol);
        drawEllipsizedText(canvas, "KronoGram", profTextX, avY - AndroidUtilities.dp(2), profMaxW, boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(subCol);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.Online), profTextX, avY + AndroidUtilities.dp(14), profMaxW, textPaint);

        // Lower info row
        float infoY = headerH + (h - headerH) / 2f;
        boldPaint.setTextSize(AndroidUtilities.dp(12.5f));
        boldPaint.setColor(defaultPrimaryText());
        String handleStr = "@kronogram";
        float handleW = boldPaint.measureText(handleStr);
        canvas.drawText(handleStr, AndroidUtilities.dp(18), infoY + AndroidUtilities.dp(4), boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(defaultAccent());
        String rightLabel = LocaleController.getString(R.string.KronoThemeEditorCatProfile);
        float maxRightW = Math.max(AndroidUtilities.dp(32), w - AndroidUtilities.dp(36) - handleW - AndroidUtilities.dp(10));
        String clippedRight = TextUtils.ellipsize(rightLabel != null ? rightLabel : "", textPaint, maxRightW, TextUtils.TruncateAt.END).toString();
        float rw = textPaint.measureText(clippedRight);
        canvas.drawText(clippedRight, w - AndroidUtilities.dp(18) - rw, infoY + AndroidUtilities.dp(4), textPaint);
    }

    // 4. ACTION BAR SCENE
    private void drawActionBarScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        paint.setColor(defaultWindowGray());
        canvas.drawRect(0, 0, w, h, paint);

        int barBg = colorFor(Theme.key_actionBarDefault, Theme.isCurrentThemeDark() ? 0xFF1F242C : 0xFF517DA2);
        int barIcon = colorFor(Theme.key_actionBarDefaultIcon, 0xFFFFFFFF);
        int barTitle = colorFor(Theme.key_actionBarDefaultTitle, 0xFFFFFFFF);
        int barSub = colorFor(Theme.key_actionBarDefaultSubtitle, 0xCCFFFFFF);
        int barSel = colorFor(Theme.key_actionBarDefaultSelector, 0x33FFFFFF);
        int searchText = colorFor(Theme.key_actionBarDefaultSearch, barTitle);
        int searchHint = colorFor(Theme.key_actionBarDefaultSearchPlaceholder, barSub);

        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.contains("archived") && k.endsWith("archived")) barBg = ov;
            else if (k.contains("actionmode") && !k.contains("icon") && !k.contains("selector")) barBg = ov;
            else if (k.contains("selector")) barSel = ov;
            else if (k.contains("icon")) barIcon = ov;
            else if (k.contains("subtitle")) barSub = ov;
            else if (k.contains("searchplaceholder")) searchHint = ov;
            else if (k.contains("search")) searchText = ov;
            else if (k.contains("title")) barTitle = ov;
        }

        float barH = AndroidUtilities.dp(50);
        paint.setColor(barBg);
        canvas.drawRect(0, 0, w, barH, paint);

        drawBackArrow(canvas, AndroidUtilities.dp(20), barH / 2f, AndroidUtilities.dp(7), barIcon);

        float barTextMaxW = Math.max(AndroidUtilities.dp(40), w - AndroidUtilities.dp(92));
        if (k.contains("search")) {
            textPaint.setTextSize(AndroidUtilities.dp(14.5f));
            boolean isHint = k.contains("placeholder");
            textPaint.setColor(isHint ? searchHint : searchText);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.Search) + "...", AndroidUtilities.dp(48), barH / 2f + AndroidUtilities.dp(5), barTextMaxW, textPaint);
        } else {
            boldPaint.setTextSize(AndroidUtilities.dp(15));
            boldPaint.setColor(barTitle);
            drawEllipsizedText(canvas, "KronoGram", AndroidUtilities.dp(48), AndroidUtilities.dp(23), barTextMaxW, boldPaint);
            textPaint.setTextSize(AndroidUtilities.dp(11.5f));
            textPaint.setColor(barSub);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorCatActionBar), AndroidUtilities.dp(48), AndroidUtilities.dp(39), barTextMaxW, textPaint);
        }

        // Right selector highlight + dots
        float rx = w - AndroidUtilities.dp(24);
        paint.setColor(barSel);
        canvas.drawCircle(rx, barH / 2f, AndroidUtilities.dp(17), paint);
        paint.setColor(barIcon);
        canvas.drawCircle(rx, barH / 2f - AndroidUtilities.dp(5), AndroidUtilities.dp(1.8f), paint);
        canvas.drawCircle(rx, barH / 2f, AndroidUtilities.dp(1.8f), paint);
        canvas.drawCircle(rx, barH / 2f + AndroidUtilities.dp(5), AndroidUtilities.dp(1.8f), paint);

        if (k.contains("submenu")) {
            int subBg = colorFor(Theme.key_actionBarDefaultSubmenuBackground, defaultWindowBg());
            int subItem = colorFor(Theme.key_actionBarDefaultSubmenuItem, defaultPrimaryText());
            int subItemIcon = colorFor(Theme.key_actionBarDefaultSubmenuItemIcon, defaultSubText());
            int subSep = colorFor(Theme.key_actionBarDefaultSubmenuSeparator, defaultDivider());
            float mw = AndroidUtilities.dp(156);
            float mh = AndroidUtilities.dp(62);
            tempRect.set(w - mw - AndroidUtilities.dp(10), barH - AndroidUtilities.dp(6), w - AndroidUtilities.dp(10), barH - AndroidUtilities.dp(6) + mh);
            paint.setColor(subBg);
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), paint);
            strokePaint.setStrokeWidth(AndroidUtilities.dp(1));
            strokePaint.setColor(subSep);
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), strokePaint);

            float menuItemMaxW = tempRect.width() - AndroidUtilities.dp(42);
            paint.setColor(subItemIcon);
            canvas.drawCircle(tempRect.left + AndroidUtilities.dp(18), tempRect.top + AndroidUtilities.dp(18), AndroidUtilities.dp(5), paint);
            textPaint.setTextSize(AndroidUtilities.dp(12.5f));
            textPaint.setColor(subItem);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.Settings), tempRect.left + AndroidUtilities.dp(32), tempRect.top + AndroidUtilities.dp(22), menuItemMaxW, textPaint);

            paint.setColor(subSep);
            canvas.drawRect(tempRect.left, tempRect.top + AndroidUtilities.dp(33), tempRect.right, tempRect.top + AndroidUtilities.dp(34), paint);

            paint.setColor(subItemIcon);
            canvas.drawCircle(tempRect.left + AndroidUtilities.dp(18), tempRect.top + AndroidUtilities.dp(47), AndroidUtilities.dp(5), paint);
            textPaint.setColor(subItem);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.Search), tempRect.left + AndroidUtilities.dp(32), tempRect.top + AndroidUtilities.dp(51), menuItemMaxW, textPaint);
        } else if (k.contains("tab")) {
            int activeTab = colorFor(Theme.key_actionBarTabActiveText, barTitle);
            int inactiveTab = colorFor(Theme.key_actionBarTabUnactiveText, barSub);
            int tabLine = colorFor(Theme.key_actionBarTabLine, activeTab);
            float tabTop = barH;
            float tabH = AndroidUtilities.dp(34);
            paint.setColor(barBg);
            canvas.drawRect(0, tabTop, w, tabTop + tabH, paint);

            boldPaint.setTextSize(AndroidUtilities.dp(12.5f));
            boldPaint.setColor(activeTab);
            String tab1Str = LocaleController.getString(R.string.KronoThemeEditorCatAll);
            String tab1Clip = TextUtils.ellipsize(tab1Str != null ? tab1Str : "", boldPaint, Math.max(AndroidUtilities.dp(32), (w - AndroidUtilities.dp(56)) * 0.45f), TextUtils.TruncateAt.END).toString();
            float tab1X = AndroidUtilities.dp(18);
            float tab1W = boldPaint.measureText(tab1Clip);
            canvas.drawText(tab1Clip, tab1X, tabTop + AndroidUtilities.dp(21), boldPaint);

            float tab2X = tab1X + tab1W + AndroidUtilities.dp(22);
            textPaint.setTextSize(AndroidUtilities.dp(12.5f));
            textPaint.setColor(inactiveTab);
            drawEllipsizedText(canvas, LocaleController.getString(R.string.Chats), tab2X, tabTop + AndroidUtilities.dp(21), Math.max(AndroidUtilities.dp(24), w - tab2X - AndroidUtilities.dp(16)), textPaint);

            paint.setColor(tabLine);
            canvas.drawRoundRect(tab1X - AndroidUtilities.dp(4), tabTop + tabH - AndroidUtilities.dp(3), tab1X + tab1W + AndroidUtilities.dp(4), tabTop + tabH, AndroidUtilities.dp(2), AndroidUtilities.dp(2), paint);
        } else {
            // Clean content preview strip below ActionBar
            paint.setColor(defaultWindowBg());
            tempRect.set(AndroidUtilities.dp(12), barH + AndroidUtilities.dp(12), w - AndroidUtilities.dp(12), h - AndroidUtilities.dp(12));
            canvas.drawRoundRect(tempRect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), paint);
            textPaint.setTextSize(AndroidUtilities.dp(12));
            textPaint.setColor(defaultSubText());
            drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewTitle), tempRect.left + AndroidUtilities.dp(12), tempRect.centerY() + AndroidUtilities.dp(4), tempRect.width() - AndroidUtilities.dp(24), textPaint);
        }
    }

    // 5. CHAT LIST SCENE (chats_*)
    private void drawChatListScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        paint.setColor(defaultWindowBg());
        canvas.drawRect(0, 0, w, h, paint);

        int nameCol = colorFor(Theme.key_chats_name, defaultPrimaryText());
        int msgCol = colorFor(Theme.key_chats_message, defaultSubText());
        int dateCol = colorFor(Theme.key_chats_date, defaultSubText());
        int unreadBg = colorFor(Theme.key_chats_unreadCounter, defaultAccent());
        int unreadMutedBg = colorFor(Theme.key_chats_unreadCounterMuted, Theme.isCurrentThemeDark() ? 0xFF4B5563 : 0xFFB8C0C8);
        int unreadText = colorFor(Theme.key_chats_unreadCounterText, 0xFFFFFFFF);
        int pinCol = colorFor(Theme.key_chats_pinnedIcon, defaultSubText());
        int muteCol = colorFor(Theme.key_chats_muteIcon, defaultSubText());
        int fabBg = colorFor(Theme.key_chats_actionBackground, defaultAccent());
        int fabIcon = colorFor(Theme.key_chats_actionIcon, 0xFFFFFFFF);

        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.contains("unreadcountermuted")) unreadMutedBg = ov;
            else if (k.contains("unreadcountertext")) unreadText = ov;
            else if (k.contains("unreadcounter")) unreadBg = ov;
            else if (k.contains("actionbackground") || k.contains("actionpressed")) fabBg = ov;
            else if (k.contains("actionicon")) fabIcon = ov;
            else if (k.contains("pinned")) pinCol = ov;
            else if (k.contains("mute")) muteCol = ov;
            else if (k.contains("date")) dateCol = ov;
            else if (k.contains("name")) nameCol = ov;
            else if (k.contains("message")) msgCol = ov;
        }

        float pad = AndroidUtilities.dp(14);
        float avR = AndroidUtilities.dp(19);
        float row1Y = h * 0.30f;
        float row2Y = h * 0.72f;

        // Row 1 (unread active chat)
        paint.setColor(colorFor(Theme.key_avatar_backgroundBlue, 0xFF4EA4F6));
        canvas.drawCircle(pad + avR, row1Y, avR, paint);
        boldPaint.setTextSize(AndroidUtilities.dp(13));
        boldPaint.setColor(colorFor(Theme.key_avatar_text, 0xFFFFFFFF));
        drawCenteredText(canvas, "K", pad + avR, row1Y, boldPaint);

        float textX = pad + avR * 2 + AndroidUtilities.dp(12);
        boldPaint.setTextSize(AndroidUtilities.dp(13.5f));
        boldPaint.setColor(nameCol);
        drawEllipsizedText(canvas, "KronoGram", textX, row1Y - AndroidUtilities.dp(2), Math.max(AndroidUtilities.dp(40), w - textX - AndroidUtilities.dp(56)), boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(msgCol);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewIncoming), textX, row1Y + AndroidUtilities.dp(13), Math.max(AndroidUtilities.dp(40), w - textX - AndroidUtilities.dp(56)), textPaint);

        textPaint.setTextSize(AndroidUtilities.dp(10.5f));
        textPaint.setColor(dateCol);
        canvas.drawText("12:45", w - AndroidUtilities.dp(44), row1Y - AndroidUtilities.dp(2), textPaint);

        // Unread badge
        float badgeR = AndroidUtilities.dp(9.5f);
        paint.setColor(unreadBg);
        canvas.drawCircle(w - AndroidUtilities.dp(24), row1Y + AndroidUtilities.dp(11), badgeR, paint);
        boldPaint.setTextSize(AndroidUtilities.dp(10));
        boldPaint.setColor(unreadText);
        drawCenteredText(canvas, "3", w - AndroidUtilities.dp(24), row1Y + AndroidUtilities.dp(11), boldPaint);

        // Divider
        paint.setColor(defaultDivider());
        canvas.drawRect(textX, h * 0.51f, w - pad, h * 0.51f + AndroidUtilities.dp(1), paint);

        // Row 2 (muted / pinned chat + FAB)
        String newsTitle = LocaleController.getString(R.string.KronoPreviewNewsTitle);
        Locale appLoc = LocaleController.getInstance().getCurrentLocale();
        String newsInitial = TextUtils.isEmpty(newsTitle) ? "N" : newsTitle.substring(0, 1).toUpperCase(appLoc != null ? appLoc : Locale.getDefault());
        paint.setColor(colorFor(Theme.key_avatar_backgroundGreen, 0xFF56B870));
        canvas.drawCircle(pad + avR, row2Y, avR, paint);
        boldPaint.setTextSize(AndroidUtilities.dp(13));
        boldPaint.setColor(colorFor(Theme.key_avatar_text, 0xFFFFFFFF));
        drawCenteredText(canvas, newsInitial, pad + avR, row2Y, boldPaint);

        boldPaint.setTextSize(AndroidUtilities.dp(13.5f));
        boldPaint.setColor(nameCol);
        float newsMaxW = Math.max(AndroidUtilities.dp(40), w - textX - AndroidUtilities.dp(90));
        String newsClip = TextUtils.ellipsize(newsTitle != null ? newsTitle : "", boldPaint, newsMaxW, TextUtils.TruncateAt.END).toString();
        canvas.drawText(newsClip, textX, row2Y - AndroidUtilities.dp(2), boldPaint);
        // Small mute dot next to title
        paint.setColor(muteCol);
        canvas.drawCircle(textX + boldPaint.measureText(newsClip) + AndroidUtilities.dp(8), row2Y - AndroidUtilities.dp(6), AndroidUtilities.dp(3.5f), paint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(msgCol);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewOutgoing), textX, row2Y + AndroidUtilities.dp(13), Math.max(AndroidUtilities.dp(40), w - textX - AndroidUtilities.dp(88)), textPaint);

        // Muted badge or pin dot
        paint.setColor(k.contains("pinned") ? pinCol : unreadMutedBg);
        canvas.drawCircle(w - AndroidUtilities.dp(68), row2Y + AndroidUtilities.dp(10), badgeR, paint);
        boldPaint.setTextSize(AndroidUtilities.dp(10));
        boldPaint.setColor(unreadText);
        drawCenteredText(canvas, k.contains("pinned") ? "★" : "9", w - AndroidUtilities.dp(68), row2Y + AndroidUtilities.dp(10), boldPaint);

        // Floating Compose FAB
        float fabR = AndroidUtilities.dp(18);
        float fabX = w - AndroidUtilities.dp(26);
        float fabY = h - AndroidUtilities.dp(26);
        paint.setColor(fabBg);
        canvas.drawCircle(fabX, fabY, fabR, paint);
        // Pencil / plus glyph inside FAB
        strokePaint.setStrokeWidth(AndroidUtilities.dp(2));
        strokePaint.setColor(fabIcon);
        canvas.drawLine(fabX - AndroidUtilities.dp(5), fabY + AndroidUtilities.dp(5), fabX + AndroidUtilities.dp(5), fabY - AndroidUtilities.dp(5), strokePaint);
        paint.setColor(fabIcon);
        canvas.drawCircle(fabX - AndroidUtilities.dp(5), fabY + AndroidUtilities.dp(5), AndroidUtilities.dp(1.5f), paint);
    }

    // 6. WINDOW / SETTINGS SCENE
    private void drawWindowSettingsScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        int grayBg = defaultWindowGray();
        int cardBg = defaultWindowBg();
        int headerCol = colorFor(Theme.key_windowBackgroundWhiteBlueHeader, defaultAccent());
        int primaryCol = defaultPrimaryText();
        int subCol = defaultSubText();
        int iconCol = colorFor(Theme.key_windowBackgroundWhiteGrayIcon, subCol);
        int valCol = colorFor(Theme.key_windowBackgroundWhiteValueText, defaultAccent());
        int divCol = defaultDivider();
        int selectorCol = colorFor(Theme.key_listSelector, Theme.isCurrentThemeDark() ? 0x1AFFFFFF : 0x14000000);

        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.contains("gray") && k.contains("background")) grayBg = ov;
            else if (k.contains("header")) headerCol = ov;
            else if (k.contains("value") || k.contains("blue") || k.contains("link") || k.contains("green") || k.contains("red")) valCol = ov;
            else if (k.contains("icon")) iconCol = ov;
            else if (k.contains("divider") || k.contains("shadow")) divCol = ov;
            else if (k.contains("selector")) selectorCol = ov;
            else if (k.contains("hint") || k.contains("graytext")) subCol = ov;
        }

        paint.setColor(grayBg);
        canvas.drawRect(0, 0, w, h, paint);

        float margin = AndroidUtilities.dp(10);
        tempRect.set(margin, margin, w - margin, h - margin);
        paint.setColor(cardBg);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);

        boldPaint.setTextSize(AndroidUtilities.dp(11.5f));
        boldPaint.setColor(headerCol);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.Settings), tempRect.left + AndroidUtilities.dp(14), tempRect.top + AndroidUtilities.dp(20), tempRect.width() - AndroidUtilities.dp(28), boldPaint);

        // Row 1 (highlighted when editing listSelector)
        float r1Top = tempRect.top + AndroidUtilities.dp(28);
        float r1H = AndroidUtilities.dp(38);
        if (k.contains("selector")) {
            paint.setColor(selectorCol);
            canvas.drawRect(tempRect.left, r1Top, tempRect.right, r1Top + r1H, paint);
        }
        paint.setColor(iconCol);
        canvas.drawCircle(tempRect.left + AndroidUtilities.dp(22), r1Top + r1H / 2f, AndroidUtilities.dp(8), paint);

        boldPaint.setTextSize(AndroidUtilities.dp(12));
        boldPaint.setColor(valCol);
        String valStr = TextUtils.ellipsize(LocaleController.getString(R.string.KronoPreviewOn), boldPaint, AndroidUtilities.dp(64), TextUtils.TruncateAt.END).toString();
        float valW = boldPaint.measureText(valStr);
        canvas.drawText(valStr, tempRect.right - AndroidUtilities.dp(16) - valW, r1Top + AndroidUtilities.dp(23), boldPaint);

        float winRowX = tempRect.left + AndroidUtilities.dp(42);
        float winRowMaxW = Math.max(AndroidUtilities.dp(40), tempRect.right - AndroidUtilities.dp(24) - valW - winRowX);
        boldPaint.setTextSize(AndroidUtilities.dp(13));
        boldPaint.setColor(primaryCol);
        drawEllipsizedText(canvas, "KronoGram", winRowX, r1Top + AndroidUtilities.dp(16), winRowMaxW, boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11));
        textPaint.setColor(subCol);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorCatWindow), winRowX, r1Top + AndroidUtilities.dp(31), winRowMaxW, textPaint);

        // Divider
        paint.setColor(divCol);
        canvas.drawRect(winRowX, r1Top + r1H, tempRect.right - AndroidUtilities.dp(12), r1Top + r1H + AndroidUtilities.dp(1.2f), paint);

        // Row 2
        float r2Top = r1Top + r1H + AndroidUtilities.dp(4);
        paint.setColor(iconCol);
        canvas.drawCircle(tempRect.left + AndroidUtilities.dp(22), r2Top + AndroidUtilities.dp(16), AndroidUtilities.dp(8), paint);
        textPaint.setTextSize(AndroidUtilities.dp(12.5f));
        textPaint.setColor(k.contains("red") || k.contains("green") || k.contains("link") ? valCol : primaryCol);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewTitle), winRowX, r2Top + AndroidUtilities.dp(20), tempRect.right - winRowX - AndroidUtilities.dp(16), textPaint);
    }

    // 7. CONTROLS SCENE (switch*, checkbox*, radio*, featuredStickers_*, progress*, button*, text_*)
    private void drawControlsScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        paint.setColor(defaultWindowBg());
        canvas.drawRect(0, 0, w, h, paint);

        int swOff = colorFor(Theme.key_switchTrack, Theme.isCurrentThemeDark() ? 0xFF4B5563 : 0xFFB8C0C8);
        int swOn = colorFor(Theme.key_switchTrackChecked, defaultAccent());
        int swThumb = 0xFFFFFFFF;
        int cbBg = colorFor(Theme.key_checkboxSquareBackground, defaultAccent());
        int cbCheck = colorFor(Theme.key_checkboxSquareCheck, 0xFFFFFFFF);
        int radioOff = colorFor(Theme.key_radioBackground, defaultSubText());
        int radioOn = colorFor(Theme.key_radioBackgroundChecked, defaultAccent());
        int btnBg = colorFor(Theme.key_featuredStickers_addButton, defaultAccent());
        int btnText = colorFor(Theme.key_featuredStickers_buttonText, 0xFFFFFFFF);

        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.startsWith("switch")) {
                if (k.contains("thumb")) swThumb = ov;
                else if (k.contains("checked")) swOn = ov;
                else swOff = ov;
            } else if (k.startsWith("checkbox")) {
                if (k.contains("check") && !k.contains("unchecked") && !k.contains("background")) cbCheck = ov;
                else cbBg = ov;
            } else if (k.startsWith("radio")) {
                if (k.contains("checked")) radioOn = ov;
                else radioOff = ov;
            } else if (k.contains("buttontext") || k.startsWith("text_")) {
                btnText = ov;
            } else {
                btnBg = ov;
            }
        }

        // Top row: Switch ON, Switch OFF, Checkbox, Radio ON, Radio OFF
        float topY = h * 0.34f;
        float swW = AndroidUtilities.dp(40);
        float swH = AndroidUtilities.dp(22);

        // Switch ON
        float x1 = AndroidUtilities.dp(18);
        tempRect.set(x1, topY - swH / 2f, x1 + swW, topY + swH / 2f);
        paint.setColor(swOn);
        canvas.drawRoundRect(tempRect, swH / 2f, swH / 2f, paint);
        paint.setColor(swThumb);
        canvas.drawCircle(tempRect.right - swH / 2f, topY, AndroidUtilities.dp(8.5f), paint);

        // Switch OFF
        float x2 = x1 + swW + AndroidUtilities.dp(14);
        tempRect.set(x2, topY - swH / 2f, x2 + swW, topY + swH / 2f);
        paint.setColor(swOff);
        canvas.drawRoundRect(tempRect, swH / 2f, swH / 2f, paint);
        paint.setColor(swThumb);
        canvas.drawCircle(tempRect.left + swH / 2f, topY, AndroidUtilities.dp(8.5f), paint);

        // Checkbox
        float x3 = x2 + swW + AndroidUtilities.dp(18);
        float cbS = AndroidUtilities.dp(22);
        tempRect.set(x3, topY - cbS / 2f, x3 + cbS, topY + cbS / 2f);
        paint.setColor(cbBg);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(5), AndroidUtilities.dp(5), paint);
        drawSingleCheck(canvas, tempRect.centerX(), tempRect.centerY(), cbCheck);

        // Radio ON
        float x4 = x3 + cbS + AndroidUtilities.dp(26);
        strokePaint.setStrokeWidth(AndroidUtilities.dp(2));
        strokePaint.setColor(radioOn);
        canvas.drawCircle(x4, topY, AndroidUtilities.dp(10), strokePaint);
        paint.setColor(radioOn);
        canvas.drawCircle(x4, topY, AndroidUtilities.dp(5), paint);

        // Radio OFF
        float x5 = x4 + AndroidUtilities.dp(32);
        strokePaint.setColor(radioOff);
        canvas.drawCircle(x5, topY, AndroidUtilities.dp(10), strokePaint);

        // Bottom row: Primary CTA button + Progress bar
        float botY = h * 0.72f;
        float btnW = Math.min(AndroidUtilities.dp(124), w * 0.45f);
        float btnH = AndroidUtilities.dp(32);
        tempRect.set(AndroidUtilities.dp(18), botY - btnH / 2f, AndroidUtilities.dp(18) + btnW, botY + btnH / 2f);
        paint.setColor(btnBg);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), paint);
        boldPaint.setTextSize(AndroidUtilities.dp(12.5f));
        boldPaint.setColor(btnText);
        drawCenteredText(canvas, LocaleController.getString(R.string.KronoThemeEditorApply), tempRect.centerX(), tempRect.centerY(), btnW - AndroidUtilities.dp(14), boldPaint);

        // Progress bar on right
        float pLeft = tempRect.right + AndroidUtilities.dp(16);
        float pRight = w - AndroidUtilities.dp(18);
        if (pRight > pLeft + AndroidUtilities.dp(30)) {
            float pH = AndroidUtilities.dp(6);
            paint.setColor(Theme.isCurrentThemeDark() ? 0x26FFFFFF : 0x1A000000);
            canvas.drawRoundRect(pLeft, botY - pH / 2f, pRight, botY + pH / 2f, pH / 2f, pH / 2f, paint);
            paint.setColor(btnBg);
            canvas.drawRoundRect(pLeft, botY - pH / 2f, pLeft + (pRight - pLeft) * 0.65f, botY + pH / 2f, pH / 2f, pH / 2f, paint);
        }
    }

    // 8. DIALOG / SHEET SCENE
    private void drawDialogScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        // Dimmed backdrop behind dialog card
        int backdrop = Theme.isCurrentThemeDark() ? 0xFF0A0D12 : 0xFFBFC6CF;
        paint.setColor(backdrop);
        canvas.drawRect(0, 0, w, h, paint);

        int dlgBg = colorFor(Theme.key_dialogBackground, defaultWindowBg());
        int dlgTitle = colorFor(Theme.key_dialogTextBlack, defaultPrimaryText());
        int dlgSub = colorFor(Theme.key_dialogTextGray2, defaultSubText());
        int dlgBtn = colorFor(Theme.key_dialogButton, defaultAccent());
        int dlgRed = colorFor(Theme.key_text_RedRegular, 0xFFE53935);
        int dlgInput = colorFor(Theme.key_dialogInputFieldActivated, dlgBtn);

        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.contains("background") && !k.contains("checkbox") && !k.contains("radio") && !k.contains("floating")) dlgBg = ov;
            else if (k.contains("red")) dlgRed = ov;
            else if (k.contains("input")) dlgInput = ov;
            else if (k.contains("button") || k.contains("blue") || k.contains("link") || k.contains("floating") || k.contains("checkbox") || k.contains("radio")) dlgBtn = ov;
            else if (k.contains("gray") || k.contains("hint")) dlgSub = ov;
            else dlgTitle = ov;
        }

        float mx = AndroidUtilities.dp(18);
        float my = AndroidUtilities.dp(10);
        tempRect.set(mx, my, w - mx, h - my);
        paint.setColor(dlgBg);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(14), AndroidUtilities.dp(14), paint);

        boldPaint.setTextSize(AndroidUtilities.dp(14));
        boldPaint.setColor(dlgTitle);
        drawEllipsizedText(canvas, "KronoGram", tempRect.left + AndroidUtilities.dp(16), tempRect.top + AndroidUtilities.dp(24), tempRect.width() - AndroidUtilities.dp(32), boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(dlgSub);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorCatDialogs), tempRect.left + AndroidUtilities.dp(16), tempRect.top + AndroidUtilities.dp(42), tempRect.width() - AndroidUtilities.dp(32), textPaint);

        // Subtle input underline
        paint.setColor(dlgInput);
        canvas.drawRect(tempRect.left + AndroidUtilities.dp(16), tempRect.top + AndroidUtilities.dp(56), tempRect.right - AndroidUtilities.dp(16), tempRect.top + AndroidUtilities.dp(58), paint);

        // Action buttons
        String ok = LocaleController.getString(R.string.OK).toUpperCase(Locale.ROOT);
        String cancel = LocaleController.getString(R.string.Cancel).toUpperCase(Locale.ROOT);
        boldPaint.setTextSize(AndroidUtilities.dp(12));
        float availBtnW = Math.max(AndroidUtilities.dp(60), tempRect.width() - AndroidUtilities.dp(48));
        String okClip = TextUtils.ellipsize(ok, boldPaint, availBtnW * 0.45f, TextUtils.TruncateAt.END).toString();
        float okW = boldPaint.measureText(okClip);
        String cancelClip = TextUtils.ellipsize(cancel, boldPaint, Math.max(AndroidUtilities.dp(24), availBtnW - okW - AndroidUtilities.dp(18)), TextUtils.TruncateAt.END).toString();
        float cancelW = boldPaint.measureText(cancelClip);
        float btnY = tempRect.bottom - AndroidUtilities.dp(14);
        boldPaint.setColor(dlgBtn);
        canvas.drawText(okClip, tempRect.right - AndroidUtilities.dp(16) - okW, btnY, boldPaint);
        boldPaint.setColor(k.contains("red") ? dlgRed : dlgSub);
        canvas.drawText(cancelClip, tempRect.right - AndroidUtilities.dp(34) - okW - cancelW, btnY, boldPaint);
    }

    // 9. MEDIA PLAYER / LOCATION SCENE
    private void drawMediaPlayerScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        if (k.startsWith("location_")) {
            // Stylized clean dark/light map tile preview + glowing location pin
            boolean dark = Theme.isCurrentThemeDark();
            paint.setColor(dark ? 0xFF1A222D : 0xFFE6EEF6);
            canvas.drawRect(0, 0, w, h, paint);
            strokePaint.setStrokeWidth(AndroidUtilities.dp(5));
            strokePaint.setColor(dark ? 0xFF253040 : 0xFFFFFFFF);
            canvas.drawLine(0, h * 0.35f, w, h * 0.65f, strokePaint);
            canvas.drawLine(w * 0.3f, 0, w * 0.55f, h, strokePaint);

            int pinBg = colorFor(Theme.key_location_sendLocationBackground, defaultAccent());
            int pinIcon = colorFor(Theme.key_location_sendLocationIcon, 0xFFFFFFFF);
            if (hasOverride) {
                if (k.contains("icon") || k.contains("text")) pinIcon = activeOverrideColor();
                else pinBg = activeOverrideColor();
            }
            float cx = w * 0.5f;
            float cy = h * 0.48f;
            paint.setColor(ColorUtils.setAlphaComponent(pinBg | 0xFF000000, 0x33));
            canvas.drawCircle(cx, cy, AndroidUtilities.dp(28), paint);
            paint.setColor(pinBg);
            canvas.drawCircle(cx, cy, AndroidUtilities.dp(16), paint);
            paint.setColor(pinIcon);
            canvas.drawCircle(cx, cy, AndroidUtilities.dp(6), paint);
            return;
        }

        int pBg = colorFor(Theme.key_player_background, defaultWindowBg());
        int pTitle = colorFor(Theme.key_player_actionBarTitle, defaultPrimaryText());
        int pSub = colorFor(Theme.key_player_actionBarSubtitle, defaultSubText());
        int pProgBg = colorFor(Theme.key_player_progressBackground, Theme.isCurrentThemeDark() ? 0x33FFFFFF : 0x22000000);
        int pProg = colorFor(Theme.key_player_progress, defaultAccent());
        int pBtn = colorFor(Theme.key_player_buttonActive, defaultAccent());
        int pTime = colorFor(Theme.key_player_time, defaultSubText());

        if (hasOverride) {
            int ov = activeOverrideColor();
            if (k.contains("background") && !k.contains("progress")) pBg = ov;
            else if (k.contains("progressbackground")) pProgBg = ov;
            else if (k.contains("progress")) pProg = ov;
            else if (k.contains("button") || k.contains("icon") || k.contains("items")) pBtn = ov;
            else if (k.contains("subtitle")) pSub = ov;
            else if (k.contains("time")) pTime = ov;
            else if (k.contains("title")) pTitle = ov;
            else pProg = ov;
        }

        paint.setColor(pBg);
        canvas.drawRect(0, 0, w, h, paint);

        float cx = AndroidUtilities.dp(34);
        float cy = h * 0.42f;
        paint.setColor(pBtn);
        canvas.drawCircle(cx, cy, AndroidUtilities.dp(18), paint);
        drawPlayTriangle(canvas, cx + AndroidUtilities.dp(1.5f), cy, AndroidUtilities.dp(7), 0xFFFFFFFF);

        float tx = AndroidUtilities.dp(64);
        float playerMaxW = Math.max(AndroidUtilities.dp(40), w - tx - AndroidUtilities.dp(16));
        boldPaint.setTextSize(AndroidUtilities.dp(14));
        boldPaint.setColor(pTitle);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoPreviewAudio), tx, cy - AndroidUtilities.dp(2), playerMaxW, boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(pSub);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorCatMedia), tx, cy + AndroidUtilities.dp(14), playerMaxW, textPaint);

        // Progress bar
        float barY = h * 0.78f;
        float barL = AndroidUtilities.dp(18);
        float barR = w - AndroidUtilities.dp(56);
        float barH = AndroidUtilities.dp(5);
        paint.setColor(pProgBg);
        canvas.drawRoundRect(barL, barY - barH / 2f, barR, barY + barH / 2f, barH / 2f, barH / 2f, paint);
        paint.setColor(pProg);
        float fillX = barL + (barR - barL) * 0.58f;
        canvas.drawRoundRect(barL, barY - barH / 2f, fillX, barY + barH / 2f, barH / 2f, barH / 2f, paint);
        canvas.drawCircle(fillX, barY, AndroidUtilities.dp(6), paint);

        textPaint.setTextSize(AndroidUtilities.dp(10.5f));
        textPaint.setColor(pTime);
        canvas.drawText("1:42", barR + AndroidUtilities.dp(10), barY + AndroidUtilities.dp(4), textPaint);
    }

    // 10. CALLS & STORIES SCENE
    private void drawCallsStoriesScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        paint.setColor(defaultWindowBg());
        canvas.drawRect(0, 0, w, h, paint);

        if (k.startsWith("stor")) {
            int c1 = colorFor(Theme.key_stories_circle1, 0xFF39C2FF);
            int c2 = colorFor(Theme.key_stories_circle2, 0xFF34D399);
            if (hasOverride) {
                if (k.endsWith("2")) c2 = activeOverrideColor();
                else c1 = activeOverrideColor();
            }
            float cy = h * 0.45f;
            float r = AndroidUtilities.dp(22);
            float[] xs = {w * 0.25f, w * 0.50f, w * 0.75f};
            String[] initials = {"A", "K", "M"};
            if (!storyGradValid || storyGradW != w || storyGradH != h || storyGradC1 != c1 || storyGradC2 != c2) {
                for (int i = 0; i < 3; i++) {
                    storyRingGradients[i] = new LinearGradient(xs[i] - r, cy - r, xs[i] + r, cy + r, c1, c2, Shader.TileMode.CLAMP);
                }
                storyGradW = w;
                storyGradH = h;
                storyGradC1 = c1;
                storyGradC2 = c2;
                storyGradValid = true;
            }
            for (int i = 0; i < 3; i++) {
                strokePaint.setStrokeWidth(AndroidUtilities.dp(2.6f));
                strokePaint.setShader(storyRingGradients[i]);
                canvas.drawCircle(xs[i], cy, r + AndroidUtilities.dp(3.5f), strokePaint);
                strokePaint.setShader(null);
                paint.setColor(colorFor(i == 0 ? Theme.key_avatar_backgroundBlue : (i == 1 ? Theme.key_avatar_backgroundViolet : Theme.key_avatar_backgroundGreen), 0xFF4EA4F6));
                canvas.drawCircle(xs[i], cy, r - AndroidUtilities.dp(1), paint);
                boldPaint.setTextSize(AndroidUtilities.dp(14));
                boldPaint.setColor(0xFFFFFFFF);
                drawCenteredText(canvas, initials[i], xs[i], cy, boldPaint);
            }
            textPaint.setTextSize(AndroidUtilities.dp(11));
            textPaint.setColor(defaultSubText());
            drawCenteredText(canvas, LocaleController.getString(R.string.KronoThemeEditorCatCalls), w / 2f, h * 0.85f, w - AndroidUtilities.dp(24), textPaint);
            return;
        }

        int green = colorFor(Theme.key_calls_callReceivedGreenIcon, 0xFF4CAF50);
        int red = colorFor(Theme.key_calls_callReceivedRedIcon, 0xFFE53935);
        if (hasOverride) {
            if (k.contains("red") || k.contains("decline") || k.contains("missed")) red = activeOverrideColor();
            else green = activeOverrideColor();
        }
        float cy = h * 0.5f;
        paint.setColor(colorFor(Theme.key_avatar_backgroundBlue, 0xFF4EA4F6));
        canvas.drawCircle(AndroidUtilities.dp(36), cy, AndroidUtilities.dp(20), paint);
        boldPaint.setTextSize(AndroidUtilities.dp(14));
        boldPaint.setColor(0xFFFFFFFF);
        drawCenteredText(canvas, "K", AndroidUtilities.dp(36), cy, boldPaint);

        float callTextMaxW = Math.max(AndroidUtilities.dp(40), w - AndroidUtilities.dp(160));
        boldPaint.setTextSize(AndroidUtilities.dp(14));
        boldPaint.setColor(defaultPrimaryText());
        drawEllipsizedText(canvas, "KronoGram", AndroidUtilities.dp(68), cy - AndroidUtilities.dp(2), callTextMaxW, boldPaint);
        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(defaultSubText());
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoPreviewVideoMeta), AndroidUtilities.dp(68), cy + AndroidUtilities.dp(14), callTextMaxW, textPaint);

        paint.setColor(green);
        canvas.drawCircle(w - AndroidUtilities.dp(68), cy, AndroidUtilities.dp(16), paint);
        drawSingleCheck(canvas, w - AndroidUtilities.dp(68), cy, 0xFFFFFFFF);

        paint.setColor(red);
        canvas.drawCircle(w - AndroidUtilities.dp(28), cy, AndroidUtilities.dp(16), paint);
        strokePaint.setStrokeWidth(AndroidUtilities.dp(2));
        strokePaint.setColor(0xFFFFFFFF);
        canvas.drawLine(w - AndroidUtilities.dp(33), cy - AndroidUtilities.dp(5), w - AndroidUtilities.dp(23), cy + AndroidUtilities.dp(5), strokePaint);
        canvas.drawLine(w - AndroidUtilities.dp(23), cy - AndroidUtilities.dp(5), w - AndroidUtilities.dp(33), cy + AndroidUtilities.dp(5), strokePaint);
    }

    // 11. ACCENT HARMONY PREVIEW (shows top bar + bubble + switch + button harmonizing together!)
    private void drawAccentHarmonyScene(Canvas canvas, int w, int h) {
        int accent = activeOverrideColor() | 0xFF000000;
        boolean dark = Theme.isCurrentThemeDark();
        int bubble = dark ? ColorUtils.blendARGB(accent, 0xFF1A1D21, 0.35f) : ColorUtils.blendARGB(accent, 0xFFFFFFFF, 0.78f);
        int accentText = ColorUtils.calculateLuminance(accent) > 0.55 ? 0xFF111111 : 0xFFFFFFFF;
        int bubbleText = ColorUtils.calculateLuminance(bubble) > 0.55 ? 0xFF111111 : 0xFFFFFFFF;

        float barH = AndroidUtilities.dp(34);
        paint.setColor(accent);
        canvas.drawRect(0, 0, w, barH, paint);
        boldPaint.setTextSize(AndroidUtilities.dp(13));
        boldPaint.setColor(accentText);
        drawEllipsizedText(canvas, "KronoGram", AndroidUtilities.dp(14), AndroidUtilities.dp(22), w - AndroidUtilities.dp(28), boldPaint);

        drawSubtleChatBackdrop(canvas, 0, barH, w, h);

        // Outgoing harmonized bubble
        float bw = Math.min(w * 0.58f, AndroidUtilities.dp(200));
        float bh = AndroidUtilities.dp(30);
        tempRect.set(w - AndroidUtilities.dp(14) - bw, barH + AndroidUtilities.dp(10), w - AndroidUtilities.dp(14), barH + AndroidUtilities.dp(10) + bh);
        paint.setColor(bubble);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);
        textPaint.setTextSize(AndroidUtilities.dp(11.5f));
        textPaint.setColor(bubbleText);
        drawEllipsizedText(canvas, LocaleController.getString(R.string.KronoThemeEditorPreviewOutgoing), tempRect.left + AndroidUtilities.dp(10), tempRect.centerY() + AndroidUtilities.dp(4), bw - AndroidUtilities.dp(20), textPaint);

        // Bottom control row: switch + CTA button
        float botY = h - AndroidUtilities.dp(22);
        float swW = AndroidUtilities.dp(36);
        float swH = AndroidUtilities.dp(20);
        tempRect.set(AndroidUtilities.dp(14), botY - swH / 2f, AndroidUtilities.dp(14) + swW, botY + swH / 2f);
        paint.setColor(ColorUtils.setAlphaComponent(accent, 0x77));
        canvas.drawRoundRect(tempRect, swH / 2f, swH / 2f, paint);
        paint.setColor(accent);
        canvas.drawCircle(tempRect.right - swH / 2f, botY, AndroidUtilities.dp(9), paint);

        float btnW = Math.min(AndroidUtilities.dp(112), Math.max(AndroidUtilities.dp(72), w - swW - AndroidUtilities.dp(44)));
        float btnH = AndroidUtilities.dp(26);
        tempRect.set(w - AndroidUtilities.dp(14) - btnW, botY - btnH / 2f, w - AndroidUtilities.dp(14), botY + btnH / 2f);
        paint.setColor(accent);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(13), AndroidUtilities.dp(13), paint);
        boldPaint.setTextSize(AndroidUtilities.dp(11));
        boldPaint.setColor(accentText);
        drawCenteredText(canvas, LocaleController.getString(R.string.KronoThemeEditorApply), tempRect.centerX(), tempRect.centerY(), btnW - AndroidUtilities.dp(14), boldPaint);
    }

    // 12. SMART GENERIC FALLBACK SCENE (infers role from raw key name)
    private void drawGenericKeyScene(Canvas canvas, int w, int h) {
        String k = overrideRawName.toLowerCase(Locale.ROOT);
        int ov = hasOverride ? activeOverrideColor() : defaultAccent();
        int cardBg = defaultWindowBg();
        int grayBg = defaultWindowGray();
        int textCol = defaultPrimaryText();
        int subCol = defaultSubText();
        int iconCol = defaultAccent();
        int divCol = defaultDivider();
        int pillBg = defaultAccent();

        boolean isBgRole = k.contains("background") || k.contains("surface") || k.contains("card");
        boolean isTextRole = k.contains("text") || k.contains("title") || k.contains("hint") || k.contains("link");
        boolean isDividerRole = k.contains("divider") || k.contains("line") || k.contains("shadow") || k.contains("border");
        boolean isIconRole = k.contains("icon") || k.contains("check") || k.contains("arrow");

        if (isBgRole) cardBg = ov;
        else if (isTextRole) textCol = ov;
        else if (isDividerRole) divCol = ov;
        else if (isIconRole) iconCol = ov;
        else pillBg = ov;

        paint.setColor(grayBg);
        canvas.drawRect(0, 0, w, h, paint);

        float m = AndroidUtilities.dp(12);
        tempRect.set(m, m, w - m, h - m);
        paint.setColor(cardBg);
        canvas.drawRoundRect(tempRect, AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);

        float cy = tempRect.centerY();
        paint.setColor(isIconRole ? ColorUtils.setAlphaComponent(iconCol | 0xFF000000, 0x26) : pillBg);
        canvas.drawCircle(tempRect.left + AndroidUtilities.dp(28), cy, AndroidUtilities.dp(18), paint);
        paint.setColor(isIconRole ? iconCol : (ColorUtils.calculateLuminance(pillBg | 0xFF000000) > 0.55 ? 0xFF111111 : 0xFFFFFFFF));
        canvas.drawCircle(tempRect.left + AndroidUtilities.dp(28), cy, AndroidUtilities.dp(7), paint);

        boldPaint.setTextSize(AndroidUtilities.dp(13.5f));
        boldPaint.setColor(textCol);
        drawEllipsizedText(canvas, "KronoGram", tempRect.left + AndroidUtilities.dp(56), cy - AndroidUtilities.dp(3), tempRect.width() - AndroidUtilities.dp(72), boldPaint);

        textPaint.setTextSize(AndroidUtilities.dp(11));
        textPaint.setColor(isTextRole ? ColorUtils.setAlphaComponent(textCol | 0xFF000000, 0xBB) : subCol);
        String sub = TextUtils.isEmpty(overrideRawName) ? LocaleController.getString(R.string.KronoThemeEditorPreviewTitle) : overrideRawName;
        String subClip = TextUtils.ellipsize(sub, textPaint, tempRect.width() - AndroidUtilities.dp(72), TextUtils.TruncateAt.END).toString();
        canvas.drawText(subClip, tempRect.left + AndroidUtilities.dp(56), cy + AndroidUtilities.dp(13), textPaint);

        paint.setColor(divCol);
        canvas.drawRect(tempRect.left + AndroidUtilities.dp(16), tempRect.bottom - AndroidUtilities.dp(12),
                tempRect.right - AndroidUtilities.dp(16), tempRect.bottom - AndroidUtilities.dp(10), paint);
    }

    // --- Vector Micro-Glyph Helpers ---

    private void drawEllipsizedText(Canvas canvas, String text, float x, float y, float maxWidth, TextPaint p) {
        if (TextUtils.isEmpty(text) || maxWidth <= 0) {
            return;
        }
        CharSequence clipped = TextUtils.ellipsize(text, p, maxWidth, TextUtils.TruncateAt.END);
        canvas.drawText(clipped, 0, clipped.length(), x, y, p);
    }

    private void drawCenteredText(Canvas canvas, String text, float cx, float cy, Paint p) {
        drawCenteredText(canvas, text, cx, cy, -1f, p);
    }

    private void drawCenteredText(Canvas canvas, String text, float cx, float cy, float maxWidth, Paint p) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        String drawStr = text;
        if (maxWidth > 0 && p instanceof TextPaint) {
            drawStr = TextUtils.ellipsize(text, (TextPaint) p, maxWidth, TextUtils.TruncateAt.END).toString();
        }
        float tw = p.measureText(drawStr);
        float baseline = cy - (p.descent() + p.ascent()) / 2f;
        canvas.drawText(drawStr, cx - tw / 2f, baseline, p);
    }

    private void drawBackArrow(Canvas canvas, float cx, float cy, float size, int color) {
        strokePaint.setStrokeWidth(AndroidUtilities.dp(1.8f));
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(color);
        canvas.drawLine(cx - size, cy, cx + size, cy, strokePaint);
        canvas.drawLine(cx - size, cy, cx - size * 0.1f, cy - size * 0.85f, strokePaint);
        canvas.drawLine(cx - size, cy, cx - size * 0.1f, cy + size * 0.85f, strokePaint);
    }

    private void drawPlayTriangle(Canvas canvas, float cx, float cy, float r, int color) {
        iconPath.reset();
        iconPath.moveTo(cx - r * 0.65f, cy - r * 0.85f);
        iconPath.lineTo(cx + r * 0.95f, cy);
        iconPath.lineTo(cx - r * 0.65f, cy + r * 0.85f);
        iconPath.close();
        paint.setColor(color);
        canvas.drawPath(iconPath, paint);
    }

    private void drawSingleCheck(Canvas canvas, float cx, float cy, int color) {
        strokePaint.setStrokeWidth(AndroidUtilities.dp(2));
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(color);
        float d = AndroidUtilities.dp(4.5f);
        canvas.drawLine(cx - d, cy, cx - d * 0.2f, cy + d * 0.75f, strokePaint);
        canvas.drawLine(cx - d * 0.2f, cy + d * 0.75f, cx + d, cy - d * 0.75f, strokePaint);
    }

    private void drawDoubleCheck(Canvas canvas, float cx, float cy, int color) {
        strokePaint.setStrokeWidth(AndroidUtilities.dp(1.4f));
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(color);
        float d = AndroidUtilities.dp(3.2f);
        // First check
        canvas.drawLine(cx - d * 1.4f, cy, cx - d * 0.7f, cy + d * 0.75f, strokePaint);
        canvas.drawLine(cx - d * 0.7f, cy + d * 0.75f, cx + d * 0.4f, cy - d * 0.85f, strokePaint);
        // Second check
        canvas.drawLine(cx + d * 0.1f, cy + d * 0.75f, cx + d * 1.3f, cy - d * 0.85f, strokePaint);
    }

    private void drawFolderGlyph(Canvas canvas, float cx, float cy, float size, int color) {
        float halfW = size * 0.55f;
        float halfH = size * 0.42f;
        iconPath.reset();
        iconPath.moveTo(cx - halfW, cy - halfH);
        iconPath.lineTo(cx - halfW * 0.15f, cy - halfH);
        iconPath.lineTo(cx + halfW * 0.05f, cy - halfH * 0.55f);
        iconPath.lineTo(cx + halfW, cy - halfH * 0.55f);
        iconPath.lineTo(cx + halfW, cy + halfH);
        iconPath.lineTo(cx - halfW, cy + halfH);
        iconPath.close();
        paint.setColor(color);
        canvas.drawPath(iconPath, paint);
    }
}
