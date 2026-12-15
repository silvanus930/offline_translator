package com.translator.speech;

public interface VadEngine extends AutoCloseable {
    void initialize() throws Exception;

    /** @return true if the frame is classified as speech */
    boolean isSpeech(float[] frame);

    @Override
    void close();
}
