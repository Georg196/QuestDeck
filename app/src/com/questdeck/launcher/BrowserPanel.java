package com.questdeck.launcher;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.URLEncoder;

/** Wide in-launcher WebView browser (uses the QuestDeck landscape panel, 16:10). */
public class BrowserPanel extends LinearLayout {
    private static final int HOME_BG = 0xFF0B1120;
    private final Context ctx;
    private final WebView webView;
    private final EditText urlBar;

    public BrowserPanel(Context context) {
        super(context);
        this.ctx = context;
        setOrientation(VERTICAL);
        setBackgroundColor(HOME_BG);
        int pad = dp(10);
        setPadding(pad, pad, pad, 0);

        webView = new WebView(context);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        // Desktop user agent: sites render a wide layout suited for a 1024dp panel.
        s.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 QuestDeck/1.0");
        webView.setBackgroundColor(HOME_BG);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (url != null && !url.startsWith("data:") && !url.startsWith("about:")) {
                    urlBar.setText(url);
                }
            }
        });
        webView.setWebChromeClient(new WebChromeClient());

        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(rounded(0x33203452, 22, 0x55FFFFFF));
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));

        TextView back = makeButton("◀");
        back.setOnClickListener(v -> {
            if (webView.canGoBack()) {
                webView.goBack();
            }
        });
        TextView home = makeButton("⌂");
        home.setOnClickListener(v -> loadHome());

        urlBar = new EditText(context);
        urlBar.setSingleLine(true);
        urlBar.setHint("Поиск или адрес сайта");
        urlBar.setTextColor(0xFFFFFFFF);
        urlBar.setHintTextColor(0x80FFFFFF);
        urlBar.setTextSize(15f);
        urlBar.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlBar.setBackground(rounded(0x22000000, 22, 0x33FFFFFF));
        urlBar.setPadding(dp(16), dp(9), dp(16), dp(9));
        urlBar.setOnEditorActionListener((v, actionId, event) -> {
            go(urlBar.getText().toString());
            return true;
        });

        TextView go = makeButton("→");
        go.setOnClickListener(v -> go(urlBar.getText().toString()));

        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fieldLp.setMargins(dp(8), 0, dp(8), 0);

        bar.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(home, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(urlBar, fieldLp);
        bar.addView(go, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams webLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        webLp.setMargins(0, dp(8), 0, 0);
        addView(webView, webLp);

        loadHome();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int fill, float radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(Math.max(1, dp(1)), strokeColor);
        return g;
    }

    private TextView makeButton(String label) {
        TextView b = new TextView(ctx);
        b.setText(label);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(18f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(7), dp(14), dp(7));
        b.setBackground(rounded(0x332E4A6A, 20, 0x44FFFFFF));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    public void onShown() {
        try {
            webView.onResume();
        } catch (Throwable ignored) {
        }
    }

    public void onHidden() {
        try {
            webView.onPause();
        } catch (Throwable ignored) {
        }
    }

    public void loadUrl(String url) {
        if (url != null && !url.isEmpty()) {
            webView.loadUrl(url);
        }
    }

    public void go(String input) {
        String q = input == null ? "" : input.trim();
        if (q.isEmpty() || "about:blank".equals(q)) {
            return;
        }
        String url;
        if (q.startsWith("http://") || q.startsWith("https://")) {
            url = q;
        } else if (q.contains(".") && !q.contains(" ")) {
            url = "https://" + q;
        } else {
            String encoded;
            try {
                encoded = URLEncoder.encode(q, "UTF-8");
            } catch (Exception e) {
                encoded = Uri.encode(q);
            }
            url = "https://ya.ru/search/?text=" + encoded;
        }
        webView.loadUrl(url);
    }

    public void loadHome() {
        if (urlBar != null) {
            urlBar.setText("");
        }
        webView.loadDataWithBaseURL("https://questdeck.local/", HOME_HTML, "text/html", "UTF-8", null);
    }

    public void destroy() {
        try {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.destroy();
        } catch (Throwable ignored) {
        }
    }

    private static final String HOME_HTML = "<!doctype html><html lang='ru'><head><meta charset='utf-8'>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>"
            + "*{box-sizing:border-box}html,body{margin:0;min-height:100%;font-family:Segoe UI,Roboto,Arial,sans-serif;"
            + "background:radial-gradient(900px 500px at 12% 0%,#173a5e 0%,#0b1120 55%,#0b1120 100%);color:#f2f7ff}"
            + ".wrap{padding:34px 38px 30px}"
            + ".brand{display:flex;align-items:center;gap:14px;margin-bottom:8px}"
            + ".orb{width:34px;height:34px;border-radius:11px;background:linear-gradient(135deg,#5ce1ff,#a78bfa,#ff7ad9);"
            + "box-shadow:0 0 26px rgba(92,225,255,.45)}"
            + "h1{margin:0;font-size:26px;letter-spacing:.5px;font-weight:800}"
            + "p.sub{margin:4px 0 24px;color:#93a7c2;font-size:14px}"
            + ".tiles{display:grid;grid-template-columns:repeat(3,1fr);gap:16px}"
            + "a.tile{display:block;text-decoration:none;color:#fff;background:linear-gradient(145deg,rgba(255,255,255,.10),rgba(255,255,255,.03));"
            + "border:1px solid rgba(255,255,255,.16);border-radius:22px;padding:20px 20px;min-height:104px;transition:.15s;"
            + "box-shadow:0 10px 30px rgba(0,0,0,.25)}"
            + "a.tile:hover{border-color:rgba(92,225,255,.65);transform:translateY(-2px);background:linear-gradient(145deg,rgba(92,225,255,.16),rgba(167,139,250,.10))}"
            + ".tile b{display:block;font-size:18px;margin-bottom:5px}"
            + ".tile span{color:#a8b9cf;font-size:12.5px;line-height:1.4}"
            + ".dot{display:inline-block;width:10px;height:10px;border-radius:50%;margin-right:8px}"
            + ".foot{margin-top:22px;color:#7288a4;font-size:12.5px}"
            + "</style></head><body><div class='wrap'>"
            + "<div class='brand'><div class='orb'></div><h1>QuestDeck Browser</h1></div>"
            + "<p class='sub'>Широкий браузер прямо в лаунчере · окно 16:10 · работает без компьютера</p>"
            + "<div class='tiles'>"
            + "<a class='tile' href='https://ya.ru'><b><span class='dot' style='background:#ff4d4d'></span>Яндекс</b><span>Поиск, почта, карты и сервисы</span></a>"
            + "<a class='tile' href='https://www.youtube.com'><b><span class='dot' style='background:#ff3b30'></span>YouTube</b><span>Видео в широком окне</span></a>"
            + "<a class='tile' href='https://web.telegram.org/k/'><b><span class='dot' style='background:#2aabee'></span>Telegram Web</b><span>Мессенджер в ландшафтном окне</span></a>"
            + "<a class='tile' href='https://www.rustore.ru/'><b><span class='dot' style='background:#22d3a5'></span>RuStore</b><span>Сайт магазина приложений</span></a>"
            + "<a class='tile' href='https://vk.com'><b><span class='dot' style='background:#4c8dff'></span>ВКонтакте</b><span>Лента, сообщения, видео</span></a>"
            + "<a class='tile' href='https://ru.wikipedia.org'><b><span class='dot' style='background:#e5e7eb'></span>Википедия</b><span>Свободная энциклопедия</span></a>"
            + "</div>"
            + "<div class='foot'>Введите адрес или поисковый запрос в строке сверху. Ссылки открываются здесь же, в широком окне QuestDeck.</div>"
            + "</div></body></html>";
}
