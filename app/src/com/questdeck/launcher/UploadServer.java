package com.questdeck.launcher;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tiny HTTP server running inside the headset: serves a dark upload page and accepts
 * multipart APK uploads from a PC or phone on the same Wi-Fi network.
 */
public class UploadServer {
    public interface Listener {
        void onFileReceived(File apk, String originalName);
        void onCoverReceived(File image, String originalName);
        void onLog(String message);
    }

    private final int port;
    private final File libraryDir;
    private final File coversDir;
    private final Listener listener;
    private volatile boolean running = false;
    private ServerSocket serverSocket;
    private ExecutorService pool;
    private Thread acceptThread;

    public UploadServer(int port, File libraryDir, File coversDir, Listener listener) {
        this.port = port;
        this.libraryDir = libraryDir;
        this.coversDir = coversDir;
        this.listener = listener;
    }

    public int getPort() {
        return port;
    }

    public synchronized void start() throws IOException {
        if (running) {
            return;
        }
        if (!libraryDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            libraryDir.mkdirs();
        }
        if (coversDir != null && !coversDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            coversDir.mkdirs();
        }
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress("0.0.0.0", port));
        running = true;
        pool = Executors.newCachedThreadPool();
        acceptThread = new Thread(() -> {
            while (running) {
                try {
                    Socket s = serverSocket.accept();
                    pool.execute(() -> handle(s));
                } catch (IOException e) {
                    if (running) {
                        listener.onLog("Ошибка сервера: " + e.getMessage());
                    }
                    break;
                }
            }
        }, "qd-upload-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public synchronized void stop() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
    }

    private void handle(Socket socket) {
        try (Socket sock = socket) {
            sock.setSoTimeout(120000);
            PushbackInputStream in = new PushbackInputStream(
                    new BufferedInputStream(sock.getInputStream(), 65536), 1 << 20);
            OutputStream out = new BufferedOutputStream(sock.getOutputStream());

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }
            String[] parts = requestLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "";
            String path = parts.length > 1 ? parts[1] : "/";
            int q = path.indexOf('?');
            if (q >= 0) {
                path = path.substring(0, q);
            }

            Map<String, String> headers = new HashMap<>();
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int c = line.indexOf(':');
                if (c > 0) {
                    headers.put(line.substring(0, c).trim().toLowerCase(Locale.ROOT),
                            line.substring(c + 1).trim());
                }
            }

            if ("GET".equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
                respond(out, 200, "OK", "text/html; charset=utf-8", HTML.getBytes(StandardCharsets.UTF_8));
            } else if ("GET".equals(method) && "/favicon.ico".equals(path)) {
                respond(out, 204, "No Content", "text/plain; charset=utf-8", new byte[0]);
            } else if ("GET".equals(method) && "/ping".equals(path)) {
                respond(out, 200, "OK", "application/json",
                        "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
            } else if ("POST".equals(method) && "/upload".equals(path)) {
                handleUpload(in, out, headers);
            } else {
                respond(out, 404, "Not Found", "text/plain; charset=utf-8",
                        "Not found".getBytes(StandardCharsets.UTF_8));
            }
            out.flush();
        } catch (Exception e) {
            listener.onLog("Ошибка соединения: " + e.getMessage());
        }
    }

    private void handleUpload(PushbackInputStream in, OutputStream out, Map<String, String> headers)
            throws IOException {
        String contentType = headers.get("content-type");
        if (contentType == null
                || !contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
            respondText(out, 400, "Bad Request", "Нужен multipart/form-data");
            return;
        }

        String boundary = null;
        for (String piece : contentType.split(";")) {
            piece = piece.trim();
            if (piece.toLowerCase(Locale.ROOT).startsWith("boundary=")) {
                boundary = piece.substring("boundary=".length()).trim();
                if (boundary.length() >= 2 && boundary.startsWith("\"") && boundary.endsWith("\"")) {
                    boundary = boundary.substring(1, boundary.length() - 1);
                }
            }
        }
        if (boundary == null || boundary.isEmpty()) {
            respondText(out, 400, "Bad Request", "Не найден boundary");
            return;
        }

        String first = readLine(in);
        if (first == null || !first.startsWith("--")) {
            respondText(out, 400, "Bad Request", "Некорректное тело запроса");
            return;
        }

        byte[] delimiter = ("\r\n--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        File saved = null;
        String savedName = null;
        String savedKind = null;
        boolean tooBig = false;
        boolean wrongType = false;

        while (true) {
            String disposition = null;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                if (line.toLowerCase(Locale.ROOT).startsWith("content-disposition:")) {
                    disposition = line.substring(line.indexOf(':') + 1).trim();
                }
            }
            if (line == null) {
                break;
            }

            String fieldName = disposition != null ? param(disposition, "name") : null;
            String filename = disposition != null ? param(disposition, "filename") : null;
            if (filename != null) {
                // Browsers send UTF-8 filenames, while readLine decodes headers as ISO-8859-1.
                try {
                    filename = new String(filename.getBytes(StandardCharsets.ISO_8859_1),
                            StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                }
            }
            String lowerName = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
            boolean isApk = lowerName.endsWith(".apk");
            boolean isImage = lowerName.endsWith(".png") || lowerName.endsWith(".jpg")
                    || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp");
            boolean isFileField = "file".equals(fieldName) || filename != null;

            File tmp = null;
            FileOutputStream fos = null;
            if (isFileField && !isApk && !isImage) {
                wrongType = true;
            }
            if ((isApk || isImage) && saved == null && !tooBig) {
                File dir = isApk ? libraryDir : coversDir;
                if (dir != null) {
                    if (!dir.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        dir.mkdirs();
                    }
                    tmp = new File(dir, ".upload_" + System.currentTimeMillis() + ".part");
                    fos = new FileOutputStream(tmp);
                }
            }

            long limit = isImage ? 64L * 1024 * 1024 : 4L * 1024 * 1024 * 1024;
            try {
                copyUntilBoundary(in, fos, delimiter, limit);
            } catch (TooBigException e) {
                tooBig = true;
                if (fos != null) {
                    try {
                        fos.close();
                    } catch (IOException ignored) {
                    }
                    fos = null;
                }
                if (tmp != null) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
                respondText(out, 413, "Payload Too Large",
                        isImage ? "Изображение больше 64 МБ" : "Файл больше 4 ГБ");
                return;
            } finally {
                if (fos != null) {
                    try {
                        fos.close();
                    } catch (IOException ignored) {
                    }
                }
            }

            String after = readLine(in);
            if ((isApk || isImage) && tmp != null && saved == null) {
                File dir = isApk ? libraryDir : coversDir;
                String clean = sanitizeFilename(filename, isApk);
                File dest = new File(dir, clean);
                if (isApk) {
                    if (dest.exists()) {
                        dest = new File(dir, System.currentTimeMillis() + "_" + clean);
                    }
                } else if (dest.exists()) {
                    // A fresh cover replaces the old one with the same name.
                    //noinspection ResultOfMethodCallIgnored
                    dest.delete();
                }
                if (tmp.renameTo(dest)) {
                    saved = dest;
                    savedName = filename;
                    if (isApk) {
                        savedKind = "apk";
                        listener.onFileReceived(dest, filename);
                    } else {
                        savedKind = "cover";
                        listener.onCoverReceived(dest, filename);
                    }
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            } else if (tmp != null) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }

            if (after != null && after.startsWith("--")) {
                break;
            }
            if (after == null || !after.isEmpty()) {
                break;
            }
        }

        if (saved != null) {
            respondText(out, 200, "OK", "{\"ok\":true,\"name\":\"" + jsonEscape(savedName)
                    + "\",\"kind\":\"" + savedKind + "\"}");
        } else if (tooBig) {
            respondText(out, 413, "Payload Too Large", "Файл слишком большой");
        } else if (wrongType) {
            respondText(out, 400, "Bad Request", "Можно загружать APK и обложки (PNG, JPG, WEBP)");
        } else {
            respondText(out, 400, "Bad Request", "Файл не получен");
        }
    }

    /** Copies bytes from in to out (or discards if out is null) until delimiter; leaves stream after delimiter. */
    private static void copyUntilBoundary(PushbackInputStream in, OutputStream out, byte[] delimiter,
                                          long maxBytes) throws IOException {
        int keep = delimiter.length - 1;
        byte[] window = new byte[keep];
        int wlen = 0;
        long written = 0;
        byte[] buf = new byte[65536];

        while (true) {
            int n = in.read(buf);
            if (n < 0) {
                throw new EOFException("Поток оборвался до конца файла");
            }
            byte[] data = new byte[wlen + n];
            System.arraycopy(window, 0, data, 0, wlen);
            System.arraycopy(buf, 0, data, wlen, n);

            int idx = indexOf(data, delimiter);
            if (idx >= 0) {
                if (out != null && idx > 0) {
                    out.write(data, 0, idx);
                }
                int after = idx + delimiter.length;
                if (after < data.length) {
                    in.unread(data, after, data.length - after);
                }
                return;
            }

            int writeLen = data.length - keep;
            if (writeLen > 0) {
                written += writeLen;
                if (written > maxBytes) {
                    throw new TooBigException();
                }
                if (out != null) {
                    out.write(data, 0, writeLen);
                }
                System.arraycopy(data, writeLen, window, 0, keep);
                wlen = keep;
            } else {
                System.arraycopy(data, 0, window, 0, data.length);
                wlen = data.length;
            }
        }
    }

    private static int indexOf(byte[] data, byte[] pattern) {
        int first = pattern[0];
        int limit = data.length - pattern.length;
        outer:
        for (int i = 0; i <= limit; i++) {
            if (data[i] != first) {
                continue;
            }
            for (int j = 1; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static String param(String header, String key) {
        String lower = header.toLowerCase(Locale.ROOT);
        String needle = key.toLowerCase(Locale.ROOT) + "=";
        int pos = 0;
        while (true) {
            int idx = lower.indexOf(needle, pos);
            if (idx < 0) {
                return null;
            }
            boolean boundaryOk = idx == 0 || header.charAt(idx - 1) == ';' || header.charAt(idx - 1) == ' ';
            if (!boundaryOk) {
                pos = idx + 1;
                continue;
            }
            int start = idx + needle.length();
            if (start >= header.length()) {
                return "";
            }
            if (header.charAt(start) == '"') {
                int end = header.indexOf('"', start + 1);
                if (end < 0) {
                    return header.substring(start + 1);
                }
                return header.substring(start + 1, end);
            }
            int end = header.indexOf(';', start);
            if (end < 0) {
                end = header.length();
            }
            return header.substring(start, end).trim();
        }
    }

    private static String sanitizeFilename(String name, boolean isApk) {
        if (name == null) {
            return isApk ? "upload.apk" : "cover.png";
        }
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-' || c == ' ') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        String clean = sb.toString().trim();
        while (clean.contains("..")) {
            clean = clean.replace("..", ".");
        }
        if (clean.isEmpty() || clean.startsWith(".")) {
            clean = "f_" + clean;
        }
        String lower = clean.toLowerCase(Locale.ROOT);
        if (isApk) {
            if (!lower.endsWith(".apk")) {
                clean = clean + ".apk";
            }
        } else if (!lower.endsWith(".png") && !lower.endsWith(".jpg")
                && !lower.endsWith(".jpeg") && !lower.endsWith(".webp")) {
            clean = clean + ".png";
        }
        if (clean.length() > 90) {
            String ext = "";
            int dot = clean.lastIndexOf('.');
            if (dot > 0) {
                ext = clean.substring(dot);
            }
            String stem = clean.substring(0, clean.length() - ext.length());
            int keep = Math.max(1, 90 - ext.length());
            if (stem.length() > keep) {
                stem = stem.substring(stem.length() - keep);
            }
            clean = stem + ext;
        }
        return clean;
    }

    private static String jsonEscape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "").replace("\n", " ");
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        while (true) {
            int b = in.read();
            if (b < 0) {
                return buf.size() == 0 ? null : buf.toString("ISO-8859-1");
            }
            if (b == '\n') {
                break;
            }
            if (b != '\r') {
                buf.write(b);
            }
        }
        return buf.toString("ISO-8859-1");
    }

    private static void respondText(OutputStream out, int code, String reason, String text) throws IOException {
        respond(out, code, reason, "text/plain; charset=utf-8", text.getBytes(StandardCharsets.UTF_8));
    }

    private static void respond(OutputStream out, int code, String reason, String contentType, byte[] body)
            throws IOException {
        String head = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    private static class TooBigException extends IOException {
    }

    private static final String HTML = "<!doctype html>\n"
            + "<html lang=\"ru\"><head><meta charset=\"utf-8\">\n"
            + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"
            + "<title>QuestDeck — загрузка APK и обложек</title>\n"
            + "<style>\n"
            + "*{box-sizing:border-box}body{margin:0;min-height:100vh;font-family:Segoe UI,Roboto,Arial,sans-serif;"
            + "background:radial-gradient(1200px 600px at 20% 0%,#16324a 0%,#0b1017 55%,#0b1017 100%);color:#f2f7ff;"
            + "display:flex;align-items:center;justify-content:center;padding:24px}\n"
            + ".card{width:100%;max-width:620px;background:#121b26;border:1px solid #24374c;border-radius:22px;"
            + "padding:28px;box-shadow:0 24px 60px rgba(0,0,0,.45)}\n"
            + ".brand{display:flex;align-items:center;gap:12px;margin-bottom:8px}\n"
            + ".logo{width:34px;height:34px;border-radius:9px;background:linear-gradient(135deg,#3fd0ff,#2e8bff);"
            + "transform:rotate(45deg);margin:5px 6px 5px 4px;box-shadow:0 0 22px rgba(63,208,255,.5)}\n"
            + "h1{margin:0;font-size:24px;letter-spacing:1px}p.sub{margin:6px 0 22px;color:#8fa3ba;font-size:14px;line-height:1.5}\n"
            + "#drop{border:2px dashed #2c4a66;border-radius:18px;padding:38px 20px;text-align:center;cursor:pointer;"
            + "transition:.15s;background:#0e1621}\n"
            + "#drop.on{border-color:#3fd0ff;background:#122538;box-shadow:0 0 0 4px rgba(63,208,255,.12) inset}\n"
            + "#drop b{display:block;font-size:18px;margin-bottom:6px}#drop span{color:#8fa3ba;font-size:14px}\n"
            + "input[type=file]{display:none}\n"
            + "button{margin-top:18px;width:100%;border:0;border-radius:14px;padding:15px;font-size:16px;font-weight:700;"
            + "color:#06131f;background:linear-gradient(90deg,#3fd0ff,#2e8bff);cursor:pointer}\n"
            + "button:disabled{opacity:.45;cursor:default}\n"
            + ".file{margin-top:14px;font-size:14px;color:#bcd0e4;word-break:break-all}\n"
            + ".bar{height:8px;border-radius:99px;background:#1b2a3b;overflow:hidden;margin-top:12px;display:none}\n"
            + ".bar i{display:block;height:100%;width:0;background:linear-gradient(90deg,#3fd0ff,#4ade80);transition:width .12s}\n"
            + ".msg{margin-top:14px;font-size:14px;min-height:20px}.ok{color:#4ade80}.err{color:#ff7b7b}\n"
            + ".hint{margin-top:20px;padding-top:16px;border-top:1px solid #1e2c3c;color:#7186a0;font-size:12.5px;line-height:1.55}\n"
            + "</style></head><body><div class=\"card\">\n"
            + "<div class=\"brand\"><div class=\"logo\"></div><h1>QUEST DECK</h1></div>\n"
            + "<p class=\"sub\">Загрузка APK и обложек в шлем по Wi-Fi. APK попадёт в архив, и шлем предложит его установить. Обложку назовите по имени пакета (например, com.beatgames.beatsaber.png) или по названию игры — она подхватится в библиотеке.</p>\n"
            + "<div id=\"drop\"><b>Перетащите APK или обложку сюда</b><span>или нажмите, чтобы выбрать файл</span></div>\n"
            + "<input id=\"inp\" type=\"file\" accept=\".apk,.png,.jpg,.jpeg,.webp,application/vnd.android.package-archive,image/*\">\n"
            + "<div id=\"file\" class=\"file\"></div>\n"
            + "<div id=\"bar\" class=\"bar\"><i></i></div>\n"
            + "<button id=\"btn\" disabled>Отправить в шлем</button>\n"
            + "<div id=\"msg\" class=\"msg\"></div>\n"
            + "<div class=\"hint\">Поддерживаются одиночные APK (не split-пакеты) и обложки PNG/JPG/WEBP. Компьютер и шлем должны быть в одной Wi-Fi сети. Отправка идёт напрямую на шлем, интернет не используется.</div>\n"
            + "</div><script>\n"
            + "var drop=document.getElementById('drop'),inp=document.getElementById('inp'),btn=document.getElementById('btn'),"
            + "fileEl=document.getElementById('file'),msg=document.getElementById('msg'),bar=document.getElementById('bar'),"
            + "fill=bar.querySelector('i'),picked=null;\n"
            + "function pick(f){if(!f)return;if(!/\\.(apk|png|jpe?g|webp)$/i.test(f.name)){msg.className='msg err';msg.textContent='Нужен файл .apk или изображение .png/.jpg/.webp';return;}"
            + "picked=f;fileEl.textContent='Выбран: '+f.name+'  ('+(f.size/1048576).toFixed(1)+' МБ)';btn.disabled=false;msg.textContent='';msg.className='msg';bar.style.display='none';fill.style.width='0';}\n"
            + "drop.onclick=function(){inp.click()};inp.onchange=function(){pick(inp.files[0])};\n"
            + "['dragenter','dragover'].forEach(function(e){drop.addEventListener(e,function(ev){ev.preventDefault();drop.classList.add('on')})});\n"
            + "['dragleave','drop'].forEach(function(e){drop.addEventListener(e,function(ev){ev.preventDefault();drop.classList.remove('on')})});\n"
            + "drop.addEventListener('drop',function(ev){pick(ev.dataTransfer.files[0])});\n"
            + "btn.onclick=function(){if(!picked)return;btn.disabled=true;msg.className='msg';msg.textContent='Отправка...';bar.style.display='block';"
            + "var fd=new FormData();fd.append('file',picked);var xhr=new XMLHttpRequest();xhr.open('POST','/upload');"
            + "xhr.upload.onprogress=function(e){if(e.lengthComputable){var p=Math.round(e.loaded/e.total*100);fill.style.width=p+'%';msg.textContent='Отправка... '+p+'%';}};"
            + "xhr.onload=function(){btn.disabled=false;if(xhr.status===200){msg.className='msg ok';fill.style.width='100%';if(/\\.apk$/i.test(picked.name)){msg.textContent='Готово! Посмотрите в шлем — там должно появиться окно подтверждения установки.';}else{msg.textContent='Готово! Обложка добавлена — откройте вкладку «Библиотека» в шлеме.';}}"
            + "else{msg.className='msg err';msg.textContent='Ошибка: '+xhr.responseText;}};"
            + "xhr.onerror=function(){btn.disabled=false;msg.className='msg err';msg.textContent='Не удалось связаться со шлемом. Проверьте Wi-Fi.';};xhr.send(fd);};\n"
            + "</script></body></html>\n";
}
