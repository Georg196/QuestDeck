package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** "Wi-Fi приём" tab in neon glass style. */
public class UploadPanelView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private String url = null;
    private boolean running = false;
    private String message = "";
    private int receivedCount = 0;

    public UploadPanelView(Context context) {
        super(context);
    }

    public void setState(String url, boolean running, String message, int receivedCount) {
        this.url = url;
        this.running = running;
        this.message = message == null ? "" : message;
        this.receivedCount = receivedCount;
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
        setMeasuredDimension(w, (int) d(620));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        if (w <= 0) {
            return;
        }
        float x0 = d(28);

        Ui.setText(text, this, 27f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Wi-Fi приём APK и обложек", x0, d(58), text);

        Ui.setText(text, this, 13.5f, Ui.MUTED, Typeface.NORMAL);
        drawLines(canvas, wrap(
                "Отправьте APK или обложку с компьютера: шлем сохранит APK в архиве и предложит установить, а картинку подхватит в библиотеке.",
                x0, d(88), w - d(56), sp(19.5f), 2));

        float top = d(122);
        float bottom = top + d(238);
        rect.set(d(24), top, w - d(24), bottom);
        Ui.drawGlass(canvas, rect, d(28), d(1.2f), paint, false);

        float innerX = rect.left + d(26);

        drawStep(canvas, "1", "ОТКРОЙТЕ ЭТОТ АДРЕС В БРАУЗЕРЕ НА ПК ИЛИ ТЕЛЕФОНЕ",
                innerX, top + d(36));

        if (url != null && running) {
            Ui.setText(text, this, 27f, Ui.TEXT, Typeface.BOLD);
            text.setTextAlign(Paint.Align.LEFT);
            text.setShader(new LinearGradient(innerX, 0, rect.right - d(26), 0,
                    new int[]{Ui.CYAN, 0xFF9B8CFF, Ui.PINK}, null, Shader.TileMode.CLAMP));
            canvas.drawText(Ui.ellipsize(url, rect.width() - d(52), text), innerX, top + d(86), text);
            text.setShader(null);
        } else {
            Ui.setText(text, this, 21f, Ui.RED, Typeface.BOLD);
            text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Wi-Fi недоступен или сервер не запущен", innerX, top + d(84), text);
        }

        drawStep(canvas, "2", "ПЕРЕТАЩИТЕ APK ИЛИ ОБЛОЖКУ В ОКНО БРАУЗЕРА", innerX, top + d(128));
        drawStep(canvas, "3", "ПОДТВЕРДИТЕ УСТАНОВКУ APK В ШЛЕМЕ", innerX, top + d(166));

        Ui.setText(text, this, 11.5f, Ui.MUTED, Typeface.NORMAL);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Компьютер и шлем в одной Wi-Fi сети · одиночные APK и обложки PNG/JPG",
                innerX, top + d(208), text);

        // Status.
        float sy = bottom + d(40);
        boolean ok = running && url != null;
        float dotX = d(35);
        float dotY = sy - d(5);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new android.graphics.RadialGradient(dotX, dotY, d(11),
                new int[]{ok ? 0x995EF2A0 : 0x99FF7B8A, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(dotX, dotY, d(11), paint);
        paint.setShader(null);
        paint.setColor(ok ? Ui.GREEN : Ui.RED);
        canvas.drawCircle(dotX, dotY, d(4.2f), paint);

        Ui.setText(text, this, 14f, ok ? Ui.GREEN : Ui.RED, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        String status = ok ? "Сервер работает · принято файлов: " + receivedCount : "Сервер не запущен";
        canvas.drawText(status, d(52), sy, text);

        float metaY = sy + d(26);
        if (!message.isEmpty()) {
            Ui.setText(text, this, 13f, Ui.MUTED, Typeface.NORMAL);
            List<String> msgLines = wrap(message, x0, metaY, w - d(56), sp(18.5f), 3);
            drawLines(canvas, msgLines);
            metaY += sp(18.5f) * Math.max(1, msgLines.size()) + d(6);
        }

        // Glass hint card.
        float hintTop = Math.max(metaY + d(2), bottom + d(116));
        rect.set(d(24), hintTop, w - d(24), hintTop + d(116));
        Ui.drawGlass(canvas, rect, d(24), d(1.1f), paint, false);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left + d(18), 0, rect.left + d(30), 0,
                Ui.CYAN, Ui.PINK, Shader.TileMode.CLAMP));
        canvas.drawCircle(rect.left + d(25), rect.top + d(25), d(4.2f), paint);
        paint.setShader(null);
        Ui.setText(text, this, 9f, Ui.CYAN, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        text.setLetterSpacing(0.08f);
        canvas.drawText("АРХИВ И ОБЛОЖКИ", rect.left + d(38), rect.top + d(28.5f), text);
        text.setLetterSpacing(0f);
        Ui.setText(text, this, 12.5f, Ui.MUTED, Typeface.NORMAL);
        drawLines(canvas, wrap(
                "Каждый загруженный APK остаётся в архиве. Обложку назовите по имени пакета или названию игры — она появится на карточке в «Библиотеке».",
                rect.left + d(18), rect.top + d(53), rect.width() - d(36), sp(18f), 3));
    }

    private void drawStep(Canvas canvas, String num, String label, float x, float baseline) {
        float cy = baseline - sp(3.8f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(x, cy - d(10), x + d(20), cy + d(10),
                0x445CE1FF, 0x44FF7AD9, Shader.TileMode.CLAMP));
        canvas.drawCircle(x + d(9.5f), cy, d(10f), paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1));
        paint.setColor(0x66FFFFFF);
        canvas.drawCircle(x + d(9.5f), cy, d(10f), paint);
        Ui.setText(text, this, 10.5f, Ui.CYAN, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(num, x + d(9.5f), cy - sp(1.2f), text);

        Ui.setText(text, this, 10.5f, Ui.CYAN, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        text.setLetterSpacing(0.08f);
        canvas.drawText(label, x + d(27), baseline, text);
        text.setLetterSpacing(0f);
    }

    private void drawLines(Canvas canvas, List<String> lines) {
        for (String line : lines) {
            canvas.drawText(line, lineX, lineY, text);
            lineY += lineStep;
        }
    }

    private float lineX;
    private float lineY;
    private float lineStep;

    private List<String> wrap(String value, float x, float baseline, float maxWidth, float lineHeight, int maxLines) {
        lineX = x;
        lineY = baseline;
        lineStep = lineHeight;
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
                        line.setLength(0);
                        break;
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
}
