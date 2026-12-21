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

/** Floating glass sidebar with brand, navigation, quick utilities and the neon Oculus Store button. */
public class RailView extends View {
    public interface Listener {
        void onTabSelected(int tab);
        void onStoreClick();
        void onWorkScreenClick();
    }

    private static final String[] TAB_TITLES = {"Приложения", "Библиотека", "Архив", "Wi-Fi", "Steam Link", "Прокси"};
    private static final String[] UTIL_TITLES = {"Пульт", "Голос"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF panel = new RectF();
    private final RectF storeRect = new RectF();
    private final RectF[] tabRects = {new RectF(), new RectF(), new RectF(), new RectF(), new RectF(), new RectF()};
    private final RectF[] utilRects = {new RectF(), new RectF()};
    private final Path path = new Path();

    private Listener listener;
    private int selectedTab = 0;
    private int appCount = 0;
    private int archivePackages = 0;
    private int archiveMissing = 0;
    private long archiveBytes = 0;
    private boolean serverRunning = false;
    private String wifiAddress = null;
    private int pressedTab = -1;
    private boolean pressedStore = false;

    public RailView(Context context) {
        super(context);
        setFocusable(true);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSelectedTab(int tab) {
        selectedTab = tab;
        invalidate();
    }

    public void setStats(int appCount, int archivePackages, int archiveMissing, long archiveBytes,
                         boolean serverRunning, String wifiAddress) {
        this.appCount = appCount;
        this.archivePackages = archivePackages;
        this.archiveMissing = archiveMissing;
        this.archiveBytes = archiveBytes;
        this.serverRunning = serverRunning;
        this.wifiAddress = wifiAddress;
        invalidate();
    }

    private float d(float v) {
        return Ui.dp(this, v);
    }

    private void layoutRects() {
        float w = getWidth();
        float h = getHeight();
        panel.set(d(10), d(10), w - d(8), h - d(10));

        float innerLeft = panel.left + d(12);
        float innerRight = panel.right - d(12);
        float tabH = d(44);
        float gap = d(6);
        float top = panel.top + d(78);
        for (int i = 0; i < 6; i++) {
            float t = top + i * (tabH + gap);
            tabRects[i].set(innerLeft, t, innerRight, t + tabH);
        }
        float utilTop = top + 6 * (tabH + gap) + d(6);
        float utilW = (innerRight - innerLeft - d(8)) / 2f;
        for (int i = 0; i < 2; i++) {
            float l = innerLeft + i * (utilW + d(8));
            utilRects[i].set(l, utilTop, l + utilW, utilTop + d(38));
        }

        float storeBottom = panel.bottom - d(14);
        storeRect.set(innerLeft, storeBottom - d(52), innerRight, storeBottom);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutRects();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        layoutRects();

        Ui.drawGlass(canvas, panel, d(30), d(1.2f), paint, false);
        drawBrand(canvas);
        for (int i = 0; i < 6; i++) {
            drawTab(canvas, i);
        }
        for (int i = 0; i < 2; i++) {
            drawUtility(canvas, i);
        }
        drawStoreButton(canvas);
        drawFooter(canvas);
    }

    private void drawBrand(Canvas canvas) {
        float cx = panel.left + d(34);
        float cy = panel.top + d(40);
        float r = d(15);

        // Neon orb logo.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, r * 2.4f,
                new int[]{0x553FD0FF, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r * 2.4f, paint);
        paint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                new int[]{Ui.CYAN, 0xFF8B7BFF, Ui.PINK}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        paint.setColor(0xE6FFFFFF);
        path.reset();
        path.moveTo(cx, cy - d(6));
        path.lineTo(cx + d(6), cy);
        path.lineTo(cx, cy + d(6));
        path.lineTo(cx - d(6), cy);
        path.close();
        canvas.drawPath(path, paint);

        Ui.setText(text, this, 20f, Ui.TEXT, Typeface.BOLD);
        text.setTextAlign(Paint.Align.LEFT);
        text.setLetterSpacing(0.01f);
        canvas.drawText("QuestDeck", panel.left + d(58), panel.top + d(44), text);
        Ui.setText(text, this, 8f, Ui.MUTED, Typeface.BOLD);
        text.setLetterSpacing(0.16f);
        canvas.drawText("SPATIAL LAUNCHER", panel.left + d(59), panel.top + d(59), text);
        text.setLetterSpacing(0f);
    }

    /** Maps the app tab id (0 apps, 7 library, 1 archive, 2 upload, 3 proxy) to the rail position. */
    private int railSelectedIndex() {
        if (selectedTab == 0) return 0; // Приложения
        if (selectedTab == 7) return 1; // Библиотека
        if (selectedTab == 1) return 2; // Архив
        if (selectedTab == 2) return 3; // Wi-Fi
        if (selectedTab == 3) return 5; // Прокси
        return -1;
    }

    private void drawTab(Canvas canvas, int i) {
        RectF r = tabRects[i];
        boolean selected = i != 4 && i == railSelectedIndex();
        boolean pressed = pressedTab == i;
        float radius = r.height() / 2f;

        if (selected) {
            Ui.drawNeonRim(canvas, r, radius, d(2.5f), paint, Ui.CYAN, Ui.VIOLET);
        }
        Ui.drawGlass(canvas, r, radius, d(1.1f), paint, pressed || selected);

        if (selected) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                    Ui.CYAN, Ui.VIOLET, Shader.TileMode.CLAMP));
            RectF bar = new RectF(r.left + d(7), r.centerY() - d(10),
                    r.left + d(10), r.centerY() + d(10));
            canvas.drawRoundRect(bar, d(2), d(2), paint);
            paint.setShader(null);
        }

        int iconColor = selected ? Ui.CYAN : Ui.MUTED;
        float ix = r.left + d(30);
        float iy = r.centerY();
        drawTabIcon(canvas, i, ix, iy, iconColor);

        Ui.setText(text, this, 15f, selected ? Ui.TEXT : Ui.MUTED,
                selected ? Typeface.BOLD : Typeface.NORMAL);
        text.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = text.getFontMetrics();
        float baseline = r.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(TAB_TITLES[i], r.left + d(50), baseline, text);

        int badge = 0;
        if (i == 0) {
            badge = appCount;
        } else if (i == 2) {
            badge = archiveMissing;
        }
        if (badge > 0) {
            Ui.setText(text, this, 10.5f, selected ? 0xFF07101E : Ui.TEXT, Typeface.BOLD);
            text.setTextAlign(Paint.Align.CENTER);
            float bw = Math.max(d(24), text.measureText(String.valueOf(badge)) + d(14));
            RectF br = new RectF(r.right - d(9) - bw, r.centerY() - d(10.5f),
                    r.right - d(9), r.centerY() + d(10.5f));
            Ui.drawPill(canvas, br, selected ? Ui.CYAN : 0x2EFFFFFF, paint);
            if (!selected) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(d(1));
                paint.setColor(0x44FFFFFF);
                canvas.drawRoundRect(br, br.height() / 2f, br.height() / 2f, paint);
            }
            fm = text.getFontMetrics();
            canvas.drawText(String.valueOf(badge), br.centerX(),
                    br.centerY() - (fm.ascent + fm.descent) / 2f, text);
        }
    }

    private void drawTabIcon(Canvas canvas, int i, float cx, float cy, int color) {
        // Rail order: 0 apps, 1 library, 2 archive, 3 wifi, 4 work screen, 5 proxy -> icon slots.
        if (i == 1) {
            i = 4;
        } else if (i == 2) {
            i = 1;
        } else if (i == 3) {
            i = 2;
        } else if (i == 4) {
            i = 5;
        } else if (i == 5) {
            i = 3;
        }
        paint.setShader(null);
        paint.setStrokeCap(Paint.Cap.BUTT);
        if (i == 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            float s = d(4.8f);
            float g = d(2.4f);
            for (int r = 0; r < 2; r++) {
                for (int c = 0; c < 2; c++) {
                    float l = cx - s - g / 2f + c * (s + g);
                    float t = cy - s - g / 2f + r * (s + g);
                    canvas.drawRoundRect(new RectF(l, t, l + s, t + s), d(2f), d(2f), paint);
                }
            }
        } else if (i == 1) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setColor(color);
            canvas.drawRoundRect(new RectF(cx - d(7.5f), cy - d(6), cx + d(7.5f), cy + d(6.5f)),
                    d(2.5f), d(2.5f), paint);
            canvas.drawLine(cx - d(7.5f), cy - d(2), cx + d(7.5f), cy - d(2), paint);
            Path chk = new Path();
            chk.moveTo(cx - d(3), cy + d(2));
            chk.lineTo(cx - d(0.5f), cy + d(4.5f));
            chk.lineTo(cx + d(4), cy - d(0.5f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawPath(chk, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        } else if (i == 2) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(2f));
            paint.setColor(color);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawArc(new RectF(cx - d(9), cy - d(5), cx + d(9), cy + d(9)), 215, 110, false, paint);
            canvas.drawArc(new RectF(cx - d(5), cy - d(1), cx + d(5), cy + d(9)), 220, 100, false, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy + d(5.5f), d(1.9f), paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        } else if (i == 3) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setColor(color);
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
        } else if (i == 5) {
            // Work screen: monitor.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setColor(color);
            canvas.drawRoundRect(new RectF(cx - d(8), cy - d(7), cx + d(8), cy + d(3.5f)),
                    d(2f), d(2f), paint);
            canvas.drawLine(cx, cy + d(3.5f), cx, cy + d(7.5f), paint);
            canvas.drawLine(cx - d(5), cy + d(7.5f), cx + d(5), cy + d(7.5f), paint);
        } else {
            // Library: open book.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.8f));
            paint.setColor(color);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawRoundRect(new RectF(cx - d(8), cy - d(6.5f), cx + d(8), cy + d(6.5f)),
                    d(2f), d(2f), paint);
            canvas.drawLine(cx, cy - d(6.5f), cx, cy + d(6.5f), paint);
            canvas.drawLine(cx - d(5.5f), cy - d(2.5f), cx - d(2.2f), cy - d(2.5f), paint);
            canvas.drawLine(cx + d(2.2f), cy - d(2.5f), cx + d(5.5f), cy - d(2.5f), paint);
            canvas.drawLine(cx - d(5.5f), cy + d(1.5f), cx - d(2.2f), cy + d(1.5f), paint);
            canvas.drawLine(cx + d(2.2f), cy + d(1.5f), cx + d(5.5f), cy + d(1.5f), paint);
        }
    }

    private void drawUtility(Canvas canvas, int i) {
        RectF r = utilRects[i];
        int tab = 4 + i;
        boolean selected = selectedTab == tab;
        boolean pressed = pressedTab == 10 + i;
        float radius = r.height() / 2f;
        if (selected) {
            Ui.drawNeonRim(canvas, r, radius, d(2f), paint, Ui.CYAN, Ui.PINK);
        }
        Ui.drawGlass(canvas, r, radius, d(1f), paint, pressed || selected);

        float ix = r.left + d(22);
        float iy = r.centerY();
        int color = selected ? Ui.PINK : Ui.MUTED;
        if (i == 0) {
            // Sliders (control center).
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.7f));
            paint.setColor(color);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int k = 0; k < 3; k++) {
                float y = cy_off(iy, k, d(4.2f));
                canvas.drawLine(ix - d(7), y, ix + d(7), y, paint);
                float knobX = ix + (k == 0 ? d(3.5f) : (k == 1 ? -d(3.5f) : d(1f)));
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(knobX, y, d(2.2f), paint);
                paint.setStyle(Paint.Style.STROKE);
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
        } else {
            // Microphone.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.7f));
            paint.setColor(color);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawRoundRect(new RectF(ix - d(3.2f), iy - d(7.5f), ix + d(3.2f), iy + d(1.5f)),
                    d(3.2f), d(3.2f), paint);
            canvas.drawArc(new RectF(ix - d(6.2f), iy - d(4), ix + d(6.2f), iy + d(4.5f)),
                    10, 160, false, paint);
            canvas.drawLine(ix, iy + d(4.5f), ix, iy + d(7f), paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }

        Ui.setText(text, this, 13f, selected ? Ui.TEXT : Ui.MUTED,
                selected ? Typeface.BOLD : Typeface.NORMAL);
        text.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(UTIL_TITLES[i], r.left + d(36),
                r.centerY() - (fm.ascent + fm.descent) / 2f, text);
    }

    private static float cy_off(float center, int k, float step) {
        return center + (k - 1) * step;
    }

    private void drawStoreButton(Canvas canvas) {
        RectF r = storeRect;
        float radius = r.height() / 2f;

        // Multicolor glow.
        paint.setStyle(Paint.Style.FILL);
        RectF g1 = new RectF(r.left - d(3), r.top - d(3), r.right + d(3), r.bottom + d(3));
        paint.setShader(new LinearGradient(g1.left, g1.top, g1.right, g1.bottom,
                new int[]{0x665CE1FF, 0x668B7BFF, 0x66FF7AD9}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(g1, radius + d(3), radius + d(3), paint);
        RectF g2 = new RectF(r.left - d(7), r.top - d(7), r.right + d(7), r.bottom + d(7));
        paint.setShader(new LinearGradient(g2.left, g2.top, g2.right, g2.bottom,
                0x335CE1FF, 0x33FF7AD9, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(g2, radius + d(7), radius + d(7), paint);
        paint.setShader(null);

        paint.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                new int[]{pressedStore ? 0xFF37C4EC : 0xFF5CE1FF, pressedStore ? 0xFF6E5BE0 : 0xFF8B7BFF,
                        pressedStore ? 0xFFE060C0 : 0xFFFF7AD9},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, radius, radius, paint);
        paint.setShader(null);

        int ink = 0xFFFFFFFF;
        float bx = r.left + d(24);
        float by = r.centerY();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d(1.8f));
        paint.setColor(ink);
        canvas.drawRoundRect(new RectF(bx - d(7), by - d(5), bx + d(7), by + d(7)), d(2.5f), d(2.5f), paint);
        canvas.drawArc(new RectF(bx - d(4), by - d(9), bx + d(4), by + d(1)), 180, 180, false, paint);

        Ui.setText(text, this, 14f, ink, Typeface.BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        text.setLetterSpacing(0.05f);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText("OCULUS STORE", r.centerX() + d(8),
                r.centerY() - (fm.ascent + fm.descent) / 2f, text);
        text.setLetterSpacing(0f);
    }

    private void drawFooter(Canvas canvas) {
        Ui.setText(text, this, 10.5f, Ui.MUTED, Typeface.NORMAL);
        text.setTextAlign(Paint.Align.LEFT);
        String stats = "Архив: " + archivePackages + " прил. · " + Ui.formatBytes(archiveBytes);
        canvas.drawText(Ui.ellipsize(stats, panel.width() - d(36), text),
                panel.left + d(16), storeRect.top - d(29), text);

        boolean online = serverRunning && wifiAddress != null;
        float dotX = panel.left + d(21);
        float dotY = storeRect.top - d(12.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(dotX, dotY, d(8),
                new int[]{online ? 0x885EF2A0 : 0x33FFFFFF, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(dotX, dotY, d(8), paint);
        paint.setShader(null);
        paint.setColor(online ? Ui.GREEN : Ui.DIM);
        canvas.drawCircle(dotX, dotY, d(3f), paint);

        Ui.setText(text, this, 10.5f, online ? 0xE6FFFFFF : Ui.DIM, Typeface.NORMAL);
        text.setTextAlign(Paint.Align.LEFT);
        String wifi = online ? "Wi-Fi приём: " + wifiAddress : "Wi-Fi приём выключен";
        canvas.drawText(Ui.ellipsize(wifi, panel.width() - d(44), text),
                panel.left + d(30), storeRect.top - d(9), text);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                pressedStore = storeRect.contains(x, y);
                pressedTab = -1;
                if (!pressedStore) {
                    for (int i = 0; i < 6; i++) {
                        if (tabRects[i].contains(x, y)) {
                            pressedTab = i;
                            break;
                        }
                    }
                    if (pressedTab < 0) {
                        for (int i = 0; i < 2; i++) {
                            if (utilRects[i].contains(x, y)) {
                                pressedTab = 10 + i;
                                break;
                            }
                        }
                    }
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                boolean storeNow = storeRect.contains(x, y);
                int tabNow = -1;
                if (!storeNow) {
                    for (int i = 0; i < 6; i++) {
                        if (tabRects[i].contains(x, y)) {
                            tabNow = i;
                            break;
                        }
                    }
                    if (tabNow < 0) {
                        for (int i = 0; i < 2; i++) {
                            if (utilRects[i].contains(x, y)) {
                                tabNow = 10 + i;
                                break;
                            }
                        }
                    }
                }
                if (storeNow != pressedStore) {
                    pressedStore = storeNow;
                    invalidate();
                }
                if (tabNow != pressedTab) {
                    pressedTab = tabNow;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean store = pressedStore && storeRect.contains(x, y);
                boolean work = pressedTab == 4 && tabRects[4].contains(x, y);
                int tab = -1;
                if (pressedTab >= 0 && pressedTab < 6 && tabRects[pressedTab].contains(x, y)) {
                    // Rail order: 0 apps, 1 library, 2 archive, 3 wifi, 4 work screen, 5 proxy.
                    if (pressedTab == 0) tab = 0;
                    else if (pressedTab == 1) tab = 7;
                    else if (pressedTab == 2) tab = 1;
                    else if (pressedTab == 3) tab = 2;
                    else if (pressedTab == 5) tab = 3;
                } else if (pressedTab >= 10 && pressedTab < 12 && utilRects[pressedTab - 10].contains(x, y)) {
                    tab = 4 + (pressedTab - 10);
                }
                pressedStore = false;
                pressedTab = -1;
                invalidate();
                if (listener != null) {
                    if (store) {
                        listener.onStoreClick();
                    } else if (work) {
                        listener.onWorkScreenClick();
                    } else if (tab >= 0) {
                        listener.onTabSelected(tab);
                    }
                }
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressedStore = false;
                pressedTab = -1;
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
