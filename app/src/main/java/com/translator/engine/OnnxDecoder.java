package com.translator.engine;

import java.nio.LongBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * Marian decoder (initial and with-past). Adapts to Optimum-style graph signatures.
 */
public final class OnnxDecoder implements AutoCloseable {
    private final OrtEnvironment env;
    private final OrtSession session;
    private final boolean withPast;
    private final String inputIdsName;
    private final String encoderHiddenName;
    private final String encoderMaskName;
    private final String logitsName;

    public OnnxDecoder(OrtEnvironment env, OrtSession session, boolean withPast) {
        this.env = env;
        this.session = session;
        this.withPast = withPast;
        this.inputIdsName = preferName(session.getInputNames(), "input_ids");
        this.encoderHiddenName = preferName(session.getInputNames(), "encoder_hidden_states");
        this.encoderMaskName = preferNameOrNull(session.getInputNames(), "encoder_attention_mask");
        this.logitsName = preferName(session.getOutputNames(), "logits");
    }

    public static final class DecoderStepResult implements AutoCloseable {
        public final float[][][] logits; // [batch][seq][vocab]
        private Map<String, OnnxTensor> presentKeyValues;

        DecoderStepResult(float[][][] logits, Map<String, OnnxTensor> present) {
            this.logits = logits;
            this.presentKeyValues = present;
        }

        /** Transfers ownership of present KV tensors to the caller. */
        public Map<String, OnnxTensor> takePresentKeyValues() {
            Map<String, OnnxTensor> out = presentKeyValues;
            presentKeyValues = null;
            return out;
        }

        @Override
        public void close() {
            if (presentKeyValues != null) {
                for (OnnxTensor t : presentKeyValues.values()) {
                    if (t != null) {
                        t.close();
                    }
                }
                presentKeyValues.clear();
                presentKeyValues = null;
            }
        }
    }

    public DecoderStepResult runInitial(long[] decoderInputIds,
                                        OnnxTensor encoderHidden,
                                        OnnxTensor encoderMask) throws Exception {
        return run(decoderInputIds, encoderHidden, encoderMask, null);
    }

    public DecoderStepResult runWithPast(long[] decoderInputIds,
                                         OnnxTensor encoderHidden,
                                         OnnxTensor encoderMask,
                                         Map<String, OnnxTensor> past) throws Exception {
        return run(decoderInputIds, encoderHidden, encoderMask, past);
    }

    private DecoderStepResult run(long[] decoderInputIds,
                                  OnnxTensor encoderHidden,
                                  OnnxTensor encoderMask,
                                  Map<String, OnnxTensor> past) throws Exception {
        long seq = decoderInputIds.length;
        long[] shape = new long[]{1, seq};
        OnnxTensor idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(decoderInputIds), shape);
        Map<String, OnnxTensor> feeds = new HashMap<>();
        feeds.put(inputIdsName, idsTensor);
        feeds.put(encoderHiddenName, encoderHidden);
        if (encoderMaskName != null && encoderMask != null) {
            feeds.put(encoderMaskName, encoderMask);
        }
        if (past != null) {
            for (Map.Entry<String, OnnxTensor> e : past.entrySet()) {
                feeds.put(e.getKey(), e.getValue());
            }
        } else if (withPast) {
            // Some graphs require empty past even on first step — rare; initial decoder used instead.
        }

        // Also feed decoder attention mask if present.
        String decMask = preferNameOrNull(session.getInputNames(), "attention_mask");
        OnnxTensor decMaskTensor = null;
        if (decMask != null && !decMask.equals(encoderMaskName)) {
            long[] mask = new long[(int) seq];
            for (int i = 0; i < seq; i++) {
                mask[i] = 1L;
            }
            decMaskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape);
            feeds.put(decMask, decMaskTensor);
        }

        try {
            OrtSession.Result result = session.run(feeds);
            OnnxTensor logitsTensor = (OnnxTensor) result.get(logitsName)
                    .orElseThrow(() -> new IllegalStateException("Missing logits"));
            Object logitsValue = logitsTensor.getValue();
            float[][][] logits = to3dFloat(logitsValue);

            Map<String, OnnxTensor> present = new HashMap<>();
            for (Map.Entry<String, OnnxValue> e : result) {
                String name = e.getKey();
                if (name.equals(logitsName)) {
                    continue;
                }
                OnnxValue ov = e.getValue();
                if (ov instanceof OnnxTensor) {
                    OnnxTensor src = (OnnxTensor) ov;
                    OnnxTensor owned = OnnxTensor.createTensor(env, src.getValue());
                    present.put(toPastName(name), owned);
                }
            }
            result.close();
            return new DecoderStepResult(logits, present);
        } finally {
            idsTensor.close();
            if (decMaskTensor != null) {
                decMaskTensor.close();
            }
        }
    }

    public boolean isWithPast() {
        return withPast;
    }

    public Set<String> inputNames() {
        return session.getInputNames();
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (Exception ignored) {
        }
    }

    private static String toPastName(String presentName) {
        if (presentName.startsWith("present.")) {
            return "past_key_values." + presentName.substring("present.".length());
        }
        if (presentName.contains("present")) {
            return presentName.replace("present", "past_key_values");
        }
        return presentName;
    }

    private static float[][][] to3dFloat(Object value) {
        if (value instanceof float[][][]) {
            return (float[][][]) value;
        }
        if (value instanceof float[][]) {
            float[][] two = (float[][]) value;
            return new float[][][]{two};
        }
        throw new IllegalStateException("Unexpected logits rank: " + value.getClass());
    }

    private static String preferName(Set<String> names, String preferred) {
        if (names.contains(preferred)) {
            return preferred;
        }
        for (String n : names) {
            if (n.endsWith(preferred) || n.contains(preferred)) {
                return n;
            }
        }
        throw new IllegalStateException("Missing ONNX name containing " + preferred + " in " + names);
    }

    private static String preferNameOrNull(Set<String> names, String preferred) {
        if (names.contains(preferred)) {
            return preferred;
        }
        for (String n : names) {
            if (n.contains(preferred)) {
                return n;
            }
        }
        return null;
    }
}
