package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.widget.LinearLayout;

/** Root layout that paints the dark "aurora" backdrop behind every translucent glass panel. */
public class BackdropLayout extends LinearLayout {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BackdropLayout(Context context) {
        super(context);
        setWillNotDraw(false);
        setOrientation(HORIZONTAL);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF060A17, 0xFF0B1126, 0xFF120B24, 0xFF070A16},
                new float[]{0f, 0.36f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        float big = Math.max(w, h);
        blob(canvas, w * 0.08f, h * 0.00f, big * 0.58f, 0x663FD0FF);
        blob(canvas, w * 0.98f, h * 0.06f, big * 0.55f, 0x667B61FF);
        blob(canvas, w * 0.84f, h * 1.04f, big * 0.55f, 0x55FF5CD6);
        blob(canvas, w * 0.20f, h * 1.00f, big * 0.50f, 0x4422D3EE);

        // Soft highlight along the top edge.
        paint.setShader(new LinearGradient(0, 0, w, 0,
                0x553FD0FF, 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w * 0.55f, Math.max(1.5f, Ui.dp(this, 1.2f)), paint);
        paint.setShader(null);
    }

    private void blob(Canvas canvas, float cx, float cy, float radius, int color) {
        int transparent = color & 0x00FFFFFF;
        paint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{color, transparent}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
    }
}
