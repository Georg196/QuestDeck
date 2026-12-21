package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Control Center: store, system settings, network, proxy, voice and apps in one glass dashboard. */
public class ControlPanelView extends View {
    public interface Listener {
        void onAction(String id);
    }

    private static final String[] IDS = {"store", "settings", "wifi", "proxy", "voice", "apps", "browser"};
    private static final String[] TITLES = {
            "Oculus Store", "Настройки шлема", "Wi-Fi", "Прокси и VPN",
            "Голосовой помощник", "Приложения", "Широкий браузер 16:10"
    };
    private static final String[] SUBTITLES = {
            "Официальный магазин", "Системные настройки", "Сеть и подключения",
            "Статус и быстрый запуск", "Команды голосом", "Вся библиотека", ""
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF[] tileRects = new RectF[6];
    private final RectF pinRect = new RectF();
    private final RectF workRect = new RectF();
    private Listener listener;
    private int pressedIndex = -1;

    private String timeText = "--:--";
    private String batteryText = "--";
    private String networkText = "Wi-Fi";
    private boolean vpnActive = false;

    public ControlPanelView(Context context) {
        super(context);
        for (int i = 0; i < 6; i++) {
            tileRects[i] = new RectF();
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setStatus(String timeText, String batteryText, String networkText, boolean vpnActive) {
        this.timeText = timeText;
        this.batteryText = batteryText;
        this.networkText = networkText;
        this.vpnActive = vpnActive;
        invalidate();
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
        setMeasuredDimension(w, (int) d(650));
    }

    private float panelWidth() {
        return getWidth() - d(48);
    }

    private void layoutTiles() {
        float left = d(24);
        float top = d(194);
        float gap = d(14);
        float tileW = (panelWidth() - gap) / 2f;
        float tileH = d(104);
        for (int i = 0; i < 6; i++) {
            int r = i / 2;
            int c = i % 2;
            float l = left + c * (tileW + gap);
            float t = top + r * (tileH + gap);
            tileRects[i].set(l, t, l + tileW, t + tileH);
        }
        float pinTop = top + 3 * (tileH + gap) + d(2);
        pinRect.set(left, pinTop, getWidth() - left, pinTop + d(54));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        if (w <= 0) {
            return;
        }
        layoutTiles();
        float x0 = d(28);

        Ui.setText(text, this, 27f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Пульт управления", x0, d(58), text);
        Ui.setText(text, this, 13.5f, Ui.MUTED, Typeface.NORMAL);
        canvas.drawText("Магазин, настройки, сеть и помощник — в одном касании.", x0, d(88), text);

        // Status strip.
        rect.set(d(24), d(110), w - d(24), d(176));
        Ui.drawGlass(canvas, rect, d(24), d(1.1f), paint, false);
        drawStatusColumn(canvas, "ВРЕМЯ", timeText, rect.left + d(22));
        drawStatusColumn(canvas, "БАТАРЕЯ", batteryText, rect.left + rect.width() * 0.24f);
        drawStatusColumn(canvas, "СЕТЬ",
                networkText + (vpnActive ? " · VPN вкл" : " · VPN выкл"), rect.left + rect.width() * 0.48f);

        for (int i = 0; i < 6; i++) {
            drawTile(canvas, i);
        }
        drawPinTile(canvas);
    }

    private void drawWorkTile(Canvas canvas) {
        boolean pressed = pressedIndex == 7;
        float radius = d(24);
        if (pressed) {
            Ui.drawNeonRim(canvas, workRect, radius, d(2f), paint, Ui.CYAN, Ui.PINK);
        }
        Ui.drawGlass(canvas, workRect, radius, d(1.1f), paint, pressed);

        float ix = workRect.left + d(34);
        float iy = workRect.centerY();
        float iconR = d(18);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(ix - iconR, iy - iconR, ix + iconR, iy + iconR,
                0x665CE1FF, 0x66FF7AD9, Shader.TileMode.CLAMP));
        canvas.drawCircle(ix, iy, iconR, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1.7f));
        paint.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(new RectF(ix - d(8), iy - d(7), ix + d(8), iy + d(3.5f)),
                d(2f), d(2f), paint);
        canvas.drawLine(ix, iy + d(3.5f), ix, iy + d(7.5f), paint);
        canvas.drawLine(ix - d(5), iy + d(7.5f), ix + d(5), iy + d(7.5f), paint);
        paint.setStrokeCap(Paint.Cap.BUTT);

        Ui.setText(text, this, 14.5f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(Ui.ellipsize("Рабочий экран", workRect.right - d(12) - (ix + d(26)), text),
                ix + d(26), workRect.centerY() - (fm.ascent + fm.descent) / 2f, text);
    }

    private void drawPinTile(Canvas canvas) {
        boolean pressed = pressedIndex == 6;
        float radius = d(24);
        if (pressed) {
            Ui.drawNeonRim(canvas, pinRect, radius, d(2f), paint, Ui.CYAN, Ui.PINK);
        }
        Ui.drawGlass(canvas, pinRect, radius, d(1.1f), paint, pressed);

        float ix = pinRect.left + d(36);
        float iy = pinRect.centerY();
        float iconR = d(18);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(ix - iconR, iy - iconR, ix + iconR, iy + iconR,
                0x665CE1FF, 0x66FF7AD9, Shader.TileMode.CLAMP));
        canvas.drawCircle(ix, iy, iconR, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1.7f));
        paint.setColor(0xFFFFFFFF);
        // Globe glyph.
        canvas.drawCircle(ix, iy, d(8f), paint);
        canvas.drawOval(new RectF(ix - d(3.6f), iy - d(8f), ix + d(3.6f), iy + d(8f)), paint);
        canvas.drawLine(ix - d(8f), iy, ix + d(8f), iy, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);

        Ui.setText(text, this, 14.5f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(Ui.ellipsize("Открыть широкий браузер (16:10)", pinRect.right - d(16) - (ix + d(28)), text),
                ix + d(28), pinRect.centerY() - (fm.ascent + fm.descent) / 2f, text);
    }

    private void drawStatusColumn(Canvas canvas, String label, String value, float x) {
        Ui.setText(text, this, 9f, Ui.MUTED, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        text.setLetterSpacing(0.1f);
        canvas.drawText(label, x, rect.top + d(24), text);
        text.setLetterSpacing(0f);
        Ui.setText(text, this, 17f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        float maxW = rect.right - d(16) - x - (x > rect.left + d(30) ? 0 : 0);
        if (label.equals("СЕТЬ")) {
            maxW = rect.right - d(18) - x;
        } else {
            maxW = rect.width() * 0.26f;
        }
        canvas.drawText(Ui.ellipsize(value, maxW, text), x, rect.top + d(48), text);
    }

    private void drawTile(Canvas canvas, int i) {
        RectF r = tileRects[i];
        boolean pressed = pressedIndex == i;
        boolean store = i == 0;
        float radius = d(26);

        if (pressed || store) {
            Ui.drawNeonRim(canvas, r, radius, d(2f), paint, Ui.CYAN, Ui.PINK);
        }
        if (store) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    pressed ? 0x775CE1FF : 0x555CE1FF, pressed ? 0x77FF7AD9 : 0x44FF7AD9,
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, radius, radius, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.3f));
            paint.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    0xCCFFFFFF, 0x55FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(r.left + d(0.6f), r.top + d(0.6f),
                    r.right - d(0.6f), r.bottom - d(0.6f)), radius, radius, paint);
            paint.setShader(null);
        } else {
            Ui.drawGlass(canvas, r, radius, d(1.1f), paint, pressed);
        }

        float ix = r.left + d(39);
        float iy = r.top + d(41);
        float iconR = d(23);
        paint.setStyle(Paint.Style.FILL);
        if (store) {
            paint.setColor(0xFF07101E);
            canvas.drawCircle(ix, iy, iconR, paint);
        } else {
            paint.setShader(new LinearGradient(ix - iconR, iy - iconR, ix + iconR, iy + iconR,
                    0x555CE1FF, 0x448B7BFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(ix, iy, iconR, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1));
            paint.setColor(0x55FFFFFF);
            canvas.drawCircle(ix, iy, iconR, paint);
        }
        drawIcon(canvas, IDS[i], ix, iy, store ? 0xFFFFFFFF : Ui.CYAN);

        float tx = r.left + d(74);
        Ui.setText(text, this, 15.5f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(Ui.ellipsize(TITLES[i], r.right - d(14) - tx, text), tx, r.top + d(40), text);

        Ui.setText(text, this, 11.5f, store ? 0xE6FFFFFF : Ui.MUTED, Typeface.NORMAL);
        List<String> sub = wrap(SUBSTITUTES[i], r.right - d(14) - tx, 2);
        float y = r.top + d(61);
        for (int k = 0; k < sub.size(); k++) {
            canvas.drawText(sub.get(k), tx, y, text);
            y += sp(16f);
        }
    }

    private static final String[] SUBSTITUTES = SUBTITLES;

    private List<String> wrap(String value, float maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : value.split("\\s+")) {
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

    private void drawIcon(Canvas canvas, String id, float cx, float cy, int color) {
        paint.setShader(null);
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.BUTT);
        if ("store".equals(id)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            canvas.drawRoundRect(new RectF(cx - d(7), cy - d(5), cx + d(7), cy + d(7)), d(2.5f), d(2.5f), paint);
            canvas.drawArc(new RectF(cx - d(4), cy - d(9), cx + d(4), cy + d(1)), 180, 180, false, paint);
        } else if ("settings".equals(id)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(2f));
            canvas.drawCircle(cx, cy, d(5.5f), paint);
            paint.setStrokeWidth(d(1.8f));
            for (int k = 0; k < 8; k++) {
                double a = Math.PI * k / 4.0;
                canvas.drawLine(cx + (float) Math.cos(a) * d(7), cy + (float) Math.sin(a) * d(7),
                        cx + (float) Math.cos(a) * d(9.5f), cy + (float) Math.sin(a) * d(9.5f), paint);
            }
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, d(1.8f), paint);
        } else if ("wifi".equals(id)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(2f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawArc(new RectF(cx - d(9), cy - d(5), cx + d(9), cy + d(9)), 215, 110, false, paint);
            canvas.drawArc(new RectF(cx - d(5), cy - d(1), cx + d(5), cy + d(9)), 220, 100, false, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy + d(5.5f), d(1.9f), paint);
        } else if ("proxy".equals(id)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setStrokeJoin(Paint.Join.ROUND);
            Path shield = new Path();
            shield.moveTo(cx, cy - d(8));
            shield.lineTo(cx + d(7), cy - d(5));
            shield.lineTo(cx + d(7), cy + d(1.5f));
            shield.quadTo(cx + d(7), cy + d(6.5f), cx, cy + d(8.5f));
            shield.quadTo(cx - d(7), cy + d(6.5f), cx - d(7), cy + d(1.5f));
            shield.lineTo(cx - d(7), cy - d(5));
            shield.close();
            canvas.drawPath(shield, paint);
            paint.setStrokeWidth(d(1.6f));
            canvas.drawLine(cx, cy - d(3), cx, cy + d(1.5f), paint);
            canvas.drawCircle(cx, cy + d(4.5f), d(1.1f), paint);
        } else if ("voice".equals(id)) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawRoundRect(new RectF(cx - d(3.4f), cy - d(8), cx + d(3.4f), cy + d(1.5f)),
                    d(3.4f), d(3.4f), paint);
            canvas.drawArc(new RectF(cx - d(6.5f), cy - d(4.5f), cx + d(6.5f), cy + d(4.5f)), 10, 160, false, paint);
            canvas.drawLine(cx, cy + d(4.5f), cx, cy + d(7.5f), paint);
        } else {
            paint.setStyle(Paint.Style.FILL);
            float s = d(4.6f);
            float g = d(2.4f);
            for (int r = 0; r < 2; r++) {
                for (int c = 0; c < 2; c++) {
                    float l = cx - s - g / 2f + c * (s + g);
                    float t = cy - s - g / 2f + r * (s + g);
                    canvas.drawRoundRect(new RectF(l, t, l + s, t + s), d(2f), d(2f), paint);
                }
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = hexIndexAt(event.getX(), event.getY());
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                pressedIndex = idx;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressedIndex != idx) {
                    pressedIndex = idx;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                int was = pressedIndex;
                pressedIndex = -1;
                invalidate();
                if (was >= 0 && was == idx && listener != null) {
                    listener.onAction(IDS[was]);
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressedIndex = -1;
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

    private int hexIndexAt(float x, float y) {
        for (int i = 0; i < tileRects.length; i++) {
            if (tileRects[i].contains(x, y)) {
                return i;
            }
        }
        if (pinRect.contains(x, y)) {
            return 6;
        }
        return -1;
    }
}
