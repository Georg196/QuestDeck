package com.questdeck.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Shared "neon glass" drawing helpers and the QuestDeck palette. */
final class Ui {
    static final int TEXT = 0xFFFFFFFF;
    static final int MUTED = 0xB8FFFFFF;
    static final int DIM = 0x70FFFFFF;

    static final int CYAN = 0xFF5CE1FF;
    static final int BLUE = 0xFF4C8DFF;
    static final int VIOLET = 0xFFA78BFA;
    static final int PINK = 0xFFFF7AD9;
    static final int GREEN = 0xFF5EF2A0;
    static final int AMBER = 0xFFFFC66D;
    static final int RED = 0xFFFF7B8A;

    private Ui() {
    }

    static float dp(View v, float value) {
        return value * v.getResources().getDisplayMetrics().density;
    }

    static float sp(View v, float value) {
        return value * v.getResources().getDisplayMetrics().scaledDensity;
    }

    static void setText(Paint p, View v, float sizeSp, int color, int style) {
        p.setTypeface(Typeface.create("sans-serif", style));
        p.setTextSize(sp(v, sizeSp));
        p.setColor(color);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setLetterSpacing(0f);
    }

    /** Frosted glass panel: translucent gradient fill + light gradient rim. */
    static void drawGlass(Canvas canvas, RectF r, float radius, float strokeWidth, Paint p, boolean pressed) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                pressed ? 0x453FD0FF : 0x2CFFFFFF,
                pressed ? 0x2F8B7BFF : 0x0AFFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, radius, radius, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(strokeWidth);
        p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                pressed ? 0xCC5CE1FF : 0x70FFFFFF,
                pressed ? 0xAAA78BFA : 0x1FFFFFFF, Shader.TileMode.CLAMP));
        float inset = strokeWidth / 2f;
        RectF rim = new RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
        canvas.drawRoundRect(rim, radius, radius, p);
        p.setShader(null);
    }

    /** Neon rim used for active/selected elements. */
    static void drawNeonRim(Canvas canvas, RectF r, float radius, float width, Paint p, int colorA, int colorB) {
        p.setStyle(Paint.Style.FILL);
        RectF glow = new RectF(r.left - width, r.top - width, r.right + width, r.bottom + width);
        p.setShader(new LinearGradient(glow.left, glow.top, glow.right, glow.bottom,
                colorA & 0x66FFFFFF | 0x55000000, colorB & 0x66FFFFFF | 0x55000000, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(glow, radius + width, radius + width, p);
        p.setShader(null);
    }

    static void drawPill(Canvas canvas, RectF r, int color, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(color);
        canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, p);
    }

    static String ellipsize(String s, float maxWidth, Paint p) {
        if (s == null) {
            return "";
        }
        if (p.measureText(s) <= maxWidth) {
            return s;
        }
        String suffix = "…";
        int end = s.length();
        while (end > 1 && p.measureText(s.substring(0, end) + suffix) > maxWidth) {
            end--;
        }
        return s.substring(0, end) + suffix;
    }

    static String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(java.util.Locale.ROOT, "%.2f ГБ", bytes / (1024.0 * 1024.0 * 1024.0));
        }
        if (bytes >= 1024L * 1024L) {
            return String.format(java.util.Locale.ROOT, "%.0f МБ", bytes / (1024.0 * 1024.0));
        }
        return String.format(java.util.Locale.ROOT, "%.0f КБ", bytes / 1024.0);
    }
}
