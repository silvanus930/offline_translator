package com.translator.engine;

import com.translator.tokenizer.MarianTokenizer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * One translation direction: tokenizer + encoder + initial decoder + cached decoder.
 */
public final class MarianModel implements AutoCloseable {
    private final String directionKey;
    private final MarianTokenizer tokenizer;
    private final OnnxEncoder encoder;
    private final OnnxDecoder decoderInit;
    private final OnnxDecoder decoderPast;
    private final int maxNewTokens;
    private final AtomicBoolean cancelFlag;

    public MarianModel(String directionKey,
                       MarianTokenizer tokenizer,
                       OnnxEncoder encoder,
                       OnnxDecoder decoderInit,
                       OnnxDecoder decoderPast,
                       int maxNewTokens,
                       AtomicBoolean cancelFlag) {
        this.directionKey = directionKey;
        this.tokenizer = tokenizer;
        this.encoder = encoder;
        this.decoderInit = decoderInit;
        this.decoderPast = decoderPast;
        this.maxNewTokens = maxNewTokens;
        this.cancelFlag = cancelFlag;
    }

    public String getDirectionKey() {
        return directionKey;
    }

    public String translate(String text) throws Exception {
        if (text == null || text.trim().isEmpty()) {
            return "";
        }
        cancelFlag.set(false);

        int[] sourceIds = tokenizer.encodeSource(text);
        long[] encoderIds = toLong(sourceIds);

        try (OnnxEncoder.EncoderOutput enc = encoder.encode(encoderIds)) {
            List<Integer> generated = new ArrayList<>();
            long startId = tokenizer.getDecoderStartTokenId();
            long[] decIds = new long[]{startId};

            OnnxDecoder.DecoderStepResult step =
                    decoderInit.runInitial(decIds, enc.lastHiddenState, enc.attentionMask);
            Map<String, OnnxTensor> past = null;
            try {
                int next = BeamSearch.selectNext(step.logits, 1, tokenizer.getPadTokenId());
                if (next == tokenizer.getEosTokenId()) {
                    return "";
                }
                generated.add(next);
                past = step.takePresentKeyValues();
            } finally {
                step.close();
            }

            for (int t = 1; t < maxNewTokens; t++) {
                if (cancelFlag.get()) {
                    throw new InterruptedException("Translation cancelled");
                }
                decIds = new long[]{generated.get(generated.size() - 1)};
                OnnxDecoder.DecoderStepResult cached =
                        decoderPast.runWithPast(decIds, enc.lastHiddenState, enc.attentionMask, past);
                try {
                    if (past != null) {
                        for (OnnxTensor tensor : past.values()) {
                            tensor.close();
                        }
                        past.clear();
                    }
                    int next = BeamSearch.selectNext(cached.logits, 1, tokenizer.getPadTokenId());
                    past = cached.takePresentKeyValues();
                    if (next == tokenizer.getEosTokenId()) {
                        break;
                    }
                    generated.add(next);
                } finally {
                    cached.close();
                }
            }

            if (past != null) {
                for (OnnxTensor tensor : past.values()) {
                    tensor.close();
                }
                past.clear();
            }

            int[] out = new int[generated.size()];
            for (int i = 0; i < generated.size(); i++) {
                out[i] = generated.get(i);
            }
            return tokenizer.decodeTargetViaSpm(out);
        }
    }

    @Override
    public void close() {
        try {
            tokenizer.close();
        } catch (Exception ignored) {
        }
        try {
            encoder.close();
        } catch (Exception ignored) {
        }
        try {
            decoderInit.close();
        } catch (Exception ignored) {
        }
        try {
            decoderPast.close();
        } catch (Exception ignored) {
        }
    }

    private static long[] toLong(int[] ids) {
        long[] out = new long[ids.length];
        for (int i = 0; i < ids.length; i++) {
            out[i] = ids[i];
        }
        return out;
    }

    public static OrtSession createSession(OrtEnvironment env, File modelFile, int intraThreads)
            throws Exception {
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(intraThreads);
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            return env.createSession(modelFile.getAbsolutePath(), options);
        }
    }
}
