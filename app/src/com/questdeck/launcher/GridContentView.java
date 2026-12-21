package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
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

/** Scrollable grid of frosted-glass application cards drawn directly on a canvas. */
public class GridContentView extends View {
    public interface Listener {
        void onOpen(AppEntry entry);
        void onMenu(AppEntry entry);
        void onFilterSelected(String key);
    }

    private static final String[] FILTER_KEYS = {"all", "games", "programs", "system", "hidden"};
    private static final String[] FILTER_TITLES = {"Все", "Игры", "Программы", "Системные", "Скрытые"};
    private final RectF[] filterRects = {new RectF(), new RectF(), new RectF(), new RectF(), new RectF()};
    private String selectedFilter = "all";
    private int pressedFilter = -1;
    private float filterBarH = 0;

    private final List<AppEntry> items = new ArrayList<>();
    private Listener listener;
    private boolean archiveMode = false;
    private String emptyTitle = "Здесь пусто";
    private String emptyText = "";

    private int cols = 3;
    private int cardW = 0;
    private int cardH = 0;
    private float padPx = 0;
    private float gapPx = 0;
    private int pressedIndex = -1;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF tmpRect = new RectF();
    private final Path clipPath = new Path();

    public GridContentView(Context context) {
        super(context);
        setFocusable(true);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSelectedFilter(String key) {
        selectedFilter = key == null ? "all" : key;
        invalidate();
    }

    public void setData(List<AppEntry> entries, boolean archiveMode, String emptyTitle, String emptyText) {
        items.clear();
        if (entries != null) {
            items.addAll(entries);
        }
        this.archiveMode = archiveMode;
        this.emptyTitle = emptyTitle;
        this.emptyText = emptyText == null ? "" : emptyText;
        pressedIndex = -1;
        requestLayout();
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
        padPx = d(18);
        gapPx = d(16);
        float minCard = d(198);
        int c = Math.max(1, (int) Math.floor((w - 2 * padPx + gapPx) / (minCard + gapPx)));
        if (items.isEmpty()) {
            c = 3;
        }
        c = Math.max(1, Math.min(c, Math.max(1, items.size())));
        cols = c;
        cardW = (int) ((w - 2 * padPx - (c - 1) * gapPx) / c);
        cardH = (int) d(160);
        filterBarH = archiveMode ? 0 : d(62);

        int rows = (items.size() + cols - 1) / cols;
        int h = (int) (padPx + filterBarH + rows * (cardH + gapPx) + padPx);
        if (items.isEmpty()) {
            h = Math.max(h, (int) d(440));
        }
        setMeasuredDimension(w, Math.max(h, MeasureSpec.getSize(heightMeasureSpec)));
    }

    private void drawFilterBar(Canvas canvas, int w) {
        float x = padPx;
        float top = padPx;
        float h = d(42);
        for (int i = 0; i < FILTER_KEYS.length; i++) {
            Ui.setText(text, this, 13.5f, 0xFFFFFFFF, Typeface.BOLD);
            float tw = text.measureText(FILTER_TITLES[i]);
            float pw = Math.max(d(64), tw + d(28));
            RectF r = filterRects[i];
            r.set(x, top, x + pw, top + h);
            boolean sel = FILTER_KEYS[i].equals(selectedFilter);
            boolean pressed = pressedFilter == i;
            float radius = h / 2f;
            if (sel) {
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                        pressed ? 0xFF39C8F2 : Ui.CYAN, pressed ? 0xFF6C5BE2 : Ui.VIOLET, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(r, radius, radius, paint);
                paint.setShader(null);
                Ui.setText(text, this, 13.5f, 0xFFFFFFFF, Typeface.BOLD);
            } else {
                Ui.drawGlass(canvas, r, radius, d(1f), paint, pressed);
                Ui.setText(text, this, 13.5f, Ui.MUTED, Typeface.NORMAL);
            }
            text.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(FILTER_TITLES[i], r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2f, text);
            x = r.right + d(8);
        }
    }

    private int filterIndexAt(float x, float y) {
        if (archiveMode) {
            return -1;
        }
        for (int i = 0; i < filterRects.length; i++) {
            if (filterRects[i].contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        if (w <= 0 || cardW <= 0) {
            return;
        }
        if (!archiveMode) {
            drawFilterBar(canvas, w);
        }
        if (items.isEmpty()) {
            drawEmpty(canvas, w);
            return;
        }
        float baseTop = padPx + filterBarH;
        for (int i = 0; i < items.size(); i++) {
            int r = i / cols;
            int c = i % cols;
            float left = padPx + c * (cardW + gapPx);
            float top = baseTop + r * (cardH + gapPx);
            drawCard(canvas, items.get(i), left, top, i == pressedIndex);
        }
    }

    private void drawCard(Canvas canvas, AppEntry e, float left, float top, boolean pressed) {
        rect.set(left, top, left + cardW, top + cardH);
        float radius = d(26);

        if (pressed) {
            Ui.drawNeonRim(canvas, rect, radius, d(2.5f), paint, Ui.CYAN, Ui.VIOLET);
        }
        Ui.drawGlass(canvas, rect, radius, d(1.2f), paint, pressed);

        float iconSize = d(72);
        float iconLeft = rect.centerX() - iconSize / 2f;
        float iconTop = rect.top + d(22);
        drawIcon(canvas, e, iconLeft, iconTop, iconSize, pressed);

        // Label: up to two lines, centered under the icon.
        Ui.setText(text, this, 15.5f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        float maxW = cardW - d(24);
        String[] lines = wrap2(e.label, maxW, text);
        float baseline = iconTop + iconSize + d(25);
        if (lines[0] != null) {
            canvas.drawText(lines[0], rect.centerX(), baseline, text);
        }
        if (lines[1] != null) {
            canvas.drawText(lines[1], rect.centerX(), baseline + sp(19f), text);
        }

        // Glass "⋮" menu button.
        float mx = rect.right - d(24);
        float my = rect.top + d(24);
        float mr = d(13);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(pressed ? new LinearGradient(mx - mr, my - mr, mx + mr, my + mr,
                Ui.CYAN, Ui.VIOLET, Shader.TileMode.CLAMP) : null);
        paint.setColor(pressed ? Ui.CYAN : 0x2EFFFFFF);
        canvas.drawCircle(mx, my, mr, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1));
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(mx, my, mr, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xF2FFFFFF);
        canvas.drawCircle(mx, my - d(4.2f), d(1.5f), paint);
        canvas.drawCircle(mx, my, d(1.5f), paint);
        canvas.drawCircle(mx, my + d(4.2f), d(1.5f), paint);
    }

    private void drawIcon(Canvas canvas, AppEntry e, float left, float top, float size, boolean pressed) {
        tmpRect.set(left, top, left + size, top + size);
        float radius = d(20);

        // Neon halo behind the icon.
        paint.setStyle(Paint.Style.FILL);
        float glowSpread = d(pressed ? 9 : 6);
        RectF glow = new RectF(left - glowSpread, top - glowSpread,
                left + size + glowSpread, top + size + glowSpread);
        paint.setShader(new LinearGradient(glow.left, glow.top, glow.right, glow.bottom,
                pressed ? 0x665CE1FF : 0x3D5CE1FF, pressed ? 0x66FF7AD9 : 0x338B7BFF,
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(glow, radius + glowSpread, radius + glowSpread, paint);
        paint.setShader(null);

        if (e.icon != null) {
            canvas.save();
            clipPath.reset();
            clipPath.addRoundRect(tmpRect, radius, radius, Path.Direction.CW);
            canvas.clipPath(clipPath);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(0xFF0B1020);
            canvas.drawRect(tmpRect, paint);
            canvas.drawBitmap(e.icon, null, tmpRect, paint);
            canvas.restore();
        } else {
            int base = fallbackColor(e.packageName);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(left, top, left + size, top + size,
                    base, darken(base, 0.5f), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(tmpRect, radius, radius, paint);
            paint.setShader(null);
            String letter = (e.label != null && !e.label.isEmpty())
                    ? e.label.substring(0, 1).toUpperCase() : "?";
            Ui.setText(text, this, 29f, Color.WHITE, Typeface.BOLD);
            text.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(letter, tmpRect.centerX(),
                    tmpRect.centerY() - (fm.ascent + fm.descent) / 2f, text);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1.1f));
        paint.setShader(new LinearGradient(tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.bottom,
                0x88FFFFFF, 0x22FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(tmpRect, radius, radius, paint);
        paint.setShader(null);
    }

    private void drawEmpty(Canvas canvas, int w) {
        float cx = w / 2f;
        float cy = getHeight() / 2f;
        float cardW = Math.min(w - d(48), d(560));
        rect.set(cx - cardW / 2f, cy - d(150), cx + cardW / 2f, cy + d(150));
        Ui.drawGlass(canvas, rect, d(32), d(1.2f), paint, false);

        // Neon orb with shield.
        float oy = rect.top + d(68);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, oy, d(58), new int[]{0x555CE1FF, 0x00000000},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, oy, d(58), paint);
        paint.setShader(new LinearGradient(cx - d(30), oy - d(30), cx + d(30), oy + d(30),
                new int[]{Ui.CYAN, 0xFF8B7BFF, Ui.PINK}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, oy, d(30), paint);
        paint.setShader(null);
        Path check = new Path();
        check.moveTo(cx - d(12), oy);
        check.lineTo(cx - d(3), oy + d(9));
        check.lineTo(cx + d(13), oy - d(9));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(4));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xFF07101E);
        canvas.drawPath(check, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);

        Ui.setText(text, this, 22f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(emptyTitle, cx, rect.top + d(132), text);

        Ui.setText(text, this, 13.5f, Ui.MUTED, Typeface.NORMAL);
        float maxW = cardW - d(64);
        String[] paragraphs = emptyText.split("\n");
        float y = rect.top + d(160);
        for (String para : paragraphs) {
            for (String line : wrapAll(para, maxW, text)) {
                canvas.drawText(line, cx, y, text);
                y += sp(19.5f);
            }
        }
    }

    private static int fallbackColor(String key) {
        int[] palette = {0xFF2E8BFF, 0xFF7C4DFF, 0xFF00B8A9, 0xFFFF8A3D, 0xFFE5484D,
                0xFF3E63DD, 0xFF12A594, 0xFFD6409F};
        int h = key == null ? 0 : Math.abs(key.hashCode());
        return palette[h % palette.length];
    }

    private static int darken(int color, float factor) {
        return Color.rgb((int) (Color.red(color) * factor),
                (int) (Color.green(color) * factor),
                (int) (Color.blue(color) * factor));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float ex = event.getX();
        float ey = event.getY();
        int filterIdx = filterIndexAt(ex, ey);
        int idx = indexAt(ex, ey);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                if (filterIdx >= 0) {
                    pressedFilter = filterIdx;
                    pressedIndex = -1;
                } else {
                    pressedFilter = -1;
                    pressedIndex = idx;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressedFilter >= 0) {
                    int f = filterIndexAt(ex, ey);
                    if (f != pressedFilter) {
                        pressedFilter = f;
                        invalidate();
                    }
                } else if (pressedIndex != idx) {
                    pressedIndex = idx;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                int wasFilter = pressedFilter;
                int was = pressedIndex;
                pressedFilter = -1;
                pressedIndex = -1;
                invalidate();
                if (wasFilter >= 0) {
                    if (wasFilter == filterIndexAt(ex, ey) && listener != null) {
                        listener.onFilterSelected(FILTER_KEYS[wasFilter]);
                        performClick();
                    }
                } else if (was >= 0 && was == idx && was < items.size()) {
                    AppEntry e = items.get(was);
                    if (isMenuHit(was, ex, ey)) {
                        if (listener != null) {
                            listener.onMenu(e);
                        }
                    } else {
                        if (listener != null) {
                            listener.onOpen(e);
                        }
                    }
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressedIndex = -1;
                pressedFilter = -1;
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
        if (items.isEmpty() || cardW <= 0) {
            return -1;
        }
        float baseTop = padPx + filterBarH;
        if (x < padPx || y < baseTop) {
            return -1;
        }
        float stepX = cardW + gapPx;
        float stepY = cardH + gapPx;
        float relY = y - baseTop;
        int c = (int) ((x - padPx) / stepX);
        int r = (int) (relY / stepY);
        if (c < 0 || c >= cols) {
            return -1;
        }
        float localX = x - padPx - c * stepX;
        float localY = relY - r * stepY;
        if (localX > cardW || localY > cardH) {
            return -1;
        }
        int idx = r * cols + c;
        return idx < items.size() ? idx : -1;
    }

    private boolean isMenuHit(int idx, float x, float y) {
        int r = idx / cols;
        int c = idx % cols;
        float left = padPx + c * (cardW + gapPx);
        float top = padPx + filterBarH + r * (cardH + gapPx);
        float mx = left + cardW - d(24);
        float my = top + d(24);
        float rr = d(24);
        return Math.hypot(x - mx, y - my) <= rr;
    }

    private String[] wrap2(String value, float maxWidth, Paint p) {
        String[] out = new String[2];
        String s = value == null ? "" : value.trim();
        if (p.measureText(s) <= maxWidth) {
            out[0] = ellipsize(s, maxWidth, p);
            return out;
        }
        String[] words = s.split("\\s+");
        StringBuilder first = new StringBuilder();
        int i = 0;
        for (; i < words.length; i++) {
            String candidate = first.length() == 0 ? words[i] : first + " " + words[i];
            if (p.measureText(candidate) <= maxWidth) {
                first.setLength(0);
                first.append(candidate);
            } else {
                break;
            }
        }
        if (first.length() == 0) {
            out[0] = ellipsize(s, maxWidth, p);
            return out;
        }
        out[0] = first.toString();
        StringBuilder rest = new StringBuilder();
        for (; i < words.length; i++) {
            if (rest.length() > 0) {
                rest.append(' ');
            }
            rest.append(words[i]);
        }
        out[1] = ellipsize(rest.toString(), maxWidth, p);
        return out;
    }

    private List<String> wrapAll(String value, float maxWidth, Paint p) {
        List<String> lines = new ArrayList<>();
        String s = value == null ? "" : value.trim();
        if (s.isEmpty()) {
            return lines;
        }
        StringBuilder line = new StringBuilder();
        for (String word : s.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (p.measureText(candidate) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
            } else {
                if (line.length() > 0) {
                    lines.add(line.toString());
                }
                line.setLength(0);
                line.append(ellipsize(word, maxWidth, p));
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }

    private String ellipsize(String s, float maxWidth, Paint p) {
        if (p.measureText(s) <= maxWidth) {
            return s;
        }
        String ellipsis = "…";
        int end = s.length();
        while (end > 1 && p.measureText(s.substring(0, end) + ellipsis) > maxWidth) {
            end--;
        }
        return s.substring(0, end) + ellipsis;
    }
}
