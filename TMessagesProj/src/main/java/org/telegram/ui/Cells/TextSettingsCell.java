/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Cells;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.Layout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.KronoConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieImageView;

import java.util.ArrayList;

public class TextSettingsCell extends FrameLayout {

    private Theme.ResourcesProvider resourcesProvider;
    private TextView textView;
    private AnimatedTextView valueTextView;
    private ImageView imageView;
    private boolean imageViewIsColorful;
    private BackupImageView valueBackupImageView;
    private ImageView valueImageView;
    public boolean needDivider;
    private boolean canDisable;
    private boolean drawLoading;
    private int padding;

    private boolean incrementLoadingProgress;
    private float loadingProgress;
    private float drawLoadingProgress;
    private int loadingSize;
    private boolean measureDelay;
    private int changeProgressStartDelay;

    private boolean stackedTwoLines;
    private boolean stackedValueMultiline;
    private TextView stackedValueTextView;
    private int stackedLeftOffset;
    private int stackedRightOffset;
    private TextPaint valueMeasurePaint;

    Paint paint;

    public TextSettingsCell(Context context) {
        this(context, 21);
    }

    public TextSettingsCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        this(context, 21, resourcesProvider);
    }

    public TextSettingsCell(Context context, int padding) {
        this(context, padding, null);
    }

    public TextSettingsCell(Context context, int padding, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.padding = padding;

        textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        textView.setLines(1);
        textView.setMaxLines(1);
        textView.setSingleLine(true);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, padding, 0, padding, 0));

        valueTextView = new AnimatedTextView(context, true, true, !LocaleController.isRTL);
        valueTextView.setAnimationProperties(.55f, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
        valueTextView.setTextSize(AndroidUtilities.dp(16));
        valueTextView.setGravity((LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
        ThemeBind.textColor(valueTextView, Theme.key_windowBackgroundWhiteValueText, resourcesProvider);
        addView(valueTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP, padding - 4, 0, padding - 4, 0));

        stackedValueTextView = new TextView(context);
        stackedValueTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        stackedValueTextView.setMaxLines(3);
        stackedValueTextView.setEllipsize(TextUtils.TruncateAt.END);
        stackedValueTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
        stackedValueTextView.setVisibility(GONE);
        ThemeBind.textColor(stackedValueTextView, Theme.key_windowBackgroundWhiteValueText, resourcesProvider);
        addView(stackedValueTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, padding, 0, padding, 0));

        imageView = new RLottieImageView(context);
        imageView.setScaleType(ImageView.ScaleType.CENTER);
        ThemeBind.colorFilter(imageView, Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        imageView.setVisibility(GONE);
        addView(imageView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL, 16, 0, 16, 0));

        valueImageView = new ImageView(context);
        valueImageView.setScaleType(ImageView.ScaleType.CENTER);
        valueImageView.setVisibility(INVISIBLE);
        ThemeBind.colorFilter(valueImageView, Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        addView(valueImageView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL, padding, 0, padding, 0));
    }

    public ImageView getValueImageView() {
        return valueImageView;
    }

    private boolean betterLayout = BuildVars.DEBUG_PRIVATE_VERSION;
    public void setBetterLayout(boolean betterLayout) {
        // I might break something with this, gonna need to further test
        this.betterLayout = betterLayout;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int measuredWidth = MeasureSpec.getSize(widthMeasureSpec);
        int baseHeight = AndroidUtilities.dp(50) + (needDivider ? 1 : 0);

        int contentWidth = measuredWidth - getPaddingLeft() - getPaddingRight();
        int titleLeft = imageView.getVisibility() == VISIBLE ? AndroidUtilities.dp(58) : AndroidUtilities.dp(padding);
        int valueRight = AndroidUtilities.dp(padding - 4);
        int availableWidth = Math.max(0, contentWidth - AndroidUtilities.dp(34));
        int width = betterLayout ? availableWidth : availableWidth / 2;

        if (valueImageView.getVisibility() == VISIBLE) {
            valueImageView.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(baseHeight, MeasureSpec.EXACTLY));
            valueRight += valueImageView.getMeasuredWidth() + AndroidUtilities.dp(8);
        }

        if (imageView.getVisibility() == VISIBLE) {
            if (imageViewIsColorful) {
                imageView.measure(MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(28), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(28), MeasureSpec.EXACTLY));
            } else {
                imageView.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(baseHeight, MeasureSpec.AT_MOST));
            }
            if (betterLayout) width -= imageView.getMeasuredWidth() + AndroidUtilities.dp(8);
        }

        if (valueBackupImageView != null && valueBackupImageView.getVisibility() == VISIBLE) {
            valueBackupImageView.measure(MeasureSpec.makeMeasureSpec(valueBackupImageView.getLayoutParams().height, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(valueBackupImageView.getLayoutParams().width, MeasureSpec.EXACTLY));
            valueRight += valueBackupImageView.getMeasuredWidth() + AndroidUtilities.dp(8);
            if (betterLayout) width -= valueBackupImageView.getMeasuredWidth() + AndroidUtilities.dp(8);
        }

        int usableOneLineWidth = Math.max(0, contentWidth - titleLeft - valueRight);
        stackedLeftOffset = titleLeft;
        stackedRightOffset = valueRight;

        if (valueTextView.getVisibility() == VISIBLE) {
            CharSequence valueText = valueTextView.getText();
            int naturalValueOneLineW = 0;
            if (!TextUtils.isEmpty(valueText)) {
                if (valueMeasurePaint == null) {
                    valueMeasurePaint = new TextPaint();
                }
                valueMeasurePaint.set(valueTextView.getPaint());
                valueMeasurePaint.setTextSize(AndroidUtilities.dp(16));
                naturalValueOneLineW = (int) Math.ceil(Layout.getDesiredWidth(valueText, valueMeasurePaint));
            }

            CharSequence titleText = textView.getText();
            int naturalTitleW = TextUtils.isEmpty(titleText) ? 0 : (int) Math.ceil(Layout.getDesiredWidth(titleText, textView.getPaint()));
            boolean fitsOneLine = naturalTitleW + AndroidUtilities.dp(12) + naturalValueOneLineW <= usableOneLineWidth;

            if (fitsOneLine) {
                stackedTwoLines = false;
                stackedValueMultiline = false;
                if (stackedValueTextView.getVisibility() != GONE) {
                    stackedValueTextView.setVisibility(GONE);
                }
                if (textView.getMaxLines() != 1) {
                    textView.setSingleLine(true);
                    textView.setMaxLines(1);
                    textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                }
                valueTextView.getDrawable().setOverrideFullWidth(usableOneLineWidth);
                valueTextView.setTextSize(AndroidUtilities.dp(16));
                valueTextView.setGravity((LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
                valueTextView.measure(MeasureSpec.makeMeasureSpec(usableOneLineWidth, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(baseHeight, MeasureSpec.EXACTLY));

                if (valueImageView.getVisibility() == VISIBLE) {
                    MarginLayoutParams params = (MarginLayoutParams) valueImageView.getLayoutParams();
                    if (LocaleController.isRTL) {
                        params.leftMargin = AndroidUtilities.dp(padding + 4) + valueTextView.getMeasuredWidth();
                    } else {
                        params.rightMargin = AndroidUtilities.dp(padding + 4) + valueTextView.getMeasuredWidth();
                    }
                }
                int textW = Math.max(0, usableOneLineWidth - valueTextView.getMeasuredWidth() - AndroidUtilities.dp(8));
                textView.measure(MeasureSpec.makeMeasureSpec(textW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(baseHeight, MeasureSpec.EXACTLY));
                setMeasuredDimension(measuredWidth, baseHeight);
            } else {
                stackedTwoLines = true;
                int stackRight = Math.max(AndroidUtilities.dp(padding), valueRight);
                int stackWidth = Math.max(0, contentWidth - titleLeft - stackRight);
                if (textView.getMaxLines() != 3) {
                    textView.setSingleLine(false);
                    textView.setMaxLines(3);
                    textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
                }
                textView.measure(MeasureSpec.makeMeasureSpec(stackWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));

                if (valueMeasurePaint == null) {
                    valueMeasurePaint = new TextPaint();
                }
                valueMeasurePaint.set(stackedValueTextView.getPaint());
                valueMeasurePaint.setTextSize(AndroidUtilities.dp(14));
                int naturalValue14W = TextUtils.isEmpty(valueText) ? 0 : (int) Math.ceil(Layout.getDesiredWidth(valueText, valueMeasurePaint));

                if (naturalValue14W > stackWidth && stackWidth > 0) {
                    stackedValueMultiline = true;
                    stackedValueTextView.setText(valueText);
                    stackedValueTextView.setTextColor(valueTextView.getTextColor());
                    stackedValueTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
                    if (stackedValueTextView.getVisibility() != VISIBLE) {
                        stackedValueTextView.setVisibility(VISIBLE);
                    }
                    stackedValueTextView.measure(MeasureSpec.makeMeasureSpec(stackWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                    valueTextView.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY));
                    int stackedHeight = Math.max(AndroidUtilities.dp(64), AndroidUtilities.dp(22) + textView.getMeasuredHeight() + stackedValueTextView.getMeasuredHeight()) + (needDivider ? 1 : 0);
                    setMeasuredDimension(measuredWidth, stackedHeight);
                } else {
                    stackedValueMultiline = false;
                    if (stackedValueTextView.getVisibility() != GONE) {
                        stackedValueTextView.setVisibility(GONE);
                    }
                    valueTextView.getDrawable().setOverrideFullWidth(stackWidth);
                    valueTextView.setTextSize(AndroidUtilities.dp(14));
                    valueTextView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                    valueTextView.measure(MeasureSpec.makeMeasureSpec(stackWidth, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(24), MeasureSpec.EXACTLY));
                    int stackedHeight = Math.max(AndroidUtilities.dp(64), AndroidUtilities.dp(20) + textView.getMeasuredHeight() + valueTextView.getMeasuredHeight()) + (needDivider ? 1 : 0);
                    setMeasuredDimension(measuredWidth, stackedHeight);
                }
            }
        } else {
            stackedTwoLines = false;
            stackedValueMultiline = false;
            if (stackedValueTextView.getVisibility() != GONE) {
                stackedValueTextView.setVisibility(GONE);
            }
            int textW = Math.max(0, contentWidth - titleLeft - AndroidUtilities.dp(padding));
            CharSequence titleText = textView.getText();
            int naturalTitleW = TextUtils.isEmpty(titleText) ? 0 : (int) Math.ceil(Layout.getDesiredWidth(titleText, textView.getPaint()));
            if (naturalTitleW > textW && textW > 0) {
                if (textView.getMaxLines() != 5) {
                    textView.setSingleLine(false);
                    textView.setMaxLines(5);
                    textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                }
                textView.measure(MeasureSpec.makeMeasureSpec(textW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                int wrappedHeight = Math.max(baseHeight, textView.getMeasuredHeight() + AndroidUtilities.dp(20) + (needDivider ? 1 : 0));
                textView.measure(MeasureSpec.makeMeasureSpec(textW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(wrappedHeight - (needDivider ? 1 : 0), MeasureSpec.EXACTLY));
                setMeasuredDimension(measuredWidth, wrappedHeight);
            } else {
                if (textView.getMaxLines() != 1) {
                    textView.setSingleLine(true);
                    textView.setMaxLines(1);
                    textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                }
                textView.measure(MeasureSpec.makeMeasureSpec(textW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(baseHeight, MeasureSpec.EXACTLY));
                setMeasuredDimension(measuredWidth, baseHeight);
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (stackedTwoLines && valueTextView.getVisibility() == VISIBLE) {
            View activeValueView = stackedValueMultiline ? stackedValueTextView : valueTextView;
            int totalContentH = textView.getMeasuredHeight() + AndroidUtilities.dp(2) + activeValueView.getMeasuredHeight();
            int startY = Math.max(AndroidUtilities.dp(8), (getMeasuredHeight() - (needDivider ? 1 : 0) - totalContentH) / 2);
            int titleW = textView.getMeasuredWidth();
            int valueW = activeValueView.getMeasuredWidth();
            int titleL = LocaleController.isRTL
                    ? (getMeasuredWidth() - getPaddingRight() - stackedLeftOffset - titleW)
                    : (getPaddingLeft() + stackedLeftOffset);
            int valueL = LocaleController.isRTL
                    ? (getMeasuredWidth() - getPaddingRight() - stackedLeftOffset - valueW)
                    : (getPaddingLeft() + stackedLeftOffset);
            textView.layout(titleL, startY, titleL + titleW, startY + textView.getMeasuredHeight());
            int valueTop = startY + textView.getMeasuredHeight() + AndroidUtilities.dp(2);
            if (stackedValueMultiline) {
                valueTextView.layout(0, 0, 0, 0);
                stackedValueTextView.layout(valueL, valueTop, valueL + valueW, valueTop + stackedValueTextView.getMeasuredHeight());
            } else {
                valueTextView.layout(valueL, valueTop, valueL + valueW, valueTop + valueTextView.getMeasuredHeight());
            }
        }
        if (measureDelay && getParent() != null) {
            changeProgressStartDelay = (int) ((getTop() / (float) ((View) getParent()).getMeasuredHeight()) * 150f);
        }
    }

    public TextView getTextView() {
        return textView;
    }

    public void setCanDisable(boolean value) {
        canDisable = value;
    }

    public AnimatedTextView getValueTextView() {
        return valueTextView;
    }

    public void setTextColor(int color) {
        ThemeBind.clear(textView); // custom color from the caller: no longer follows the theme key
        textView.setTextColor(color);
    }

    public void setTextValueColor(int color) {
        ThemeBind.clear(valueTextView); // custom color from the caller: no longer follows the theme key
        ThemeBind.clear(stackedValueTextView);
        valueTextView.setTextColor(color);
        stackedValueTextView.setTextColor(color);
    }

    public void setText(CharSequence text, boolean divider) {
        textView.setText(text);
        valueTextView.setVisibility(INVISIBLE);
        stackedValueTextView.setVisibility(GONE);
        valueImageView.setVisibility(INVISIBLE);
        needDivider = divider;
        setWillNotDraw(!divider);
        requestLayout();
    }

    public void setTextAndValue(CharSequence text, CharSequence value, boolean divider) {
        setTextAndValue(text, value, false, divider);
    }

    public void setTextAndValue(CharSequence text, CharSequence value, boolean animated, boolean divider) {
        textView.setText(text);
        valueImageView.setVisibility(INVISIBLE);
        if (value != null) {
            valueTextView.setText(value, animated);
            valueTextView.setVisibility(VISIBLE);
        } else {
            valueTextView.setVisibility(INVISIBLE);
            stackedValueTextView.setVisibility(GONE);
        }
        needDivider = divider;
        setWillNotDraw(!divider);
        requestLayout();
    }

    public void setTextAndIcon(CharSequence text, int resId, boolean divider) {
        textView.setText(text);
        valueTextView.setVisibility(INVISIBLE);
        stackedValueTextView.setVisibility(GONE);
        if (resId != 0) {
            valueImageView.setVisibility(VISIBLE);
            valueImageView.setImageResource(resId);
        } else {
            valueImageView.setVisibility(INVISIBLE);
        }
        needDivider = divider;
        setWillNotDraw(!divider);
        requestLayout();
    }

    public void setValue(CharSequence value, boolean animated) {
        valueTextView.setText(value, animated);
        requestLayout();
    }

    public void setIcon(int resId) {
        MarginLayoutParams params = (MarginLayoutParams) textView.getLayoutParams();
        imageViewIsColorful = false;
        if (resId == 0) {
            imageView.setVisibility(GONE);
            if (LocaleController.isRTL) {
                params.rightMargin = AndroidUtilities.dp(this.padding);
            } else {
                params.leftMargin = AndroidUtilities.dp(this.padding);
            }
        } else {
            imageView.setImageResource(resId);
            ThemeBind.colorFilter(imageView, Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider, PorterDuff.Mode.MULTIPLY);
            imageView.setBackground(null);
            imageView.setVisibility(VISIBLE);
            if (LocaleController.isRTL) {
                params.rightMargin = AndroidUtilities.dp(58);
            } else {
                params.leftMargin = AndroidUtilities.dp(58);
            }
        }
    }

    public void setIconAndTextColors(int iconColorKey, int textColorKey) {
        if (iconColorKey != 0) {
            ThemeBind.colorFilter(imageView, iconColorKey, resourcesProvider, PorterDuff.Mode.MULTIPLY);
        }
        if (textColorKey != 0) {
            ThemeBind.textColor(textView, textColorKey, resourcesProvider);
        }
    }

    public void setColorfulIcon(int resId, int color) {
        MarginLayoutParams params = (MarginLayoutParams) textView.getLayoutParams();
        imageViewIsColorful = true;
        if (resId == 0) {
            imageView.setVisibility(GONE);
            if (LocaleController.isRTL) {
                params.rightMargin = AndroidUtilities.dp(this.padding);
            } else {
                params.leftMargin = AndroidUtilities.dp(this.padding);
            }
        } else {
            imageView.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(8), color));
            imageView.setImageResource(resId);
            imageView.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.MULTIPLY));
            imageView.setVisibility(VISIBLE);
            if (LocaleController.isRTL) {
                params.rightMargin = AndroidUtilities.dp(58);
            } else {
                params.leftMargin = AndroidUtilities.dp(58);
            }
        }
    }

    public void setEnabled(boolean value, ArrayList<Animator> animators) {
        setEnabled(value);
        if (animators != null) {
            animators.add(ObjectAnimator.ofFloat(textView, "alpha", value ? 1.0f : 0.5f));
            if (valueTextView.getVisibility() == VISIBLE) {
                animators.add(ObjectAnimator.ofFloat(valueTextView, "alpha", value ? 1.0f : 0.5f));
                animators.add(ObjectAnimator.ofFloat(stackedValueTextView, "alpha", value ? 1.0f : 0.5f));
            }
            if (valueImageView.getVisibility() == VISIBLE) {
                animators.add(ObjectAnimator.ofFloat(valueImageView, "alpha", value ? 1.0f : 0.5f));
            }
        } else {
            textView.setAlpha(value ? 1.0f : 0.5f);
            if (valueTextView.getVisibility() == VISIBLE) {
                valueTextView.setAlpha(value ? 1.0f : 0.5f);
                stackedValueTextView.setAlpha(value ? 1.0f : 0.5f);
            }
            if (valueImageView.getVisibility() == VISIBLE) {
                valueImageView.setAlpha(value ? 1.0f : 0.5f);
            }
        }
    }

    @Override
    public void setEnabled(boolean value) {
        super.setEnabled(value);
        textView.setAlpha(value || !canDisable ? 1.0f : 0.5f);
        if (valueTextView.getVisibility() == VISIBLE) {
            valueTextView.setAlpha(value || !canDisable ? 1.0f : 0.5f);
            stackedValueTextView.setAlpha(value || !canDisable ? 1.0f : 0.5f);
        }
        if (valueImageView.getVisibility() == VISIBLE) {
            valueImageView.setAlpha(value || !canDisable ? 1.0f : 0.5f);
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (drawLoading || drawLoadingProgress != 0) {
            if (paint == null) {
                paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setColor(Theme.getColor(Theme.key_dialogSearchBackground, resourcesProvider));
            }
            //LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT;
            if (incrementLoadingProgress) {
                loadingProgress += 16 / 1000f;
                if (loadingProgress > 1f) {
                    loadingProgress = 1f;
                    incrementLoadingProgress = false;
                }
            } else {
                loadingProgress -= 16 / 1000f;
                if (loadingProgress < 0) {
                    loadingProgress = 0;
                    incrementLoadingProgress = true;
                }
            }

            if (changeProgressStartDelay > 0) {
                changeProgressStartDelay -= 15;
            } else if (drawLoading && drawLoadingProgress != 1f) {
                drawLoadingProgress += 16 / 150f;
                if (drawLoadingProgress > 1f) {
                    drawLoadingProgress = 1f;
                }
            } else if (!drawLoading && drawLoadingProgress != 0) {
                drawLoadingProgress -= 16 / 150f;
                if (drawLoadingProgress < 0) {
                    drawLoadingProgress = 0;
                }
            }

            float alpha = (0.6f + 0.4f * loadingProgress) * drawLoadingProgress;
            paint.setAlpha((int) (255 * alpha));
            int cy = getMeasuredHeight() >> 1;
            AndroidUtilities.rectTmp.set(getMeasuredWidth() - AndroidUtilities.dp(padding) - AndroidUtilities.dp(loadingSize), cy - AndroidUtilities.dp(3), getMeasuredWidth() - AndroidUtilities.dp(padding), cy + AndroidUtilities.dp(3));
            if (LocaleController.isRTL) {
                AndroidUtilities.rectTmp.left = getMeasuredWidth() - AndroidUtilities.rectTmp.left;
                AndroidUtilities.rectTmp.right = getMeasuredWidth() - AndroidUtilities.rectTmp.right;
            }
            canvas.drawRoundRect(AndroidUtilities.rectTmp, AndroidUtilities.dp(3), AndroidUtilities.dp(3), paint);
            invalidate();
        }
        valueTextView.setAlpha(stackedValueMultiline ? 0f : (1f - drawLoadingProgress));
        if (stackedValueMultiline) {
            stackedValueTextView.setAlpha(1f - drawLoadingProgress);
            if (stackedValueTextView.getCurrentTextColor() != valueTextView.getTextColor()) {
                stackedValueTextView.setTextColor(valueTextView.getTextColor());
            }
        }
        super.dispatchDraw(canvas);

        if (needDivider) {
            if (KronoConfig.isTelegramXStyle()) {
                canvas.drawLine(0, getMeasuredHeight() - 1, getMeasuredWidth(), getMeasuredHeight() - 1, Theme.dividerPaint);
            } else if (KronoConfig.isMaterialYouStyle()) {
                int startInset = AndroidUtilities.dp(imageView.getVisibility() == View.VISIBLE ? 58 : 20);
                int endInset = AndroidUtilities.dp(20);
                canvas.drawLine(LocaleController.isRTL ? endInset : startInset, getMeasuredHeight() - 1, getMeasuredWidth() - (LocaleController.isRTL ? startInset : endInset), getMeasuredHeight() - 1, Theme.dividerPaint);
            } else {
                int offset = AndroidUtilities.dp(imageView.getVisibility() == View.VISIBLE ? 60 : 20);
                canvas.drawLine(LocaleController.isRTL ? 0 : offset, getMeasuredHeight() - 1, getMeasuredWidth() - (LocaleController.isRTL ? offset : 0), getMeasuredHeight() - 1, Theme.dividerPaint);
            }
        }
    }


    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setText(textView.getText() + (valueTextView != null && valueTextView.getVisibility() == View.VISIBLE ? "\n" + valueTextView.getText() : ""));
        info.setEnabled(isEnabled());
    }

    public void setDrawLoading(boolean drawLoading, int size, boolean animated) {
        this.drawLoading = drawLoading;
        this.loadingSize = size;

        if (!animated) {
            drawLoadingProgress = drawLoading ? 1f : 0f;
        } else {
            measureDelay = true;
        }
        invalidate();
    }

    public BackupImageView getValueBackupImageView() {
        if (valueBackupImageView == null) {
            valueBackupImageView = new BackupImageView(getContext());
            addView(valueBackupImageView, LayoutHelper.createFrame(24, 24, (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL, padding - 4, 0, padding - 4, 0));
        }
        return valueBackupImageView;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (valueBackupImageView != null && valueBackupImageView.getImageReceiver() != null && valueBackupImageView.getImageReceiver().getDrawable() instanceof AnimatedEmojiDrawable) {
            ((AnimatedEmojiDrawable) valueBackupImageView.getImageReceiver().getDrawable()).removeView(this);
        }
    }

    public void updateRTL() {
        textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        removeView(textView);
        addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, padding, 0, padding, 0));

        valueTextView.setGravity((LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
        removeView(valueTextView);
        addView(valueTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP, padding, 0, padding, 0));

        removeView(imageView);
        addView(imageView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL, 21, 0, 21, 0));

        removeView(valueImageView);
        addView(valueImageView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL, padding, 0, padding, 0));
    }
}
