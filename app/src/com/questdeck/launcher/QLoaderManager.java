package com.questdeck.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Built-in QLoader: reads the Quest Games/FFA.txt catalog from the QLoader Google Drive remote,
 * enriches entries with Meta Store metadata/covers and downloads APK files straight into the
 * library archive folder (no PC required).
 */
final class QLoaderManager {
    private static final String TAG = "QuestDeck";

    interface Listener {
        void onCatalogBusy(boolean busy);

        void onCatalogUpdated(int count, String notice, boolean manual);

        void onDownloadProgress(String pkg);

        void onDownloadFinished(QGame game, File apk, boolean installAfter);

        void onDownloadFailed(QGame game, String error);

        void onCoverUpdated(String pkg);
    }

    static final int ST_NONE = 0;
    static final int ST_QUEUED = 1;
    static final int ST_RESOLVING = 2;
    static final int ST_DOWNLOADING = 3;
    static final int ST_ERROR = 4;

    // Legacy QLoader Google Drive fallback (unused): credentials are not bundled in this repository.
    private static final String OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String CLIENT_ID = "";
    private static final String CLIENT_SECRET = "";
    private static final String REFRESH_TOKEN = "";
    private static final String DRIVE_API = "https://www.googleapis.com/drive/v3/files";
    private static final String FOLDER_NAME = "Quest Games";
    private static final String LIST_NAME = "FFA.txt";
    private static final String META_URL = "https://cloud.dipvr.ru:8008/api/v1/oculusgames/";
    private static final String PLACEHOLDER_PACKAGE = "stop.access.stop";

    private static final class HttpStatusException extends IOException {
        final int code;

        HttpStatusException(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    private static final class DownloadTask {
        final QGame game;
        final boolean installAfter;
        volatile int state = ST_QUEUED;
        volatile int progress = -1;
        volatile long downloaded = 0;
        volatile long total = 0;
        volatile boolean cancelRequested = false;
        volatile String error = null;
        volatile Process process = null;

        DownloadTask(QGame game, boolean installAfter) {
            this.game = game;
            this.installAfter = installAfter;
        }

        boolean isActive() {
            return state == ST_QUEUED || state == ST_RESOLVING || state == ST_DOWNLOADING;
        }
    }

    private final Context context;
    private final File libraryDir;
    private final Covers covers;
    private final Listener listener;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private final File cacheFile;

    private final List<QGame> games = new ArrayList<>();
    private final Map<String, QGame> byPackage = new HashMap<>();
    private String notice = "";
    private long lastRefresh = 0;
    private boolean busy = false;
    private boolean cacheLoaded = false;

    private final ExecutorService coverExec = Executors.newSingleThreadExecutor();
    private final ExecutorService downloadExec = Executors.newFixedThreadPool(2);
    private final Set<String> coverPending = Collections.synchronizedSet(new HashSet<String>());
    private final Map<String, DownloadTask> tasks = new HashMap<>();
    private String lastFfaText = "";
    private long refreshGen = 0;
    private static final long REFRESH_TIMEOUT_MS = 60000L;
    private static final String YAAS_ROOT = "Quest Games";
    private static final String YAAS_LIST = "FFA.txt";
    private static final String[] YAAS_MIRRORS = {
            "FFA-56", "FFA-55", "FFA-54", "FFA-53", "FFA-52", "FFA-51", "FFA-14", "FFA-13", "FFA-12"
    };
    private ServerSocket yaasProxy;
    private int yaasProxyPort = 0;
    private File yaasConf;
    private File yaasCa;
    private Map<String, String> pkgGenres = null;
    private Map<String, JSONObject> pkgInfo = null;

    QLoaderManager(Context ctx, File libraryDir, Covers covers, Listener listener) {
        this.context = ctx.getApplicationContext();
        this.libraryDir = libraryDir;
        this.covers = covers;
        this.listener = listener;
        this.prefs = this.context.getSharedPreferences("questdeck_qloader", Context.MODE_PRIVATE);
        this.cacheFile = new File(this.context.getFilesDir(), "qloader_catalog.json");
    }

    // ------------------------------------------------------------------ state

    int count() {
        synchronized (lock) {
            return games.size();
        }
    }

    List<QGame> games() {
        synchronized (lock) {
            return new ArrayList<>(games);
        }
    }

    QGame find(String pkg) {
        if (pkg == null) {
            return null;
        }
        synchronized (lock) {
            return byPackage.get(pkg);
        }
    }

    String notice() {
        synchronized (lock) {
            return notice == null ? "" : notice;
        }
    }

    long lastRefresh() {
        synchronized (lock) {
            return lastRefresh;
        }
    }

    int downloadState(String pkg) {
        synchronized (tasks) {
            DownloadTask t = tasks.get(pkg);
            return t == null ? ST_NONE : t.state;
        }
    }

    int downloadProgress(String pkg) {
        synchronized (tasks) {
            DownloadTask t = tasks.get(pkg);
            return t == null ? -1 : t.progress;
        }
    }

    private void rebuildIndex() {
        byPackage.clear();
        for (QGame g : games) {
            if (g.packageName != null && !g.packageName.isEmpty()) {
                byPackage.put(g.packageName, g);
            }
        }
    }

    void shutdown() {
        synchronized (tasks) {
            for (DownloadTask t : tasks.values()) {
                t.cancelRequested = true;
                try {
                    Process p = t.process;
                    if (p != null) {
                        p.destroy();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            if (yaasProxy != null) {
                yaasProxy.close();
            }
        } catch (Throwable ignored) {
        }
        coverExec.shutdownNow();
        downloadExec.shutdownNow();
    }

    // ------------------------------------------------------------------ YAAS engine (rclone + local DNS proxy)

    private File yaasWorkDir() {
        File d = new File(context.getFilesDir(), "yaas");
        if (!d.exists()) {
            //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        }
        return d;
    }

    private File rcloneBinary() throws IOException {
        File f = new File(context.getApplicationInfo().nativeLibraryDir, "librclone.so");
        if (!f.exists()) {
            throw new IOException("движок YAAS не найден в приложении");
        }
        return f;
    }

    private synchronized File ensureRcloneConf() throws IOException {
        if (yaasConf != null && yaasConf.exists()) {
            return yaasConf;
        }
        File out = new File(yaasWorkDir(), "rclone.conf");
        try (InputStream in = context.getAssets().open("yaas_rclone.conf");
             OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
            }
        }
        yaasConf = out;
        return out;
    }

    private synchronized File ensureCaBundle() throws IOException {
        if (yaasCa != null && yaasCa.exists() && yaasCa.length() > 1000) {
            return yaasCa;
        }
        File out = new File(yaasWorkDir(), "ca.pem");
        File dir = new File("/system/etc/security/cacerts");
        File[] certs = dir.listFiles();
        if (certs == null || certs.length == 0) {
            throw new IOException("в системе не найдены корневые сертификаты");
        }
        try (OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            for (File c : certs) {
                if (!c.isFile()) {
                    continue;
                }
                try (InputStream in = new FileInputStream(c)) {
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        os.write(buf, 0, n);
                    }
                    os.write('\n');
                } catch (IOException ignored) {
                }
            }
        }
        yaasCa = out;
        return out;
    }

    private synchronized void ensureProxy() throws IOException {
        if (yaasProxy != null && yaasProxyPort > 0 && !yaasProxy.isClosed()) {
            return;
        }
        ServerSocket ss = new ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"));
        yaasProxy = ss;
        yaasProxyPort = ss.getLocalPort();
        Thread t = new Thread(() -> {
            while (!ss.isClosed()) {
                try {
                    final Socket client = ss.accept();
                    Thread h = new Thread(() -> handleProxy(client), "yaas-proxy");
                    h.setDaemon(true);
                    h.start();
                } catch (IOException e) {
                    break;
                }
            }
        }, "yaas-proxy-accept");
        t.setDaemon(true);
        t.start();
    }

    /** Minimal HTTP CONNECT proxy: rclone (pure Go) has no system DNS on Android, Java does the resolving. */
    private void handleProxy(Socket client) {
        Socket remote = null;
        try {
            client.setSoTimeout(15000);
            InputStream in = client.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int state = 0;
            while (state < 4) {
                int c = in.read();
                if (c < 0) {
                    return;
                }
                head.write(c);
                if ((state == 0 || state == 2) && c == '\r') {
                    state++;
                } else if ((state == 1 || state == 3) && c == '\n') {
                    state++;
                } else {
                    state = (c == '\r') ? 1 : 0;
                }
                if (head.size() > 16384) {
                    return;
                }
            }
            String text = new String(head.toByteArray(), StandardCharsets.ISO_8859_1);
            String first = text.split("\r\n", 2)[0];
            String[] parts = first.split(" ");
            if (parts.length < 2 || !"CONNECT".equalsIgnoreCase(parts[0])) {
                client.getOutputStream().write("HTTP/1.1 405 Method Not Allowed\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                return;
            }
            String target = parts[1];
            int colon = target.lastIndexOf(':');
            String host = colon > 0 ? target.substring(0, colon) : target;
            int port = colon > 0 ? Integer.parseInt(target.substring(colon + 1)) : 443;
            remote = new Socket();
            remote.connect(new java.net.InetSocketAddress(host, port), 15000);
            remote.setTcpNoDelay(true);
            client.setSoTimeout(0);
            OutputStream cout = client.getOutputStream();
            cout.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
            cout.flush();
            final Socket r = remote;
            Thread up = new Thread(() -> pump(client, r), "yaas-proxy-up");
            up.setDaemon(true);
            up.start();
            pump(r, client);
        } catch (Throwable ignored) {
        } finally {
            try {
                client.close();
            } catch (Throwable ignored) {
            }
            try {
                if (remote != null) {
                    remote.close();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void pump(Socket from, Socket to) {
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                to.shutdownOutput();
            } catch (Throwable ignored) {
            }
        }
    }

    private ProcessBuilder rcloneBuilder(java.util.List<String> args) throws IOException {
        ensureProxy();
        File conf = ensureRcloneConf();
        File ca = ensureCaBundle();
        File work = yaasWorkDir();
        java.util.List<String> cmd = new ArrayList<>();
        cmd.add(rcloneBinary().getAbsolutePath());
        cmd.addAll(args);
        cmd.add("--config");
        cmd.add(conf.getAbsolutePath());
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(work);
        java.util.Map<String, String> env = pb.environment();
        env.put("HOME", work.getAbsolutePath());
        env.put("TMPDIR", context.getCacheDir().getAbsolutePath());
        env.put("SSL_CERT_FILE", ca.getAbsolutePath());
        String proxyUrl = "http://127.0.0.1:" + yaasProxyPort;
        env.put("HTTPS_PROXY", proxyUrl);
        env.put("HTTP_PROXY", proxyUrl);
        env.put("https_proxy", proxyUrl);
        env.put("http_proxy", proxyUrl);
        env.put("NO_PROXY", "");
        return pb;
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) {
            return;
        }
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    deleteRecursive(k);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static File findLargestApk(File dir) {
        List<File> all = new ArrayList<>();
        collectApks(dir, all);
        File best = null;
        for (File f : all) {
            if (best == null || f.length() > best.length()) {
                best = f;
            }
        }
        return best;
    }

    private static int parsePercent(String line) {
        if (line == null) {
            return -1;
        }
        int p = line.indexOf('%');
        while (p >= 0) {
            int i = p - 1;
            while (i >= 0 && (line.charAt(i) == ' ' || line.charAt(i) == '.')) {
                i--;
            }
            int end = i + 1;
            while (i >= 0 && Character.isDigit(line.charAt(i))) {
                i--;
            }
            if (end > i + 1) {
                try {
                    return Integer.parseInt(line.substring(i + 1, end));
                } catch (Exception ignored) {
                }
            }
            p = line.indexOf('%', p + 1);
        }
        return -1;
    }

    private Map<String, String> genresMap() {
        if (pkgGenres == null) {
            Map<String, String> m = new HashMap<>();
            try (InputStream in = context.getAssets().open("oculus_genres.json")) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                }
                JSONObject o = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    m.put(k, o.optString(k, ""));
                }
            } catch (Exception e) {
                Log.w(TAG, "YAAS genres load failed: " + e.getMessage());
            }
            pkgGenres = m;
        }
        return pkgGenres;
    }

    /** Raw Meta Store genres string (pipe-separated) for a package, or null. */
    String genresOf(String pkg) {
        return pkg == null ? null : genresMap().get(pkg);
    }

    /** Genre names (Meta Store metadata snapshot bundled in assets) for a catalog package. */
    boolean matchesGenre(String pkg, String genreKey) {
        if (genreKey == null || genreKey.isEmpty()) {
            return true;
        }
        String g = genresOf(pkg);
        if (g == null) {
            return false;
        }
        String low = "|" + g.toLowerCase(Locale.ROOT) + "|";
        if (low.contains("|" + genreKey.toLowerCase(Locale.ROOT) + "|")) {
            return true;
        }
        // Accept both "Fitness & Wellness" and "Fitness & wellness" spellings from Meta metadata.
        return false;
    }

    /** Meta Store info snapshot (developer, description, rating, genres) for a catalog package. */
    JSONObject infoOf(String pkg) {
        if (pkg == null) {
            return null;
        }
        if (pkgInfo == null) {
            Map<String, JSONObject> m = new HashMap<>();
            try (InputStream in = context.getAssets().open("oculus_info.json")) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                }
                JSONObject o = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject v = o.optJSONObject(k);
                    if (v != null) {
                        m.put(k, v);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "YAAS info load failed: " + e.getMessage());
            }
            pkgInfo = m;
        }
        return pkgInfo.get(pkg);
    }

    // ------------------------------------------------------------------ cache

    void loadCache() {
        synchronized (lock) {
            if (cacheLoaded) {
                return;
            }
            cacheLoaded = true;
        }
        try {
            if (!cacheFile.exists()) {
                return;
            }
            String s = readFileText(cacheFile);
            JSONObject root = parseObj(s);
            if (root == null) {
                return;
            }
            JSONArray arr = root.optJSONArray("games");
            List<QGame> list = new ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    QGame g = QGame.fromJson(o);
                    if (g.packageName == null || g.packageName.isEmpty()) {
                        continue;
                    }
                    list.add(g);
                }
            }
            synchronized (lock) {
                games.clear();
                games.addAll(list);
                rebuildIndex();
                notice = root.optString("notice", "");
                lastRefresh = root.optLong("lastRefresh", 0);
            }
            Log.i(TAG, "qloader cache loaded: " + list.size() + " games");
        } catch (Exception e) {
            Log.w(TAG, "qloader cache load failed: " + e.getMessage());
        }
    }

    private void saveCache() {
        try {
            JSONObject root = new JSONObject();
            JSONArray arr = new JSONArray();
            synchronized (lock) {
                for (QGame g : games) {
                    arr.put(g.toJson());
                }
                root.put("notice", notice == null ? "" : notice);
                root.put("lastRefresh", lastRefresh);
            }
            root.put("games", arr);
            byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
            File tmp = new File(cacheFile.getParentFile(), cacheFile.getName() + ".tmp");
            try (OutputStream os = new FileOutputStream(tmp)) {
                os.write(bytes);
            }
            if (cacheFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                cacheFile.delete();
            }
            if (!tmp.renameTo(cacheFile)) {
                try (OutputStream os = new FileOutputStream(cacheFile)) {
                    os.write(bytes);
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Exception e) {
            Log.w(TAG, "qloader cache save failed: " + e.getMessage());
        }
    }

    private static String readFileText(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    // ------------------------------------------------------------------ catalog

    void refreshIfStale(long maxAgeMs) {
        boolean need;
        synchronized (lock) {
            need = lastRefresh <= 0 || System.currentTimeMillis() - lastRefresh > maxAgeMs;
        }
        if (need) {
            refreshCatalog(false);
        }
    }

    void refreshCatalog(boolean manual) {
        final long gen;
        synchronized (lock) {
            if (busy) {
                if (manual) {
                    final int c = games.size();
                    final String n = notice;
                    main.post(() -> listener.onCatalogUpdated(c, n, true));
                }
                return;
            }
            busy = true;
            gen = ++refreshGen;
        }
        main.post(() -> listener.onCatalogBusy(true));
        Thread worker = new Thread(() -> doRefreshCatalog(manual, gen), "qloader-refresh");
        worker.setDaemon(true);
        worker.start();
        // Hard deadline: without a working route to Google the socket connect can hang for minutes.
        main.postDelayed(() -> onRefreshTimeout(gen, manual), REFRESH_TIMEOUT_MS);
    }

    private void onRefreshTimeout(long gen, boolean manual) {
        int count;
        String resultNotice;
        synchronized (lock) {
            if (!busy || refreshGen != gen) {
                return;
            }
            busy = false;
            refreshGen++;
            notice = "Не удалось обновить каталог YAAS: превышено время ожидания. "
                    + "Проверьте интернет на шлеме (мирроры YAAS недоступны).";
            count = games.size();
            resultNotice = notice;
        }
        Log.w(TAG, "qloader catalog refresh timed out");
        final int cc = count;
        final String nn = resultNotice;
        main.post(() -> {
            listener.onCatalogBusy(false);
            listener.onCatalogUpdated(cc, nn, manual);
        });
    }

    private List<QGame> fetchCatalogFromDrive() throws IOException {
        File tmp = new File(context.getCacheDir(), "yaas_ffa.txt");
        String preferred = prefs.getString("yaas_mirror", "");
        List<String> order = new ArrayList<>();
        if (!preferred.isEmpty()) {
            order.add(preferred);
        }
        for (String m : YAAS_MIRRORS) {
            if (!order.contains(m)) {
                order.add(m);
            }
        }
        String lastError = "мирроры YAAS недоступны";
        for (String mirror : order) {
            if (Thread.currentThread().isInterrupted()) {
                break;
            }
            if (tmp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            File log = new File(context.getCacheDir(), "yaas_ffa.log");
            List<String> args = new ArrayList<>();
            args.add("copyto");
            args.add(mirror + ":" + YAAS_ROOT + "/" + YAAS_LIST);
            args.add(tmp.getAbsolutePath());
            args.add("--timeout");
            args.add("10s");
            args.add("--contimeout");
            args.add("6s");
            args.add("--retries");
            args.add("1");
            args.add("--low-level-retries");
            args.add("1");
            args.add("--stats");
            args.add("0");
            Process p = null;
            try {
                ProcessBuilder pb = rcloneBuilder(args);
                pb.redirectErrorStream(true);
                pb.redirectOutput(log);
                p = pb.start();
                boolean done = p.waitFor(35000, TimeUnit.MILLISECONDS);
                if (!done) {
                    p.destroy();
                    p.waitFor(2, TimeUnit.SECONDS);
                    lastError = "миррор " + mirror + " не ответил";
                    continue;
                }
                if (p.exitValue() == 0 && tmp.exists() && tmp.length() > 20) {
                    prefs.edit().putString("yaas_mirror", mirror).apply();
                    lastFfaText = new String(readFileBytes(tmp), StandardCharsets.UTF_8);
                    return parseFfa(lastFfaText);
                }
                lastError = "миррор " + mirror + " не отдал список игр";
            } catch (Exception e) {
                lastError = friendly(e);
            } finally {
                if (p != null) {
                    p.destroy();
                }
            }
        }
        throw new IOException(lastError);
    }

    private static byte[] readFileBytes(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        }
    }

    private void doRefreshCatalog(boolean manual, long gen) {
        List<QGame> parsed = null;
        String fetchError = null;
        try {
            parsed = fetchCatalogFromDrive();
        } catch (Exception e) {
            fetchError = catalogError(e);
            Log.w(TAG, "qloader catalog refresh failed: " + fetchError);
        }
        int count;
        String resultNotice;
        synchronized (lock) {
            if (refreshGen != gen || !busy) {
                // The refresh already timed out (or was superseded): ignore the late result.
                return;
            }
            if (parsed != null) {
                String text = lastFfaText == null ? "" : lastFfaText;
                boolean stub = text.contains(PLACEHOLDER_PACKAGE) || text.contains("! There is nothing here");
                Map<String, QGame> old = new HashMap<>();
                for (QGame g : games) {
                    old.put(g.packageName, g);
                }
                for (QGame g : parsed) {
                    QGame p = old.get(g.packageName);
                    if (p == null) {
                        continue;
                    }
                    if (g.developer.isEmpty()) {
                        g.developer = p.developer;
                    }
                    if (g.description.isEmpty()) {
                        g.description = p.description;
                    }
                    if (g.coverUrl.isEmpty()) {
                        g.coverUrl = p.coverUrl;
                    }
                    if (g.rating == 0) {
                        g.rating = p.rating;
                    }
                    if (g.ratingCount == 0) {
                        g.ratingCount = p.ratingCount;
                    }
                }
                games.clear();
                games.addAll(parsed);
                rebuildIndex();
                lastRefresh = System.currentTimeMillis();
                if (parsed.isEmpty()) {
                    notice = stub
                            ? "YAAS вернул заглушку: доступ к архиву игр ограничен (FFA.txt пуст)."
                            : "Каталог YAAS пуст.";
                } else {
                    notice = "";
                }
            } else {
                notice = "Не удалось обновить каталог YAAS: " + (fetchError == null ? "неизвестная ошибка" : fetchError);
            }
            busy = false;
            count = games.size();
            resultNotice = notice;
        }
        if (parsed != null) {
            saveCache();
            Log.i(TAG, "qloader catalog refreshed: " + count + " games"
                    + (resultNotice.isEmpty() ? "" : " (" + resultNotice + ")"));
        }
        final String nn = resultNotice;
        final int cc = count;
        main.post(() -> {
            listener.onCatalogBusy(false);
            listener.onCatalogUpdated(cc, nn, manual);
        });
        if (parsed != null) {
            ensureCovers();
        }
    }

    static List<QGame> parseFfa(String text) {
        Map<String, QGame> byPkg = new LinkedHashMap<>();
        if (text == null) {
            return new ArrayList<>();
        }
        String[] lines = text.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw == null ? "" : raw.trim();
            if (line.startsWith("\uFEFF")) {
                line = line.substring(1).trim();
            }
            if (line.isEmpty()) {
                continue;
            }
            String low = line.toLowerCase(Locale.ROOT);
            if (low.startsWith("game name;")) {
                continue;
            }
            String[] p = line.split(";", -1);
            if (p.length < 6) {
                continue;
            }
            String name = p[0].trim();
            String release = p[1].trim();
            String pkg = p[2].trim();
            String vcRaw = p[3].trim();
            String updated = p[4].trim();
            String sizeRaw = p[5].trim();
            if (pkg.isEmpty() || pkg.equalsIgnoreCase(PLACEHOLDER_PACKAGE)) {
                continue;
            }
            if (line.contains("There is nothing here") || name.contains("disperse")) {
                continue;
            }
            long vc;
            try {
                vc = Long.parseLong(vcRaw);
            } catch (Exception e) {
                continue;
            }
            double mb = 0;
            try {
                mb = Double.parseDouble(sizeRaw.replace(',', '.'));
            } catch (Exception ignored) {
            }
            if (name.isEmpty()) {
                name = release.isEmpty() ? pkg : release;
            }
            if (release.isEmpty()) {
                release = name;
            }
            QGame g = new QGame();
            g.name = name;
            g.releaseName = release;
            g.packageName = pkg;
            g.versionCode = vc;
            g.updated = updated;
            g.sizeMb = mb;
            QGame prev = byPkg.get(pkg);
            if (prev == null || vc > prev.versionCode) {
                byPkg.put(pkg, g);
            }
        }
        return new ArrayList<>(byPkg.values());
    }

    // ------------------------------------------------------------------ covers / metadata

    private void ensureCovers() {
        // Catalog has thousands of entries; covers are not fetched one-by-one in the background.
    }

    private void fetchCover(QGame g) {
        final String pkg = g.packageName;
        try {
            JSONObject meta = null;
            try {
                HttpURLConnection c = openGet(META_URL + enc(pkg), null, 15000, 25000);
                try {
                    int code = c.getResponseCode();
                    if (code == 200) {
                        String body = readAllText(c.getInputStream(), 512 * 1024);
                        if (body.startsWith("{")) {
                            meta = parseObj(body);
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "qloader meta failed " + pkg + ": " + e.getMessage());
                } finally {
                    c.disconnect();
                }
            } catch (Exception e) {
                Log.w(TAG, "qloader meta request failed " + pkg + ": " + e.getMessage());
            }
            if (meta == null) {
                return;
            }
            String mp = meta.optString("package_name", "");
            if (!mp.isEmpty() && !mp.equalsIgnoreCase(pkg)) {
                return;
            }
            String coverUrl = meta.optString("cover_url", "");
            boolean changed = false;
            synchronized (lock) {
                if (!coverUrl.isEmpty() && !coverUrl.equals(g.coverUrl)) {
                    g.coverUrl = coverUrl;
                    changed = true;
                }
                String dev = meta.optString("developer_name", "");
                if (!dev.isEmpty() && !dev.equals(g.developer)) {
                    g.developer = dev;
                    changed = true;
                }
                String desc = meta.optString("description", "");
                if (desc.length() > 600) {
                    desc = desc.substring(0, 600);
                }
                if (!desc.isEmpty() && !desc.equals(g.description)) {
                    g.description = desc;
                    changed = true;
                }
                double rating = meta.optDouble("quality_rating_aggregate", 0);
                if (!Double.isNaN(rating) && !Double.isInfinite(rating) && rating > 0 && rating != g.rating) {
                    g.rating = rating;
                    changed = true;
                }
                int rc = meta.optInt("rating_count", 0);
                if (rc > 0 && rc != g.ratingCount) {
                    g.ratingCount = rc;
                    changed = true;
                }
            }
            if (changed) {
                saveCache();
            }
            if (coverUrl.isEmpty() || covers.get(pkg, g.name) != null) {
                return;
            }
            try {
                byte[] img = httpGetBytes(coverUrl, 10 * 1024 * 1024);
                if (covers.saveBytes(pkg, img)) {
                    Log.i(TAG, "qloader cover saved for " + pkg);
                    main.post(() -> listener.onCoverUpdated(pkg));
                }
            } catch (Exception e) {
                Log.w(TAG, "qloader cover download failed for " + pkg + ": " + e.getMessage());
            }
        } finally {
            coverPending.remove(pkg);
        }
    }

    // ------------------------------------------------------------------ downloads

    void download(QGame game, boolean installAfter) {
        if (game == null || game.packageName == null || game.packageName.isEmpty()) {
            return;
        }
        final String pkg = game.packageName;
        DownloadTask task = new DownloadTask(game, installAfter);
        synchronized (tasks) {
            DownloadTask prev = tasks.get(pkg);
            if (prev != null && prev.isActive()) {
                return;
            }
            tasks.put(pkg, task);
        }
        main.post(() -> listener.onDownloadProgress(pkg));
        downloadExec.execute(() -> runDownload(task));
    }

    void cancelDownload(String pkg) {
        if (pkg == null) {
            return;
        }
        DownloadTask t;
        synchronized (tasks) {
            t = tasks.get(pkg);
        }
        if (t == null) {
            return;
        }
        t.cancelRequested = true;
        try {
            Process p = t.process;
            if (p != null) {
                p.destroy();
            }
        } catch (Throwable ignored) {
        }
        if (t.state == ST_QUEUED) {
            removeTask(t);
            main.post(() -> listener.onDownloadProgress(pkg));
        }
    }

    private void removeTask(DownloadTask task) {
        synchronized (tasks) {
            if (tasks.get(task.game.packageName) == task) {
                tasks.remove(task.game.packageName);
            }
        }
    }

    private void postProgress(String pkg) {
        main.post(() -> listener.onDownloadProgress(pkg));
    }

    private void runDownload(DownloadTask task) {
        final String pkg = task.game.packageName;
        final String safe = pkg.replaceAll("[^A-Za-z0-9._-]", "_");
        File stage = new File(context.getFilesDir(), "yaas/dl_" + safe);
        try {
            if (task.cancelRequested) {
                removeTask(task);
                return;
            }
            long known = task.game.sizeBytes();
            if (known > 0) {
                long free = libraryDir.getUsableSpace();
                if (free > 0 && free < known + 64L * 1024 * 1024) {
                    throw new IOException("Недостаточно места: нужно " + Ui.formatBytes(known)
                            + ", свободно " + Ui.formatBytes(free));
                }
            }
            task.state = ST_RESOLVING;
            postProgress(pkg);
            String rel = task.game.releaseName == null ? "" : task.game.releaseName.trim();
            if (rel.isEmpty()) {
                rel = task.game.name == null ? "" : task.game.name.trim();
            }
            if (rel.isEmpty()) {
                throw new IOException("не указано имя релиза");
            }
            List<String> mirrors = new ArrayList<>();
            String savedMirror = prefs.getString("yaas_mirror", "");
            if (!savedMirror.isEmpty()) {
                mirrors.add(savedMirror);
            }
            for (String m : YAAS_MIRRORS) {
                if (!mirrors.contains(m)) {
                    mirrors.add(m);
                }
            }
            int rc = -1;
            String lastMirrorError = null;
            String usedMirror = null;
            for (String mirror : mirrors) {
                if (task.cancelRequested) {
                    break;
                }
                deleteRecursive(stage);
                if (!stage.mkdirs()) {
                    throw new IOException("не удалось создать папку загрузки");
                }
                List<String> args = new ArrayList<>();
                args.add("copy");
                args.add(mirror + ":" + YAAS_ROOT + "/" + rel);
                args.add(stage.getAbsolutePath());
                args.add("--timeout");
                args.add("30s");
                args.add("--contimeout");
                args.add("10s");
                args.add("--retries");
                args.add("1");
                args.add("--low-level-retries");
                args.add("2");
                args.add("--stats");
                args.add("1s");
                args.add("--stats-one-line");
                args.add("--stats-unit");
                args.add("bytes");
                args.add("--transfers");
                args.add("1");
                args.add("--checkers");
                args.add("1");
                ProcessBuilder pb = rcloneBuilder(args);
                pb.redirectErrorStream(true);
                Process p = pb.start();
                task.process = p;
                task.state = ST_DOWNLOADING;
                task.progress = 0;
                postProgress(pkg);
                long lastPost = 0;
                int lastPct = -1;
                try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (task.cancelRequested) {
                            p.destroy();
                            break;
                        }
                        int pct = parsePercent(line);
                        if (pct >= 0) {
                            task.progress = Math.max(task.progress, Math.min(99, pct));
                        }
                        long now = System.currentTimeMillis();
                        if (now - lastPost > 500 || (task.progress != lastPct && now - lastPost > 200)) {
                            lastPost = now;
                            lastPct = task.progress;
                            postProgress(pkg);
                        }
                    }
                } catch (IOException ignored) {
                }
                try {
                    rc = p.waitFor();
                } catch (InterruptedException ie) {
                    p.destroy();
                    throw new IOException("Загрузка прервана");
                }
                task.process = null;
                if (task.cancelRequested) {
                    break;
                }
                if (rc == 0) {
                    usedMirror = mirror;
                    break;
                }
                lastMirrorError = "миррор " + mirror + " не отдал файл (код " + rc + ")";
                Log.w(TAG, "YAAS download mirror failed: " + pkg + " @" + mirror + " rc=" + rc);
            }
            if (task.cancelRequested) {
                deleteRecursive(stage);
                removeTask(task);
                postProgress(pkg);
                return;
            }
            if (rc != 0) {
                throw new IOException(lastMirrorError != null ? lastMirrorError : "не удалось скачать файл");
            }
            if (usedMirror != null && !usedMirror.equals(savedMirror)) {
                prefs.edit().putString("yaas_mirror", usedMirror).apply();
            }
            File apk = findLargestApk(stage);
            if (apk == null) {
                throw new IOException("в загруженном архиве нет APK-файла");
            }
            PackageInfo info = context.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            if (info == null || info.applicationInfo == null) {
                throw new IOException("Скачанный APK повреждён");
            }
            String apkPkg = info.packageName;
            long vc = info.getLongVersionCode();
            if (vc <= 0) {
                vc = task.game.versionCode;
            }
            String outSafe = apkPkg.replaceAll("[^A-Za-z0-9._-]", "_");
            File dest = new File(libraryDir, outSafe + "_" + vc + ".apk");
            deleteOtherArchives(apkPkg, dest);
            if (dest.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            }
            if (!apk.renameTo(dest)) {
                copyFile(apk, dest);
            }
            deleteRecursive(stage);
            task.progress = 100;
            removeTask(task);
            postProgress(pkg);
            Log.i(TAG, "YAAS download finished: " + pkg + " -> " + dest.getName());
            main.post(() -> listener.onDownloadFinished(task.game, dest, task.installAfter));
        } catch (Exception e) {
            deleteRecursive(stage);
            if (task.cancelRequested) {
                removeTask(task);
                postProgress(pkg);
                return;
            }
            task.state = ST_ERROR;
            task.progress = -1;
            task.error = friendly(e);
            Log.w(TAG, "YAAS download failed: " + pkg + ": " + task.error);
            postProgress(pkg);
            main.post(() -> listener.onDownloadFailed(task.game, task.error));
        }
    }

    private void downloadToFile(String token, String fileId, File part, long expected, DownloadTask task)
            throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            if (task.cancelRequested) {
                return;
            }
            HttpURLConnection c = null;
            try {
                c = openGet(DRIVE_API + "/" + enc(fileId) + "?alt=media&supportsAllDrives=true",
                        token, 30000, 60000);
                int code = c.getResponseCode();
                if (code == 401) {
                    throw new HttpStatusException(401, "Google Drive требует повторный вход");
                }
                if (code != 200) {
                    throw httpError(code, errorBody(c));
                }
                long total = expected > 0 ? expected : c.getContentLengthLong();
                if (total <= 0) {
                    total = task.game.sizeBytes();
                }
                task.total = total;
                long downloaded = 0;
                long lastPost = 0;
                int lastPct = -1;
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (task.cancelRequested) {
                            return;
                        }
                        out.write(buf, 0, n);
                        downloaded += n;
                        int pct = total > 0 ? (int) Math.min(100, downloaded * 100 / total) : -1;
                        task.downloaded = downloaded;
                        task.progress = pct;
                        long now = System.currentTimeMillis();
                        if (now - lastPost >= 450 || (pct >= 0 && pct != lastPct && now - lastPost >= 150)) {
                            lastPost = now;
                            lastPct = pct;
                            postProgress(task.game.packageName);
                        }
                    }
                }
                task.progress = 100;
                postProgress(task.game.packageName);
                if (total > 0 && downloaded < total) {
                    throw new IOException("Соединение прервано на " + Ui.formatBytes(downloaded)
                            + " из " + Ui.formatBytes(total));
                }
                return;
            } catch (IOException e) {
                last = e;
                if (task.cancelRequested) {
                    return;
                }
                if (e instanceof HttpStatusException) {
                    int code = ((HttpStatusException) e).code;
                    if (code == 401 || code == 404 || code == 403) {
                        throw e;
                    }
                }
                if (attempt < 2) {
                    try {
                        Thread.sleep(1500L * (attempt + 1));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Загрузка прервана");
                    }
                }
            } finally {
                if (c != null) {
                    c.disconnect();
                }
            }
        }
        throw last != null ? last : new IOException("Ошибка загрузки");
    }

    private void deleteOtherArchives(String pkg, File keep) {
        PackageManager pm = context.getPackageManager();
        List<File> files = new ArrayList<>();
        collectApks(libraryDir, files);
        for (File f : files) {
            if (f.equals(keep)) {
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

    private static void copyFile(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    // ------------------------------------------------------------------ Google Drive

    private JSONObject resolveApk(String token, QGame game) throws IOException {
        String folderId = ensureFolderId(token);
        String rel = game.releaseName == null ? "" : game.releaseName.trim();
        if (rel.isEmpty()) {
            rel = game.name == null ? "" : game.name.trim();
        }
        if (rel.isEmpty()) {
            return null;
        }
        String[] candidates = {rel + ".apk", rel};
        for (String cand : candidates) {
            String q = "'" + folderId + "' in parents and trashed = false and name = '" + esc(cand) + "'";
            JSONArray arr = searchFiles(token, q, "id,name,size,modifiedTime,mimeType");
            JSONObject best = pickApk(arr, cand);
            if (best != null) {
                return best;
            }
        }
        JSONArray arr = searchFiles(token,
                "trashed = false and name = '" + esc(rel + ".apk") + "'", "id,name,size,modifiedTime,mimeType");
        return pickApk(arr, rel + ".apk");
    }

    private static JSONObject pickApk(JSONArray arr, String wantName) {
        if (arr == null || arr.length() == 0) {
            return null;
        }
        JSONObject first = null;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String mime = o.optString("mimeType", "");
            if (mime.contains("folder")) {
                continue;
            }
            String name = o.optString("name", "");
            if (name.equalsIgnoreCase(wantName)) {
                return o;
            }
            if (first == null) {
                first = o;
            }
        }
        return first;
    }

    private String ensureFolderId(String token) throws IOException {
        String id = prefs.getString("folder_id", "");
        if (!id.isEmpty()) {
            return id;
        }
        JSONArray arr = searchFiles(token, "name = '" + esc(FOLDER_NAME)
                        + "' and mimeType = 'application/vnd.google-apps.folder' and trashed = false",
                "id,name");
        JSONObject f = arr == null ? null : arr.optJSONObject(0);
        if (f == null) {
            throw new IOException("В QLoader не найдена папка «" + FOLDER_NAME + "»");
        }
        id = f.optString("id", "");
        if (id.isEmpty()) {
            throw new IOException("Не удалось определить папку QLoader");
        }
        prefs.edit().putString("folder_id", id).apply();
        return id;
    }

    private JSONObject ensureFfaFile(String token, boolean force) throws IOException {
        String id = prefs.getString("ffa_id", "");
        if (!id.isEmpty() && !force) {
            try {
                JSONObject meta = driveGetJson(token, DRIVE_API + "/" + enc(id)
                        + "?fields=id,name,modifiedTime,size&supportsAllDrives=true");
                if (!meta.optString("id", "").isEmpty()) {
                    return meta;
                }
            } catch (HttpStatusException e) {
                if (e.code != 404) {
                    throw e;
                }
            }
            prefs.edit().remove("ffa_id").apply();
        }
        String folderId = ensureFolderId(token);
        JSONArray arr = searchFiles(token, "'" + folderId + "' in parents and name = '"
                + esc(LIST_NAME) + "' and trashed = false", "id,name,modifiedTime,size");
        JSONObject f = arr == null ? null : arr.optJSONObject(0);
        if (f == null) {
            throw new IOException("В QLoader не найден список игр " + LIST_NAME);
        }
        id = f.optString("id", "");
        if (!id.isEmpty()) {
            prefs.edit().putString("ffa_id", id).apply();
        }
        return f;
    }

    private JSONArray searchFiles(String token, String q, String fileFields) throws IOException {
        String url = DRIVE_API + "?q=" + enc(q) + "&fields=" + enc("files(" + fileFields + ")")
                + "&pageSize=20&spaces=drive&supportsAllDrives=true&includeItemsFromAllDrives=true";
        JSONObject j = driveGetJson(token, url);
        JSONArray files = j.optJSONArray("files");
        return files == null ? new JSONArray() : files;
    }

    private JSONObject driveGetJson(String token, String url) throws IOException {
        HttpURLConnection c = openGet(url, token, 20000, 40000);
        try {
            int code = c.getResponseCode();
            if (code != 200) {
                throw httpError(code, errorBody(c));
            }
            String body = readAllText(c.getInputStream(), 4 * 1024 * 1024);
            JSONObject o = parseObj(body);
            if (o == null) {
                throw new IOException("Некорректный ответ Google Drive");
            }
            return o;
        } finally {
            c.disconnect();
        }
    }

    private byte[] downloadBytes(String token, String fileId, int maxBytes, boolean retried) throws IOException {
        HttpURLConnection c = openGet(DRIVE_API + "/" + enc(fileId) + "?alt=media&supportsAllDrives=true",
                token, 20000, 60000);
        try {
            int code = c.getResponseCode();
            if (code == 401) {
                c.disconnect();
                if (retried) {
                    throw new HttpStatusException(401, "Google Drive требует повторный вход");
                }
                return downloadBytes(accessToken(true), fileId, maxBytes, true);
            }
            if (code != 200) {
                throw httpError(code, errorBody(c));
            }
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (maxBytes > 0 && bos.size() > maxBytes) {
                        throw new IOException("Файл слишком большой");
                    }
                }
                return bos.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    private synchronized String accessToken(boolean force) throws IOException {
        long now = System.currentTimeMillis();
        if (!force) {
            String cached = prefs.getString("access_token", "");
            long exp = prefs.getLong("expires_at", 24L * 3600L * 1000L);
            if (!cached.isEmpty() && exp > now + 60000L) {
                return cached;
            }
        }
        HttpURLConnection c = (HttpURLConnection) new URL(OAUTH_TOKEN_URL).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.setRequestProperty("User-Agent", "QuestDeck/1.0 (Android)");
        String form = "client_id=" + enc(CLIENT_ID)
                + "&client_secret=" + enc(CLIENT_SECRET)
                + "&refresh_token=" + enc(REFRESH_TOKEN)
                + "&grant_type=refresh_token";
        try {
            try (OutputStream os = c.getOutputStream()) {
                os.write(form.getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            if (code != 200) {
                String body = errorBody(c);
                if (body.contains("invalid_grant")) {
                    throw new IOException("Доступ QLoader к Google Drive отклонён (invalid_grant)");
                }
                throw new IOException("Google OAuth: HTTP " + code);
            }
            String body = readAllText(c.getInputStream(), 65536);
            JSONObject j = parseObj(body);
            if (j == null) {
                throw new IOException("Google OAuth: некорректный ответ");
            }
            String tok = j.optString("access_token", "");
            if (tok.isEmpty()) {
                throw new IOException("Google OAuth не вернул токен");
            }
            long expiresIn = j.optLong("expires_in", 3600);
            long exp = System.currentTimeMillis() + Math.max(60, expiresIn) * 1000L;
            prefs.edit().putString("access_token", tok).putLong("expires_at", exp).apply();
            return tok;
        } finally {
            c.disconnect();
        }
    }

    // ------------------------------------------------------------------ HTTP helpers

    private static HttpURLConnection openGet(String url, String token, int connectMs, int readMs)
            throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(connectMs);
        c.setReadTimeout(readMs);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "QuestDeck/1.0 (Android)");
        if (token != null) {
            c.setRequestProperty("Authorization", "Bearer " + token);
        }
        return c;
    }

    private byte[] httpGetBytes(String url, int maxBytes) throws IOException {
        HttpURLConnection c = openGet(url, null, 15000, 30000);
        try {
            int code = c.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > maxBytes) {
                        throw new IOException("Файл слишком большой");
                    }
                }
                return bos.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    private static String readAllText(InputStream in, int limit) throws IOException {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            int allow = limit - bos.size();
            if (allow <= 0) {
                break;
            }
            bos.write(buf, 0, Math.min(n, allow));
        }
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String errorBody(HttpURLConnection c) {
        try (InputStream es = c.getErrorStream()) {
            return es == null ? "" : readAllText(es, 16384);
        } catch (Exception e) {
            return "";
        }
    }

    private IOException httpError(int code, String body) {
        String low = body == null ? "" : body.toLowerCase(Locale.ROOT);
        if (code == 401) {
            return new HttpStatusException(401, "Google Drive требует повторный вход");
        }
        if (code == 404) {
            return new HttpStatusException(404, "Файл не найден в QLoader");
        }
        if (code == 403 && (low.contains("quota") || low.contains("ratelimit") || low.contains("rate limit"))) {
            return new HttpStatusException(403,
                    "Google Drive временно ограничил запросы (квота) — попробуйте позже");
        }
        if (code == 429 || code >= 500) {
            return new HttpStatusException(code, "Сервер QLoader временно недоступен (HTTP " + code + ")");
        }
        String msg = null;
        try {
            JSONObject j = new JSONObject(body == null ? "" : body);
            Object err = j.opt("error");
            if (err instanceof JSONObject) {
                msg = ((JSONObject) err).optString("message", null);
            } else if (err != null) {
                msg = j.optString("error_description", String.valueOf(err));
            }
        } catch (Exception ignored) {
        }
        return new HttpStatusException(code, msg != null && !msg.isEmpty() ? msg : "HTTP " + code);
    }

    private static JSONObject parseObj(String s) {
        if (s == null) {
            return null;
        }
        try {
            return new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Exception e) {
            return s == null ? "" : s;
        }
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("'", "\\'");
    }

    private static String friendly(Throwable e) {
        if (e == null) {
            return "неизвестная ошибка";
        }
        String m = e.getMessage();
        if (m == null || m.trim().isEmpty()) {
            m = e.getClass().getSimpleName();
        }
        return m;
    }

    /** Human-readable catalog refresh error (network/TLS failures get an actionable hint). */
    private static String catalogError(Throwable e) {
        String m = friendly(e);
        String low = m.toLowerCase(Locale.ROOT);
        if (low.contains("connection closed") || low.contains("sslhandshake") || low.contains("eofexception")
                || low.contains("timeout") || low.contains("timed out") || low.contains("unable to resolve host")
                || low.contains("failed to connect") || low.contains("network is unreachable")
                || low.contains("connectexception")) {
            return "нет доступа к Google Drive. Проверьте интернет или VPN/прокси на шлеме "
                    + "(сейчас соединение с Google закрывается)";
        }
        return m;
    }
}
