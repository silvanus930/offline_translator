package com.translator.speech;

import android.content.Context;
import android.util.Log;

import com.translator.utils.AssetUtils;

import java.io.File;

/**
 * Sherpa-ONNX offline TTS via JNI. Speaks by synthesizing PCM and playing through AudioPlayer.
 */
public final class SherpaTtsEngine implements TtsEngine {
    private static final String TAG = "SherpaTtsEngine";

    static {
        System.loadLibrary("offline_translator");
    }

    private final Context context;
    private final AudioPlayer player = new AudioPlayer();
    private long nativeHandleEn;
    private long nativeHandleJa;
    private boolean initialized;

    public SherpaTtsEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public synchronized void initialize() throws Exception {
        if (initialized) {
            return;
        }
        AssetUtils.ensureModelPackPresent(context);
        File root = AssetUtils.modelsRoot(context);
        File enDir = new File(new File(root, "tts"), "en");
        File jaDir = new File(new File(root, "tts"), "ja");
        if (!hasTtsFiles(enDir) || !hasTtsFiles(jaDir)) {
            throw new IllegalStateException(
                    "Missing Sherpa-ONNX TTS voices under model_pack/models/tts/en and .../ja");
        }
        nativeHandleEn = nativeInit(enDir.getAbsolutePath());
        nativeHandleJa = nativeInit(jaDir.getAbsolutePath());
        if (nativeHandleEn == 0L || nativeHandleJa == 0L) {
            throw new IllegalStateException("Sherpa TTS init failed");
        }
        initialized = true;
        Log.i(TAG, "Sherpa TTS ready");
    }

    @Override
    public synchronized void speak(String text, String language) throws Exception {
        if (!initialized) {
            initialize();
        }
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        stop();
        boolean ja = language != null && (language.startsWith("ja") || language.startsWith("jp"));
        long handle = ja ? nativeHandleJa : nativeHandleEn;
        float[] pcm = nativeSynthesize(handle, text);
        if (pcm == null || pcm.length == 0) {
            return;
        }
        int sampleRate = nativeSampleRate(handle);
        player.playFloatPcm(pcm, sampleRate);
    }

    @Override
    public void stop() {
        player.stop();
        if (nativeHandleEn != 0L) {
            nativeStop(nativeHandleEn);
        }
        if (nativeHandleJa != 0L) {
            nativeStop(nativeHandleJa);
        }
    }

    @Override
    public synchronized void close() {
        stop();
        if (nativeHandleEn != 0L) {
            nativeClose(nativeHandleEn);
            nativeHandleEn = 0L;
        }
        if (nativeHandleJa != 0L) {
            nativeClose(nativeHandleJa);
            nativeHandleJa = 0L;
        }
        player.close();
        initialized = false;
    }

    private static boolean hasTtsFiles(File dir) {
        if (!dir.isDirectory()) {
            return false;
        }
        File tokens = new File(dir, "tokens.txt");
        if (!tokens.exists() || tokens.length() == 0) {
            return false;
        }
        File model = new File(dir, "model.onnx");
        if (model.exists() && model.length() > 0) {
            return true;
        }
        File[] onnx = dir.listFiles((d, name) -> name.endsWith(".onnx"));
        return onnx != null && onnx.length > 0;
    }

    private static native long nativeInit(String modelDir);

    private static native void nativeClose(long handle);

    private static native void nativeStop(long handle);

    private static native float[] nativeSynthesize(long handle, String text);

    private static native int nativeSampleRate(long handle);
}
