package com.questdeck.launcher;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Calls an OpenAI-compatible API: speech-to-text, chat and optional text-to-speech + DuckDuckGo search. */
public final class AiClient {
    private static final String TAG = "QuestDeck";
    private static final int[] LOCAL_PROXY_PORTS = {10809, 10808};
    private static volatile int loggedProxyPort = -99;

    private AiClient() {
    }

    /**
     * HAPP Proxy Utility keeps a local HTTP proxy on 127.0.0.1:10809/10808. The system VPN
     * interface on Horizon OS often drops TLS connections, while this local proxy works reliably.
     */
    private static HttpURLConnection open(URL url) throws Exception {
        for (int port : LOCAL_PROXY_PORTS) {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress("127.0.0.1", port), 120);
                if (loggedProxyPort != port) {
                    loggedProxyPort = port;
                    Log.i(TAG, "ai: using local HAPP proxy 127.0.0.1:" + port);
                }
                return (HttpURLConnection) url.openConnection(
                        new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", port)));
            } catch (Exception ignored) {
            }
        }
        if (loggedProxyPort != 0) {
            loggedProxyPort = 0;
            Log.i(TAG, "ai: direct connection (local proxy not found)");
        }
        return (HttpURLConnection) url.openConnection();
    }

    private static String joinUrl(String base, String path) {
        String b = base == null ? "" : base.trim();
        while (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        return b + path;
    }

    public static String transcribe(AiConfig cfg, File wav) throws Exception {
        String sttBase = cfg.sttBaseUrl == null ? "" : cfg.sttBaseUrl.trim();
        boolean el = (sttBase.toLowerCase(Locale.ROOT).contains("elevenlabs")
                || (cfg.sttModel != null && cfg.sttModel.toLowerCase(Locale.ROOT).trim().startsWith("scribe")))
                && cfg.sttApiKey != null && !cfg.sttApiKey.trim().isEmpty();
        String boundary = "----QuestDeck" + System.currentTimeMillis();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        if (el) {
            writeField(body, boundary, "model_id", cfg.sttModel);
            writeField(body, boundary, "language_code", "ru");
        } else {
            writeField(body, boundary, "model", cfg.sttModel);
            writeField(body, boundary, "language", "ru");
            writeField(body, boundary, "response_format", "json");
        }
        byte[] audio = readFile(wav);
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write("Content-Disposition: form-data; name=\"file\"; filename=\"audio.wav\"\r\n".getBytes(StandardCharsets.UTF_8));
        body.write("Content-Type: audio/wav\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        body.write(audio);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        String base = el ? (sttBase.isEmpty() ? "https://api.elevenlabs.io/v1" : sttBase) : cfg.baseUrl;
        String path = el ? "/speech-to-text" : "/audio/transcriptions";
        HttpURLConnection conn = open(new URL(joinUrl(base, path)));
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(90000);
        conn.setDoOutput(true);
        if (el) {
            conn.setRequestProperty("xi-api-key", cfg.sttApiKey.trim());
        } else {
            conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey);
        }
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        conn.setFixedLengthStreamingMode(body.size());
        try (OutputStream out = conn.getOutputStream()) {
            body.writeTo(out);
        }
        String response = readResponse(conn);
        JSONObject json = new JSONObject(response);
        return json.optString("text", "").trim();
    }

    private static void writeField(ByteArrayOutputStream body, String boundary, String name, String value)
            throws Exception {
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
        body.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    public static String chat(AiConfig cfg, String userText, String searchContext) throws Exception {
        String now = new SimpleDateFormat("d MMMM yyyy, HH:mm", new Locale("ru", "RU")).format(new Date());
        String system = "Ты — Джарвис, дружелюбный и умный голосовой помощник в VR-шлеме Meta Quest. "
                + "Отвечай на русском языке, кратко и по делу: обычно 1–3 предложения, без markdown, без списков и без эмодзи, "
                + "потому что твой ответ читается вслух и показывается на небольшой панели. "
                + "Если вопрос просит актуальную информацию — используй переданные результаты веб-поиска. "
                + "Если результатов поиска нет, честно ответь по своим знаниям и при необходимости уточни, что данные могут быть неполными. "
                + "Текущая дата и время: " + now + ".";
        String content = userText;
        if (searchContext != null && !searchContext.trim().isEmpty()) {
            content = "Вопрос пользователя: " + userText
                    + "\n\nРезультаты веб-поиска (используй их для ответа, перескажи суть кратко):\n" + searchContext;
        }
        JSONArray messages = new JSONArray();
        JSONObject sys = new JSONObject();
        sys.put("role", "system");
        sys.put("content", system);
        messages.put(sys);
        JSONObject user = new JSONObject();
        user.put("role", "user");
        user.put("content", content);
        messages.put(user);

        List<String> models = new ArrayList<>();
        if (cfg.chatModel != null && !cfg.chatModel.trim().isEmpty()) {
            models.add(cfg.chatModel.trim());
        }
        boolean openrouter = cfg.baseUrl != null && cfg.baseUrl.toLowerCase(Locale.ROOT).contains("openrouter");
        if (openrouter) {
            // z-ai/glm-5.3:free is often rate-limited upstream; automatically fall back to other free models.
            String[] fallbacks = {
                    "nvidia/nemotron-3.5-lightning:free",
                    "openrouter/free",
                    "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free",
                    "nvidia/nemotron-3.5-super-vl:free"
            };
            for (String m : fallbacks) {
                if (!models.contains(m)) {
                    models.add(m);
                }
            }
        }
        Exception lastError = null;
        for (String model : models) {
            try {
                String answer = chatWithModel(cfg, model, messages);
                if (answer != null && !answer.trim().isEmpty()) {
                    if (!model.equals(cfg.chatModel)) {
                        Log.i(TAG, "ai: fallback chat model used: " + model);
                    }
                    return answer.trim();
                }
                lastError = new Exception("Пустой ответ модели " + model);
            } catch (Exception e) {
                lastError = e;
                Log.w(TAG, "ai: chat model failed: " + model + " -> "
                        + (e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }
        throw lastError != null ? lastError : new Exception("Нет доступной модели ИИ");
    }

    private static String chatWithModel(AiConfig cfg, String model, JSONArray messages) throws Exception {
        JSONObject req = new JSONObject();
        req.put("model", model);
        req.put("messages", messages);
        req.put("temperature", 0.4);
        req.put("max_tokens", 1200);
        req.put("stream", false);
        if (cfg.baseUrl != null && cfg.baseUrl.contains("groq")
                && (model.contains("gpt-oss") || model.contains("qwen3"))) {
            req.put("reasoning_effort", "low");
        }
        HttpURLConnection conn = open(new URL(joinUrl(cfg.baseUrl, "/chat/completions")));
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(90000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        byte[] data = req.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(data);
        }
        String response = readResponse(conn);
        JSONObject json = new JSONObject(response);
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new Exception("Пустой ответ модели");
        }
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        String text = "";
        if (message != null) {
            Object content = message.opt("content");
            if (content instanceof String) {
                text = (String) content;
            }
        }
        text = text == null ? "" : text.trim();
        if ("null".equalsIgnoreCase(text)) {
            text = "";
        }
        return text;
    }

    /** Optional cloud TTS (OpenAI /audio/speech). Returns true when audio was written. */
    public static boolean tts(AiConfig cfg, String text, File outFile) {
        try {
            if (!cfg.ttsEnabled() || text == null || text.trim().isEmpty()) {
                return false;
            }
            String ttsBase = cfg.ttsBaseUrl == null ? "" : cfg.ttsBaseUrl.trim();
            String ttsModel = cfg.ttsModel == null ? "" : cfg.ttsModel.trim();
            String cfgBase = cfg.baseUrl == null ? "" : cfg.baseUrl.trim();
            String modelLower = ttsModel.toLowerCase(Locale.ROOT);
            boolean openrouterTts = ttsBase.toLowerCase(Locale.ROOT).contains("openrouter")
                    || (ttsBase.isEmpty() && cfgBase.toLowerCase(Locale.ROOT).contains("openrouter")
                    && (modelLower.contains("fish-audio") || modelLower.contains("heygen")));
            if (openrouterTts) {
                // OpenRouter speech API (free models: fish-audio/s3-pro:free, heygen/heygen-voice-1-turbo:free).
                String ttsKey = (cfg.ttsApiKey != null && !cfg.ttsApiKey.trim().isEmpty())
                        ? cfg.ttsApiKey.trim() : (cfg.apiKey == null ? "" : cfg.apiKey.trim());
                if (ttsKey.isEmpty()) {
                    return false;
                }
                boolean pcm = modelLower.contains("heygen");
                JSONObject req = new JSONObject();
                req.put("model", ttsModel);
                req.put("input", text);
                req.put("response_format", pcm ? "pcm" : "mp3");
                if (cfg.ttsVoice != null && !cfg.ttsVoice.trim().isEmpty()) {
                    req.put("voice", cfg.ttsVoice.trim());
                }
                String base = ttsBase.isEmpty() ? cfgBase : ttsBase;
                if (base.endsWith("/")) {
                    base = base.substring(0, base.length() - 1);
                }
                HttpURLConnection conn = open(new URL(base + "/audio/speech"));
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(90000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Authorization", "Bearer " + ttsKey);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] body = req.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(body);
                }
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    return false;
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (InputStream in = conn.getInputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                }
                byte[] audio = bos.toByteArray();
                if (audio.length < 300) {
                    return false;
                }
                try (FileOutputStream out = new FileOutputStream(outFile)) {
                    if (pcm) {
                        writeWavHeader(out, audio.length, 44100, 1, 16);
                    }
                    out.write(audio);
                }
                return true;
            }
            if (cfg.ttsApiKey != null && !cfg.ttsApiKey.trim().isEmpty()) {
                // ElevenLabs multilingual TTS (separate provider, good Russian pronunciation).
                String voiceId = cfg.ttsVoice != null && !cfg.ttsVoice.trim().isEmpty()
                        ? cfg.ttsVoice.trim() : "EXAVITQu4vr4xnSDxMaL";
                String modelId = cfg.ttsModel != null && !cfg.ttsModel.trim().isEmpty()
                        ? cfg.ttsModel.trim() : "eleven_multilingual_v2";
                String base = cfg.ttsBaseUrl != null && !cfg.ttsBaseUrl.trim().isEmpty()
                        ? cfg.ttsBaseUrl.trim() : "https://api.elevenlabs.io/v1";
                JSONObject req = new JSONObject();
                req.put("text", text);
                req.put("model_id", modelId);
                JSONObject vs = new JSONObject();
                vs.put("stability", 0.4);
                vs.put("similarity_boost", 0.75);
                req.put("voice_settings", vs);
                String url = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
                url = url + "/text-to-speech/" + voiceId + "?output_format=mp3_44100_128";
                HttpURLConnection conn = open(new URL(url));
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(20000);
                conn.setReadTimeout(90000);
                conn.setDoOutput(true);
                conn.setRequestProperty("xi-api-key", cfg.ttsApiKey.trim());
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setRequestProperty("Accept", "audio/mpeg");
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(req.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    return false;
                }
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int n;
                    long total = 0;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        total += n;
                    }
                    return total > 300;
                }
            }
            String voice = cfg.baseUrl.contains("groq") ? "Fritz-PlayAI" : "nova";
            JSONObject req = new JSONObject();
            req.put("model", cfg.ttsModel);
            req.put("voice", voice);
            req.put("input", text);
            req.put("response_format", "wav");
            HttpURLConnection conn = open(new URL(joinUrl(cfg.baseUrl, "/audio/speech")));
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(90000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] data = req.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(data);
            }
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return false;
            }
            try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(outFile)) {
                byte[] buf = new byte[8192];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    total += n;
                }
                return total > 300;
            }
        } catch (Throwable t) {
            return false;
        }
    }

    private static void writeWavHeader(OutputStream out, int dataLen, int sampleRate, int channels, int bits)
            throws Exception {
        int byteRate = sampleRate * channels * bits / 8;
        int blockAlign = channels * bits / 8;
        java.nio.ByteBuffer h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        h.putInt(36 + dataLen);
        h.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        h.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        h.putInt(16);
        h.putShort((short) 1);
        h.putShort((short) channels);
        h.putInt(sampleRate);
        h.putInt(byteRate);
        h.putShort((short) blockAlign);
        h.putShort((short) bits);
        h.put("data".getBytes(StandardCharsets.US_ASCII));
        h.putInt(dataLen);
        out.write(h.array());
    }

    private static final Pattern RESULT_LINK = Pattern.compile(
            "<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern RESULT_SNIPPET = Pattern.compile(
            "<a[^>]*class=\"result__snippet\"[^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** Web search: Tavily when a key is configured, otherwise DuckDuckGo HTML fallback. */
    public static String search(String query, String tavilyKey) {
        if (tavilyKey != null && !tavilyKey.trim().isEmpty()) {
            String tavily = tavilySearch(query, tavilyKey.trim());
            if (tavily != null && !tavily.isEmpty()) {
                return tavily;
            }
        }
        return duckSearch(query);
    }

    private static String tavilySearch(String query, String key) {
        try {
            JSONObject req = new JSONObject();
            req.put("query", query);
            req.put("max_results", 5);
            req.put("search_depth", "basic");
            req.put("api_key", key);
            HttpURLConnection conn = open(new URL("https://api.tavily.com/search"));
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(18000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Authorization", "Bearer " + key);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] data = req.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(data);
            }
            String response = readResponse(conn);
            JSONObject json = new JSONObject(response);
            JSONArray results = json.optJSONArray("results");
            if (results == null) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            int count = 0;
            for (int i = 0; i < results.length() && count < 5; i++) {
                JSONObject r = results.optJSONObject(i);
                if (r == null) {
                    continue;
                }
                String title = r.optString("title", "").trim();
                String content = r.optString("content", "").trim();
                if (content.length() > 500) {
                    content = content.substring(0, 500);
                }
                sb.append(++count).append(". ").append(title);
                if (!content.isEmpty()) {
                    sb.append(" — ").append(content);
                }
                sb.append('\n');
            }
            return count > 0 ? sb.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String duckSearch(String query) {
        try {
            URL url = new URL("https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query, "UTF-8"));
            HttpURLConnection conn = open(url);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0 Safari/537.36");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0 && buffer.size() < 600000) {
                    buffer.write(buf, 0, n);
                }
            }
            String html = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            Matcher links = RESULT_LINK.matcher(html);
            Matcher snippets = RESULT_SNIPPET.matcher(html);
            StringBuilder sb = new StringBuilder();
            int count = 0;
            while (links.find() && count < 5) {
                String title = stripHtml(links.group(2));
                String snippet = "";
                if (snippets.find()) {
                    snippet = stripHtml(snippets.group(1));
                }
                if (!title.isEmpty()) {
                    sb.append(++count).append(". ").append(title);
                    if (!snippet.isEmpty()) {
                        sb.append(" — ").append(snippet);
                    }
                    sb.append('\n');
                }
            }
            return count > 0 ? sb.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String stripHtml(String s) {
        if (s == null) {
            return "";
        }
        String out = s.replaceAll("<[^>]+>", " ");
        out = out.replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#x27;", "'").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">");
        return out.replaceAll("\\s+", " ").trim();
    }

    private static String readResponse(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        if (stream != null) {
            try (InputStream in = stream) {
                byte[] data = new byte[8192];
                int n;
                while ((n = in.read(data)) > 0 && buf.size() < 1000000) {
                    buf.write(data, 0, n);
                }
            }
        }
        String text = new String(buf.toByteArray(), StandardCharsets.UTF_8);
        if (code < 200 || code >= 300) {
            String shortMsg = text.length() > 300 ? text.substring(0, 300) : text;
            throw new Exception("HTTP " + code + ": " + shortMsg);
        }
        return text;
    }

    private static byte[] readFile(File file) throws Exception {
        try (InputStream in = new java.io.FileInputStream(file)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] data = new byte[8192];
            int n;
            while ((n = in.read(data)) > 0) {
                buf.write(data, 0, n);
            }
            return buf.toByteArray();
        }
    }
}
