package com.translator.engine;

/**
 * Token selection helpers. Beam size 1 = greedy (default).
 * Multi-beam with KV cache reorder can be enabled after greedy matches reference.
 */
public final class BeamSearch {
    private BeamSearch() {
    }

    public static int argmax(float[] logits) {
        return argmax(logits, -1);
    }

    /** Argmax with optional blocked token id (e.g. Marian pad / bad_words). */
    public static int argmax(float[] logits, int blockedId) {
        int best = 0;
        float bestScore = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < logits.length; i++) {
            if (i == blockedId) {
                continue;
            }
            float v = logits[i];
            if (v > bestScore) {
                bestScore = v;
                best = i;
            }
        }
        return best;
    }

    public static int selectNext(float[][][] logits, int beamSize) {
        return selectNext(logits, beamSize, -1);
    }

    public static int selectNext(float[][][] logits, int beamSize, int blockedId) {
        // logits: [batch=1][seq][vocab] — use last time step
        float[][] seq = logits[0];
        float[] last = seq[seq.length - 1];
        if (beamSize <= 1) {
            return argmax(last, blockedId);
        }
        // Placeholder: still greedy until beam+cache reorder is validated.
        return argmax(last, blockedId);
    }
}
