package com.translator.engine;

import java.nio.LongBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * Runs Marian encoder ONNX graph once per input sequence.
 */
public final class OnnxEncoder implements AutoCloseable {
    private final OrtEnvironment env;
    private final OrtSession session;
    private final String inputIdsName;
    private final String attentionMaskName;
    private final String hiddenStatesName;

    public OnnxEncoder(OrtEnvironment env, OrtSession session) {
        this.env = env;
        this.session = session;
        this.inputIdsName = preferName(session.getInputNames(), "input_ids");
        this.attentionMaskName = preferNameOrNull(session.getInputNames(), "attention_mask");
        this.hiddenStatesName = preferName(session.getOutputNames(), "last_hidden_state");
    }

    public static final class EncoderOutput implements AutoCloseable {
        public final OnnxTensor lastHiddenState;
        public final OnnxTensor attentionMask;
        public final long sequenceLength;

        EncoderOutput(OnnxTensor hidden, OnnxTensor mask, long seqLen) {
            this.lastHiddenState = hidden;
            this.attentionMask = mask;
            this.sequenceLength = seqLen;
        }

        @Override
        public void close() {
            if (lastHiddenState != null) {
                lastHiddenState.close();
            }
            if (attentionMask != null) {
                attentionMask.close();
            }
        }
    }

    public EncoderOutput encode(long[] inputIds) throws Exception {
        long seq = inputIds.length;
        long[] shape = new long[]{1, seq};
        long[] mask = new long[(int) seq];
        for (int i = 0; i < seq; i++) {
            mask[i] = 1L;
        }

        OnnxTensor idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(inputIds), shape);
        OnnxTensor maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape);
        try {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            inputs.put(inputIdsName, idsTensor);
            if (attentionMaskName != null) {
                inputs.put(attentionMaskName, maskTensor);
            }
            try (OrtSession.Result result = session.run(inputs)) {
                OnnxTensor hidden = (OnnxTensor) result.get(hiddenStatesName)
                        .orElseThrow(() -> new IllegalStateException("Missing encoder hidden states"));
                Object value = hidden.getValue();
                OnnxTensor ownedHidden = OnnxTensor.createTensor(env, value);
                OnnxTensor ownedMask = OnnxTensor.createTensor(env, LongBuffer.wrap(mask.clone()), shape);
                return new EncoderOutput(ownedHidden, ownedMask, seq);
            }
        } finally {
            idsTensor.close();
            maskTensor.close();
        }
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (Exception ignored) {
        }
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
        if (names.isEmpty()) {
            throw new IllegalStateException("ONNX graph has no names for " + preferred);
        }
        return names.iterator().next();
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
