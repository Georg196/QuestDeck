package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Steam-style cover library: portrait cards with favorites, categories and a filter bar. */
public class LibraryView extends View {
    public interface Listener {
        void onOpen(AppEntry entry);
        void onMenu(AppEntry entry);
        void onFilterSelected(String key);
        void onFavoriteToggle(AppEntry entry);
        void onInstallApk();
        void onManageCategories();
        void onCatalogRefresh();
        void onSearchRequested();
        void onCatalogFilterRequested();
    }

    public static class Chip {
        public final String key;
        public final String title;

        public Chip(String key, String title) {
            this.key = key;
            this.title = title;
        }
    }

    public static final String MANAGE_KEY = "__manage";
    public static final String SEARCH_KEY = "__search";
    public static final String FILTER_KEY = "__filter";

    private final List<AppEntry> items = new ArrayList<>();
    private final List<Chip> chips = new ArrayList<>();
    private final List<RectF> chipRects = new ArrayList<>();
    private String selectedFilter = "all";
    private Listener listener;
    private String emptyTitle = "Здесь пусто";
    private String emptyText = "";
    private int totalCount = 0;
    private int favoriteCount = 0;

    private int cols = 4;
    private int cardW = 0;
    private int cardH = 0;
    private float padPx = 0;
    private float gapPx = 0;
    private float headerH = 0;
    private float chipsH = 0;
    private int measuredW = 0;
    private final RectF installRect = new RectF();
    private final RectF qlRect = new RectF();
    private int pressedIndex = -1;
    private int pressedChip = -1;
    private boolean pressedInstall = false;
    private boolean pressedQl = false;
    private boolean catalogBusy = false;
    private int catalogCount = 0;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF barRect = new RectF();
    private final RectF dstRect = new RectF();
    private final Rect srcRect = new Rect();
    private final Path clipPath = new Path();
    private final Path starPath = new Path();

    public LibraryView(Context context) {
        super(context);
        setFocusable(true);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setFilters(List<Chip> list, String selected) {
        chips.clear();
        if (list != null) {
            chips.addAll(list);
        }
        selectedFilter = selected == null ? "all" : selected;
        requestLayout();
        invalidate();
    }

    public void setData(List<AppEntry> entries, int totalCount, int favoriteCount,
                        String emptyTitle, String emptyText) {
        items.clear();
        if (entries != null) {
            items.addAll(entries);
        }
        this.totalCount = totalCount;
        this.favoriteCount = favoriteCount;
        this.emptyTitle = emptyTitle == null ? "Здесь пусто" : emptyTitle;
        this.emptyText = emptyText == null ? "" : emptyText;
        pressedIndex = -1;
        pressedChip = -1;
        pressedInstall = false;
        pressedQl = false;
        requestLayout();
        invalidate();
    }

    /** Updates the QLoader header button state and the number of games in the catalog. */
    public void setCatalogState(boolean busy, int count) {
        catalogBusy = busy;
        catalogCount = count;
        invalidate();
    }

    private float d(float v) {
        return Ui.dp(this, v);
    }

    private float sp(float v) {
        return Ui.sp(this, v);
    }

    private float chipsTop() {
        return padPx + d(76);
    }

    private void layoutChips(int w) {
        chipRects.clear();
        float x = padPx;
        float y = chipsTop();
        float chipH = d(40);
        float gap = d(10);
        float rowGap = d(10);
        float maxX = w - padPx;
        for (int i = 0; i < chips.size(); i++) {
            Ui.setText(text, this, 13f, 0xFFFFFFFF, Typeface.BOLD);
            float tw = text.measureText(chips.get(i).title);
            float cw = Math.min(Math.max(d(64), tw + d(32)), maxX - padPx);
            if (x + cw > maxX && x > padPx) {
                x = padPx;
                y += chipH + rowGap;
            }
            chipRects.add(new RectF(x, y, x + cw, y + chipH));
            x += cw + gap;
        }
        chipsH = chips.isEmpty() ? 0 : (y + chipH) - chipsTop();
        float buttonW = d(174);
        installRect.set(w - padPx - buttonW, padPx + d(8), w - padPx, padPx + d(52));
        float qlW = d(150);
        float qlGap = d(12);
        qlRect.set(installRect.left - qlGap - qlW, padPx + d(8), installRect.left - qlGap, padPx + d(52));
        headerH = chipsTop() + chipsH + d(14);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        if (w <= 0) {
            w = getResources().getDisplayMetrics().widthPixels;
        }
        measuredW = w;
        padPx = d(18);
        gapPx = d(16);
        float minCard = d(210);
        cols = Math.max(1, (int) Math.floor((w - 2 * padPx + gapPx) / (minCard + gapPx)));
        cardW = (int) ((w - 2 * padPx - (cols - 1) * gapPx) / cols);
        cardH = (int) (cardW * 1.34f);
        layoutChips(w);

        int rows = (items.size() + cols - 1) / cols;
        int h = (int) (headerH + rows * (cardH + gapPx) + padPx);
        if (items.isEmpty()) {
            h = Math.max(h, (int) d(470));
        }
        setMeasuredDimension(w, Math.max(h, MeasureSpec.getSize(heightMeasureSpec)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        if (w <= 0 || cardW <= 0) {
            return;
        }
        if (w != measuredW || chipRects.size() != chips.size()) {
            measuredW = w;
            layoutChips(w);
        }
        drawHeader(canvas, w);
        for (int i = 0; i < chips.size() && i < chipRects.size(); i++) {
            drawChip(canvas, i);
        }
        if (items.isEmpty()) {
            drawEmpty(canvas, w);
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            RectF r = cardRect(i);
            drawCard(canvas, items.get(i), r.left, r.top, i == pressedIndex);
        }
    }

    private void drawHeader(Canvas canvas, int w) {
        Ui.setText(text, this, 27f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Библиотека", padPx + d(4), padPx + d(40), text);

        Ui.setText(text, this, 12.5f, Ui.MUTED, Typeface.NORMAL);
        String sub = "Приложений: " + totalCount + " · в избранном: " + favoriteCount;
        if (catalogCount > 0) {
            sub = sub + " · в каталоге: " + catalogCount;
        }
        canvas.drawText(Ui.ellipsize(sub, w - padPx * 2 - d(372), text),
                padPx + d(4), padPx + d(62), text);

        // QLoader catalog button.
        RectF qr = qlRect;
        float qRadius = qr.height() / 2f;
        Ui.drawGlass(canvas, qr, qRadius, d(1.2f), paint, pressedQl || catalogBusy);
        if (catalogBusy) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x335CE1FF);
            canvas.drawRoundRect(qr, qRadius, qRadius, paint);
        }
        Ui.setText(text, this, 13f, catalogBusy ? Ui.CYAN : 0xFFFFFFFF, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics qfm = text.getFontMetrics();
        String qlLabel = catalogBusy ? "Загрузка…" : "YAAS";
        canvas.drawText(Ui.ellipsize(qlLabel, qr.width() - d(16), text), qr.centerX(),
                qr.centerY() - (qfm.ascent + qfm.descent) / 2f, text);

        RectF r = installRect;
        float radius = r.height() / 2f;
        Ui.drawGlass(canvas, r, radius, d(1.2f), paint, pressedInstall);
        if (pressedInstall) {
            Ui.drawNeonRim(canvas, r, radius, d(2f), paint, Ui.CYAN, Ui.VIOLET);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                pressedInstall ? 0xCC5CE1FF : 0xFF5CE1FF, pressedInstall ? 0xCC8B7BFF : 0xFF8B7BFF,
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, radius, radius, paint);
        paint.setShader(null);
        Ui.setText(text, this, 13.5f, 0xFFFFFFFF, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText("＋ Установить APK", r.centerX(),
                r.centerY() - (fm.ascent + fm.descent) / 2f, text);
    }

    private void drawChip(Canvas canvas, int i) {
        RectF r = chipRects.get(i);
        Chip chip = chips.get(i);
        boolean selected = chip.key.equals(selectedFilter);
        boolean pressed = pressedChip == i;
        float radius = r.height() / 2f;
        Ui.setText(text, this, 13f, 0xFFFFFFFF, Typeface.BOLD);
        if (selected) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    pressed ? 0xFF39C8F2 : Ui.CYAN, pressed ? 0xFF6C5BE2 : Ui.VIOLET,
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, radius, radius, paint);
            paint.setShader(null);
            Ui.setText(text, this, 13f, 0xFFFFFFFF, Typeface.BOLD);
        } else {
            Ui.drawGlass(canvas, r, radius, d(1f), paint, pressed);
            boolean manage = MANAGE_KEY.equals(chip.key);
            Ui.setText(text, this, 13f, manage ? Ui.CYAN : Ui.MUTED, Typeface.NORMAL);
        }
        text.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(Ui.ellipsize(chip.title, r.width() - d(18), text), r.centerX(),
                r.centerY() - (fm.ascent + fm.descent) / 2f, text);
    }

    private RectF cardRect(int idx) {
        int row = idx / cols;
        int col = idx % cols;
        float left = padPx + col * (cardW + gapPx);
        float top = headerH + row * (cardH + gapPx);
        rect.set(left, top, left + cardW, top + cardH);
        return rect;
    }

    private void drawCard(Canvas canvas, AppEntry e, float left, float top, boolean pressed) {
        rect.set(left, top, left + cardW, top + cardH);
        float radius = d(22);

        if (pressed) {
            Ui.drawNeonRim(canvas, rect, radius, d(2.5f), paint, Ui.CYAN, Ui.VIOLET);
        }

        canvas.save();
        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.clipPath(clipPath);
        drawCover(canvas, e, rect);
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1.2f));
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                0x88FFFFFF, 0x22FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setShader(null);

        // Status line under the title.
        String status;
        int statusColor;
        if (e.statusText != null && !e.statusText.isEmpty()) {
            status = e.statusText;
            statusColor = e.statusColor != 0 ? e.statusColor : Ui.TEXT;
        } else {
            status = e.installed ? "Установлено" : "В архиве";
            if (e.category != null && !e.category.isEmpty()) {
                status = status + " · " + e.category;
            }
            statusColor = e.installed ? Ui.GREEN : Ui.AMBER;
        }
        Ui.setText(text, this, 11.5f, statusColor, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(Ui.ellipsize(status, cardW - d(28), text),
                rect.left + d(14), rect.bottom - d(14), text);

        // Download progress bar (top of the card, under the glass controls).
        if (e.progress >= 0) {
            drawProgress(canvas, rect, e.progress);
        }

        // Title: up to two lines.
        Ui.setText(text, this, 15.5f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        String[] lines = wrap2(e.label, cardW - d(28), text);
        if (lines[1] != null) {
            canvas.drawText(lines[0], rect.left + d(14), rect.bottom - d(57), text);
            canvas.drawText(lines[1], rect.left + d(14), rect.bottom - d(36), text);
        } else if (lines[0] != null) {
            canvas.drawText(lines[0], rect.left + d(14), rect.bottom - d(36), text);
        }

        // Favorite star (top-left).
        float sx = rect.left + d(26);
        float sy = rect.top + d(26);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x73070A16);
        canvas.drawCircle(sx, sy, d(16), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1));
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(sx, sy, d(16), paint);
        buildStar(sx, sy, d(8.8f), d(4f));
        if (e.favorite) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.AMBER);
            canvas.drawPath(starPath, paint);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.5f));
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(0xF2FFFFFF);
            canvas.drawPath(starPath, paint);
            paint.setStrokeJoin(Paint.Join.MITER);
        }

        // Glass "⋮" menu button (top-right).
        float mx = rect.right - d(26);
        float my = rect.top + d(26);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x73070A16);
        canvas.drawCircle(mx, my, d(15), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1));
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(mx, my, d(15), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xF2FFFFFF);
        canvas.drawCircle(mx, my - d(4.4f), d(1.6f), paint);
        canvas.drawCircle(mx, my, d(1.6f), paint);
        canvas.drawCircle(mx, my + d(4.4f), d(1.6f), paint);
    }

    private void drawProgress(Canvas canvas, RectF card, int progress) {
        float left = card.left + d(14);
        float right = card.right - d(14);
        float top = card.top + d(50);
        float h = d(5);
        barRect.set(left, top, right, top + h);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0x66070A16);
        canvas.drawRoundRect(barRect, h / 2f, h / 2f, paint);
        int p = Math.max(0, Math.min(100, progress));
        float w = (right - left) * p / 100f;
        if (w > 0) {
            barRect.set(left, top, left + Math.max(w, h), top + h);
            paint.setShader(new LinearGradient(left, top, right, top + h,
                    Ui.CYAN, Ui.VIOLET, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(barRect, h / 2f, h / 2f, paint);
            paint.setShader(null);
        }
    }

    private void drawCover(Canvas canvas, AppEntry e, RectF r) {
        paint.setStyle(Paint.Style.FILL);
        if (e.cover != null) {
            centerCrop(canvas, e.cover, r);
        } else {
            int base = fallbackColor(e.packageName);
            paint.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    base, darken(base, 0.35f), Shader.TileMode.CLAMP));
            canvas.drawRect(r, paint);
            paint.setShader(null);

            float cx = r.centerX();
            float cy = r.top + r.height() * 0.38f;
            float glowR = r.width() * 0.55f;
            paint.setShader(new RadialGradient(cx, cy, glowR, 0x55FFFFFF, 0x00FFFFFF,
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, glowR, paint);
            paint.setShader(null);

            if (e.icon != null) {
                float s = Math.min(r.width() * 0.5f, r.height() * 0.4f);
                dstRect.set(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f);
                paint.setColor(0xFF0B1020);
                canvas.drawRoundRect(dstRect, d(20), d(20), paint);
                canvas.save();
                clipPath.reset();
                clipPath.addRoundRect(dstRect, d(20), d(20), Path.Direction.CW);
                canvas.clipPath(clipPath);
                canvas.drawBitmap(e.icon, null, dstRect, paint);
                canvas.restore();
            } else {
                String letter = (e.label != null && !e.label.isEmpty())
                        ? e.label.substring(0, 1).toUpperCase() : "?";
                Ui.setText(text, this, 42f, Color.WHITE, Typeface.BOLD);
                text.setTextAlign(Paint.Align.CENTER);
                Paint.FontMetrics fm = text.getFontMetrics();
                canvas.drawText(letter, cx, cy - (fm.ascent + fm.descent) / 2f, text);
            }
        }

        // Bottom scrim for the title and status.
        paint.setShader(new LinearGradient(0, r.top + r.height() * 0.3f, 0, r.bottom,
                new int[]{0x00070A16, 0xB3070A16, 0xFF070A16},
                new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(r, paint);
        paint.setShader(null);

        // Top scrim for the star and menu buttons.
        float topH = d(66);
        paint.setShader(new LinearGradient(0, r.top, 0, r.top + topH,
                0x80070A16, 0x00070A16, Shader.TileMode.CLAMP));
        canvas.drawRect(r.left, r.top, r.right, r.top + topH, paint);
        paint.setShader(null);
    }

    private void centerCrop(Canvas canvas, Bitmap bmp, RectF dst) {
        float bw = bmp.getWidth();
        float bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0) {
            return;
        }
        float scale = Math.max(dst.width() / bw, dst.height() / bh);
        float sw = dst.width() / scale;
        float sh = dst.height() / scale;
        float sx = (bw - sw) / 2f;
        float sy = (bh - sh) / 2f;
        srcRect.set(Math.round(sx), Math.round(sy), Math.round(sx + sw), Math.round(sy + sh));
        canvas.drawBitmap(bmp, srcRect, dst, paint);
    }

    private void buildStar(float cx, float cy, float outer, float inner) {
        starPath.reset();
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 5;
            float rr = (i % 2 == 0) ? outer : inner;
            float x = cx + (float) (Math.cos(angle) * rr);
            float y = cy + (float) (Math.sin(angle) * rr);
            if (i == 0) {
                starPath.moveTo(x, y);
            } else {
                starPath.lineTo(x, y);
            }
        }
        starPath.close();
    }

    private void drawEmpty(Canvas canvas, int w) {
        float cx = w / 2f;
        float top = headerH + d(30);
        float cardW = Math.min(w - d(48), d(600));
        rect.set(cx - cardW / 2f, top, cx + cardW / 2f, top + d(290));
        Ui.drawGlass(canvas, rect, d(32), d(1.2f), paint, false);

        float oy = rect.top + d(68);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, oy, d(58), new int[]{0x555CE1FF, 0x00000000},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, oy, d(58), paint);
        paint.setShader(new LinearGradient(cx - d(30), oy - d(30), cx + d(30), oy + d(30),
                new int[]{Ui.CYAN, 0xFF8B7BFF, Ui.PINK}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, oy, d(30), paint);
        paint.setShader(null);
        buildStar(cx, oy, d(14), d(6.2f));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF07101E);
        canvas.drawPath(starPath, paint);

        Ui.setText(text, this, 21f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(emptyTitle, cx, rect.top + d(136), text);

        Ui.setText(text, this, 13.5f, Ui.MUTED, Typeface.NORMAL);
        float maxW = cardW - d(64);
        float y = rect.top + d(168);
        for (String para : emptyText.split("\n")) {
            for (String line : wrapAll(para, maxW, text)) {
                canvas.drawText(line, cx, y, text);
                y += sp(20f);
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

    private RectF hitCard(int idx) {
        int row = idx / cols;
        int col = idx % cols;
        float left = padPx + col * (cardW + gapPx);
        float top = headerH + row * (cardH + gapPx);
        rect.set(left, top, left + cardW, top + cardH);
        return rect;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float ex = event.getX();
        float ey = event.getY();
        int chipIdx = chipAt(ex, ey);
        int idx = indexAt(ex, ey);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                pressedQl = qlRect.contains(ex, ey);
                pressedInstall = !pressedQl && installRect.contains(ex, ey);
                if (pressedQl || pressedInstall) {
                    pressedChip = -1;
                    pressedIndex = -1;
                } else if (chipIdx >= 0) {
                    pressedChip = chipIdx;
                    pressedIndex = -1;
                } else {
                    pressedChip = -1;
                    pressedIndex = idx;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressedQl) {
                    boolean now = qlRect.contains(ex, ey);
                    if (now != pressedQl) {
                        pressedQl = now;
                        invalidate();
                    }
                } else if (pressedInstall) {
                    boolean now = installRect.contains(ex, ey);
                    if (now != pressedInstall) {
                        pressedInstall = now;
                        invalidate();
                    }
                } else if (pressedChip >= 0) {
                    int f = chipAt(ex, ey);
                    if (f != pressedChip) {
                        pressedChip = f;
                        invalidate();
                    }
                } else if (pressedIndex != idx) {
                    pressedIndex = idx;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean wasQl = pressedQl;
                boolean wasInstall = pressedInstall;
                int wasChip = pressedChip;
                int was = pressedIndex;
                pressedQl = false;
                pressedInstall = false;
                pressedChip = -1;
                pressedIndex = -1;
                invalidate();
                if (wasQl) {
                    if (qlRect.contains(ex, ey) && listener != null) {
                        listener.onCatalogRefresh();
                        performClick();
                    }
                } else if (wasInstall) {
                    if (installRect.contains(ex, ey) && listener != null) {
                        listener.onInstallApk();
                        performClick();
                    }
                } else if (wasChip >= 0) {
                    if (wasChip == chipAt(ex, ey) && wasChip < chips.size() && listener != null) {
                        onChipActivated(chips.get(wasChip).key);
                        performClick();
                    }
                } else if (was >= 0 && was == idx && was < items.size() && listener != null) {
                    AppEntry e = items.get(was);
                    if (isStarHit(was, ex, ey)) {
                        listener.onFavoriteToggle(e);
                    } else if (isMenuHit(was, ex, ey)) {
                        listener.onMenu(e);
                    } else {
                        listener.onOpen(e);
                    }
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressedIndex = -1;
                pressedChip = -1;
                pressedInstall = false;
                pressedQl = false;
                invalidate();
                return false;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void onChipActivated(String key) {
        if (listener == null) {
            return;
        }
        if (MANAGE_KEY.equals(key)) {
            listener.onManageCategories();
        } else if (SEARCH_KEY.equals(key)) {
            listener.onSearchRequested();
        } else if (FILTER_KEY.equals(key)) {
            listener.onCatalogFilterRequested();
        } else {
            listener.onFilterSelected(key);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private int chipAt(float x, float y) {
        for (int i = 0; i < chipRects.size() && i < chips.size(); i++) {
            if (chipRects.get(i).contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    private int indexAt(float x, float y) {
        if (items.isEmpty() || cardW <= 0) {
            return -1;
        }
        if (x < padPx || y < headerH) {
            return -1;
        }
        float stepX = cardW + gapPx;
        float stepY = cardH + gapPx;
        float relY = y - headerH;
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

    private boolean isStarHit(int idx, float x, float y) {
        RectF r = hitCard(idx);
        return Math.hypot(x - (r.left + d(26)), y - (r.top + d(26))) <= d(26);
    }

    private boolean isMenuHit(int idx, float x, float y) {
        RectF r = hitCard(idx);
        return Math.hypot(x - (r.right - d(26)), y - (r.top + d(26))) <= d(26);
    }

    private String[] wrap2(String value, float maxWidth, Paint p) {
        String[] out = new String[2];
        String s = value == null ? "" : value.trim();
        if (p.measureText(s) <= maxWidth) {
            out[0] = Ui.ellipsize(s, maxWidth, p);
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
            out[0] = Ui.ellipsize(s, maxWidth, p);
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
        out[1] = Ui.ellipsize(rest.toString(), maxWidth, p);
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
                line.append(Ui.ellipsize(word, maxWidth, p));
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }
}
