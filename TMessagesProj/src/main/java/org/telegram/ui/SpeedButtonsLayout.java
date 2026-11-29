package org.telegram.ui;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

public class SpeedButtonsLayout extends LinearLayout {

    ActionBarMenuSubItem[] speedItems = new ActionBarMenuSubItem[5];
    private final LinearLayout compactRow;
    private final TextView[] compactButtons = new TextView[4];
    private static final float[] COMPACT_SPEEDS = new float[]{0.5f, 1.0f, 1.5f, 2.0f};
    private static final String[] COMPACT_LABELS = new String[]{"0.5x", "1x", "1.5x", "2x"};
    private boolean compactMode;
    private int lastCompactActiveIndex = -2;

    public SpeedButtonsLayout(Context context, Callback callback) {
        super(context);
        setOrientation(VERTICAL);

        ActionBarMenuSubItem item = ActionBarMenuItem.addItem(this, R.drawable.msg_speed_0_2, LocaleController.getString(R.string.SpeedVerySlow), false, null);
        item.setColors(0xfffafafa, 0xfffafafa);
        item.setOnClickListener((view) -> {
            callback.onSpeedSelected(0.2f, true, true);
        });
        item.setSelectorColor(0x0fffffff);
        speedItems[0] = item;

        item = ActionBarMenuItem.addItem(this, R.drawable.msg_speed_slow, LocaleController.getString(R.string.SpeedSlow), false, null);
        item.setColors(0xfffafafa, 0xfffafafa);
        item.setOnClickListener((view) -> {
            callback.onSpeedSelected(0.5f, true, true);
        });
        item.setSelectorColor(0x0fffffff);
        speedItems[1] = item;

        item = ActionBarMenuItem.addItem(this, R.drawable.msg_speed_normal, LocaleController.getString(R.string.SpeedNormal), false, null);
        item.setColors(0xfffafafa, 0xfffafafa);
        item.setOnClickListener((view) -> {
            callback.onSpeedSelected(1f, true, true);
        });
        item.setSelectorColor(0x0fffffff);
        speedItems[2] = item;

        item = ActionBarMenuItem.addItem(this, R.drawable.msg_speed_fast, LocaleController.getString(R.string.SpeedFast), false, null);
        item.setColors(0xfffafafa, 0xfffafafa);
        item.setOnClickListener((view) -> {
            callback.onSpeedSelected(1.5f, true, true);
        });
        item.setSelectorColor(0x0fffffff);
        speedItems[3] = item;

        item = ActionBarMenuItem.addItem(this, R.drawable.msg_speed_superfast, LocaleController.getString(R.string.SpeedVeryFast), false, null);
        item.setColors(0xfffafafa, 0xfffafafa);
        item.setOnClickListener((view) -> {
            callback.onSpeedSelected(2f, true, true);
        });
        item.setSelectorColor(0x0fffffff);
        speedItems[4] = item;

        compactRow = new LinearLayout(context);
        compactRow.setOrientation(HORIZONTAL);
        compactRow.setGravity(Gravity.CENTER_VERTICAL);
        compactRow.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
        compactRow.setVisibility(View.GONE);
        for (int i = 0; i < COMPACT_SPEEDS.length; i++) {
            final float speedVal = COMPACT_SPEEDS[i];
            TextView btn = new TextView(context);
            btn.setText(COMPACT_LABELS[i]);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            btn.setTypeface(AndroidUtilities.bold());
            btn.setGravity(Gravity.CENTER);
            btn.setTextColor(0xfffafafa);
            btn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(8), 0x16ffffff, 0x33ffffff));
            btn.setOnClickListener(v -> callback.onSpeedSelected(speedVal, true, true));
            compactButtons[i] = btn;
            LayoutParams lp = new LayoutParams(0, AndroidUtilities.dp(32), 1f);
            lp.leftMargin = AndroidUtilities.dp(3);
            lp.rightMargin = AndroidUtilities.dp(3);
            compactRow.addView(btn, lp);
        }
        addView(compactRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        FrameLayout gap = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        gap.setMinimumWidth(AndroidUtilities.dp(196));
        gap.setBackgroundColor(0xff181818);
        addView(gap);
        LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) gap.getLayoutParams();
        if (LocaleController.isRTL) {
            layoutParams.gravity = Gravity.RIGHT;
        }
        layoutParams.width = LayoutHelper.MATCH_PARENT;
        layoutParams.height = AndroidUtilities.dp(8);
        gap.setLayoutParams(layoutParams);
    }

    public void setCompactMode(boolean compact) {
        if (this.compactMode == compact) {
            return;
        }
        this.compactMode = compact;
        for (ActionBarMenuSubItem speedItem : speedItems) {
            if (speedItem != null) {
                speedItem.setVisibility(compact ? View.GONE : View.VISIBLE);
            }
        }
        compactRow.setVisibility(compact ? View.VISIBLE : View.GONE);
    }

    public void update(float currentVideoSpeed, boolean isFinal) {
        for (int a = 0; a < speedItems.length; a++) {
            if (isFinal && (
                    a == 0 && Math.abs(currentVideoSpeed - 0.2f) < 0.01f ||
                            a == 1 && Math.abs(currentVideoSpeed - 0.5f) < 0.1f ||
                            a == 2 && Math.abs(currentVideoSpeed - 1.0f) < 0.1f ||
                            a == 3 && Math.abs(currentVideoSpeed - 1.5f) < 0.1f ||
                            a == 4 && Math.abs(currentVideoSpeed - 2.0f) < 0.1f
            )) {
                speedItems[a].setColors(0xff6BB6F9, 0xff6BB6F9);
            } else {
                speedItems[a].setColors(0xfffafafa, 0xfffafafa);
            }
        }
        int activeIndex = -1;
        if (isFinal) {
            for (int i = 0; i < COMPACT_SPEEDS.length; i++) {
                if (Math.abs(currentVideoSpeed - COMPACT_SPEEDS[i]) < 0.08f) {
                    activeIndex = i;
                    break;
                }
            }
        }
        if (activeIndex != lastCompactActiveIndex) {
            lastCompactActiveIndex = activeIndex;
            for (int i = 0; i < compactButtons.length; i++) {
                boolean active = i == activeIndex;
                compactButtons[i].setTextColor(active ? 0xff6BB6F9 : 0xfffafafa);
                compactButtons[i].setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                        AndroidUtilities.dp(8),
                        active ? 0x336BB6F9 : 0x16ffffff,
                        0x446BB6F9
                ));
            }
        }
    }

    public interface Callback {
        void onSpeedSelected(float speed, boolean isFinal, boolean closeMenu);
    }
}
