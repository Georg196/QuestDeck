package com.questdeck.launcher;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;

/** Records microphone audio to a 16 kHz mono WAV with simple silence detection. */
public class VoiceRecorder {
    public interface Callback {
        void onFinished(File wav, boolean tooShort, String error);
    }

    private static final int SAMPLE_RATE = 16000;
    private final Callback callback;
    private volatile boolean running = false;
    private volatile boolean cancelled = false;
    private Thread thread;

    public VoiceRecorder(Callback callback) {
        this.callback = callback;
    }

    public boolean isRecording() {
        return running;
    }

    public void start(File outFile) {
        if (running) {
            return;
        }
        cancelled = false;
        thread = new Thread(() -> record(outFile), "qd-voice-recorder");
        thread.setDaemon(true);
        thread.start();
    }

    /** Finish normally and deliver the recording to the callback. */
    public void stop() {
        running = false;
    }

    /** Abort without calling the callback. */
    public void cancel() {
        cancelled = true;
        running = false;
    }

    @SuppressLint("MissingPermission")
    private void record(File outFile) {
        AudioRecord recorder = null;
        try {
            int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            int bufSize = Math.max(minBuf > 0 ? minBuf : 3200, SAMPLE_RATE / 10 * 2);
            recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize);
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                deliver(null, false, "Микрофон недоступен (AudioRecord не инициализирован)");
                return;
            }
            recorder.startRecording();
            running = true;
            ByteArrayOutputStream pcm = new ByteArrayOutputStream(SAMPLE_RATE * 2 * 8);
            byte[] buf = new byte[bufSize];
            long start = System.currentTimeMillis();
            long speechStart = 0;
            long lastVoice = 0;
            boolean heardSpeech = false;

            while (running && System.currentTimeMillis() - start < 15000) {
                int n = recorder.read(buf, 0, buf.length);
                if (n <= 0) {
                    continue;
                }
                long now = System.currentTimeMillis();
                long sum = 0;
                for (int i = 0; i + 1 < n; i += 2) {
                    int s = (short) ((buf[i] & 0xff) | (buf[i + 1] << 8));
                    sum += (long) s * s;
                }
                double rms = Math.sqrt(sum / Math.max(1, n / 2));
                if (rms > 450) {
                    if (!heardSpeech) {
                        heardSpeech = true;
                        speechStart = now;
                    }
                    lastVoice = now;
                }
                pcm.write(buf, 0, n);
                // Stop after ~1.2 s of silence once speech was heard.
                if (heardSpeech && now - lastVoice > 1200 && now - speechStart > 500) {
                    break;
                }
            }
            running = false;
            try {
                recorder.stop();
            } catch (Exception ignored) {
            }

            if (cancelled) {
                return;
            }
            byte[] data = pcm.toByteArray();
            if (!heardSpeech || data.length < SAMPLE_RATE) {
                deliver(null, true, null);
                return;
            }
            writeWav(outFile, data);
            deliver(outFile, false, null);
        } catch (Throwable t) {
            running = false;
            if (!cancelled) {
                deliver(null, false, t.getMessage() == null ? t.toString() : t.getMessage());
            }
        } finally {
            if (recorder != null) {
                try {
                    recorder.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void deliver(File wav, boolean tooShort, String error) {
        if (!cancelled) {
            callback.onFinished(wav, tooShort, error);
        }
    }

    private static void writeWav(File outFile, byte[] pcm) throws Exception {
        long totalLen = pcm.length + 36;
        try (RandomAccessFile raf = new RandomAccessFile(outFile, "rw")) {
            raf.setLength(0);
            raf.writeBytes("RIFF");
            raf.writeInt(Integer.reverseBytes((int) (totalLen)));
            raf.writeBytes("WAVE");
            raf.writeBytes("fmt ");
            raf.writeInt(Integer.reverseBytes(16));
            raf.writeShort(Short.reverseBytes((short) 1));
            raf.writeShort(Short.reverseBytes((short) 1));
            raf.writeInt(Integer.reverseBytes(SAMPLE_RATE));
            raf.writeInt(Integer.reverseBytes(SAMPLE_RATE * 2));
            raf.writeShort(Short.reverseBytes((short) 2));
            raf.writeShort(Short.reverseBytes((short) 16));
            raf.writeBytes("data");
            raf.writeInt(Integer.reverseBytes(pcm.length));
            raf.write(pcm);
        }
        // Ensure the file is readable and has content.
        try (FileOutputStream ignored = new FileOutputStream(outFile, true)) {
        }
    }
}
