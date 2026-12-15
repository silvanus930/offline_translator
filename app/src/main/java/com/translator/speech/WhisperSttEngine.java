package com.translator.speech;

import android.content.Context;
import android.util.Log;

import com.translator.utils.AssetUtils;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * whisper.cpp multilingual Base via JNI (liboffline_translator).
 */
public final class WhisperSttEngine implements SttEngine {
    private static final String TAG = "WhisperSttEngine";

    static {
        System.loadLibrary("offline_translator");
    }

    private final Context context;
    private final AtomicBoolean cancel = new AtomicBoolean(false);
    private long nativeHandle;
    private boolean initialized;

    public WhisperSttEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public synchronized void initialize() throws Exception {
        if (initialized) {
            return;
        }
        AssetUtils.ensureModelPackPresent(context);
        File root = AssetUtils.modelsRoot(context);
        File model = findWhisperModel(new File(root, "stt"));
        if (model == null) {
            throw new IllegalStateException(
                    "Missing Whisper model under model_pack/models/stt/ (e.g. ggml-base-q5_1.bin)");
        }
        nativeHandle = nativeInit(model.getAbsolutePath());
        if (nativeHandle == 0L) {
            throw new IllegalStateException("whisper.cpp init failed for " + model);
        }
        initialized = true;
        Log.i(TAG, "Whisper STT ready: " + model.getName());
    }

    @Override
    public synchronized String transcribe(short[] pcm16mono, int sampleRate, String languageHint)
            throws Exception {
        if (!initialized) {
            initialize();
        }
        cancel.set(false);
        if (pcm16mono == null || pcm16mono.length == 0) {
            return "";
        }
        String lang = languageHint == null ? "auto" : languageHint;
        if (lang.startsWith("en")) {
            lang = "en";
        } else if (lang.startsWith("ja") || lang.startsWith("jp")) {
            lang = "ja";
        }
        String text = nativeTranscribe(nativeHandle, pcm16mono, sampleRate, lang);
        if (cancel.get()) {
            throw new InterruptedException("STT cancelled");
        }
        return text == null ? "" : text.trim();
    }

    @Override
    public void cancel() {
        cancel.set(true);
        if (nativeHandle != 0L) {
            nativeCancel(nativeHandle);
        }
    }

    @Override
    public synchronized void close() {
        cancel.set(true);
        if (nativeHandle != 0L) {
            nativeClose(nativeHandle);
            nativeHandle = 0L;
        }
        initialized = false;
    }

    private static File findWhisperModel(File dir) {
        if (!dir.isDirectory()) {
            return null;
        }
        String[] preferred = {
                "ggml-base-q5_1.bin",
                "ggml-base-q5_0.bin",
                "ggml-base-q5.bin",
                "ggml-base-q8_0.bin",
                "ggml-base.bin",
                "ggml-tiny.bin"
        };
        for (String n : preferred) {
            File f = new File(dir, n);
            if (f.exists() && f.length() > 0) {
                return f;
            }
        }
        File[] files = dir.listFiles((d, name) -> name.startsWith("ggml") || name.endsWith(".bin")
                || name.endsWith(".gguf"));
        if (files != null && files.length > 0) {
            return files[0];
        }
        return null;
    }

    private static native long nativeInit(String modelPath);

    private static native void nativeClose(long handle);

    private static native void nativeCancel(long handle);

    private static native String nativeTranscribe(long handle, short[] pcm, int sampleRate,
                                                   String language);
}
