package com.translator.engine;

import android.content.Context;
import android.util.Log;

import com.translator.tokenizer.MarianTokenizer;
import com.translator.utils.AssetUtils;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * Copies assets, creates Ort sessions, lazy-loads one direction at a time if needed.
 */
public final class ModelManager implements AutoCloseable {
    private static final String TAG = "ModelManager";

    public static final String DIR_EN_JA = "en-ja";
    public static final String DIR_JA_EN = "ja-en";

    private final Context appContext;
    private final OrtEnvironment env;
    private final AtomicBoolean cancelFlag;
    private volatile int intraThreads;
    private final int maxNewTokens;

    private MarianModel enJa;
    private MarianModel jaEn;
    private File modelsRoot;
    private boolean assetsReady;

    public ModelManager(Context context, AtomicBoolean cancelFlag, int intraThreads, int maxNewTokens) {
        this.appContext = context.getApplicationContext();
        this.env = OrtEnvironment.getEnvironment();
        this.cancelFlag = cancelFlag;
        this.intraThreads = intraThreads;
        this.maxNewTokens = maxNewTokens;
    }

    public synchronized void prepareAssets() throws Exception {
        if (assetsReady) {
            return;
        }
        AssetUtils.ensureModelPackPresent(appContext);
        modelsRoot = AssetUtils.modelsRoot(appContext);
        assetsReady = true;
        Log.i(TAG, "Model pack ready under " + modelsRoot.getAbsolutePath());
    }

    public synchronized MarianModel getModel(String sourceLang, String targetLang) throws Exception {
        prepareAssets();
        String key = directionKey(sourceLang, targetLang);
        if (DIR_EN_JA.equals(key)) {
            if (enJa == null) {
                // Optionally unload other direction under memory pressure.
                enJa = loadDirection(DIR_EN_JA);
            }
            return enJa;
        }
        if (DIR_JA_EN.equals(key)) {
            if (jaEn == null) {
                jaEn = loadDirection(DIR_JA_EN);
            }
            return jaEn;
        }
        throw new IllegalArgumentException("Unsupported direction: " + sourceLang + " -> " + targetLang);
    }

    public synchronized void unloadAll() {
        if (enJa != null) {
            enJa.close();
            enJa = null;
        }
        if (jaEn != null) {
            jaEn.close();
            jaEn = null;
        }
    }

    public int getIntraThreads() {
        return intraThreads;
    }

    /** Unloads loaded models so the next load uses the new thread count. */
    public synchronized void setIntraThreads(int threads) {
        int next = Math.max(1, Math.min(8, threads));
        if (next == intraThreads) {
            return;
        }
        unloadAll();
        intraThreads = next;
        Log.i(TAG, "NMT intra-op threads set to " + intraThreads);
    }

    public File getModelsRoot() {
        return modelsRoot;
    }

    private MarianModel loadDirection(String dirName) throws Exception {
        File dir = new File(modelsRoot, dirName);
        if (!dir.isDirectory()) {
            throw new IllegalStateException("Missing model directory: " + dir.getAbsolutePath()
                    + " — place exported ONNX + tokenizer files under model_pack/models/" + dirName);
        }
        File encoderFile = requireModel(dir, "encoder_model.onnx", "encoder.onnx");
        File decoderFile = requireModel(dir, "decoder_model.onnx", "decoder.onnx");
        File decoderPastFile = requireModel(dir, "decoder_with_past_model.onnx",
                "decoder_with_past.onnx", "decoder_model_merged.onnx");

        MarianTokenizer tokenizer = new MarianTokenizer(dir, MarianTokenizer.loadConfig(dir));
        OrtSession encSession = MarianModel.createSession(env, encoderFile, intraThreads);
        OrtSession decInitSession = MarianModel.createSession(env, decoderFile, intraThreads);
        OrtSession decPastSession = MarianModel.createSession(env, decoderPastFile, intraThreads);

        OnnxEncoder encoder = new OnnxEncoder(env, encSession);
        OnnxDecoder decoderInit = new OnnxDecoder(env, decInitSession, false);
        OnnxDecoder decoderPast = new OnnxDecoder(env, decPastSession, true);

        Log.i(TAG, "Loaded Marian direction " + dirName);
        return new MarianModel(dirName, tokenizer, encoder, decoderInit, decoderPast,
                maxNewTokens, cancelFlag);
    }

    private static File requireModel(File dir, String... names) {
        for (String n : names) {
            File f = new File(dir, n);
            if (f.exists() && f.isFile() && f.length() > 0) {
                return f;
            }
        }
        throw new IllegalStateException("Missing ONNX model in " + dir + " expected one of: "
                + String.join(", ", names));
    }

    public static String directionKey(String sourceLang, String targetLang) {
        String s = normalizeLang(sourceLang);
        String t = normalizeLang(targetLang);
        if ("en".equals(s) && "ja".equals(t)) {
            return DIR_EN_JA;
        }
        if ("ja".equals(s) && "en".equals(t)) {
            return DIR_JA_EN;
        }
        throw new IllegalArgumentException("Only en<->ja supported");
    }

    public static String normalizeLang(String lang) {
        if (lang == null) {
            return "";
        }
        String l = lang.trim().toLowerCase();
        if (l.startsWith("en")) {
            return "en";
        }
        if (l.startsWith("ja") || l.startsWith("jp")) {
            return "ja";
        }
        return l;
    }

    @Override
    public synchronized void close() {
        unloadAll();
    }
}
