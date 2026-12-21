package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Jarvis voice assistant tab: animated assistant orb (idle / listening / thinking / speaking),
 * answer card and API settings button.
 */
public class VoicePanelView extends View {
    public interface Listener {
        void onMicClick();
        void onSettingsClick();
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF card = new RectF();
    private final RectF settingsRect = new RectF();
    private final RectF ringRect = new RectF();
    private Listener listener;

    private boolean listening = false;
    private boolean speaking = false;
    private boolean thinking = false;
    private boolean pressed = false;
    private boolean pressedSettings = false;
    private long stateSince = SystemClock.uptimeMillis();
    private String headline = "Джарвис готов";
    private String detail = "Нажмите на сферу и говорите по-русски: открою приложение, отвечу на вопрос или найду информацию.";
    private float micCx = 0;
    private float micCy = 0;
    private float micR = 0;

    public VoicePanelView(Context context) {
        super(context);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isListening() {
        return listening;
    }

    public void setState(boolean listening, String headline, String detail) {
        boolean wasListening = this.listening;
        this.listening = listening;
        if (headline != null) {
            this.headline = headline;
            String h = headline.toLowerCase();
            this.thinking = !listening && (headline.contains("…") || h.contains("обрабат")
                    || h.contains("думаю") || h.contains("распознаю") || h.contains("секунду"));
            if (listening) {
                this.speaking = false;
            }
        }
        if (detail != null) {
            this.detail = detail;
        }
        if (wasListening != listening) {
            stateSince = SystemClock.uptimeMillis();
        }
        invalidate();
    }

    /** Called while TTS audio is being prepared/played. */
    public void setSpeaking(boolean speaking) {
        if (this.speaking != speaking) {
            this.speaking = speaking;
            if (speaking) {
                this.listening = false;
                this.thinking = false;
            }
            stateSince = SystemClock.uptimeMillis();
            invalidate();
        }
    }

    private float d(float v) {
        return Ui.dp(this, v);
    }

    private float sp(float v) {
        return Ui.sp(this, v);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        if (w <= 0) {
            w = getResources().getDisplayMetrics().widthPixels;
        }
        setMeasuredDimension(w, (int) d(660));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        if (w <= 0) {
            return;
        }
        long t = SystemClock.uptimeMillis();
        float sec = t / 1000f;
        float x0 = d(28);
        boolean active = listening || speaking || thinking;

        // ---------------- Header
        Ui.setText(text, this, 32f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        text.setLetterSpacing(0.08f);
        text.setShader(new LinearGradient(x0, 0, x0 + d(260), 0,
                new int[]{Ui.CYAN, 0xFF8B7BFF, Ui.PINK}, null, Shader.TileMode.CLAMP));
        canvas.drawText("JARVIS", x0, d(62), text);
        text.setShader(null);
        text.setLetterSpacing(0f);

        Ui.setText(text, this, 12.5f, Ui.MUTED, Typeface.NORMAL);
        canvas.drawText("Голосовой ассистент • персональный ИИ в шлеме", x0, d(88), text);

        // Status pill (top-right).
        String stateLabel;
        int stateColor;
        if (listening) {
            stateLabel = "СЛУШАЮ";
            stateColor = Ui.CYAN;
        } else if (thinking) {
            stateLabel = "ДУМАЮ";
            stateColor = Ui.VIOLET;
        } else if (speaking) {
            stateLabel = "ГОВОРЮ";
            stateColor = Ui.PINK;
        } else {
            stateLabel = "ОНЛАЙН";
            stateColor = Ui.GREEN;
        }
        Ui.setText(text, this, 11f, stateColor, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        text.setLetterSpacing(0.1f);
        float pillW = Math.max(d(112), text.measureText(stateLabel) + d(58));
        rect.set(w - x0 - pillW, d(26), w - x0, d(54));
        Ui.drawGlass(canvas, rect, d(14), d(1.1f), paint, false);
        float dotR = d(4.5f);
        float pulse = 0.65f + 0.35f * (float) Math.sin(sec * (active ? 6f : 2.2f));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((((int) (pulse * 255)) << 24) | (stateColor & 0x00FFFFFF));
        canvas.drawCircle(rect.left + d(18), rect.centerY(), dotR, paint);
        paint.setColor(stateColor);
        canvas.drawCircle(rect.left + d(18), rect.centerY(), d(2.4f), paint);
        Ui.setText(text, this, 11f, stateColor, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(stateLabel, rect.left + d(30),
                rect.centerY() - (text.getFontMetrics().ascent + text.getFontMetrics().descent) / 2f, text);
        text.setLetterSpacing(0f);

        // ---------------- Assistant orb
        micCx = w / 2f;
        micCy = d(242);
        micR = d(64);
        float breath = 1f + 0.035f * (float) Math.sin(sec * 1.8f);

        // Ambient glow.
        int glowCenter = listening ? 0x885CE1FF : thinking ? 0x888B7BFF : speaking ? 0x88FF7AD9 : 0x555CE1FF;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(micCx, micCy, d(178) * breath,
                new int[]{glowCenter, 0x22A78BFA, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(micCx, micCy, d(178) * breath, paint);
        paint.setShader(null);

        // Radial audio bars (Siri-like wave).
        int bars = 64;
        float baseR = micR + d(20);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(d(2.4f));
        for (int i = 0; i < bars; i++) {
            double a = i * 2 * Math.PI / bars;
            float amp;
            if (listening) {
                amp = d(5) + d(20) * Math.abs((float) Math.sin(i * 0.52 + sec * 5.2))
                        * (0.65f + 0.35f * (float) Math.sin(sec * 3.1 + i * 0.21));
            } else if (speaking) {
                amp = d(7) + d(24) * Math.abs((float) Math.sin(i * 0.78 - sec * 7.5))
                        * (0.55f + 0.45f * Math.abs((float) Math.sin(sec * 4.3 + i * 0.37)));
            } else if (thinking) {
                amp = d(3) + d(9) * (0.5f + 0.5f * (float) Math.sin(i * 0.6 + sec * 4.5));
            } else {
                amp = d(2) + d(3.2f) * (0.5f + 0.5f * (float) Math.sin(i * 0.4 + sec * 1.7));
            }
            float ca = (float) Math.cos(a);
            float sa = (float) Math.sin(a);
            float r1 = baseR;
            float r2 = baseR + amp;
            float mix = 0.5f + 0.5f * (float) Math.sin(a + sec * (active ? 1.6f : 0.5f));
            int c = lerpColor(listening ? Ui.CYAN : thinking ? 0xFFA78BFA : speaking ? Ui.PINK : Ui.CYAN,
                    0xFF7C9BFF, mix);
            paint.setColor((0xCC << 24) | (c & 0x00FFFFFF));
            canvas.drawLine(micCx + ca * r1, micCy + sa * r1, micCx + ca * r2, micCy + sa * r2, paint);
        }

        // Orbiting arcs.
        float orbitR = micR + d(48) * breath;
        ringRect.set(micCx - orbitR, micCy - orbitR, micCx + orbitR, micCy + orbitR);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float rot = (t % 6000L) / 6000f * 360f;
        if (thinking) {
            paint.setStrokeWidth(d(3.2f));
            paint.setColor(0xE0A78BFA);
            canvas.drawArc(ringRect, rot, 110, false, paint);
            paint.setColor(0xD05CE1FF);
            canvas.drawArc(ringRect, rot + 130, 70, false, paint);
            paint.setColor(0xD0FF7AD9);
            canvas.drawArc(ringRect, rot + 230, 55, false, paint);
        } else if (listening || speaking) {
            paint.setStrokeWidth(d(2.2f));
            paint.setColor(0xB05CE1FF);
            canvas.drawArc(ringRect, rot, 70, false, paint);
            paint.setColor(0x90FF7AD9);
            canvas.drawArc(ringRect, rot + 180, 50, false, paint);
        } else {
            paint.setStrokeWidth(d(1.6f));
            paint.setColor(0x555CE1FF);
            canvas.drawArc(ringRect, rot, 40, false, paint);
            paint.setColor(0x44FF7AD9);
            canvas.drawArc(ringRect, rot + 180, 30, false, paint);
        }

        // Expanding pulse rings.
        if (listening || speaking || thinking) {
            long period = listening ? 1800L : speaking ? 1400L : 2200L;
            float phase = (t % period) / (float) period;
            for (int k = 0; k < 3; k++) {
                float p = (phase + k / 3f) % 1f;
                float rr = micR + p * d(62);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(d(2f));
                int col = speaking ? Ui.PINK : thinking ? 0xFFA78BFA : Ui.CYAN;
                paint.setColor((((int) ((1f - p) * 0.6f * 255f)) << 24) | (col & 0x00FFFFFF));
                canvas.drawCircle(micCx, micCy, rr, paint);
            }
        }

        // Core sphere.
        float r = micR * (pressed ? 0.95f : 1f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1.6f));
        paint.setColor(0x99FFFFFF);
        paint.setStrokeCap(Paint.Cap.BUTT);
        canvas.drawCircle(micCx, micCy, r + d(7), paint);
        paint.setStyle(Paint.Style.FILL);
        int c1 = speaking ? 0xFF5CE1FF : listening ? 0xFF5CE1FF : thinking ? 0xFFA78BFA : 0xFF6F8CFF;
        int c2 = speaking ? 0xFFFF7AD9 : listening ? 0xFF8B7BFF : thinking ? 0xFFFF7AD9 : 0xFFA78BFA;
        paint.setShader(new LinearGradient(micCx - r, micCy - r, micCx + r, micCy + r,
                new int[]{c1, c2}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(micCx, micCy, r, paint);
        paint.setShader(null);
        paint.setShader(new RadialGradient(micCx - r * 0.35f, micCy - r * 0.42f, r * 1.35f,
                new int[]{0x66FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(micCx, micCy, r, paint);
        paint.setShader(null);

        // Center icon: equalizer (speaking) / rotating dots (thinking) / microphone.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        if (speaking) {
            float bw = d(6.5f);
            float gap = d(5f);
            float total = 5 * bw + 4 * gap;
            float startX = micCx - total / 2f + bw / 2f;
            for (int i = 0; i < 5; i++) {
                float lvl = 0.25f + 0.75f * Math.abs((float) Math.sin(sec * 9.5f + i * 1.15f));
                float bh = d(42) * lvl;
                float bx = startX + i * (bw + gap);
                rect.set(bx - bw / 2f, micCy - bh / 2f, bx + bw / 2f, micCy + bh / 2f);
                canvas.drawRoundRect(rect, bw / 2f, bw / 2f, paint);
            }
        } else if (thinking) {
            float orbit2 = d(17);
            for (int i = 0; i < 3; i++) {
                double a = sec * 4.2 + i * 2 * Math.PI / 3;
                float dx = micCx + (float) Math.cos(a) * orbit2;
                float dy = micCy + (float) Math.sin(a) * orbit2;
                paint.setColor(i == 0 ? 0xFFFFFFFF : 0xCCFFFFFF);
                canvas.drawCircle(dx, dy, d(4.6f), paint);
            }
            paint.setColor(0x99FFFFFF);
            canvas.drawCircle(micCx, micCy, d(2.6f), paint);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(3.4f));
            paint.setColor(0xFFFFFFFF);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawRoundRect(new RectF(micCx - d(9), micCy - d(21), micCx + d(9), micCy + d(4)),
                    d(9), d(9), paint);
            canvas.drawArc(new RectF(micCx - d(18), micCy - d(11), micCx + d(18), micCy + d(15)),
                    15, 150, false, paint);
            canvas.drawLine(micCx, micCy + d(15), micCx, micCy + d(24), paint);
            canvas.drawLine(micCx - d(9), micCy + d(24), micCx + d(9), micCy + d(24), paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }

        // ---------------- Status / answer card
        float cardTop = d(392);
        card.set(d(24), cardTop, w - d(24), cardTop + d(170));
        if (active) {
            Ui.drawNeonRim(canvas, card, d(28), d(2f), paint, Ui.CYAN, Ui.PINK);
        }
        Ui.drawGlass(canvas, card, d(28), d(1.2f), paint, active);

        // Animated accent line at card top.
        float lineL = card.left + d(26);
        float lineR = card.right - d(26);
        float lineY = card.top + d(14);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(lineL, 0, lineR, 0,
                new int[]{0x005CE1FF, Ui.CYAN, Ui.VIOLET, Ui.PINK, 0x00FF7AD9},
                new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(lineL, lineY, lineR, lineY + d(3)), d(1.5f), d(1.5f), paint);
        paint.setShader(null);
        if (thinking || listening || speaking) {
            float p = (t % 1600L) / 1600f;
            float sx = lineL + (lineR - lineL) * p;
            paint.setColor(0xE0FFFFFF);
            canvas.drawCircle(sx, lineY + d(1.5f), d(3.2f), paint);
        }

        Ui.setText(text, this, 18.5f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        List<String> heads = wrap(headline, card.width() - d(44), 2);
        float hy = card.top + d(48);
        for (String line : heads) {
            canvas.drawText(line, card.centerX(), hy, text);
            hy += sp(23f);
        }
        Ui.setText(text, this, 13.5f, 0xFFC9D8F2, Typeface.NORMAL);
        List<String> dets = wrap(detail, card.width() - d(48), 4);
        float dy = Math.max(hy + sp(1f), card.top + d(78));
        for (int i = 0; i < dets.size(); i++) {
            canvas.drawText(Ui.ellipsize(dets.get(i), card.width() - d(44), text),
                    card.centerX(), dy + i * sp(19f), text);
        }

        // ---------------- Settings button
        settingsRect.set(d(24), d(586), w - d(24), d(638));
        if (pressedSettings) {
            Ui.drawNeonRim(canvas, settingsRect, d(26), d(2f), paint, Ui.CYAN, Ui.PINK);
        }
        Ui.drawGlass(canvas, settingsRect, d(26), d(1.1f), paint, pressedSettings);
        Ui.setText(text, this, 14f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText("Настроить ИИ и API-ключ  →", settingsRect.centerX(),
                settingsRect.centerY() - (fm.ascent + fm.descent) / 2f, text);

        if (isAttachedToWindow()) {
            postInvalidateOnAnimation();
        }
    }

    private static int lerpColor(int a, int b, float f) {
        f = Math.max(0f, Math.min(1f, f));
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.rgb((int) (ar + (br - ar) * f), (int) (ag + (bg - ag) * f), (int) (ab + (bb - ab) * f));
    }

    private List<String> wrap(String value, float maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (value == null || value.trim().isEmpty()) {
            return lines;
        }
        StringBuilder line = new StringBuilder();
        for (String word : value.trim().split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (text.measureText(candidate) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
            } else {
                if (line.length() > 0) {
                    lines.add(line.toString());
                    if (lines.size() >= maxLines) {
                        return lines;
                    }
                }
                line.setLength(0);
                line.append(word);
            }
        }
        if (line.length() > 0 && lines.size() < maxLines) {
            lines.add(line.toString());
        }
        return lines;
    }

    private boolean hitMic(float x, float y) {
        return Math.hypot(x - micCx, y - micCy) <= micR + d(24);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = hitMic(x, y);
                pressedSettings = settingsRect.contains(x, y);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                boolean micNow = hitMic(x, y);
                boolean setNow = settingsRect.contains(x, y);
                if (micNow != pressed || setNow != pressedSettings) {
                    pressed = micNow;
                    pressedSettings = setNow;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean fireMic = pressed && hitMic(x, y);
                boolean fireSettings = pressedSettings && settingsRect.contains(x, y);
                pressed = false;
                pressedSettings = false;
                invalidate();
                if (fireMic && listener != null) {
                    listener.onMicClick();
                    performClick();
                } else if (fireSettings && listener != null) {
                    listener.onSettingsClick();
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = false;
                pressedSettings = false;
                invalidate();
                return false;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
