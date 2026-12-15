package com.translator.engine;

import java.util.LinkedHashMap;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;

/**
 * Holds decoder past/present key-value tensors between decoding steps.
 */
public final class KVCache implements AutoCloseable {
    private final Map<String, OnnxTensor> tensors = new LinkedHashMap<>();

    public void put(String name, OnnxTensor tensor) {
        OnnxTensor prev = tensors.put(name, tensor);
        if (prev != null && prev != tensor) {
            prev.close();
        }
    }

    public OnnxTensor get(String name) {
        return tensors.get(name);
    }

    public Map<String, OnnxTensor> asMap() {
        return tensors;
    }

    public boolean isEmpty() {
        return tensors.isEmpty();
    }

    public void clear() {
        for (OnnxTensor t : tensors.values()) {
            if (t != null) {
                t.close();
            }
        }
        tensors.clear();
    }

    /**
     * Replace cache from Ort session outputs whose names start with present / past.
     */
    public void replaceFromOutputs(Map<String, OnnxValue> outputs, String presentPrefix,
                                   String pastPrefix) throws Exception {
        clear();
        for (Map.Entry<String, OnnxValue> e : outputs.entrySet()) {
            String name = e.getKey();
            if (!(e.getValue() instanceof OnnxTensor)) {
                continue;
            }
            OnnxTensor tensor = (OnnxTensor) e.getValue();
            String cacheName = name;
            if (name.startsWith(presentPrefix)) {
                cacheName = pastPrefix + name.substring(presentPrefix.length());
            }
            // Take ownership: duplicate reference by keeping tensor open; close result set carefully.
            put(cacheName, tensor);
        }
    }

    @Override
    public void close() {
        clear();
    }
}
