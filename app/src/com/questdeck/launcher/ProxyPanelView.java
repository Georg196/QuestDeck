package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Proxy / VPN status and quick launch panel. */
public class ProxyPanelView extends View {
    public interface Listener {
        void onAction(String id);
    }

    private static final String[] IDS = {"proxy_app", "amnezia", "vpn_settings", "wifi_settings"};
    private static final String[] TITLES = {"Proxy Utility", "AmneziaVPN", "Настройки VPN", "Настройки Wi-Fi"};
    private static final String[] SUBTITLES = {"Открыть приложение", "Открыть приложение", "Системный экран", "Системный экран"};
    private static final int[] ICON_COLORS = {Ui.CYAN, Ui.VIOLET, Ui.AMBER, Ui.PINK};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF[] tileRects = new RectF[4];
    private Listener listener;
    private int pressedIndex = -1;

    private boolean vpnActive = false;
    private String vpnIface = "";
    private String wifiText = "Wi-Fi";

    public ProxyPanelView(Context context) {
        super(context);
        for (int i = 0; i < 4; i++) {
            tileRects[i] = new RectF();
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setStatus(boolean vpnActive, String vpnIface, String wifiText) {
        this.vpnActive = vpnActive;
        this.vpnIface = vpnIface == null ? "" : vpnIface;
        this.wifiText = wifiText == null ? "Wi-Fi" : wifiText;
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
        setMeasuredDimension(w, (int) d(640));
    }

    private void layoutTiles() {
        float left = d(24);
        float top = d(262);
        float gap = d(14);
        float tileW = (getWidth() - d(48) - gap) / 2f;
        float tileH = d(84);
        for (int i = 0; i < 4; i++) {
            int r = i / 2;
            int c = i % 2;
            float l = left + c * (tileW + gap);
            float t = top + r * (tileH + gap);
            tileRects[i].set(l, t, l + tileW, t + tileH);
        }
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
        canvas.drawText("Прокси и VPN", x0, d(58), text);
        Ui.setText(text, this, 13.5f, Ui.MUTED, Typeface.NORMAL);
        canvas.drawText("Статус VPN, Proxy Utility, AmneziaVPN и системные настройки сети.", x0, d(88), text);

        // Big status card.
        rect.set(d(24), d(112), w - d(24), d(242));
        Ui.drawGlass(canvas, rect, d(28), d(1.2f), paint, false);

        float dotX = rect.left + d(38);
        float dotY = rect.top + d(44);
        int glow = vpnActive ? Ui.PINK : Ui.GREEN;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(dotX, dotY, d(26),
                new int[]{(glow & 0x00FFFFFF) | 0x88000000, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(dotX, dotY, d(26), paint);
        paint.setShader(null);
        paint.setColor(glow);
        canvas.drawCircle(dotX, dotY, d(8), paint);

        float tx = rect.left + d(68);
        Ui.setText(text, this, 20f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(vpnActive ? "VPN включён" : "VPN выключен", tx, rect.top + d(41), text);

        Ui.setText(text, this, 12.5f, Ui.MUTED, Typeface.NORMAL);
        String sub = vpnActive
                ? "Весь трафик идёт через " + (vpnIface.isEmpty() ? "VPN-интерфейс" : vpnIface)
                  + ". Проверьте профиль, если интернет не работает."
                : "Шлем выходит в интернет напрямую — это лучший вариант для низкого пинга.";
        List<String> subLines = wrap(sub, rect.right - d(20) - tx, 2);
        float yy = rect.top + d(62);
        for (String line : subLines) {
            canvas.drawText(line, tx, yy, text);
            yy += sp(17.5f);
        }
        Ui.setText(text, this, 11.5f, Ui.MUTED, Typeface.NORMAL);
        canvas.drawText(Ui.ellipsize(wifiText, rect.right - d(20) - tx, text), tx, rect.bottom - d(16), text);

        for (int i = 0; i < 4; i++) {
            drawTile(canvas, i);
        }

        // Hint card.
        rect.set(d(24), d(468), w - d(24), d(620));
        Ui.drawGlass(canvas, rect, d(26), d(1.1f), paint, false);
        Ui.setText(text, this, 9.5f, Ui.CYAN, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        text.setLetterSpacing(0.1f);
        canvas.drawText("ОНЛАЙН-ИГРЫ И МИНИМАЛЬНЫЙ ПИНГ", rect.left + d(20), rect.top + d(28), text);
        text.setLetterSpacing(0f);
        Ui.setText(text, this, 12.5f, Ui.MUTED, Typeface.NORMAL);
        List<String> body = wrap(
                "Полностью выключенный VPN даёт самый низкий пинг. Если игра без VPN не подключается — "
                        + "включите VPN только для нужных сервисов (split tunneling / per-app proxy в Proxy Utility), "
                        + "а игровые серверы оставьте напрямую. Кнопки ниже открывают приложения и системные экраны — "
                        + "Android не позволяет чужому приложению включать VPN за Proxy Utility.",
                rect.width() - d(40), 4);
        float by = rect.top + d(52);
        for (String line : body) {
            canvas.drawText(line, rect.left + d(20), by, text);
            by += sp(18f);
        }
    }

    private void drawTile(Canvas canvas, int i) {
        RectF r = tileRects[i];
        boolean pressed = pressedIndex == i;
        float radius = d(24);
        if (pressed) {
            Ui.drawNeonRim(canvas, r, radius, d(2f), paint, Ui.CYAN, Ui.VIOLET);
        }
        Ui.drawGlass(canvas, r, radius, d(1.1f), paint, pressed);

        float ix = r.left + d(36);
        float iy = r.centerY();
        float iconR = d(21);
        int color = ICON_COLORS[i];
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(ix - iconR, iy - iconR, ix + iconR, iy + iconR,
                (color & 0x00FFFFFF) | 0x55000000, 0x228B7BFF, Shader.TileMode.CLAMP));
        canvas.drawCircle(ix, iy, iconR, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1));
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(ix, iy, iconR, paint);

        drawIcon(canvas, i, ix, iy, color);

        float tx = r.left + d(68);
        Ui.setText(text, this, 14.5f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(Ui.ellipsize(TITLES[i], r.right - d(12) - tx, text), tx, r.centerY() - d(1), text);
        Ui.setText(text, this, 11f, Ui.MUTED, Typeface.NORMAL);
        canvas.drawText(Ui.ellipsize(SUBTITLES[i], r.right - d(12) - tx, text), tx, r.centerY() + d(16), text);
    }

    private void drawIcon(Canvas canvas, int i, float cx, float cy, int color) {
        paint.setShader(null);
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.BUTT);
        if (i == 0) {
            // Shield with dot.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setStrokeJoin(Paint.Join.ROUND);
            android.graphics.Path shield = new android.graphics.Path();
            shield.moveTo(cx, cy - d(7.5f));
            shield.lineTo(cx + d(6.5f), cy - d(4.5f));
            shield.lineTo(cx + d(6.5f), cy + d(1.5f));
            shield.quadTo(cx + d(6.5f), cy + d(6f), cx, cy + d(8f));
            shield.quadTo(cx - d(6.5f), cy + d(6f), cx - d(6.5f), cy + d(1.5f));
            shield.lineTo(cx - d(6.5f), cy - d(4.5f));
            shield.close();
            canvas.drawPath(shield, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy + d(0.5f), d(2.2f), paint);
        } else if (i == 1) {
            // Lock.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            canvas.drawRoundRect(new RectF(cx - d(6.5f), cy - d(2), cx + d(6.5f), cy + d(7)),
                    d(2.5f), d(2.5f), paint);
            canvas.drawArc(new RectF(cx - d(4), cy - d(8.5f), cx + d(4), cy + d(2)), 180, 180, false, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy + d(2.5f), d(1.5f), paint);
        } else if (i == 2) {
            // Sliders.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx - d(7), cy - d(4), cx + d(7), cy - d(4), paint);
            canvas.drawLine(cx - d(7), cy + d(1), cx + d(7), cy + d(1), paint);
            canvas.drawLine(cx - d(7), cy + d(6), cx + d(7), cy + d(6), paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx + d(2.5f), cy - d(4), d(2.2f), paint);
            canvas.drawCircle(cx - d(3), cy + d(1), d(2.2f), paint);
            canvas.drawCircle(cx + d(1), cy + d(6), d(2.2f), paint);
        } else {
            // Wi-Fi.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(2f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawArc(new RectF(cx - d(8.5f), cy - d(5), cx + d(8.5f), cy + d(8.5f)), 215, 110, false, paint);
            canvas.drawArc(new RectF(cx - d(4.5f), cy - d(1), cx + d(4.5f), cy + d(8.5f)), 220, 100, false, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy + d(5.2f), d(1.8f), paint);
        }
    }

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

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int idx = indexAt(event.getX(), event.getY());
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

    private int indexAt(float x, float y) {
        for (int i = 0; i < tileRects.length; i++) {
            if (tileRects[i].contains(x, y)) {
                return i;
            }
        }
        return -1;
    }
}
