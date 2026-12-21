package com.questdeck.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;

/** OpenAI-compatible AI settings (base URL, API key, models) stored in SharedPreferences. */
public class AiConfig {
    public String baseUrl = "https://api.groq.com/openai/v1";
    public String apiKey = "";
    public String chatModel = "openai/gpt-oss-120b";
    public String sttModel = "whisper-large-v3-turbo";
    public String ttsModel = "";
    public String searchKey = "";
    /** Separate TTS provider (e.g. ElevenLabs), optional. */
    public String ttsBaseUrl = "";
    public String ttsApiKey = "";
    public String ttsVoice = "";
    /** Separate STT provider (e.g. ElevenLabs Scribe), optional. */
    public String sttBaseUrl = "";
    public String sttApiKey = "";

    public static AiConfig load(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences("questdeck", Context.MODE_PRIVATE);
        AiConfig c = new AiConfig();
        c.baseUrl = prefs.getString("ai_base_url", c.baseUrl);
        c.apiKey = prefs.getString("ai_api_key", c.apiKey);
        c.chatModel = prefs.getString("ai_chat_model", c.chatModel);
        c.sttModel = prefs.getString("ai_stt_model", c.sttModel);
        c.ttsModel = prefs.getString("ai_tts_model", c.ttsModel);
        c.searchKey = prefs.getString("ai_search_key", c.searchKey);
        c.ttsBaseUrl = prefs.getString("ai_tts_base_url", c.ttsBaseUrl);
        c.ttsApiKey = prefs.getString("ai_tts_api_key", c.ttsApiKey);
        c.ttsVoice = prefs.getString("ai_tts_voice", c.ttsVoice);
        c.sttBaseUrl = prefs.getString("ai_stt_base_url", c.sttBaseUrl);
        c.sttApiKey = prefs.getString("ai_stt_api_key", c.sttApiKey);
        applyExternalConfig(ctx, prefs, c);
        return c;
    }

    /** Optional: a key can be delivered without VR keyboard via files/ai_config.json (deleted after import). */
    private static void applyExternalConfig(Context ctx, SharedPreferences prefs, AiConfig c) {
        try {
            File base = ctx.getExternalFilesDir(null);
            if (base == null) {
                return;
            }
            File f = new File(base, "ai_config.json");
            if (!f.exists()) {
                return;
            }
            String raw;
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] data = new byte[(int) Math.min(in.available(), 65536)];
                int off = 0;
                while (off < data.length) {
                    int n = in.read(data, off, data.length - off);
                    if (n < 0) {
                        break;
                    }
                    off += n;
                }
                raw = new String(data, 0, off, StandardCharsets.UTF_8);
            }
            JSONObject json = new JSONObject(raw);
            boolean changed = false;
            if (json.has("base_url")) {
                c.baseUrl = json.optString("base_url", c.baseUrl);
                changed = true;
            }
            if (json.has("api_key")) {
                c.apiKey = json.optString("api_key", c.apiKey);
                changed = true;
            }
            if (json.has("chat_model")) {
                c.chatModel = json.optString("chat_model", c.chatModel);
                changed = true;
            }
            if (json.has("stt_model")) {
                c.sttModel = json.optString("stt_model", c.sttModel);
                changed = true;
            }
            if (json.has("tts_model")) {
                c.ttsModel = json.optString("tts_model", c.ttsModel);
                changed = true;
            }
            if (json.has("search_key")) {
                c.searchKey = json.optString("search_key", c.searchKey);
                changed = true;
            }
            if (json.has("tts_base_url")) {
                c.ttsBaseUrl = json.optString("tts_base_url", c.ttsBaseUrl);
                changed = true;
            }
            if (json.has("tts_api_key")) {
                c.ttsApiKey = json.optString("tts_api_key", c.ttsApiKey);
                changed = true;
            }
            if (json.has("tts_voice")) {
                c.ttsVoice = json.optString("tts_voice", c.ttsVoice);
                changed = true;
            }
            if (json.has("stt_base_url")) {
                c.sttBaseUrl = json.optString("stt_base_url", c.sttBaseUrl);
                changed = true;
            }
            if (json.has("stt_api_key")) {
                c.sttApiKey = json.optString("stt_api_key", c.sttApiKey);
                changed = true;
            }
            if (changed) {
                c.save(ctx);
            }
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        } catch (Throwable ignored) {
        }
    }

    public void save(Context ctx) {
        ctx.getSharedPreferences("questdeck", Context.MODE_PRIVATE).edit()
                .putString("ai_base_url", trim(baseUrl))
                .putString("ai_api_key", trim(apiKey))
                .putString("ai_chat_model", trim(chatModel))
                .putString("ai_stt_model", trim(sttModel))
                .putString("ai_tts_model", trim(ttsModel))
                .putString("ai_search_key", trim(searchKey))
                .putString("ai_tts_base_url", trim(ttsBaseUrl))
                .putString("ai_tts_api_key", trim(ttsApiKey))
                .putString("ai_tts_voice", trim(ttsVoice))
                .putString("ai_stt_base_url", trim(sttBaseUrl))
                .putString("ai_stt_api_key", trim(sttApiKey))
                .apply();
    }

    public boolean ready() {
        return baseUrl != null && !baseUrl.trim().isEmpty()
                && apiKey != null && !apiKey.trim().isEmpty();
    }

    public boolean ttsEnabled() {
        return (ttsApiKey != null && !ttsApiKey.trim().isEmpty())
                || (ttsModel != null && !ttsModel.trim().isEmpty());
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
