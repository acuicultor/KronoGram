package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.text.TextUtils;
import android.view.View;

import com.google.zxing.EncodeHintType;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.TelegramQRCodeWriter;
import org.telegram.messenger.Utilities;

import java.util.HashMap;

public class KronoQrView extends View {
    private static final int CROSSFADE_WIDTH_DP = 140;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final AnimatedFloat contentBitmapAlpha = new AnimatedFloat(1f, this, 0, 2000, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final Paint crossfadeFromPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crossfadeToPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] radii = new float[8];

    private RLottieDrawable loadingMatrix;
    private Bitmap contentBitmap;
    private Bitmap oldContentBitmap;
    private Bitmap qrLogo;
    private String link;
    private Integer hadWidth;
    private Integer hadHeight;
    private String hadLink;
    private boolean firstPrepare = true;

    public KronoQrView(Context context) {
        super(context);
        crossfadeFromPaint.setShader(new LinearGradient(0, 0, 0, AndroidUtilities.dp(CROSSFADE_WIDTH_DP), new int[]{0xffffffff, 0}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        crossfadeFromPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        crossfadeToPaint.setShader(new LinearGradient(0, 0, 0, AndroidUtilities.dp(CROSSFADE_WIDTH_DP), new int[]{0, 0xffffffff}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        crossfadeToPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw || h != oldh) {
            if (qrLogo != null) {
                qrLogo.recycle();
                qrLogo = null;
            }
            Utilities.themeQueue.postRunnable(() -> prepareContent(w, h));
        }
    }

    private void drawLoading(Canvas canvas, int multiple, int size, float scale) {
        if (loadingMatrix == null) {
            loadingMatrix = new RLottieDrawable(R.raw.qr_matrix, AndroidUtilities.dp(200), AndroidUtilities.dp(200));
            loadingMatrix.setMasterParent(this);
            loadingMatrix.setAutoRepeat(1);
            loadingMatrix.setColorFilter(Color.BLACK, PorterDuff.Mode.MULTIPLY);
            loadingMatrix.start();
        }
        int width = getWidth();
        loadingMatrix.setBounds(16, 16, width - 16, width - 16);
        loadingMatrix.draw(canvas);
        int imageBlocks = Math.round((size - 32) / 4.65f / multiple);
        if (imageBlocks % 2 != 37 % 2) {
            imageBlocks++;
        }
        int imageSize = imageBlocks * multiple - 24;
        int imageX = (size - imageSize) / 2;
        canvas.save();
        canvas.scale(scale, scale);
        paint.setColor(Color.BLACK);
        TelegramQRCodeWriter.drawSideQuads(canvas, 0, 0, paint, 7, multiple, 16, size, .75f, radii, true);
        if (qrLogo == null && imageSize > 0) {
            String svg = AndroidUtilities.readRes(null, R.raw.qr_logo);
            qrLogo = SvgHelper.getBitmap(svg, imageSize, imageSize, false);
        }
        if (qrLogo != null) {
            canvas.drawBitmap(qrLogo, imageX, imageX, null);
        }
        canvas.restore();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(0, 0, getMeasuredWidth(), getMeasuredHeight(), AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);

        int width = getWidth();
        if (width <= 0) {
            return;
        }
        int qrSize = 37;
        int multiple = Math.max(1, width / qrSize);
        int size = multiple * qrSize + 32;
        float scale = width / (float) size;
        float crossfadeAlpha = contentBitmapAlpha.set(1f);
        boolean crossfading = crossfadeAlpha > 0 && crossfadeAlpha < 1;

        if (crossfadeAlpha < 1f) {
            if (crossfading) {
                AndroidUtilities.rectTmp.set(0, 0, size, size);
                canvas.saveLayerAlpha(AndroidUtilities.rectTmp, 255, Canvas.ALL_SAVE_FLAG);
            }
            if (oldContentBitmap != null && !oldContentBitmap.isRecycled()) {
                canvas.save();
                canvas.scale(scale, scale);
                canvas.drawBitmap(oldContentBitmap, 0, 0, null);
                canvas.restore();
            } else {
                drawLoading(canvas, multiple, size, scale);
            }
            if (crossfading) {
                float h = AndroidUtilities.dp(CROSSFADE_WIDTH_DP);
                canvas.save();
                canvas.translate(0, -h + (size + h) * (1f - crossfadeAlpha));
                canvas.drawRect(0, 0, size, size + h, crossfadeToPaint);
                canvas.restore();
                canvas.restore();
            }
        }
        if (crossfadeAlpha > 0f) {
            if (crossfading) {
                AndroidUtilities.rectTmp.set(0, 0, getWidth(), getHeight());
                canvas.saveLayerAlpha(AndroidUtilities.rectTmp, 255, Canvas.ALL_SAVE_FLAG);
            }
            if (contentBitmap != null && !contentBitmap.isRecycled()) {
                canvas.save();
                canvas.scale(scale, scale);
                canvas.drawBitmap(contentBitmap, 0f, 0f, null);
                canvas.restore();
            } else {
                drawLoading(canvas, multiple, size, scale);
            }
            if (crossfading) {
                float h = AndroidUtilities.dp(CROSSFADE_WIDTH_DP);
                canvas.save();
                canvas.translate(0, -h + (getHeight() + h) * (1f - crossfadeAlpha));
                canvas.drawRect(0, -h - getHeight(), getWidth(), getHeight() + h, crossfadeFromPaint);
                canvas.restore();
                canvas.restore();
            }
        }
    }

    public void clear() {
        link = hadLink = null;
        if (contentBitmap != null) {
            contentBitmap.recycle();
            contentBitmap = null;
        }
        if (oldContentBitmap != null) {
            oldContentBitmap.recycle();
            oldContentBitmap = null;
        }
        firstPrepare = true;
        invalidate();
    }

    public void setData(String link) {
        this.link = link;
        final int w = getWidth();
        final int h = getHeight();
        Utilities.themeQueue.postRunnable(() -> prepareContent(w, h));
        invalidate();
    }

    private void prepareContent(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        final String currentLink = this.link;
        if (TextUtils.isEmpty(currentLink)) {
            AndroidUtilities.runOnUIThread(() -> {
                firstPrepare = false;
                if (contentBitmap != null) {
                    Bitmap oldBitmap = contentBitmap;
                    contentBitmap = null;
                    contentBitmapAlpha.set(0, true);
                    if (oldContentBitmap != null) {
                        oldContentBitmap.recycle();
                    }
                    oldContentBitmap = oldBitmap;
                    invalidate();
                }
            });
            return;
        }
        if (TextUtils.equals(currentLink, hadLink) && hadWidth != null && hadHeight != null && hadWidth == w && hadHeight == h) {
            return;
        }
        Bitmap qrBitmap = null;
        HashMap<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 0);
        TelegramQRCodeWriter writer = new TelegramQRCodeWriter();
        try {
            qrBitmap = writer.encode(currentLink, w, h, hints, null, 0.75f, 0, Color.BLACK);
        } catch (Exception e) {
            FileLog.e(e);
        }
        if (qrBitmap == null) {
            return;
        }
        final Bitmap bitmap = qrBitmap;
        hadWidth = w;
        hadHeight = h;
        hadLink = currentLink;
        AndroidUtilities.runOnUIThread(() -> {
            if (!TextUtils.equals(this.link, currentLink)) {
                bitmap.recycle();
                return;
            }
            Bitmap oldBitmap = contentBitmap;
            contentBitmap = bitmap;
            if (!firstPrepare) {
                contentBitmapAlpha.set(0, true);
            }
            firstPrepare = false;
            if (oldContentBitmap != null) {
                oldContentBitmap.recycle();
            }
            oldContentBitmap = oldBitmap;
            invalidate();
        });
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (loadingMatrix != null) {
            loadingMatrix.stop();
            loadingMatrix.recycle(false);
            loadingMatrix = null;
        }
        if (qrLogo != null) {
            qrLogo.recycle();
            qrLogo = null;
        }
    }
}
