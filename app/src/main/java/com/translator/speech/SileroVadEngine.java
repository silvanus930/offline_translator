package com.translator.speech;

import android.content.Context;
import android.util.Log;

import com.translator.utils.AssetUtils;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * Silero VAD via ONNX Runtime. Expects model_pack/models/vad/silero_vad.onnx on device.
 * Falls back to energy VAD if the ONNX file is missing (still offline).
 */
public final class SileroVadEngine implements VadEngine {
    private static final String TAG = "SileroVadEngine";
    private static final float ENERGY_THRESHOLD = 0.01f;

    private final Context context;
    private OrtEnvironment env;
    private OrtSession session;
    private boolean useEnergyFallback;
    private float[] state;
    private int sampleRate = 16000;
    private volatile float speechThreshold = 0.5f;

    public SileroVadEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Probability threshold for classifying a frame as speech (typical 0.3–0.7). */
    public void setSpeechThreshold(float threshold) {
        speechThreshold = Math.max(0.1f, Math.min(0.9f, threshold));
    }

    public float getSpeechThreshold() {
        return speechThreshold;
    }

    @Override
    public synchronized void initialize() throws Exception {
        if (session != null || useEnergyFallback) {
            return;
        }
        AssetUtils.ensureModelPackPresent(context);
        File root = AssetUtils.modelsRoot(context);
        File model = new File(new File(root, "vad"), "silero_vad.onnx");
        if (!model.exists() || model.length() == 0) {
            Log.w(TAG, "silero_vad.onnx missing — using energy VAD fallback");
            useEnergyFallback = true;
            return;
        }
        env = OrtEnvironment.getEnvironment();
        try (OrtSession.SessionOptions opts = new OrtSession.SessionOptions()) {
            opts.setIntraOpNumThreads(1);
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            session = env.createSession(model.getAbsolutePath(), opts);
        }
        // Silero v4/v5 typically keep internal state; size depends on export.
        state = new float[2 * 1 * 128];
        Log.i(TAG, "Silero VAD loaded");
    }

    @Override
    public synchronized boolean isSpeech(float[] frame) {
        if (useEnergyFallback || session == null) {
            return energySpeech(frame);
        }
        try {
            // Common Silero ONNX inputs: input, sr, state (names vary by export).
            // Adapt feeds to actual graph; this covers the widely used 16k export shape.
            Map<String, OnnxTensor> feeds = new HashMap<>();
            OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(frame),
                    new long[]{1, frame.length});
            feeds.put(prefer(session.getInputNames(), "input"), input);

            OnnxTensor srTensor = null;
            String srName = preferOrNull(session.getInputNames(), "sr");
            if (srName != null) {
                srTensor = OnnxTensor.createTensor(env, new long[]{sampleRate});
                feeds.put(srName, srTensor);
            }
            OnnxTensor stateTensor = null;
            String stateName = preferOrNull(session.getInputNames(), "state");
            if (stateName != null && state != null) {
                stateTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(state),
                        new long[]{2, 1, state.length / 2L});
                feeds.put(stateName, stateTensor);
            }

            try (OrtSession.Result result = session.run(feeds)) {
                String outName = prefer(session.getOutputNames(), "output");
                OnnxTensor out = (OnnxTensor) result.get(outName).get();
                Object val = out.getValue();
                float prob;
                if (val instanceof float[]) {
                    prob = ((float[]) val)[0];
                } else if (val instanceof float[][]) {
                    prob = ((float[][]) val)[0][0];
                } else {
                    prob = energySpeech(frame) ? 1f : 0f;
                }
                String stateOut = preferOrNull(session.getOutputNames(), "stateN");
                if (stateOut == null) {
                    stateOut = preferOrNull(session.getOutputNames(), "state");
                }
                if (stateOut != null && result.get(stateOut).isPresent()) {
                    Object st = ((OnnxTensor) result.get(stateOut).get()).getValue();
                    if (st instanceof float[]) {
                        state = (float[]) st;
                    } else if (st instanceof float[][][]) {
                        float[][][] s3 = (float[][][]) st;
                        int n = 0;
                        float[] flat = new float[s3.length * s3[0].length * s3[0][0].length];
                        for (float[][] a : s3) {
                            for (float[] b : a) {
                                for (float c : b) {
                                    flat[n++] = c;
                                }
                            }
                        }
                        state = flat;
                    }
                }
                return prob >= speechThreshold;
            } finally {
                input.close();
                if (srTensor != null) {
                    srTensor.close();
                }
                if (stateTensor != null) {
                    stateTensor.close();
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "VAD infer failed, energy fallback", e);
            return energySpeech(frame);
        }
    }

    private static boolean energySpeech(float[] frame) {
        if (frame == null || frame.length == 0) {
            return false;
        }
        double sum = 0;
        for (float v : frame) {
            sum += v * v;
        }
        return Math.sqrt(sum / frame.length) >= ENERGY_THRESHOLD;
    }

    private static String prefer(java.util.Set<String> names, String key) {
        if (names.contains(key)) {
            return key;
        }
        for (String n : names) {
            if (n.contains(key)) {
                return n;
            }
        }
        return names.iterator().next();
    }

    private static String preferOrNull(java.util.Set<String> names, String key) {
        if (names.contains(key)) {
            return key;
        }
        for (String n : names) {
            if (n.toLowerCase().contains(key.toLowerCase())) {
                return n;
            }
        }
        return null;
    }

    @Override
    public synchronized void close() {
        if (session != null) {
            try {
                session.close();
            } catch (Exception ignored) {
            }
            session = null;
        }
    }
}
