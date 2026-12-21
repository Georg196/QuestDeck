package com.questdeck.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.media.MediaPlayer;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int TAB_APPS = 0;
    private static final int TAB_ARCHIVE = 1;
    private static final int TAB_UPLOAD = 2;
    private static final int TAB_PROXY = 3;
    private static final int TAB_CONTROL = 4;
    private static final int TAB_VOICE = 5;
    private static final int TAB_BROWSER = 6;
    private static final int TAB_LIBRARY = 7;
    private static final String TAG = "QuestDeck";
    private static final int PORT = 8090;
    private static final int ICON_PX = 160;
    private static final int BG = 0xFF070A16;
    private static final int REQ_MIC = 77;
    private static final int REQ_COVER = 91;
    private static final int REQ_APK = 92;

    private static final Set<String> HIDDEN_PACKAGES = new HashSet<>(Arrays.asList(
            "com.oculus.vrshell",
            "com.oculus.systemux",
            "com.oculus.firsttimenux",
            "com.oculus.guardiansetup",
            "com.oculus.guardian",
            "com.oculus.guardianresources",
            "com.oculus.os.chargecontrol",
            "com.oculus.os.voidactivity",
            "com.oculus.os.clearactivity",
            "com.oculus.os.qrcodereader",
            "com.oculus.os.vrlockscreen",
            "com.oculus.maintenanceboot",
            "com.oculus.nux.ota",
            "com.oculus.updater",
            "com.oculus.panelapp.kiosk",
            "com.oculus.panelapp.devicepairing",
            "com.oculus.panelapp.settings",
            "com.oculus.panelapp.calendar",
            "com.oculus.panelapp.library",
            "com.oculus.bugreportservice",
            "com.oculus.bugreportuploader",
            "com.meta.systemui",
            "com.meta.environment.prod.nuxd",
            "com.meta.surfacetypingnux"
    ));

    private RailView rail;
    private ScrollView scroll;
    private LinearLayout mainColumn;
    private LinearLayout libraryHeader;
    private LinearLayout wifiContainer;
    private EditText librarySearchInput;
    private TextView libraryYaasButton;
    private GridContentView grid;
    private LibraryView library;
    private LibraryStore libraryStore;
    private QLoaderManager qloader;
    private boolean qloaderBusy = false;
    private String librarySearch = "";
    private String catalogType = "all";
    private String catalogGenre = "";
    private String lastLibrarySummary = "";
    private static final String[] GAME_GENRE_KEYS = {
            "Action", "Shooter", "Adventure", "Simulation", "Puzzle", "Sports", "Survival", "Arcade"
    };
    private static final String[] GAME_GENRE_TITLES = {
            "Экшен", "Шутеры", "Приключения", "Симуляторы", "Головоломки", "Спорт", "Выживание", "Аркады"
    };
    private static final String[] GAME_GENRE_ICONS = {
            "💥", "🎯", "🧭", "🚀", "🧩", "⚽", "🏕", "👾"
    };
    private static final String[] APP_GENRE_KEYS = {
            "Utilities", "Media", "Creativity", "Productivity", "Learning", "Community",
            "Fitness & Wellness", "Computer Link"
    };
    private static final String[] APP_GENRE_TITLES = {
            "Утилиты", "Медиа", "Творчество", "Продуктивность", "Обучение", "Сообщество",
            "Фитнес", "Подключение к ПК"
    };
    private static final String[] APP_GENRE_ICONS = {
            "🛠", "🎬", "🎨", "📝", "🎓", "💬", "🏋", "🖥"
    };
    private static final String[] ALL_GENRE_KEYS = {
            "Action", "Simulation", "Puzzle", "Sports", "Media", "Utilities", "Creativity", "Learning"
    };
    private static final String[] ALL_GENRE_TITLES = {
            "Экшен", "Симуляторы", "Головоломки", "Спорт", "Медиа", "Утилиты", "Творчество", "Обучение"
    };
    private static final String[] ALL_GENRE_ICONS = {
            "💥", "🚀", "🧩", "⚽", "🎬", "🛠", "🎨", "🎓"
    };
    private Covers covers;
    private String libraryFilter = "all";
    private String coverTargetPackage = null;
    private UploadPanelView uploadPanel;
    private ControlPanelView controlPanel;
    private ProxyPanelView proxyPanel;
    private VoicePanelView voicePanel;
    private BrowserPanel browserPanel;

    private File libraryDir;
    private UploadServer server;
    private String serverError = null;
    private int selectedTab = TAB_APPS;
    private int receivedCount = 0;
    private String lastUploadMessage = "";

    private String appsFilter = "all";
    private List<AppEntry> installedEntries = new ArrayList<>();
    private List<AppEntry> missingArchiveEntries = new ArrayList<>();
    private final Set<String> vrPackages = new HashSet<>();

    private static final Set<String> GAME_PACKAGES = new HashSet<>(Arrays.asList(
            "com.BigBoxVR.PopulationONE",
            "com.vrchat.oculus.quest",
            "com.polyarc.Moss2",
            "mr.com.polyarc.MossGame",
            "unity.SUPERHOT_Team.SUPERHOT_VR_QA",
            "games.b4t.epicrollercoasters.oculus",
            "com.camouflaj.salmon",
            "ru.camouflaj.manta",
            "mr.com.TomFoerster.ZombiesMR",
            "mr.com.Cyborn.WallTownWonder",
            "com.CarbonStudio.Tempestfall",
            "com.TriangleFactory.HyperDash",
            "com.vr.demo.dungeon.roguelike.adventure",
            "com.epicgames.FPS",
            "com.AEXLAB.VAIL",
            "com.oculus.samples.firsthand",
            "com.meta.curio.toybox"
    ));
    private final Map<String, AppEntry> archiveMap = new HashMap<>();
    private long archiveBytes = 0;
    private int archivePackageCount = 0;

    private final Map<String, Bitmap> iconCache = new HashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private BroadcastReceiver packageReceiver;
    private boolean receiverRegistered = false;

    private final QLoaderManager.Listener qloaderListener = new QLoaderManager.Listener() {
        @Override
        public void onCatalogBusy(boolean busy) {
            qloaderBusy = busy;
            if (libraryYaasButton != null) {
                libraryYaasButton.setText(busy ? "YAAS…" : "YAAS");
            }
            if ("catalog".equals(libraryFilter)) {
                refreshLibrary();
            }
        }

        @Override
        public void onCatalogUpdated(int count, String notice, boolean manual) {
            Log.i(TAG, "qloader catalog updated: count=" + count + " manual=" + manual + " notice=" + notice);
            refreshLibrary();
            if (notice != null && !notice.isEmpty()) {
                toast(notice);
            } else if (count > 0) {
                toast("Каталог YAAS: игр — " + count);
            }
        }

        @Override
        public void onDownloadProgress(String pkg) {
            if (selectedTab == TAB_LIBRARY) {
                refreshLibrary();
            }
        }

        @Override
        public void onDownloadFinished(QGame game, File apk, boolean installAfter) {
            Log.i(TAG, "qloader download finished: pkg=" + game.packageName
                    + " apk=" + (apk == null ? "null" : apk.getName()) + " installAfter=" + installAfter);
            lastUploadMessage = "Игра «" + game.name + "» загружена в архив.";
            toast("«" + game.name + "» загружена" + (installAfter ? " — подтвердите установку" : ""));
            refreshAll();
            if (installAfter && apk != null && apk.exists()) {
                installFromArchive(apk);
            }
        }

        @Override
        public void onDownloadFailed(QGame game, String error) {
            Log.w(TAG, "qloader download failed: pkg=" + game.packageName + " error=" + error);
            toast("Не удалось скачать «" + game.name + "»: " + error);
            refreshLibrary();
        }

        @Override
        public void onCoverUpdated(String pkg) {
            if (selectedTab == TAB_LIBRARY) {
                refreshLibrary();
            }
        }
    };

    private SpeechRecognizer speechRecognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean voiceListening = false;
    private VoiceRecorder voiceRecorder;
    private MediaPlayer replyPlayer;
    private boolean voiceBusy = false;

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        hideSystemBars();

        File base = getExternalFilesDir(null);
        if (base == null) {
            base = getFilesDir();
        }
        libraryDir = new File(base, "library");
        if (!libraryDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            libraryDir.mkdirs();
        }
        covers = new Covers(base);
        libraryStore = new LibraryStore(this);
        qloader = new QLoaderManager(this, libraryDir, covers, qloaderListener);
        qloader.loadCache();

        appsFilter = getSharedPreferences("questdeck", MODE_PRIVATE).getString("apps_filter", "all");
        libraryFilter = getSharedPreferences("questdeck", MODE_PRIVATE).getString("library_filter", "all");
        buildUi();
        try {
            AiConfig ac = AiConfig.load(this);
            Log.i(TAG, "ai config ready=" + ac.ready() + " model=" + ac.chatModel
                    + " stt=" + ac.sttModel + " search=" + (ac.searchKey != null && !ac.searchKey.isEmpty()));
        } catch (Exception ignored) {
        }
        startServer();
        try {
            Intent keep = new Intent(this, KeepAliveService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(keep);
            } else {
                startService(keep);
            }
        } catch (Throwable ignored) {
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 78);
            } catch (Throwable ignored) {
            }
        }
        registerPackageReceiver();
        refreshAll();
        selectTab(TAB_APPS);
        qloader.refreshIfStale(30L * 60L * 1000L);
        handleVoiceIntent(getIntent());
    }

    private void handleVoiceIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        boolean openVoice = intent.getBooleanExtra("open_voice", false);
        if (!openVoice) {
            return;
        }
        intent.removeExtra("open_voice");
        selectTab(TAB_VOICE);
        mainHandler.postDelayed(() -> {
            if (!voiceBusy && (voiceRecorder == null || !voiceRecorder.isRecording())) {
                onVoiceButton();
            }
        }, 600);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleVoiceIntent(intent);
    }

    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void buildUi() {
        BackdropLayout root = new BackdropLayout(this);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        rail = new RailView(this);
        rail.setLayoutParams(new LinearLayout.LayoutParams((int) dp(236), LinearLayout.LayoutParams.MATCH_PARENT));
        rail.setListener(new RailView.Listener() {
            @Override
            public void onTabSelected(int tab) {
                selectTab(tab);
            }

            @Override
            public void onStoreClick() {
                openStore();
            }

            @Override
            public void onWorkScreenClick() {
                openWorkScreen();
            }

            @Override
            public void onCastClick() {
                openCast();
            }
        });

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0x00000000);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipToPadding(false);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        grid = new GridContentView(this);
        grid.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        grid.setListener(new GridContentView.Listener() {
            @Override
            public void onOpen(AppEntry entry) {
                if (entry.installed) {
                    launchApp(entry);
                } else {
                    installFromArchive(new File(entry.archivePath));
                }
            }

            @Override
            public void onMenu(AppEntry entry) {
                showEntryMenu(entry);
            }

            @Override
            public void onFilterSelected(String key) {
                Log.i(TAG, "apps filter selected: " + key);
                appsFilter = key == null ? "all" : key;
                getSharedPreferences("questdeck", MODE_PRIVATE).edit()
                        .putString("apps_filter", appsFilter).apply();
                refreshAppsGrid();
                scroll.scrollTo(0, 0);
            }
        });

        library = new LibraryView(this);
        library.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        library.setListener(new LibraryView.Listener() {
            @Override
            public void onOpen(AppEntry entry) {
                showEntryDetails(entry);
            }

            @Override
            public void onMenu(AppEntry entry) {
                showEntryMenu(entry);
            }

            @Override
            public void onFilterSelected(String key) {
                libraryFilter = key == null ? "all" : key;
                Log.i(TAG, "library filter selected: " + libraryFilter);
                refreshLibrary();
                scroll.scrollTo(0, 0);
            }

            @Override
            public void onFavoriteToggle(AppEntry entry) {
                boolean next = !libraryStore.isFavorite(entry.packageName);
                libraryStore.setFavorite(entry.packageName, next);
                entry.favorite = next;
                toast(next ? "Добавлено в избранное" : "Убрано из избранного");
                refreshLibrary();
            }

            @Override
            public void onCatalogFilterRequested() {
                showCatalogFilterDialog();
            }
        });

        uploadPanel = new UploadPanelView(this);
        uploadPanel.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        controlPanel = new ControlPanelView(this);
        controlPanel.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        controlPanel.setListener(this::handleControlAction);

        proxyPanel = new ProxyPanelView(this);
        proxyPanel.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        proxyPanel.setListener(this::handleProxyAction);

        // Wi-Fi tab = APK/cover upload + everything related to proxy and VPN.
        wifiContainer = new LinearLayout(this);
        wifiContainer.setOrientation(LinearLayout.VERTICAL);
        wifiContainer.addView(uploadPanel);
        wifiContainer.addView(proxyPanel);

        voicePanel = new VoicePanelView(this);
        voicePanel.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        voicePanel.setListener(new VoicePanelView.Listener() {
            @Override
            public void onMicClick() {
                onVoiceButton();
            }

            @Override
            public void onSettingsClick() {
                showAiSettingsDialog();
            }
        });

        scroll.addView(grid);

        libraryHeader = buildLibraryHeader();
        libraryHeader.setVisibility(View.GONE);

        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);
        mainColumn.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        mainColumn.addView(libraryHeader);
        mainColumn.addView(scroll);

        FrameLayout content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        content.addView(mainColumn, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        browserPanel = new BrowserPanel(this);
        browserPanel.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        browserPanel.setVisibility(View.GONE);
        content.addView(browserPanel);

        root.addView(rail);
        root.addView(content);
        setContentView(root);
    }

    private TextView makeHeaderButton(String label, boolean primary, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(0xFFFFFFFF);
        GradientDrawable bg = new GradientDrawable();
        if (primary) {
            bg.setColors(new int[]{0xFF5CE1FF, 0xFF8B7BFF});
            bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            bg.setStroke(Math.max(1, (int) dp(1.2f)), 0x99FFFFFF);
        } else {
            bg.setColor(0x33203452);
            bg.setStroke(Math.max(1, (int) dp(1.1f)), 0x66FFFFFF);
        }
        bg.setCornerRadius(dp(22));
        tv.setBackground(bg);
        tv.setPadding((int) dp(14), (int) dp(10), (int) dp(14), (int) dp(10));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private LinearLayout buildLibraryHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding((int) dp(22), (int) dp(10), (int) dp(22), (int) dp(4));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.setMarginEnd((int) dp(16));
        titleBox.setLayoutParams(titleParams);
        TextView title = new TextView(this);
        title.setText("Библиотека");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(24f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleBox.addView(title);
        TextView sub = new TextView(this);
        sub.setText("Игры, приложения и каталог YAAS");
        sub.setTextColor(Ui.MUTED);
        sub.setTextSize(11f);
        titleBox.addView(sub);
        row.addView(titleBox);

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(0x33203452);
        sbg.setCornerRadius(dp(22));
        sbg.setStroke(Math.max(1, (int) dp(1.1f)), 0x66FFFFFF);
        searchBox.setBackground(sbg);
        searchBox.setPadding((int) dp(14), 0, (int) dp(6), 0);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(0, (int) dp(44), 1f);
        searchBox.setLayoutParams(searchParams);

        librarySearchInput = new EditText(this);
        librarySearchInput.setSingleLine(true);
        librarySearchInput.setBackground(null);
        librarySearchInput.setHint("🔍 Поиск по библиотеке и YAAS");
        librarySearchInput.setHintTextColor(0x88FFFFFF);
        librarySearchInput.setTextColor(0xFFFFFFFF);
        librarySearchInput.setTextSize(13.5f);
        librarySearchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        librarySearchInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        librarySearchInput.setPadding(0, 0, 0, 0);
        librarySearchInput.setText(librarySearch == null ? "" : librarySearch);
        if (librarySearchInput.getText() != null) {
            librarySearchInput.setSelection(librarySearchInput.getText().length());
        }
        librarySearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s == null ? "" : s.toString();
                if (!q.equals(librarySearch)) {
                    librarySearch = q;
                    refreshLibrary();
                    if (scroll != null) {
                        scroll.scrollTo(0, 0);
                    }
                }
            }
        });
        librarySearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                try {
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                    }
                } catch (Exception ignored) {
                }
                refreshLibrary();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        searchBox.addView(librarySearchInput, inputParams);

        TextView clear = new TextView(this);
        clear.setText("✕");
        clear.setTextColor(0xCCFFFFFF);
        clear.setTextSize(14f);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding((int) dp(8), (int) dp(6), (int) dp(8), (int) dp(6));
        clear.setClickable(true);
        clear.setOnClickListener(v -> {
            librarySearch = "";
            if (librarySearchInput != null) {
                librarySearchInput.setText("");
            }
            refreshLibrary();
            if (scroll != null) {
                scroll.scrollTo(0, 0);
            }
        });
        searchBox.addView(clear, new LinearLayout.LayoutParams((int) dp(34), (int) dp(40)));

        row.addView(searchBox);

        libraryYaasButton = makeHeaderButton("YAAS", false, this::openQLoaderCatalog);
        LinearLayout.LayoutParams yaasParams = new LinearLayout.LayoutParams((int) dp(82), (int) dp(44));
        yaasParams.setMarginStart((int) dp(10));
        row.addView(libraryYaasButton, yaasParams);

        TextView apkBtn = makeHeaderButton("＋ APK", true, this::pickApkFile);
        LinearLayout.LayoutParams apkParams = new LinearLayout.LayoutParams((int) dp(108), (int) dp(44));
        apkParams.setMarginStart((int) dp(8));
        row.addView(apkBtn, apkParams);

        return row;
    }

    private void selectTab(int tab) {
        Log.i(TAG, "selectTab " + tab);
        if (tab == TAB_PROXY) {
            tab = TAB_UPLOAD;
        }
        if (tab != TAB_VOICE) {
            cancelVoiceCapture();
        }
        selectedTab = tab;
        rail.setSelectedTab(tab);
        if (tab == TAB_BROWSER) {
            mainColumn.setVisibility(View.GONE);
            browserPanel.setVisibility(View.VISIBLE);
            browserPanel.onShown();
            return;
        }
        if (browserPanel.getVisibility() == View.VISIBLE) {
            browserPanel.onHidden();
            browserPanel.setVisibility(View.GONE);
        }
        mainColumn.setVisibility(View.VISIBLE);
        libraryHeader.setVisibility(tab == TAB_LIBRARY ? View.VISIBLE : View.GONE);
        scroll.setVisibility(View.VISIBLE);
        scroll.removeAllViews();
        if (tab == TAB_UPLOAD) {
            updateUploadPanel();
            updateStatusPanels();
            scroll.addView(wifiContainer);
        } else if (tab == TAB_CONTROL) {
            updateStatusPanels();
            scroll.addView(controlPanel);
        } else if (tab == TAB_VOICE) {
            scroll.addView(voicePanel);
        } else if (tab == TAB_LIBRARY) {
            refreshLibrary();
            scroll.addView(library);
        } else {
            if (tab == TAB_ARCHIVE) {
                grid.setSelectedFilter("all");
                grid.setData(visibleArchiveEntries(), true, "Архив в порядке",
                        "Все приложения из архива сейчас установлены или скрыты.\n"
                                + "Если обновление что-то удалит, они появятся здесь —\n"
                                + "и их можно будет вернуть одним нажатием.");
            } else {
                applyAppsFilterToGrid();
            }
            scroll.addView(grid);
        }
        scroll.scrollTo(0, 0);
    }

    private List<AppEntry> visibleArchiveEntries() {
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry e : missingArchiveEntries) {
            if (!e.hidden) {
                out.add(e);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ server

    private void startServer() {
        server = new UploadServer(PORT, libraryDir, covers.dir(), new UploadServer.Listener() {
            @Override
            public void onFileReceived(File apk, String originalName) {
                mainHandler.post(() -> handleIncomingApk(apk, originalName));
            }

            @Override
            public void onCoverReceived(File image, String originalName) {
                mainHandler.post(() -> handleIncomingCover(image, originalName));
            }

            @Override
            public void onLog(String message) {
                mainHandler.post(() -> {
                    lastUploadMessage = message;
                    updateUploadPanel();
                });
            }
        });
        try {
            server.start();
            serverError = null;
        } catch (IOException e) {
            serverError = e.getMessage() == null ? e.toString() : e.getMessage();
            lastUploadMessage = "Не удалось запустить сервер: " + serverError;
        }
    }

    private String wifiIp() {
        try {
            String fallback = null;
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                String name = ni.getName();
                if (name == null || name.startsWith("tun") || name.startsWith("rmnet")
                        || name.startsWith("dummy") || name.startsWith("sit")) {
                    continue;
                }
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()
                            && !address.isLinkLocalAddress()) {
                        String ip = address.getHostAddress();
                        if (name.startsWith("wlan")) {
                            return ip;
                        }
                        if (fallback == null) {
                            fallback = ip;
                        }
                    }
                }
            }
            return fallback;
        } catch (Exception e) {
            return null;
        }
    }

    private String wifiSsid() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) {
                return null;
            }
            WifiInfo info = wm.getConnectionInfo();
            if (info == null) {
                return null;
            }
            String ssid = info.getSSID();
            if (ssid == null || ssid.contains("<unknown>") || "0x".equals(ssid)) {
                return null;
            }
            if (ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                ssid = ssid.substring(1, ssid.length() - 1);
            }
            return ssid;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean serverOk() {
        return serverError == null && server != null;
    }

    private void updateUploadPanel() {
        String ip = wifiIp();
        boolean ok = serverOk() && ip != null;
        String url = ok ? "http://" + ip + ":" + PORT : null;
        uploadPanel.setState(url, ok, lastUploadMessage, receivedCount);
        updateRail();
    }

    private void updateRail() {
        String ip = wifiIp();
        boolean online = serverOk() && ip != null;
        rail.setStats(installedEntries.size(), archivePackageCount, missingArchiveEntries.size(),
                archiveBytes, online, online ? ip + ":" + PORT : null);
        updateStatusPanels();
    }

    // ------------------------------------------------------------------ status

    private boolean isVpnActive() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                for (Network n : cm.getAllNetworks()) {
                    NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                    if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private String vpnInterfaceName() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                String name = ni.getName();
                if (ni.isUp() && name != null && name.startsWith("tun")) {
                    return name;
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private String timeText() {
        try {
            return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        } catch (Exception e) {
            return "--:--";
        }
    }

    private String batteryText() {
        try {
            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery == null) {
                return "--";
            }
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level < 0 || scale <= 0) {
                return "--";
            }
            int pct = Math.round(level * 100f / scale);
            boolean charging = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    == BatteryManager.BATTERY_STATUS_CHARGING;
            return pct + "%" + (charging ? " · зарядка" : "");
        } catch (Exception e) {
            return "--";
        }
    }

    private void updateStatusPanels() {
        String ip = wifiIp();
        String ssid = wifiSsid();
        String network;
        if (ip != null && ssid != null) {
            network = ssid + " · " + ip;
        } else if (ip != null) {
            network = "Wi-Fi · " + ip;
        } else {
            network = "нет сети";
        }
        boolean vpn = isVpnActive();
        String iface = vpn ? vpnInterfaceName() : "";
        controlPanel.setStatus(timeText(), batteryText(), network, vpn);
        proxyPanel.setStatus(vpn, iface, "Wi-Fi: " + network);
    }

    // ------------------------------------------------------------------ apps

    private void refreshAll() {
        PackageManager pm = getPackageManager();
        installedEntries = new ArrayList<>();
        HashMap<String, AppEntry> installedMap = new HashMap<>();

        vrPackages.clear();
        try {
            List<ResolveInfo> vr = pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory("com.oculus.intent.category.VR"), 0);
            for (ResolveInfo v : vr) {
                if (v.activityInfo != null && v.activityInfo.applicationInfo != null) {
                    vrPackages.add(v.activityInfo.applicationInfo.packageName);
                }
            }
        } catch (Exception ignored) {
        }

        Intent mainIntent = new Intent(Intent.ACTION_MAIN);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
        for (ResolveInfo ri : resolved) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || ai.applicationInfo == null) {
                continue;
            }
            String pkg = ai.applicationInfo.packageName;
            if (pkg == null || pkg.equals(getPackageName()) || HIDDEN_PACKAGES.contains(pkg)
                    || installedMap.containsKey(pkg)) {
                continue;
            }
            AppEntry e = new AppEntry();
            e.packageName = pkg;
            e.installed = true;
            e.label = safeLabel(ri.loadLabel(pm), pkg);
            e.isSystem = (ai.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && (ai.applicationInfo.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            try {
                PackageInfo pi = pm.getPackageInfo(pkg, 0);
                e.versionName = pi.versionName == null ? "" : pi.versionName;
                e.versionCode = pi.getLongVersionCode();
            } catch (Exception ignored) {
            }
            e.icon = loadInstalledIcon(pm, ri, pkg + ":" + e.versionCode);
            if (GAME_PACKAGES.contains(pkg) || ai.applicationInfo.category == ApplicationInfo.CATEGORY_GAME) {
                e.cat = AppEntry.CAT_GAME;
            } else if (isMetaOrSystem(pkg) || e.isSystem) {
                e.cat = AppEntry.CAT_SYSTEM;
            } else {
                e.cat = AppEntry.CAT_PROGRAM;
            }
            installedMap.put(pkg, e);
        }

        archiveMap.clear();
        archiveBytes = 0;
        List<File> files = new ArrayList<>();
        collectApks(libraryDir, files);
        for (File f : files) {
            archiveBytes += f.length();
            AppEntry archived = readArchiveEntry(pm, f);
            if (archived == null) {
                continue;
            }
            AppEntry prev = archiveMap.get(archived.packageName);
            if (prev == null || archived.versionCode > prev.versionCode) {
                archiveMap.put(archived.packageName, archived);
            }
        }
        archivePackageCount = archiveMap.size();

        for (AppEntry e : installedMap.values()) {
            AppEntry archived = archiveMap.get(e.packageName);
            if (archived != null) {
                e.archived = true;
                e.archivePath = archived.archivePath;
            }
            e.hidden = libraryStore.isHidden(e.packageName);
            installedEntries.add(e);
        }

        missingArchiveEntries = new ArrayList<>();
        for (AppEntry archived : archiveMap.values()) {
            boolean pkgInstalled = false;
            try {
                pm.getPackageInfo(archived.packageName, 0);
                pkgInstalled = true;
            } catch (Exception ignored) {
            }
            if (!pkgInstalled) {
                AppEntry missing = copyOf(archived);
                missing.hidden = libraryStore.isHidden(missing.packageName);
                missingArchiveEntries.add(missing);
            }
        }

        final Collator collator = Collator.getInstance(new Locale("ru", "RU"));
        Collections.sort(installedEntries, (a, b) -> {
            boolean sysA = isMetaOrSystem(a.packageName);
            boolean sysB = isMetaOrSystem(b.packageName);
            if (sysA != sysB) {
                return sysA ? 1 : -1;
            }
            int c = collator.compare(a.label, b.label);
            return c != 0 ? c : a.packageName.compareTo(b.packageName);
        });
        Collections.sort(missingArchiveEntries, (a, b) -> {
            int c = collator.compare(a.label, b.label);
            return c != 0 ? c : a.packageName.compareTo(b.packageName);
        });

        refreshLibrary();

        if (selectedTab == TAB_UPLOAD) {
            updateUploadPanel();
        } else if (selectedTab == TAB_ARCHIVE) {
            grid.setData(visibleArchiveEntries(), true, "Архив в порядке",
                    "Все приложения из архива сейчас установлены или скрыты.\n"
                            + "Если обновление что-то удалит, они появятся здесь —\n"
                            + "и их можно будет вернуть одним нажатием.");
            updateRail();
        } else if (selectedTab == TAB_APPS) {
            applyAppsFilterToGrid();
            updateRail();
        } else if (selectedTab == TAB_LIBRARY) {
            refreshLibrary();
            updateRail();
        } else {
            updateRail();
        }
    }

    private List<AppEntry> filteredApps() {
        if ("hidden".equals(appsFilter)) {
            List<AppEntry> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (AppEntry e : installedEntries) {
                if (e.hidden && seen.add(e.packageName)) {
                    out.add(e);
                }
            }
            for (AppEntry e : missingArchiveEntries) {
                if (e.hidden && seen.add(e.packageName)) {
                    out.add(e);
                }
            }
            return out;
        }
        if (appsFilter == null || "all".equals(appsFilter)) {
            List<AppEntry> out = new ArrayList<>();
            for (AppEntry e : installedEntries) {
                if (!e.hidden) {
                    out.add(e);
                }
            }
            return out;
        }
        int want;
        if ("games".equals(appsFilter)) {
            want = AppEntry.CAT_GAME;
        } else if ("programs".equals(appsFilter)) {
            want = AppEntry.CAT_PROGRAM;
        } else {
            want = AppEntry.CAT_SYSTEM;
        }
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry e : installedEntries) {
            if (!e.hidden && e.cat == want) {
                out.add(e);
            }
        }
        return out;
    }

    private void applyAppsFilterToGrid() {
        grid.setSelectedFilter(appsFilter);
        List<AppEntry> list = filteredApps();
        String title;
        String text;
        if ("hidden".equals(appsFilter)) {
            title = "Скрытых приложений нет";
            text = "В меню «⋮» приложения выберите «Скрыть приложение» — оно появится здесь, и его можно будет вернуть.";
        } else if ("all".equals(appsFilter)) {
            title = "Приложений пока нет";
            text = "Не найдено ни одного запускаемого приложения.";
        } else {
            title = "В этой категории пусто";
            text = "Нет приложений в выбранном фильтре. Выберите другой фильтр или «Все».";
        }
        grid.setData(list, false, title, text);
    }

    private void refreshAppsGrid() {
        applyAppsFilterToGrid();
    }

    // ------------------------------------------------------------------ library

    private void refreshLibrary() {
        if (library == null || libraryStore == null || covers == null) {
            return;
        }
        List<AppEntry> all = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (AppEntry e : installedEntries) {
            if (e.hidden) {
                seen.add(e.packageName);
                continue;
            }
            if (seen.add(e.packageName)) {
                all.add(e);
            }
        }
        for (AppEntry e : missingArchiveEntries) {
            if (e.hidden) {
                seen.add(e.packageName);
                continue;
            }
            if (seen.add(e.packageName)) {
                all.add(e);
            }
        }
        int catalogCount = qloader == null ? 0 : qloader.count();
        if (libraryFilter == null || libraryFilter.isEmpty()) {
            libraryFilter = "all";
        }
        if (!("all".equals(libraryFilter) || "installed".equals(libraryFilter)
                || "fav".equals(libraryFilter) || "catalog".equals(libraryFilter)
                || libraryFilter.startsWith("cat:"))) {
            libraryFilter = "all";
        }
        boolean catalogFilter = "catalog".equals(libraryFilter);
        boolean favFilter = "fav".equals(libraryFilter);
        boolean catFilter = libraryFilter.startsWith("cat:");
        boolean allFilter = "all".equals(libraryFilter);
        String query = librarySearch == null ? "" : librarySearch.trim().toLowerCase(Locale.ROOT);
        boolean includeCatalogOnly = qloader != null
                && (catalogFilter || favFilter || catFilter || (allFilter && !query.isEmpty()));
        if (includeCatalogOnly) {
            final int CATALOG_LIMIT = "apps".equals(catalogType) ? 400 : 60;
            int catalogShown = 0;
            for (QGame g : qloader.games()) {
                if (g.packageName == null || g.packageName.isEmpty() || seen.contains(g.packageName)) {
                    continue;
                }
                if (!query.isEmpty() && !matchesQuery(g.name, g.packageName, query)
                        && !matchesQuery(g.releaseName, g.packageName, query)) {
                    continue;
                }
                if (catalogFilter) {
                    if (!matchesCatalogType(g)) {
                        continue;
                    }
                    if (catalogGenre != null && !catalogGenre.isEmpty()
                            && !qloader.matchesGenre(g.packageName, catalogGenre)) {
                        continue;
                    }
                    if (catalogShown >= CATALOG_LIMIT) {
                        continue;
                    }
                } else if (favFilter) {
                    if (!libraryStore.isFavorite(g.packageName)) {
                        continue;
                    }
                } else if (catFilter) {
                    if (!libraryFilter.substring(4).equals(libraryStore.categoryOf(g.packageName))) {
                        continue;
                    }
                } else if (allFilter) {
                    if (catalogShown >= CATALOG_LIMIT) {
                        continue;
                    }
                }
                seen.add(g.packageName);
                AppEntry e = new AppEntry();
                e.packageName = g.packageName;
                e.label = g.name == null || g.name.isEmpty() ? g.packageName : g.name;
                e.versionName = "";
                e.versionCode = 0;
                e.installed = false;
                e.archived = false;
                e.catalogOnly = true;
                all.add(e);
                if (catalogFilter || allFilter) {
                    catalogShown++;
                }
            }
        }
        int favCount = 0;
        for (AppEntry e : all) {
            e.favorite = libraryStore.isFavorite(e.packageName);
            e.category = libraryStore.categoryOf(e.packageName);
            e.cover = covers.get(e.packageName, e.label);
            applyCatalogState(e);
            if (e.favorite) {
                favCount++;
            }
        }

        List<String> categories = libraryStore.categories();
        if (libraryFilter == null || libraryFilter.isEmpty()) {
            libraryFilter = "all";
        }
        if (libraryFilter.startsWith("cat:")) {
            String name = libraryFilter.substring(4);
            if (!categories.contains(name)) {
                libraryFilter = "all";
            }
        }

        final Collator collator = Collator.getInstance(new Locale("ru", "RU"));
        List<AppEntry> filtered = new ArrayList<>();
        for (AppEntry e : all) {
            if (libraryMatches(e)) {
                filtered.add(e);
            }
        }
        Collections.sort(filtered, (a, b) -> {
            if (a.favorite != b.favorite) {
                return a.favorite ? -1 : 1;
            }
            String la = a.label == null ? "" : a.label;
            String lb = b.label == null ? "" : b.label;
            int c = collator.compare(la, lb);
            return c != 0 ? c : a.packageName.compareTo(b.packageName);
        });

        List<LibraryView.Chip> chips = new ArrayList<>();
        chips.add(new LibraryView.Chip("all", "Все"));
        chips.add(new LibraryView.Chip("installed", "Установленные"));
        chips.add(new LibraryView.Chip("fav", "Избранное"));
        chips.add(new LibraryView.Chip(LibraryView.FILTER_KEY, catalogFilterChipTitle()));
        String selectedChipKey = libraryFilter;
        if ("catalog".equals(libraryFilter) || libraryFilter.startsWith("cat:")) {
            selectedChipKey = LibraryView.FILTER_KEY;
        }

        String title;
        String text;
        if ("catalog".equals(libraryFilter)) {
            if (qloaderBusy && catalogCount == 0) {
                title = "Загрузка каталога YAAS…";
                text = "Получаю список игр из YAAS. Это может занять несколько секунд.";
            } else if (catalogCount > 0 && ((librarySearch != null && !librarySearch.trim().isEmpty())
                    || !"all".equals(catalogType) || (catalogGenre != null && !catalogGenre.isEmpty()))) {
                title = "Ничего не найдено";
                text = "По выбранным фильтрам ничего не найдено.\nИзмените условия в кнопке «Фильтр» или в строке поиска сверху.";
            } else {
                title = "В каталоге YAAS пока пусто";
                String notice = qloader == null ? "" : qloader.notice();
                text = (notice == null || notice.isEmpty()
                        ? "В каталоге YAAS сейчас нет доступных игр."
                        : notice)
                        + "\nНажмите «YAAS» вверху, чтобы обновить каталог.";
            }
        } else if ("installed".equals(libraryFilter)) {
            title = "Нет установленных приложений";
            text = "Установите приложение из архива или каталога YAAS — оно появится здесь.";
        } else if ("fav".equals(libraryFilter)) {
            title = "В избранном пока пусто";
            text = "Нажмите на звёздочку на карточке приложения или выберите «В избранное» в меню — оно появится здесь.";
        } else if (libraryFilter.startsWith("cat:")) {
            title = "В категории пока пусто";
            text = "Выберите «В категорию…» в меню приложения, чтобы добавить его сюда.";
        } else {
            title = "Библиотека пуста";
            text = "Установите APK кнопкой «＋ APK» сверху, загрузите его по Wi-Fi или откройте каталог YAAS кнопкой «YAAS».";
        }
        String summary = "refreshLibrary filter=" + libraryFilter + " all=" + all.size()
                + " visible=" + filtered.size() + " catalog=" + catalogCount
                + " busy=" + qloaderBusy + " notice=" + (qloader == null ? "" : qloader.notice());
        if (!summary.equals(lastLibrarySummary)) {
            lastLibrarySummary = summary;
            Log.i(TAG, summary);
        }
        if (libraryYaasButton != null) {
            libraryYaasButton.setText(qloaderBusy ? "YAAS…" : "YAAS");
        }
        library.setFilters(chips, selectedChipKey);
        library.setData(filtered, all.size(), favCount, title, text);
        getSharedPreferences("questdeck", MODE_PRIVATE).edit()
                .putString("library_filter", libraryFilter).apply();
    }

    private static boolean matchesQuery(String name, String pkg, String query) {
        if (query == null || query.isEmpty()) {
            return true;
        }
        String q = query.toLowerCase(Locale.ROOT);
        if (name != null && name.toLowerCase(Locale.ROOT).contains(q)) {
            return true;
        }
        return pkg != null && pkg.toLowerCase(Locale.ROOT).contains(q);
    }

    private boolean libraryMatches(AppEntry e) {
        String query = librarySearch == null ? "" : librarySearch.trim().toLowerCase(Locale.ROOT);
        if (!query.isEmpty() && !matchesQuery(e.label, e.packageName, query)) {
            return false;
        }
        if (libraryFilter == null || "all".equals(libraryFilter)) {
            return true;
        }
        if ("catalog".equals(libraryFilter)) {
            if (!e.inCatalog) {
                return false;
            }
            boolean app = isCatalogApp(e.packageName, e.label, e);
            if ("games".equals(catalogType) && app) {
                return false;
            }
            if ("apps".equals(catalogType) && !app) {
                return false;
            }
            if (catalogGenre != null && !catalogGenre.isEmpty()
                    && (qloader == null || !qloader.matchesGenre(e.packageName, catalogGenre))) {
                return false;
            }
            return true;
        }
        if ("installed".equals(libraryFilter)) {
            return e.installed;
        }
        if ("fav".equals(libraryFilter)) {
            return e.favorite;
        }
        if (libraryFilter.startsWith("cat:")) {
            return libraryFilter.substring(4).equals(e.category);
        }
        return true;
    }

    /** True when a catalog release is an application/utility rather than a game. */
    private boolean isCatalogApp(QGame g) {
        if (g == null) {
            return false;
        }
        return isCatalogApp(g.packageName, g.name, null);
    }

    private boolean isCatalogApp(String pkg, String name, AppEntry e) {
        if (name != null && name.startsWith("!")) {
            return true;
        }
        if (e != null && e.label != null && e.label.startsWith("!")) {
            return true;
        }
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        String nm = name == null ? "" : name.toLowerCase(Locale.ROOT);

        // Explicit application packages (browsers, messengers, players, remote desktop, VPN, tools).
        if (p.startsWith("com.yandex.") || p.startsWith("ru.yandex.") || p.startsWith("org.telegram.")
                || p.startsWith("com.opera.") || p.startsWith("alvr.")
                || p.equals("com.android.chrome") || p.equals("com.lonelycatgames.xplore") || p.endsWith(".xplore")
                || p.contains("mozilla.vrbrowser")
                || p.contains("browser") || p.contains("steamlink")
                || p.contains("vpn") || p.contains("proxy") || p.contains("byedpi")
                || p.contains("openvpn") || p.contains("shizuku") || p.contains("filemanager")
                || p.contains("file.explorer") || p.contains("translate")
                || p.contains("keyboard") || p.contains("webdav") || p.contains("videoplayer")
                || p.contains("video.player") || p.contains("skybox.player") || p.contains("music_player")
                || p.contains("virtualdesktop") || p.contains("deovr") || p.contains("pigasus")
                || p.contains("heresphere") || p.contains("whirligig") || p.contains("spotify")
                || p.contains("peacock") || p.contains("iptv") || p.contains("pclinkservice")
                || p.contains("plutosphere") || p.contains("mrds") || p.contains("rdvr")
                || p.contains("oculus4xvrplayerov") || p.contains("moonplayer")
                || p.contains("cinevoid") || p.contains("grandcinema") || p.contains("twinkle")
                || p.contains("forplex") || p.contains("spatialcamera")) {
            return true;
        }
        if (nm.contains("browser") || nm.contains("браузер") || nm.contains("telegram")
                || nm.contains("телеграм") || nm.contains("steam link") || nm.contains("yandex")
                || nm.contains("яндекс") || nm.contains("translate") || nm.contains("перевод")
                || nm.contains("file manager") || nm.contains("file explorer") || nm.contains("file server")
                || nm.contains("video player") || nm.contains("media player") || nm.contains("music player")
                || nm.contains("video editor") || nm.contains("virtual desktop") || nm.contains("keyboard")
                || nm.contains("клавиатура") || nm.equals("opera gx") || nm.startsWith("opera ")
                || nm.contains("chrome browser") || nm.equals("chrome")
                || nm.contains("firefox reality") || nm.contains("remote desktop")
                || nm.contains("remote play") || nm.contains("iptv") || nm.contains("spotify")
                || nm.contains("peacock") || nm.contains("plex")
                || nm.equals("notes") || nm.endsWith(" notes") || nm.contains("заметки")) {
            return true;
        }

        String genres = qloader == null ? null : qloader.genresOf(pkg);
        if (genres != null && !genres.trim().isEmpty()) {
            String low = "|" + genres.toLowerCase(Locale.ROOT) + "|";
            String[] hardGame = {"action", "shooter", "adventure", "simulation", "puzzle", "sports",
                    "survival", "arcade", "sandbox", "fighting", "platformer", "rhythm", "strategy",
                    "role playing", "racing", "narrative", "party game", "tabletop",
                    "travel & exploration", "hands-on training", "medical", "learning",
                    "fitness & wellness"};
            for (String gg : hardGame) {
                if (low.contains("|" + gg + "|")) {
                    return false;
                }
            }
            String[] appOnly = {"utilities", "productivity", "computer link", "app hub", "shopping"};
            for (String ag : appOnly) {
                if (low.contains("|" + ag + "|")) {
                    return true;
                }
            }
            if (low.contains("|media|") && (nm.contains("video") || nm.contains("media")
                    || nm.contains("player") || nm.contains("cinema") || nm.contains("gallery")
                    || nm.contains("music") || nm.contains("movie") || nm.contains("stream"))) {
                return true;
            }
        }
        if (e != null) {
            if (e.cat == AppEntry.CAT_GAME) {
                return false;
            }
            if (e.cat == AppEntry.CAT_PROGRAM || e.cat == AppEntry.CAT_SYSTEM) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesCatalogType(QGame g) {
        if (!"games".equals(catalogType) && !"apps".equals(catalogType)) {
            return true;
        }
        boolean app = isCatalogApp(g);
        if ("games".equals(catalogType)) {
            return !app;
        }
        return app;
    }

    /** Fills QLoader catalog fields and the card status line for a library entry. */
    private void applyCatalogState(AppEntry e) {
        e.inCatalog = false;
        e.catalogRelease = null;
        e.catalogVersion = 0;
        e.catalogSizeBytes = 0;
        e.statusText = null;
        e.statusColor = 0;
        e.progress = -1;
        QGame g = qloader == null ? null : qloader.find(e.packageName);
        if (g == null) {
            return;
        }
        e.inCatalog = true;
        e.catalogRelease = g.releaseName;
        e.catalogVersion = g.versionCode;
        e.catalogSizeBytes = g.sizeBytes();
        int st = qloader.downloadState(e.packageName);
        int prog = qloader.downloadProgress(e.packageName);
        boolean hasUpdate = e.versionCode > 0 && g.versionCode > e.versionCode;
        boolean downloading = st == QLoaderManager.ST_QUEUED
                || st == QLoaderManager.ST_RESOLVING
                || st == QLoaderManager.ST_DOWNLOADING;
        String status;
        int color;
        if (downloading) {
            e.progress = prog < 0 ? 0 : Math.min(100, prog);
            status = prog >= 0 ? "Загрузка · " + prog + "%" : "Загрузка…";
            color = Ui.CYAN;
        } else if (st == QLoaderManager.ST_ERROR) {
            status = "Ошибка загрузки";
            color = Ui.RED;
        } else if (e.installed) {
            status = hasUpdate ? "Установлено · есть обновление" : "Установлено";
            color = hasUpdate ? Ui.AMBER : Ui.GREEN;
        } else if (e.archived) {
            status = hasUpdate ? "В архиве · доступно обновление" : "В архиве";
            color = hasUpdate ? Ui.CYAN : Ui.AMBER;
        } else {
            String size = e.catalogSizeBytes > 0 ? " · " + Ui.formatBytes(e.catalogSizeBytes) : "";
            status = "Доступно" + size;
            color = Ui.CYAN;
        }
        if (e.category != null && !e.category.isEmpty()) {
            status = status + " · " + e.category;
        }
        e.statusText = status;
        e.statusColor = color;
    }

    private void startCatalogDownload(AppEntry e, boolean installAfter) {
        if (qloader == null) {
            return;
        }
        QGame g = qloader.find(e.packageName);
        if (g == null) {
            toast("Игра не найдена в каталоге YAAS");
            return;
        }
        int st = qloader.downloadState(e.packageName);
        if (st == QLoaderManager.ST_QUEUED || st == QLoaderManager.ST_RESOLVING
                || st == QLoaderManager.ST_DOWNLOADING) {
            toast("Загрузка уже идёт");
            return;
        }
        long size = g.sizeBytes();
        long free = libraryDir == null ? 0 : libraryDir.getUsableSpace();
        if (size > 0 && free > 0 && free < size + 48L * 1024 * 1024) {
            toast("Недостаточно места: нужно " + Ui.formatBytes(size)
                    + ", свободно " + Ui.formatBytes(free));
            return;
        }
        Log.i(TAG, "qloader download requested: pkg=" + g.packageName
                + " version=" + g.versionCode + " installAfter=" + installAfter);
        qloader.download(g, installAfter);
        toast("Загрузка «" + g.name + "» началась"
                + (installAfter ? " — после завершения откроется установка" : ""));
        refreshLibrary();
    }

    private String catalogFilterChipTitle() {
        if (libraryFilter != null && libraryFilter.startsWith("cat:")) {
            return "Фильтр: " + libraryFilter.substring(4);
        }
        StringBuilder sb = new StringBuilder("Фильтр");
        if ("games".equals(catalogType)) {
            sb.append(": Игры");
        } else if ("apps".equals(catalogType)) {
            sb.append(": Приложения");
        }
        if (catalogGenre != null && !catalogGenre.isEmpty()) {
            sb.append(sb.length() > 6 ? " · " : ": ").append(genreTitle(catalogGenre));
        }
        return sb.toString();
    }

    private static String[] genreKeysForType(String type) {
        if ("games".equals(type)) {
            return GAME_GENRE_KEYS;
        }
        if ("apps".equals(type)) {
            return APP_GENRE_KEYS;
        }
        return ALL_GENRE_KEYS;
    }

    private static String[] genreTitlesForType(String type) {
        if ("games".equals(type)) {
            return GAME_GENRE_TITLES;
        }
        if ("apps".equals(type)) {
            return APP_GENRE_TITLES;
        }
        return ALL_GENRE_TITLES;
    }

    private static String[] genreIconsForType(String type) {
        if ("games".equals(type)) {
            return GAME_GENRE_ICONS;
        }
        if ("apps".equals(type)) {
            return APP_GENRE_ICONS;
        }
        return ALL_GENRE_ICONS;
    }

    private static String genreTitle(String key) {
        String[][] keySets = {GAME_GENRE_KEYS, APP_GENRE_KEYS, ALL_GENRE_KEYS};
        String[][] titleSets = {GAME_GENRE_TITLES, APP_GENRE_TITLES, ALL_GENRE_TITLES};
        for (int s = 0; s < keySets.length; s++) {
            for (int i = 0; i < keySets[s].length; i++) {
                if (keySets[s][i].equals(key)) {
                    return titleSets[s][i];
                }
            }
        }
        return key == null ? "" : key;
    }

    private void applyCatalogFilter(String type, String genre) {
        catalogType = type == null ? "all" : type;
        catalogGenre = genre == null ? "" : genre;
        libraryFilter = "catalog";
        refreshLibrary();
        if (scroll != null) {
            scroll.scrollTo(0, 0);
        }
    }

    private LinearLayout.LayoutParams filterTileParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        int m = (int) dp(4);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private TextView filterTile(String label, boolean selected, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setTextSize(13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(selected ? 0xFF08111F : 0xFFFFFFFF);
        GradientDrawable bg = new GradientDrawable();
        if (selected) {
            bg.setColors(new int[]{0xFF5CE1FF, 0xFF8B7BFF});
            bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            bg.setStroke(Math.max(1, (int) dp(1.5f)), 0xFFAFC4FF);
        } else {
            bg.setColor(0x22FFFFFF);
            bg.setStroke(Math.max(1, (int) dp(1)), 0x55FFFFFF);
        }
        bg.setCornerRadius(dp(14));
        tv.setBackground(bg);
        tv.setPadding((int) dp(6), (int) dp(12), (int) dp(6), (int) dp(12));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private TextView filterSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Ui.CYAN);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.08f);
        tv.setPadding((int) dp(4), (int) dp(8), 0, (int) dp(2));
        return tv;
    }

    private void showCatalogFilterDialog() {
        final AlertDialog[] holder = new AlertDialog[1];
        final String[] workType = {catalogType == null ? "all" : catalogType};
        final String[] workGenre = {catalogGenre == null ? "" : catalogGenre};
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) dp(18);
        root.setPadding(pad, (int) dp(4), pad, (int) dp(4));
        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            root.removeAllViews();

            root.addView(filterSectionTitle("ТИП"));
            LinearLayout typeRow = new LinearLayout(this);
            typeRow.setOrientation(LinearLayout.HORIZONTAL);
            final String[] typeIds = {"all", "games", "apps"};
            final String[] typeLabels = {"✨ Всё", "🎮 Игры", "📱 Приложения"};
            for (int i = 0; i < typeIds.length; i++) {
                final String typeId = typeIds[i];
                typeRow.addView(filterTile(typeLabels[i], typeId.equals(workType[0]), () -> {
                    workType[0] = typeId;
                    workGenre[0] = "";
                    applyCatalogFilter(typeId, "");
                    render[0].run();
                }), filterTileParams());
            }
            root.addView(typeRow);

            String typeTitle = "games".equals(workType[0]) ? "ИГРЫ"
                    : "apps".equals(workType[0]) ? "ПРИЛОЖЕНИЯ" : "ВСЁ";
            root.addView(filterSectionTitle("ОСНОВНЫЕ ЖАНРЫ · " + typeTitle));
            final String[] keys = genreKeysForType(workType[0]);
            final String[] titles = genreTitlesForType(workType[0]);
            final String[] icons = genreIconsForType(workType[0]);
            LinearLayout genreWrap = new LinearLayout(this);
            genreWrap.setOrientation(LinearLayout.VERTICAL);
            int total = keys.length + 1;
            LinearLayout row = null;
            for (int i = 0; i < total; i++) {
                if (i % 2 == 0) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    genreWrap.addView(row);
                }
                if (i == 0) {
                    boolean sel = workGenre[0].isEmpty();
                    row.addView(filterTile("🎲 Любой жанр", sel, () -> {
                        applyCatalogFilter(workType[0], "");
                        if (holder[0] != null) {
                            holder[0].dismiss();
                        }
                    }), filterTileParams());
                } else {
                    final int gi = i - 1;
                    boolean sel = keys[gi].equals(workGenre[0]);
                    row.addView(filterTile(icons[gi] + " " + titles[gi], sel, () -> {
                        applyCatalogFilter(workType[0], keys[gi]);
                        if (holder[0] != null) {
                            holder[0].dismiss();
                        }
                    }), filterTileParams());
                }
            }
            root.addView(genreWrap);

            root.addView(filterSectionTitle("КАТЕГОРИИ"));
            final List<String> cats = libraryStore.categories();
            LinearLayout catWrap = new LinearLayout(this);
            catWrap.setOrientation(LinearLayout.VERTICAL);
            int catTotal = cats.size() + 1;
            LinearLayout catRow = null;
            for (int i = 0; i < catTotal; i++) {
                if (i % 2 == 0) {
                    catRow = new LinearLayout(this);
                    catRow.setOrientation(LinearLayout.HORIZONTAL);
                    catWrap.addView(catRow);
                }
                if (i < cats.size()) {
                    final String name = cats.get(i);
                    boolean sel = ("cat:" + name).equals(libraryFilter);
                    catRow.addView(filterTile("🏷 " + name, sel, () -> {
                        libraryFilter = "cat:" + name;
                        refreshLibrary();
                        if (scroll != null) {
                            scroll.scrollTo(0, 0);
                        }
                        if (holder[0] != null) {
                            holder[0].dismiss();
                        }
                    }), filterTileParams());
                } else {
                    catRow.addView(filterTile("＋ Категории…", false, () -> {
                        if (holder[0] != null) {
                            holder[0].dismiss();
                        }
                        showManageCategories();
                    }), filterTileParams());
                }
            }
            root.addView(catWrap);
        };
        render[0].run();

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        AlertDialog dialog = new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Фильтр библиотеки")
                .setView(sv)
                .setNeutralButton("Сбросить всё", (d, w) -> applyCatalogFilter("all", ""))
                .setNegativeButton("Закрыть", null)
                .create();
        holder[0] = dialog;
        dialog.show();
    }

    private String buildEntryDetailsText(AppEntry e) {
        StringBuilder sb = new StringBuilder();
        QGame g = qloader == null ? null : qloader.find(e.packageName);
        JSONObject info = qloader == null ? null : qloader.infoOf(e.packageName);
        boolean util = isCatalogApp(e.packageName, e.label, e);
        sb.append("Тип: ").append(util ? "приложение / утилита" : "игра").append("\n");
        sb.append("Пакет: ").append(e.packageName).append("\n");
        if (info != null) {
            String genres = info.optString("g", "").replace("|", ", ").trim();
            if (!genres.isEmpty()) {
                sb.append("Жанры: ").append(genres).append("\n");
            }
            String dev = info.optString("d", "").trim();
            if (!dev.isEmpty()) {
                sb.append("Разработчик: ").append(dev).append("\n");
            }
            double rating = info.optDouble("r", 0);
            int rc = info.optInt("c", 0);
            if (rating > 0) {
                sb.append("Рейтинг: ").append(String.format(Locale.ROOT, "%.1f", rating))
                        .append(rc > 0 ? " (" + rc + " оценок)" : "").append("\n");
            }
        }
        if (e.installed || e.archived) {
            sb.append("Версия на устройстве: ")
                    .append(e.versionName == null || e.versionName.isEmpty() ? "?" : e.versionName)
                    .append(" (").append(e.versionCode).append(")\n");
        }
        if (e.archived && e.archivePath != null) {
            File af = new File(e.archivePath);
            sb.append("Архив: ").append(af.getName());
            if (af.exists()) {
                sb.append(" · ").append(Ui.formatBytes(af.length()));
            }
            sb.append("\n");
        }
        if (g != null) {
            sb.append("В каталоге YAAS: v").append(g.versionCode);
            if (g.sizeBytes() > 0) {
                sb.append(" · ").append(Ui.formatBytes(g.sizeBytes()));
            }
            if (g.updated != null && !g.updated.isEmpty()) {
                sb.append(" · ").append(g.updated);
            }
            sb.append("\n");
            if (e.versionCode > 0) {
                sb.append(g.versionCode > e.versionCode ? "Доступно обновление\n" : "Версия актуальна\n");
            }
        }
        if (e.statusText != null && !e.statusText.isEmpty()) {
            sb.append("Статус: ").append(e.statusText.replace(" · ", ", ")).append("\n");
        }
        if (info != null) {
            String desc = info.optString("s", "").trim();
            if (!desc.isEmpty()) {
                sb.append("\n").append(desc);
            }
        } else if (g == null && !e.installed && !e.archived) {
            sb.append("\nОписание недоступно.");
        }
        return sb.toString().trim();
    }

    private void showPropertiesDialog(AppEntry e) {
        StringBuilder sb = new StringBuilder();
        sb.append(buildEntryDetailsText(e)).append("\n\n");
        sb.append("Установлено: ").append(e.installed ? "да" : "нет").append("\n");
        sb.append("В архиве: ").append(e.archived ? "да" : "нет").append("\n");
        if (e.archivePath != null) {
            sb.append("Путь архива: ").append(e.archivePath).append("\n");
        }
        sb.append("Избранное: ").append(libraryStore.isFavorite(e.packageName) ? "да" : "нет").append("\n");
        sb.append("Скрыто: ").append(libraryStore.isHidden(e.packageName) ? "да" : "нет").append("\n");
        String cat = libraryStore.categoryOf(e.packageName);
        sb.append("Категория: ").append(cat == null ? "не выбрана" : cat);
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Свойства: " + (e.label == null ? e.packageName : e.label))
                .setMessage(sb.toString())
                .setPositiveButton("Закрыть", null)
                .show();
    }

    /** Steam-like library page: click on a card opens details with the primary action button. */
    private void showEntryDetails(final AppEntry e) {
        final QGame cg = qloader == null ? null : qloader.find(e.packageName);
        int dlState = cg == null ? QLoaderManager.ST_NONE : qloader.downloadState(e.packageName);
        final boolean downloading = dlState == QLoaderManager.ST_QUEUED
                || dlState == QLoaderManager.ST_RESOLVING
                || dlState == QLoaderManager.ST_DOWNLOADING;
        final boolean hasUpdate = cg != null && e.versionCode > 0 && cg.versionCode > e.versionCode;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) dp(20);
        box.setPadding(pad, (int) dp(8), pad, 0);
        Bitmap img = e.cover != null ? e.cover : e.icon;
        if (img != null) {
            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (int) dp(200)));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(img);
            box.addView(iv);
        }
        TextView title = new TextView(this);
        title.setText(e.label == null ? e.packageName : e.label);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(21f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, (int) dp(12), 0, (int) dp(4));
        box.addView(title);
        TextView status = new TextView(this);
        status.setText(e.statusText != null && !e.statusText.isEmpty()
                ? e.statusText : (e.installed ? "Установлено" : "В архиве"));
        status.setTextColor(e.statusColor != 0 ? e.statusColor : Ui.GREEN);
        status.setTextSize(13f);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(status);
        TextView details = new TextView(this);
        details.setText(buildEntryDetailsText(e));
        details.setTextColor(0xFFC9D8F2);
        details.setTextSize(13.5f);
        details.setLineSpacing(dp(3), 1f);
        details.setPadding(0, (int) dp(10), 0, (int) dp(6));
        box.addView(details);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);

        final String primaryLabel;
        final Runnable primaryAction;
        if (downloading) {
            primaryLabel = "Отменить загрузку";
            primaryAction = () -> {
                if (qloader != null) {
                    qloader.cancelDownload(e.packageName);
                }
                toast("Загрузка отменена");
                refreshLibrary();
            };
        } else if (e.installed) {
            primaryLabel = "Запустить";
            primaryAction = () -> launchApp(e);
        } else if (e.archived && e.archivePath != null) {
            primaryLabel = hasUpdate ? "Скачать обновление и установить" : "Установить из архива";
            primaryAction = () -> {
                if (hasUpdate && cg != null) {
                    startCatalogDownload(e, true);
                } else {
                    installFromArchive(new File(e.archivePath));
                }
            };
        } else if (cg != null) {
            String size = cg.sizeBytes() > 0 ? " (" + Ui.formatBytes(cg.sizeBytes()) + ")" : "";
            primaryLabel = "Скачать и установить" + size;
            primaryAction = () -> startCatalogDownload(e, true);
        } else {
            primaryLabel = null;
            primaryAction = null;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this, R.style.DeckDialog)
                .setView(sv)
                .setNeutralButton("Действия…", (d, w) -> showEntryMenu(e))
                .setNegativeButton("Закрыть", null);
        if (primaryLabel != null) {
            b.setPositiveButton(primaryLabel, (d, w) -> primaryAction.run());
        }
        b.show();
    }

    private void showLibrarySearch() {
        final EditText input = makeDialogInput(librarySearch, "Название игры или пакет");
        FrameLayout wrap = new FrameLayout(this);
        int pad = (int) dp(20);
        wrap.setPadding(pad, (int) dp(8), pad, 0);
        wrap.addView(input);
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Поиск по каталогу YAAS")
                .setView(wrap)
                .setPositiveButton("Найти", (d, w) -> {
                    librarySearch = input.getText().toString().trim();
                    libraryFilter = "catalog";
                    refreshLibrary();
                    if (scroll != null) {
                        scroll.scrollTo(0, 0);
                    }
                })
                .setNeutralButton("Сбросить", (d, w) -> {
                    librarySearch = "";
                    refreshLibrary();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void openQLoaderCatalog() {
        Log.i(TAG, "YAAS catalog button pressed");
        libraryFilter = "catalog";
        refreshLibrary();
        if (scroll != null) {
            scroll.scrollTo(0, 0);
        }
        if (qloader != null) {
            qloader.refreshCatalog(true);
        }
    }

    private void handleIncomingCover(File image, String originalName) {
        covers.reload();
        receivedCount++;
        lastUploadMessage = "Обложка «" + originalName + "» получена и подключена в библиотеке.";
        refreshAll();
        updateUploadPanel();
    }

    private static boolean isMetaOrSystem(String pkg) {
        return pkg.startsWith("com.oculus.") || pkg.startsWith("com.meta.") || pkg.startsWith("com.android.");
    }

    private static AppEntry copyOf(AppEntry e) {
        AppEntry copy = new AppEntry();
        copy.packageName = e.packageName;
        copy.label = e.label;
        copy.versionName = e.versionName;
        copy.versionCode = e.versionCode;
        copy.isSystem = e.isSystem;
        copy.installed = e.installed;
        copy.archived = e.archived;
        copy.archivePath = e.archivePath;
        copy.icon = e.icon;
        copy.cover = e.cover;
        copy.favorite = e.favorite;
        copy.hidden = e.hidden;
        copy.category = e.category;
        copy.inCatalog = e.inCatalog;
        copy.catalogRelease = e.catalogRelease;
        copy.catalogVersion = e.catalogVersion;
        copy.catalogSizeBytes = e.catalogSizeBytes;
        copy.catalogOnly = e.catalogOnly;
        copy.statusText = e.statusText;
        copy.statusColor = e.statusColor;
        copy.progress = e.progress;
        return copy;
    }

    private static String safeLabel(CharSequence label, String pkg) {
        String s = label == null ? "" : label.toString().trim();
        return s.isEmpty() ? pkg : s;
    }

    private Bitmap loadInstalledIcon(PackageManager pm, ResolveInfo ri, String cacheKey) {
        Bitmap cached = iconCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        try {
            Drawable drawable = ri.loadIcon(pm);
            Bitmap bitmap = drawableToBitmap(drawable, ICON_PX);
            if (bitmap != null) {
                iconCache.put(cacheKey, bitmap);
            }
            return bitmap;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap drawableToBitmap(Drawable drawable, int size) {
        if (drawable == null) {
            return null;
        }
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(canvas);
        return bitmap;
    }

    private static void collectApks(File dir, List<File> out) {
        if (dir == null || !dir.exists()) {
            return;
        }
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File f : children) {
            if (f.isDirectory()) {
                collectApks(f, out);
            } else if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                out.add(f);
            }
        }
    }

    private AppEntry readArchiveEntry(PackageManager pm, File file) {
        try {
            PackageInfo info = pm.getPackageArchiveInfo(file.getAbsolutePath(), 0);
            if (info == null || info.applicationInfo == null) {
                return null;
            }
            ApplicationInfo ai = info.applicationInfo;
            ai.sourceDir = file.getAbsolutePath();
            ai.publicSourceDir = file.getAbsolutePath();

            AppEntry e = new AppEntry();
            e.packageName = info.packageName;
            e.installed = false;
            e.archived = true;
            e.archivePath = file.getAbsolutePath();
            e.versionName = info.versionName == null ? "" : info.versionName;
            e.versionCode = info.getLongVersionCode();
            try {
                e.label = safeLabel(ai.loadLabel(pm), e.packageName);
            } catch (Throwable t) {
                e.label = e.packageName;
            }
            String cacheKey = "archive:" + file.getAbsolutePath() + ":" + file.lastModified();
            Bitmap cached = iconCache.get(cacheKey);
            if (cached != null) {
                e.icon = cached;
            } else {
                try {
                    Bitmap bmp = drawableToBitmap(ai.loadIcon(pm), ICON_PX);
                    if (bmp != null) {
                        iconCache.put(cacheKey, bmp);
                        e.icon = bmp;
                    }
                } catch (Throwable ignored) {
                }
            }
            return e;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ actions

    private void launchApp(AppEntry e) {
        Log.i(TAG, "launchApp " + e.packageName);
        Intent launch = getPackageManager().getLaunchIntentForPackage(e.packageName);
        if (launch == null) {
            toast("Не удалось найти activity для запуска");
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // No explicit launch bounds: let Horizon OS restore the panel's last saved size for this app.
        try {
            startActivity(launch);
        } catch (Exception ex) {
            toast("Не удалось запустить: " + ex.getMessage());
        }
    }

    private void requestHomeShortcut() {
        try {
            ShortcutManager sm = (ShortcutManager) getSystemService(SHORTCUT_SERVICE);
            if (sm == null) {
                toast("Закрепление иконок недоступно на этом шлеме");
                return;
            }
            if (!sm.isRequestPinShortcutSupported()) {
                toast("Оболочка Meta не поддерживает закрепление иконок");
                return;
            }
            Intent launch = new Intent(this, MainActivity.class);
            launch.setAction(Intent.ACTION_MAIN);
            launch.addCategory(Intent.CATEGORY_LAUNCHER);
            ShortcutInfo shortcut = new ShortcutInfo.Builder(this, "questdeck_home")
                    .setShortLabel("QuestDeck")
                    .setLongLabel("QuestDeck — лаунчер")
                    .setIcon(Icon.createWithResource(this, R.drawable.ic_launcher))
                    .setIntent(launch)
                    .build();
            boolean requested = sm.requestPinShortcut(shortcut, null);
            toast(requested
                    ? "Подтвердите закрепление QuestDeck в появившемся окне шлема"
                    : "Не удалось запросить закрепление иконки");
        } catch (Exception e) {
            toast("Закрепление недоступно: " + e.getMessage());
        }
    }

    private void maybeAutoPin() {
        try {
            SharedPreferences prefs = getSharedPreferences("questdeck", MODE_PRIVATE);
            if (prefs.getBoolean("pin_requested_v2", false)) {
                return;
            }
            prefs.edit().putBoolean("pin_requested_v2", true).apply();
            mainHandler.postDelayed(this::requestHomeShortcut, 1200);
        } catch (Exception ignored) {
        }
    }

    private void launchPackage(String pkg, String errorMessage) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) {
            toast(errorMessage);
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(launch);
        } catch (Exception ex) {
            toast(errorMessage + ": " + ex.getMessage());
        }
    }

    private void openSystemSettings(String action) {
        try {
            startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ex) {
            toast("Не удалось открыть настройки: " + ex.getMessage());
        }
    }

    private void handleControlAction(String id) {
        Log.i(TAG, "control action " + id);
        switch (id) {
            case "store":
                openStore();
                break;
            case "settings":
                openSystemSettings(Settings.ACTION_SETTINGS);
                break;
            case "wifi":
                openSystemSettings(Settings.ACTION_WIFI_SETTINGS);
                break;
            case "proxy":
                selectTab(TAB_UPLOAD);
                break;
            case "voice":
                selectTab(TAB_VOICE);
                break;
            case "apps":
                selectTab(TAB_APPS);
                break;
            case "browser":
                selectTab(TAB_BROWSER);
                break;
            case "workscreen":
                openWorkScreen();
                break;
            default:
                break;
        }
    }

    private void handleProxyAction(String id) {
        switch (id) {
            case "proxy_app":
                launchPackage("su.happ.proxyutility", "Proxy Utility не установлен");
                break;
            case "amnezia":
                launchPackage("org.amnezia.vpn", "AmneziaVPN не установлен");
                break;
            case "vpn_settings":
                openSystemSettings(Settings.ACTION_VPN_SETTINGS);
                break;
            case "wifi_settings":
                openSystemSettings(Settings.ACTION_WIFI_SETTINGS);
                break;
            default:
                break;
        }
    }

    private void openStore() {
        Intent store = new Intent(Intent.ACTION_MAIN);
        store.setComponent(new ComponentName("com.oculus.store", "com.oculus.store.StoreActivity"));
        store.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (getPackageManager().resolveActivity(store, 0) == null) {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.oculus.store");
            if (launch == null) {
                toast("Oculus Store не найден");
                return;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            store = launch;
        }
        try {
            startActivity(store);
        } catch (Exception ex) {
            toast("Не удалось открыть Store: " + ex.getMessage());
        }
    }

    private void openMetaLibrary() {
        Log.i(TAG, "openMetaLibrary");
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.oculus.panelapp.library");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                return;
            }
        } catch (Exception ignored) {
        }
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            intent.setComponent(new ComponentName("com.oculus.panelapp.library",
                    "com.oculus.navigator.library.app.NavigatorLibraryActivity"));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception ex) {
            toast("Не удалось открыть библиотеку Meta: " + ex.getMessage());
        }
    }

    private void openWorkScreen() {
        Log.i(TAG, "openSteamLink");
        // Official Steam Link VR first, then ALVR client, then Moonlight if installed.
        String[] candidates = {"com.valvesoftware.steamlinkvr", "alvr.client.stable",
                "com.moonlight_stream.moonlight", "com.moonlight_stream.moonlight.root", "com.limelight"};
        for (String pkg : candidates) {
            try {
                Intent li = getPackageManager().getLaunchIntentForPackage(pkg);
                if (li != null) {
                    li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(li);
                    Log.i(TAG, "launched " + pkg);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Steam Link")
                .setMessage("На шлеме не найден Steam Link (com.valvesoftware.steamlinkvr) или ALVR.\n\n"
                        + "Для игры по Wi-Fi без фризов:\n"
                        + "1. На ПК запустите Steam и включите Remote Play (Настройки → Remote Play).\n"
                        + "2. Подключите ПК к роутеру кабелем Ethernet (сейчас ПК на Wi-Fi — возможны фризы).\n"
                        + "3. Шлем и ПК должны быть в одной сети 5 ГГц; в Steam Link выберите компьютер и выполните сопряжение по PIN.")
                .setPositiveButton("Понятно", null)
                .show();
    }

    /**
     * Starts the Horizon OS cast flow (Chromecast / Google Cast receivers, Meta Horizon app, web).
     * Returns "cast" if the system cast dialog opened, "quick" for the quick-controls panel with the
     * Cast tile, "settings" for the cast settings relay, or "none" if nothing could be opened.
     */
    static String startCastFlow(Context context) {
        // 1. Native cast dialog (protected by a system permission; works if the OS allows this caller).
        try {
            Intent cast = new Intent("START_CASTING");
            cast.setComponent(new ComponentName("com.oculus.metacam",
                    "com.oculus.metacam.dialogactivity.SharingDialogActivityModal"));
            cast.putExtra("dim_background", false);
            cast.putExtra("target", "modal");
            cast.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(cast);
            Log.i(TAG, "cast: system dialog started");
            return "cast";
        } catch (Throwable t) {
            Log.w(TAG, "cast: system dialog unavailable: " + t);
        }
        // 2. Quick controls (exported): contains the Cast tile and the same cast dialog flow.
        try {
            Intent qc = new Intent(Intent.ACTION_MAIN);
            qc.setComponent(new ComponentName("com.oculus.panelapp.settings",
                    "com.oculus.navigator.quickcontrols.app.NavigatorQuickControlsActivity"));
            qc.addCategory("com.oculus.intent.category.NAVIGATOR_APP");
            qc.addCategory("com.oculus.intent.category.2D");
            qc.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(qc);
            Log.i(TAG, "cast: quick controls started");
            return "quick";
        } catch (Throwable t) {
            Log.w(TAG, "cast: quick controls unavailable: " + t);
        }
        // 3. Cast settings relay.
        try {
            Intent settings = new Intent("android.settings.CAST_SETTINGS");
            settings.addCategory("com.oculus.intent.category.2D");
            settings.addCategory(Intent.CATEGORY_DEFAULT);
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(settings);
            Log.i(TAG, "cast: settings started");
            return "settings";
        } catch (Throwable t) {
            Log.w(TAG, "cast: settings unavailable: " + t);
        }
        return "none";
    }

    /** Rail «Трансляция»: opens the system screen casting UI to Chromecast receivers / Meta Horizon app / web. */
    private void openCast() {
        Log.i(TAG, "openCast");
        String result = startCastFlow(this);
        if ("quick".equals(result)) {
            toast("Быстрые настройки: нажмите «Трансляция» и выберите приёмник");
        } else if ("settings".equals(result)) {
            toast("Открыты настройки трансляции");
        } else if ("none".equals(result)) {
            new AlertDialog.Builder(this, R.style.DeckDialog)
                    .setTitle("Трансляция экрана")
                    .setMessage("Не удалось открыть системное окно трансляции.\n\n"
                            + "Наденьте шлем, нажмите кнопку Meta → «Трансляция» (Cast) и выберите приёмник "
                            + "Chromecast / Google Cast (например, AirReceiver или AirScreen на ТВ или планшете) "
                            + "либо «Веб» и откройте meta.com/casting на компьютере.\n\n"
                            + "Miracast-приёмники без поддержки Chromecast шлем не увидят. "
                            + "Приёмник и шлем должны быть в одной сети Wi-Fi.")
                    .setPositiveButton("Понятно", null)
                    .show();
        }
    }

    private void handleIncomingApk(File tmp, String originalName) {
        PackageManager pm = getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(tmp.getAbsolutePath(), 0);
        if (info == null || info.applicationInfo == null) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            lastUploadMessage = "Файл «" + originalName + "» не является корректным APK.";
            updateUploadPanel();
            return;
        }
        String pkg = info.packageName;
        long versionCode = info.getLongVersionCode();
        String safePkg = pkg.replaceAll("[^A-Za-z0-9._-]", "_");
        File dest = new File(libraryDir, safePkg + "_" + versionCode + ".apk");

        List<File> existing = new ArrayList<>();
        collectApks(libraryDir, existing);
        for (File f : existing) {
            if (f.equals(tmp)) {
                continue;
            }
            try {
                PackageInfo old = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
                if (old != null && pkg.equals(old.packageName)) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            } catch (Throwable ignored) {
            }
        }
        if (dest.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
        }
        if (!tmp.renameTo(dest)) {
            try {
                copyFile(tmp, dest);
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            } catch (Exception ex) {
                lastUploadMessage = "Не удалось сохранить APK в архив: " + ex.getMessage();
                updateUploadPanel();
                return;
            }
        }

        receivedCount++;
        lastUploadMessage = "Получен «" + originalName + "» (" + pkg + "). Подтвердите установку в шлеме.";
        refreshAll();
        updateUploadPanel();
        installFromArchive(dest);
    }

    private static void copyFile(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    private void installFromArchive(File apk) {
        if (apk == null || !apk.exists()) {
            toast("APK-файл не найден");
            return;
        }
        if (!getPackageManager().canRequestPackageInstalls()) {
            showInstallPermissionDialog();
            return;
        }
        try {
            ApkInstaller.install(this, apk);
            lastUploadMessage = "Окно установки открыто — подтвердите установку в шлеме. Файл сохранён в архиве.";
            updateUploadPanel();
        } catch (Exception ex) {
            String msg = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            toast("Не удалось начать установку: " + msg);
            lastUploadMessage = "Не удалось начать установку: " + msg;
            updateUploadPanel();
        }
    }

    private void showInstallPermissionDialog() {
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Нужно разрешение на установку")
                .setMessage("Разрешите QuestDeck устанавливать приложения: Настройки → Приложения → "
                        + "QuestDeck → Установка неизвестных приложений.")
                .setPositiveButton("Открыть настройки", (d, w) -> {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    } catch (Exception ex) {
                        try {
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception ignored) {
                            toast("Откройте настройки вручную: Приложения → QuestDeck");
                        }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showEntryMenu(AppEntry e) {
        QGame cg = qloader == null ? null : qloader.find(e.packageName);
        int dlState = cg == null ? QLoaderManager.ST_NONE : qloader.downloadState(e.packageName);
        boolean downloading = dlState == QLoaderManager.ST_QUEUED
                || dlState == QLoaderManager.ST_RESOLVING
                || dlState == QLoaderManager.ST_DOWNLOADING;
        boolean hasUpdate = cg != null && e.versionCode > 0 && cg.versionCode > e.versionCode;
        boolean onDevice = e.installed || e.archived;

        StringBuilder message = new StringBuilder();
        message.append("Пакет: ").append(e.packageName);
        if (onDevice && ((e.versionName != null && !e.versionName.isEmpty()) || e.versionCode > 0)) {
            message.append("\nВерсия: ").append(e.versionName == null || e.versionName.isEmpty()
                    ? "?" : e.versionName).append(" (").append(e.versionCode).append(")");
        } else if (cg != null) {
            message.append("\nВерсия в каталоге: ").append(cg.versionCode);
        }
        if (cg != null) {
            message.append("\nYAAS: доступно v").append(cg.versionCode);
            if (cg.sizeBytes() > 0) {
                message.append(", ").append(Ui.formatBytes(cg.sizeBytes()));
            }
            if (hasUpdate) {
                message.append(" · есть обновление");
            }
            if (downloading) {
                int pr = qloader.downloadProgress(e.packageName);
                message.append("\nЗагрузка: ").append(pr >= 0 ? pr + "%" : "идёт…");
            } else if (dlState == QLoaderManager.ST_ERROR) {
                message.append("\nПрошлая загрузка завершилась ошибкой");
            }
        }
        if (e.installed) {
            message.append("\nАрхив: ").append(e.archived ? "защищено, APK сохранён" : "копии APK нет");
        }
        String currentCategory = libraryStore.categoryOf(e.packageName);
        message.append("\nИзбранное: ").append(libraryStore.isFavorite(e.packageName) ? "да" : "нет");
        message.append("\nКатегория: ").append(currentCategory == null ? "не выбрана" : currentCategory);
        if (onDevice) {
            message.append("\nСкрыто: ").append(libraryStore.isHidden(e.packageName) ? "да" : "нет");
        }

        List<String> items = new ArrayList<>();
        if (e.installed) {
            items.add("Запустить");
        }
        if (e.archived && e.archivePath != null) {
            items.add(e.installed ? "Переустановить из архива" : "Установить из архива");
        }
        if (cg != null) {
            String size = cg.sizeBytes() > 0 ? " (" + Ui.formatBytes(cg.sizeBytes()) + ")" : "";
            if (downloading) {
                items.add("Отменить загрузку");
            } else if (hasUpdate) {
                items.add("Скачать обновление" + size + " и установить");
                items.add("Скачать обновление" + size + " в архив");
            } else if (!e.installed && !e.archived) {
                items.add("Скачать и установить" + size);
                items.add("Скачать в архив" + size);
            } else if (dlState == QLoaderManager.ST_ERROR) {
                items.add("Повторить загрузку" + size);
            }
        }
        boolean fav = libraryStore.isFavorite(e.packageName);
        items.add(fav ? "Убрать из избранного" : "В избранное");
        items.add("В категорию…");
        items.add("Сменить обложку…");
        items.add("Свойства");
        if (onDevice) {
            items.add(libraryStore.isHidden(e.packageName) ? "Показать приложение" : "Скрыть приложение");
        }
        if (e.installed) {
            items.add("Настройки приложения");
            items.add("Удалить, сохранив данные");
            items.add("Удалить приложение");
        }
        if (e.archived && e.archivePath != null) {
            items.add("Удалить APK из архива");
        }

        final String[] arr = items.toArray(new String[0]);
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle(e.label)
                .setMessage(message.toString())
                .setItems(arr, (d, which) -> {
                    String choice = arr[which];
                    if ("Запустить".equals(choice)) {
                        launchApp(e);
                    } else if ("Установить из архива".equals(choice)
                            || "Переустановить из архива".equals(choice)) {
                        if (e.archivePath != null) {
                            installFromArchive(new File(e.archivePath));
                        }
                    } else if (choice.startsWith("Скачать и установить")) {
                        startCatalogDownload(e, true);
                    } else if (choice.startsWith("Скачать в архив")) {
                        startCatalogDownload(e, false);
                    } else if (choice.startsWith("Скачать обновление")) {
                        startCatalogDownload(e, choice.endsWith("и установить"));
                    } else if (choice.startsWith("Повторить загрузку")) {
                        startCatalogDownload(e, !e.installed && !e.archived);
                    } else if ("Отменить загрузку".equals(choice)) {
                        if (qloader != null) {
                            qloader.cancelDownload(e.packageName);
                        }
                        toast("Загрузка отменена");
                        refreshLibrary();
                    } else if ("В избранное".equals(choice)) {
                        libraryStore.setFavorite(e.packageName, true);
                        e.favorite = true;
                        toast("Добавлено в избранное");
                        refreshLibrary();
                    } else if ("Убрать из избранного".equals(choice)) {
                        libraryStore.setFavorite(e.packageName, false);
                        e.favorite = false;
                        toast("Убрано из избранного");
                        refreshLibrary();
                    } else if ("В категорию…".equals(choice)) {
                        showCategoryPicker(e);
                    } else if ("Сменить обложку…".equals(choice)) {
                        pickCover(e);
                    } else if ("Свойства".equals(choice)) {
                        showPropertiesDialog(e);
                    } else if ("Настройки приложения".equals(choice)) {
                        openAppSettings(e.packageName);
                    } else if ("Скрыть приложение".equals(choice)
                            || "Показать приложение".equals(choice)) {
                        toggleHidden(e);
                    } else if ("Удалить, сохранив данные".equals(choice)) {
                        confirmUninstallKeepData(e);
                    } else if ("Удалить приложение".equals(choice)) {
                        confirmUninstall(e);
                    } else if ("Удалить APK из архива".equals(choice)) {
                        confirmDeleteArchive(e);
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private EditText makeDialogInput(String value, String hint) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(value == null ? "" : value);
        input.setHint(hint == null ? "" : hint);
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0x70FFFFFF);
        input.setTextSize(14.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x33203452);
        bg.setCornerRadius(dp(12));
        bg.setStroke(Math.max(1, (int) dp(1)), 0x55FFFFFF);
        input.setBackground(bg);
        input.setPadding((int) dp(12), (int) dp(10), (int) dp(12), (int) dp(10));
        return input;
    }

    private void showCategoryPicker(AppEntry e) {
        final List<String> cats = libraryStore.categories();
        final String current = libraryStore.categoryOf(e.packageName);
        List<String> options = new ArrayList<>();
        for (String c : cats) {
            options.add((c.equals(current) ? "✓ " : "") + c);
        }
        options.add("Без категории");
        options.add("＋ Новая категория…");
        options.add("Управление категориями…");
        final String[] arr = options.toArray(new String[0]);
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Категория для «" + e.label + "»")
                .setItems(arr, (d, which) -> {
                    String choice = arr[which];
                    if ("Без категории".equals(choice)) {
                        libraryStore.setCategory(e.packageName, null);
                        e.category = null;
                        toast("Категория снята");
                        refreshLibrary();
                    } else if ("＋ Новая категория…".equals(choice)) {
                        promptNewCategory(e);
                    } else if ("Управление категориями…".equals(choice)) {
                        showManageCategories();
                    } else if (which >= 0 && which < cats.size()) {
                        String name = cats.get(which);
                        libraryStore.setCategory(e.packageName, name);
                        e.category = name;
                        toast("Категория: " + name);
                        refreshLibrary();
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void promptNewCategory(final AppEntry assignTo) {
        final EditText input = makeDialogInput("", "Например: Мои игры");
        FrameLayout wrap = new FrameLayout(this);
        int pad = (int) dp(20);
        wrap.setPadding(pad, (int) dp(8), pad, 0);
        wrap.addView(input);
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Новая категория")
                .setView(wrap)
                .setPositiveButton("Создать", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        toast("Введите название категории");
                        return;
                    }
                    libraryStore.addCategory(name);
                    if (assignTo != null) {
                        libraryStore.setCategory(assignTo.packageName, name);
                        assignTo.category = name;
                    }
                    toast("Категория «" + name + "» создана");
                    refreshLibrary();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showManageCategories() {
        final List<String> cats = libraryStore.categories();
        List<String> options = new ArrayList<>(cats);
        options.add("＋ Новая категория…");
        final String[] arr = options.toArray(new String[0]);
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Категории библиотеки")
                .setItems(arr, (d, which) -> {
                    if (which == cats.size()) {
                        promptNewCategory(null);
                    } else {
                        showCategoryActions(cats.get(which));
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void showCategoryActions(final String name) {
        final String[] actions = {"Переименовать", "Удалить категорию"};
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle(name)
                .setItems(actions, (d, which) -> {
                    if (which == 0) {
                        promptRenameCategory(name);
                    } else {
                        confirmDeleteCategory(name);
                    }
                })
                .setNegativeButton("Назад", (d, w) -> showManageCategories())
                .show();
    }

    private void promptRenameCategory(final String oldName) {
        final EditText input = makeDialogInput(oldName, "Название категории");
        input.setSelection(input.getText().length());
        FrameLayout wrap = new FrameLayout(this);
        int pad = (int) dp(20);
        wrap.setPadding(pad, (int) dp(8), pad, 0);
        wrap.addView(input);
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Переименовать категорию")
                .setView(wrap)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String to = input.getText().toString().trim();
                    if (to.isEmpty()) {
                        toast("Введите название категории");
                        return;
                    }
                    libraryStore.renameCategory(oldName, to);
                    if (("cat:" + oldName).equals(libraryFilter)) {
                        libraryFilter = "cat:" + to;
                    }
                    toast("Категория переименована");
                    refreshLibrary();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void confirmDeleteCategory(final String name) {
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Удалить категорию «" + name + "»?")
                .setMessage("Приложения останутся в библиотеке, но без этой категории.")
                .setPositiveButton("Удалить", (d, w) -> {
                    libraryStore.deleteCategory(name);
                    if (("cat:" + name).equals(libraryFilter)) {
                        libraryFilter = "all";
                    }
                    toast("Категория удалена");
                    refreshLibrary();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void pickCover(AppEntry e) {
        coverTargetPackage = e.packageName;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_COVER);
        } catch (Exception ex) {
            coverTargetPackage = null;
            toast("Не нашлось приложения для выбора картинки. Загрузите обложку по Wi-Fi: «"
                    + e.packageName + ".jpg» или «" + e.label + ".jpg».");
        }
    }

    private void pickApkFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_APK);
        } catch (Exception ex) {
            toast("Не нашлось приложения для выбора файла. Загрузите APK по Wi-Fi.");
        }
    }

    private void handlePickedApk(Uri uri) {
        try {
            String name = "picked.apk";
            try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) {
                        String n = c.getString(idx);
                        if (n != null && !n.trim().isEmpty()) {
                            name = n.trim();
                        }
                    }
                }
            }
            if (!name.toLowerCase(Locale.ROOT).endsWith(".apk")) {
                name = name + ".apk";
            }
            File tmp = new File(libraryDir, ".picked_" + System.currentTimeMillis() + ".part");
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(tmp)) {
                if (in == null) {
                    throw new IOException("Пустой файл");
                }
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
            handleIncomingApk(tmp, name);
        } catch (Exception ex) {
            toast("Не удалось открыть APK: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage()));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQ_COVER) {
                coverTargetPackage = null;
            }
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQ_COVER) {
            String pkg = coverTargetPackage;
            coverTargetPackage = null;
            if (pkg == null) {
                return;
            }
            if (covers.saveFromUri(this, uri, pkg)) {
                toast("Обложка обновлена");
                refreshLibrary();
            } else {
                toast("Не удалось прочитать изображение");
            }
        } else if (requestCode == REQ_APK) {
            handlePickedApk(uri);
        }
    }

    private void openAppSettings(String pkg) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + pkg)));
        } catch (Exception e) {
            toast("Не удалось открыть настройки приложения");
        }
    }

    private void toggleHidden(AppEntry e) {
        boolean hide = !libraryStore.isHidden(e.packageName);
        libraryStore.setHidden(e.packageName, hide);
        e.hidden = hide;
        toast(hide
                ? "Приложение скрыто: «Приложения» → «Скрытые»"
                : "Приложение снова показано");
        refreshAll();
    }

    private void confirmUninstallKeepData(AppEntry e) {
        String extra = e.archived
                ? "Копия APK останется в архиве — приложение можно будет восстановить."
                : "Копии APK в архиве нет: для возврата понадобится APK-файл.";
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Удалить «" + e.label + "», сохранив данные?")
                .setMessage("Приложение будет удалено с устройства, но его данные (прогресс игры, "
                        + "сохранения и настройки) останутся в памяти шлема. При повторной установке "
                        + "этого же приложения они восстановятся.\n\nВ системном окне подтвердите удаление — "
                        + "галочка «Сохранить данные приложения» будет уже включена.\n" + extra)
                .setPositiveButton("Удалить, сохранив данные", (d, w) -> {
                    if (libraryStore.isHidden(e.packageName)) {
                        libraryStore.setHidden(e.packageName, false);
                    }
                    try {
                        Intent uninstall = new Intent(Intent.ACTION_DELETE,
                                Uri.fromParts("package", e.packageName, null));
                        // AOSP PackageInstaller shows the "Keep app data" checkbox when this extra is set.
                        uninstall.putExtra("com.android.packageinstaller.extra.KEEP_DATA", true);
                        startActivity(uninstall);
                    } catch (Exception ex) {
                        toast("Не удалось открыть удаление: " + ex.getMessage());
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void confirmUninstall(AppEntry e) {
        String extra = e.archived
                ? "Копия APK останется в архиве — приложение можно будет восстановить."
                : "Копии APK в архиве нет: восстановить без APK-файла не получится.";
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Удалить «" + e.label + "»?")
                .setMessage("Приложение и все его данные (прогресс и настройки) будут удалены с устройства. " + extra)
                .setPositiveButton("Удалить", (d, w) -> {
                    if (libraryStore.isHidden(e.packageName)) {
                        libraryStore.setHidden(e.packageName, false);
                    }
                    try {
                        startActivity(new Intent(Intent.ACTION_DELETE,
                                Uri.fromParts("package", e.packageName, null)));
                    } catch (Exception ex) {
                        toast("Не удалось открыть удаление: " + ex.getMessage());
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void confirmDeleteArchive(AppEntry e) {
        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Удалить APK из архива?")
                .setMessage("Файл «" + new File(e.archivePath).getName()
                        + "» будет удалён с шлема. Приложение останется установленным, "
                        + "но защита архива для него пропадёт.")
                .setPositiveButton("Удалить APK", (d, w) -> {
                    File f = new File(e.archivePath);
                    if (f.exists() && f.delete()) {
                        toast("APK удалён из архива");
                    }
                    refreshAll();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ voice

    private void initTts() {
        try {
            tts = new TextToSpeech(this, status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    try {
                        int res = tts.setLanguage(new Locale("ru", "RU"));
                        ttsReady = res != TextToSpeech.LANG_MISSING_DATA
                                && res != TextToSpeech.LANG_NOT_SUPPORTED;
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
            ttsReady = false;
        }
    }

    private void speak(String message) {
        if (ttsReady && tts != null && message != null) {
            try {
                tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "questdeck");
            } catch (Throwable ignored) {
            }
        }
    }

    private final RecognitionListener recognitionListener = new RecognitionListener() {
        @Override
        public void onReadyForSpeech(Bundle params) {
            voicePanel.setState(true, "Слушаю…", "Говорите команду.");
        }

        @Override
        public void onBeginningOfSpeech() {
        }

        @Override
        public void onRmsChanged(float rmsdB) {
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
        }

        @Override
        public void onEndOfSpeech() {
            voicePanel.setState(true, "Обрабатываю…", "Секунду…");
        }

        @Override
        public void onError(int error) {
            voiceListening = false;
            Log.w(TAG, "voice: onError code=" + error);
            String message;
            switch (error) {
                case SpeechRecognizer.ERROR_NO_MATCH:
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                    message = "Ничего не расслышал. Попробуйте ещё раз.";
                    break;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    message = "Нет доступа к микрофону.";
                    break;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                    message = "Распознавание уже занято другим приложением.";
                    break;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                    message = "Проблема с сетью распознавания. Попробуйте ещё раз.";
                    break;
                case SpeechRecognizer.ERROR_AUDIO:
                    message = "Ошибка записи звука.";
                    break;
                case 12:
                    message = "Распознавание не поддерживает этот язык. Говорите по-английски.";
                    break;
                default:
                    message = "Ошибка распознавания (код " + error + ").";
                    break;
            }
            voicePanel.setState(false, "Не получилось", message);
            speak(message);
        }

        @Override
        public void onResults(Bundle results) {
            voiceListening = false;
            ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            Log.i(TAG, "voice: results=" + (list == null ? "null" : list.toString()));
            if (list == null || list.isEmpty()) {
                voicePanel.setState(false, "Ничего не расслышал", "Попробуйте ещё раз.");
                return;
            }
            onVoiceText(list.get(0));
        }

        @Override
        public void onPartialResults(Bundle partialResults) {
            ArrayList<String> list = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (list != null && !list.isEmpty() && list.get(0) != null) {
                voicePanel.setState(true, "Слушаю…", "«" + list.get(0) + "»");
            }
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
        }
    };

    private void onVoiceButton() {
        Log.i(TAG, "voice: mic tapped, listening=" + voiceListening
                + " recording=" + (voiceRecorder != null && voiceRecorder.isRecording()));
        if (voiceListening && speechRecognizer != null) {
            try {
                speechRecognizer.stopListening();
            } catch (Throwable ignored) {
            }
            voiceListening = false;
            voicePanel.setState(false, "Обрабатываю…", "Секунду…");
            return;
        }
        if (voiceRecorder != null && voiceRecorder.isRecording()) {
            voiceRecorder.stop();
            voicePanel.setState(false, "Обрабатываю…", "Секунду…");
            return;
        }
        if (voiceBusy) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "voice: RECORD_AUDIO not granted, requesting");
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            voicePanel.setState(false, "Нужен доступ к микрофону",
                    "Подтвердите разрешение в системном окне и нажмите на микрофон ещё раз.");
            return;
        }
        AiConfig cfg = AiConfig.load(this);
        if (!cfg.ready()) {
            showAiSettingsDialog();
            return;
        }
        // Horizon OS on-device SpeechRecognizer supports only en-US (error 12 for ru-RU),
        // so Russian speech always goes through recorder + ElevenLabs Scribe (cloud STT).
        boolean sysAvailable = false;
        if (sysAvailable) {
            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
                    speechRecognizer.setRecognitionListener(recognitionListener);
                }
                Intent ri = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU");
                ri.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU");
                ri.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
                ri.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
                ri.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
                voiceListening = true;
                voicePanel.setState(true, "Слушаю…", "Говорите по-русски. Нажмите на сферу ещё раз, чтобы закончить.");
                speechRecognizer.startListening(ri);
                Log.i(TAG, "voice: system SpeechRecognizer started");
                return;
            } catch (Throwable t) {
                Log.w(TAG, "voice: system speech failed: " + t.getMessage());
                voiceListening = false;
            }
        }
        File wav = new File(getCacheDir(), "voice_input.wav");
        voiceListening = true;
        voicePanel.setState(true, "Слушаю…", "Говорите по-русски. Нажмите на микрофон ещё раз, чтобы закончить.");
        voiceRecorder = new VoiceRecorder((file, tooShort, error) ->
                runOnUiThread(() -> onVoiceRecorded(file, tooShort, error)));
        voiceRecorder.start(wav);
    }

    private void cancelVoiceCapture() {
        voiceListening = false;
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
            } catch (Throwable ignored) {
            }
        }
        if (voiceRecorder != null) {
            voiceRecorder.cancel();
            voiceRecorder = null;
        }
    }

    private void onVoiceRecorded(File wav, boolean tooShort, String error) {
        voiceListening = false;
        voiceRecorder = null;
        if (error != null) {
            Log.w(TAG, "voice: recorder error=" + error);
            voicePanel.setState(false, "Ошибка микрофона", error);
            return;
        }
        if (tooShort || wav == null || !wav.exists()) {
            voicePanel.setState(false, "Ничего не услышала", "Нажмите на микрофон и говорите громче.");
            return;
        }
        voiceBusy = true;
        voicePanel.setState(false, "Распознаю…", "Секунду…");
        new Thread(() -> {
            try {
                AiConfig cfg = AiConfig.load(MainActivity.this);
                String text = AiClient.transcribe(cfg, wav);
                Log.i(TAG, "voice: stt=" + text);
                runOnUiThread(() -> onVoiceText(text));
            } catch (Exception e) {
                Log.e(TAG, "voice: stt failed", e);
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                runOnUiThread(() -> {
                    voiceBusy = false;
                    voicePanel.setState(false, "Ошибка распознавания", msg);
                });
            }
        }, "qd-stt").start();
    }

    private void onVoiceText(String text) {
        if (text == null || text.trim().isEmpty()) {
            voiceBusy = false;
            voicePanel.setState(false, "Ничего не расслышала", "Попробуйте сказать ещё раз.");
            return;
        }
        final String query = text.trim();
        Log.i(TAG, "voice: text=" + query);
        voicePanel.setState(false, "Вы сказали:", "«" + query + "»");
        if (handleLocalVoiceCommand(query)) {
            voiceBusy = false;
            return;
        }
        voicePanel.setState(false, "Думаю…", "«" + query + "»");
        new Thread(() -> {
            try {
                AiConfig cfg = AiConfig.load(MainActivity.this);
                String searchContext = null;
                if (needsWebSearch(query)) {
                    searchContext = AiClient.search(query, cfg.searchKey);
                    Log.i(TAG, "voice: search=" + (searchContext == null ? "none" : searchContext));
                }
                String answer = AiClient.chat(cfg, query, searchContext);
                Log.i(TAG, "voice: answer=" + answer);
                final String finalAnswer = answer;
                runOnUiThread(() -> {
                    voiceBusy = false;
                    voicePanel.setState(false, "Ответ:", finalAnswer);
                });
                speakReply(finalAnswer);
            } catch (Exception e) {
                Log.e(TAG, "voice: llm failed", e);
                String msg = e.getMessage() == null ? e.toString() : e.getMessage();
                runOnUiThread(() -> {
                    voiceBusy = false;
                    voicePanel.setState(false, "Ошибка ИИ", msg);
                });
            }
        }, "qd-llm").start();
    }

    private static boolean needsWebSearch(String text) {
        String q = text.toLowerCase(Locale.ROOT);
        if (q.endsWith("?")) {
            return true;
        }
        String[] keys = {"найди", "поищи", "поиск", "новост", "погод", "курс", "кто так", "что так",
                "когда", "где ", "сколько", "последн", "сейчас", "сегодня", "search", "news",
                "weather", "price", "2026"};
        for (String k : keys) {
            if (q.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private void speakReply(String reply) {
        if (reply == null || reply.trim().isEmpty()) {
            return;
        }
        try {
            AiConfig cfg = AiConfig.load(this);
            if (!cfg.ready() || !cfg.ttsEnabled()) {
                return;
            }
            new Thread(() -> {
                try {
                    File out = new File(getCacheDir(),
                            cfg.ttsApiKey != null && !cfg.ttsApiKey.trim().isEmpty()
                                    ? "tts_reply.mp3" : "tts_reply.wav");
                    if (AiClient.tts(cfg, reply, out)) {
                        runOnUiThread(() -> playAudio(out));
                    } else {
                        runOnUiThread(() -> {
                            if (voicePanel != null) {
                                voicePanel.setSpeaking(false);
                            }
                        });
                    }
                } catch (Exception e) {
                    Log.w(TAG, "voice: tts failed: " + e.getMessage());
                }
            }, "qd-tts").start();
        } catch (Exception ignored) {
        }
    }

    private void playAudio(File file) {
        try {
            if (replyPlayer != null) {
                try {
                    replyPlayer.release();
                } catch (Exception ignored) {
                }
                replyPlayer = null;
            }
            if (voicePanel != null) {
                voicePanel.setSpeaking(false);
            }
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(file.getAbsolutePath());
            mp.setOnCompletionListener(m -> {
                try {
                    m.release();
                } catch (Exception ignored) {
                }
                if (replyPlayer == m) {
                    replyPlayer = null;
                }
                if (voicePanel != null) {
                    voicePanel.setSpeaking(false);
                }
            });
            mp.setOnErrorListener((m, what, extra) -> {
                try {
                    m.release();
                } catch (Exception ignored) {
                }
                if (replyPlayer == m) {
                    replyPlayer = null;
                }
                if (voicePanel != null) {
                    voicePanel.setSpeaking(false);
                }
                return true;
            });
            mp.prepare();
            mp.start();
            replyPlayer = mp;
            if (voicePanel != null) {
                voicePanel.setSpeaking(true);
            }
        } catch (Exception e) {
            Log.w(TAG, "voice: play failed: " + e.getMessage());
            if (voicePanel != null) {
                voicePanel.setSpeaking(false);
            }
        }
    }

    private EditText makeSettingsField(LinearLayout box, String label, String value, String hint) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(0xFFB8D4EE);
        l.setTextSize(12.5f);
        l.setPadding(0, (int) dp(8), 0, (int) dp(2));
        box.addView(l);
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setText(value == null ? "" : value);
        e.setHint(hint == null ? "" : hint);
        e.setTextColor(0xFFFFFFFF);
        e.setHintTextColor(0x70FFFFFF);
        e.setTextSize(14.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x33203452);
        bg.setCornerRadius(dp(12));
        bg.setStroke(Math.max(1, (int) dp(1)), 0x55FFFFFF);
        e.setBackground(bg);
        e.setPadding((int) dp(12), (int) dp(10), (int) dp(12), (int) dp(10));
        box.addView(e);
        return e;
    }

    private void showAiSettingsDialog() {
        AiConfig cfg = AiConfig.load(this);
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) dp(20), (int) dp(6), (int) dp(20), (int) dp(10));
        sv.addView(box);

        EditText base = makeSettingsField(box, "Base URL (OpenAI-совместимый API)",
                cfg.baseUrl, "https://api.groq.com/openai/v1");
        EditText key = makeSettingsField(box, "API key", cfg.apiKey, "gsk_... / sk-...");
        EditText chat = makeSettingsField(box, "Модель для ответов", cfg.chatModel, "openai/gpt-oss-120b");
        EditText stt = makeSettingsField(box, "Модель распознавания речи", cfg.sttModel, "whisper-large-v3-turbo");
        EditText ttsField = makeSettingsField(box, "Модель озвучки (пусто — без голоса)", cfg.ttsModel, "пусто — ответы текстом");
        EditText searchField = makeSettingsField(box, "Tavily API key для веб-поиска (необязательно)",
                cfg.searchKey, "tvly-...");

        TextView note = new TextView(this);
        note.setText("Groq: один ключ на распознавание речи и ответы. Веб-поиск — через Tavily (если ключ указан). Ключи хранятся только на шлеме.");
        note.setTextColor(0x99FFFFFF);
        note.setTextSize(12f);
        note.setPadding(0, (int) dp(8), 0, 0);
        box.addView(note);

        new AlertDialog.Builder(this, R.style.DeckDialog)
                .setTitle("Джарвис — ключи ИИ")
                .setView(sv)
                .setPositiveButton("Сохранить", (d, w) -> {
                    AiConfig c = new AiConfig();
                    c.baseUrl = base.getText().toString().trim();
                    c.apiKey = key.getText().toString().trim();
                    c.chatModel = chat.getText().toString().trim();
                    c.sttModel = stt.getText().toString().trim();
                    c.ttsModel = ttsField.getText().toString().trim();
                    c.searchKey = searchField.getText().toString().trim();
                    if (c.baseUrl.isEmpty()) {
                        c.baseUrl = "https://api.groq.com/openai/v1";
                    }
                    c.save(this);
                    voicePanel.setState(false, c.ready() ? "Джарвис готов" : "Нужен API-ключ",
                            c.ready() ? "Нажмите на микрофон и говорите по-русски."
                                    : "Нажмите «Настроить ИИ и API-ключ» и вставьте ключ.");
                    toast(c.ready() ? "Ключ сохранён" : "Ключ пустой — голос не будет работать");
                })
                .setNeutralButton("Очистить ключ", (d, w) -> {
                    SharedPreferences prefs = getSharedPreferences("questdeck", MODE_PRIVATE);
                    prefs.edit().putString("ai_api_key", "").apply();
                    voicePanel.setState(false, "Ключ удалён",
                            "Нажмите «Настроить ИИ и API-ключ», чтобы ввести новый.");
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private boolean handleLocalVoiceCommand(String text) {
        String raw = text == null ? "" : text.trim();
        String norm = raw.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^a-zа-я0-9\\s-]", " ").replaceAll("\\s+", " ").trim();
        Log.i(TAG, "voice: local command check=" + norm);
        String reply;

        if (norm.matches(".*(закрой|закрыть|выход|выключи лаунчер).*")) {
            reply = "Закрываю лаунчер";
            voicePanel.setState(false, "Готово", reply);
            speakReply(reply);
            mainHandler.postDelayed(this::finish, 500);
            return true;
        }

        if (norm.matches("^(пожалуйста )?(открой |покажи )?(рабочий экран|экран пк|экран компьютера|work screen|pc screen|desktop)$")
                || norm.matches("^(please )?(open |show )?(work screen|pc screen|desktop)$")) {
            openWorkScreen();
            reply = "Открываю рабочий экран";
        } else if (norm.contains("трансляц") || norm.contains("стрим") || norm.contains("cast")
                || norm.contains("поток")) {
            openCast();
            reply = "Открываю трансляцию экрана";
        } else if (norm.matches("^(пожалуйста )?(открой |запусти |включи )?(браузер|веб|интернет)$")
                || norm.matches("^(please )?(open |launch |start )?(browser|web|internet)$")) {
            selectTab(TAB_BROWSER);
            reply = "Открываю широкий браузер 16:10";
        } else if (norm.contains("библиотек") || norm.equals("library") || norm.equals("open library")
                || norm.equals("meta library")) {
            reply = "Кнопка «Библиотека» пока не работает";
        } else if (norm.contains("магазин") || norm.contains("store") || norm.contains("shop")) {
            reply = "Открываю Oculus Store";
            openStore();
        } else if (norm.contains("proxy utility")) {
            reply = "Открываю Proxy Utility";
            launchPackage("su.happ.proxyutility", "Proxy Utility не установлен");
        } else if (norm.contains("прокси") || norm.contains("впн") || norm.contains("proxy")
                || norm.contains("vpn")) {
            if (norm.contains("настройк") || norm.contains("setting")) {
                openSystemSettings(Settings.ACTION_VPN_SETTINGS);
                reply = "Открываю настройки VPN";
            } else {
                selectTab(TAB_UPLOAD);
                reply = "Открываю Wi-Fi, прокси и VPN";
            }
        } else if (norm.contains("вайфай") || norm.contains("вай фай") || norm.contains("wifi")
                || norm.contains("wi fi")) {
            selectTab(TAB_UPLOAD);
            reply = "Открываю раздел Wi-Fi, прокси и VPN";
        } else if (norm.contains("настройк") || norm.contains("setting")) {
            openSystemSettings(Settings.ACTION_SETTINGS);
            reply = "Открываю настройки шлема";
        } else if (norm.contains("архив") || norm.contains("archive")) {
            selectTab(TAB_ARCHIVE);
            reply = "Открываю архив";
        } else if (norm.contains("пульт") || norm.contains("control") || norm.contains("panel")) {
            selectTab(TAB_CONTROL);
            reply = "Открываю пульт управления";
        } else if (norm.equals("приложения") || norm.equals("мои приложения") || norm.equals("apps")
                || norm.equals("app list")) {
            selectTab(TAB_APPS);
            reply = "Открываю приложения";
        } else {
            String openQuery = null;
            if (norm.matches("^(пожалуйста )?(открой|запусти|включи)\\s+.+")) {
                openQuery = norm.replaceAll("^(пожалуйста\\s+)?(открой|запусти|включи)\\s+", "")
                        .replaceAll("^(приложение|программу|игру|игра)\\s+", "").trim();
            } else if (norm.matches("^(please )?(open|launch|start|play)\\s+.+")) {
                openQuery = norm.replaceAll("^(please\\s+)?(open|launch|start|play)\\s+", "")
                        .replaceAll("^(the\\s+)?(app|application|game)\\s+", "").trim();
            }
            if (openQuery == null || openQuery.isEmpty()) {
                return false;
            }
            AppEntry found = findApp(openQuery);
            if (found != null) {
                reply = "Открываю " + found.label;
                launchApp(found);
            } else {
                reply = "Не нашла приложение «" + openQuery + "».";
            }
        }

        if (selectedTab == TAB_VOICE) {
            voicePanel.setState(false, "Вы сказали:", "«" + raw + "» — " + reply);
        }
        speakReply(reply);
        return true;
    }

    private AppEntry findApp(String query) {
        String q = query.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^a-zа-я0-9\\s]", " ").replaceAll("\\s+", " ").trim();
        if (q.isEmpty()) {
            return null;
        }
        String aliasPackage = resolveAlias(q);
        if (aliasPackage != null) {
            for (AppEntry e : installedEntries) {
                if (e.packageName.startsWith(aliasPackage)) {
                    return e;
                }
            }
        }
        AppEntry starts = null;
        AppEntry contains = null;
        for (AppEntry e : installedEntries) {
            String label = e.label == null ? "" : e.label.toLowerCase(Locale.ROOT).replace('ё', 'е');
            String pkg = e.packageName.toLowerCase(Locale.ROOT);
            if (label.equals(q)) {
                return e;
            }
            if (label.startsWith(q) && starts == null) {
                starts = e;
            }
            if (contains == null && (label.contains(q) || q.contains(label)
                    || pkg.contains(q) || pkg.contains(q.replace(' ', '.')))) {
                contains = e;
            }
        }
        return starts != null ? starts : contains;
    }

    private static String resolveAlias(String q) {
        if (q.contains("vrchat") || q.contains("vr chat") || q.contains("v r chat")
                || q.contains("vi ar chat") || q.contains("в р чат") || q.contains("виар чат")
                || q.contains("вр чат")) {
            return "com.vrchat.oculus.quest";
        }
        if (q.contains("meta browser") || q.contains("oculus browser")) {
            return "com.oculus.browser";
        }
        if (q.contains("yandex") || q.contains("яндекс")) {
            return "com.yandex.browser";
        }
        if (q.contains("telegram") || q.contains("tele gram") || q.equals("chats") || q.equals("chat")
                || q.contains("телеграм")) {
            return "org.telegram.messenger";
        }
        if (q.contains("youtube") || q.contains("you tube") || q.contains("ютуб")) {
            return "com.google.android.apps.youtube.vr.oculus";
        }
        if (q.contains("alice") || q.contains("alisa") || q.contains("алис")) {
            return "com.yandex.aliceapp";
        }
        if (q.contains("moss") || q.contains("мосс")) {
            return (q.contains("one") || q.contains("1") || q.contains("first"))
                    ? "mr.com.polyarc.MossGame" : "com.polyarc.Moss2";
        }
        if (q.contains("population")) {
            return "com.BigBoxVR.PopulationONE";
        }
        if (q.contains("steam")) {
            return "com.valvesoftware.steamlinkvr";
        }
        if (q.contains("alvr")) {
            return "alvr.client.stable";
        }
        if (q.contains("amnezia")) {
            return "org.amnezia.vpn";
        }
        if (q.contains("proxy utility") || q.equals("happ")) {
            return "su.happ.proxyutility";
        }
        if (q.contains("eva")) {
            return "com.impaq.evaaivr";
        }
        if (q.contains("pilauncher") || q.contains("pi launcher")) {
            return "com.lvonasek.pilauncher";
        }
        if (q.contains("superhot") || q.contains("super hot")) {
            return "unity.SUPERHOT_Team.SUPERHOT_VR_QA";
        }
        if (q.contains("hyper dash") || q.contains("hyperdash")) {
            return "com.TriangleFactory.HyperDash";
        }
        if (q.contains("zombie")) {
            return "mr.com.TomFoerster.ZombiesMR";
        }
        if (q.contains("wall town") || q.contains("walltown")) {
            return "mr.com.Cyborn.WallTownWonder";
        }
        if (q.contains("roller") || q.contains("coaster")) {
            return "games.b4t.epicrollercoasters.oculus";
        }
        if (q.contains("tempest")) {
            return "com.CarbonStudio.Tempestfall";
        }
        if (q.contains("first hand") || q.contains("firsthand")) {
            return "com.oculus.samples.firsthand";
        }
        if (q.contains("quill")) {
            return "com.facebook.arvr.quillplayer";
        }
        return null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_MIC) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.i(TAG, "voice: mic permission granted");
                onVoiceButton();
            } else {
                voicePanel.setState(false, "Микрофон запрещён",
                        "Разрешите доступ к микрофону в настройках приложения.");
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle

    private void registerPackageReceiver() {
        packageReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                refreshAll();
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED);
        filter.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(packageReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(packageReceiver, filter);
        }
        receiverRegistered = true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        refreshAll();
        updateUploadPanel();
        updateStatusPanels();
    }

    @Override
    protected void onPause() {
        cancelVoiceCapture();
        if (replyPlayer != null) {
            try {
                replyPlayer.release();
            } catch (Exception ignored) {
            }
            replyPlayer = null;
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (receiverRegistered && packageReceiver != null) {
            try {
                unregisterReceiver(packageReceiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
        if (server != null) {
            server.stop();
        }
        if (qloader != null) {
            qloader.shutdown();
        }
        if (browserPanel != null) {
            browserPanel.destroy();
        }
        cancelVoiceCapture();
        if (replyPlayer != null) {
            try {
                replyPlayer.release();
            } catch (Exception ignored) {
            }
            replyPlayer = null;
        }
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
        if (tts != null) {
            try {
                tts.shutdown();
            } catch (Exception ignored) {
            }
            tts = null;
        }
        super.onDestroy();
    }
}
