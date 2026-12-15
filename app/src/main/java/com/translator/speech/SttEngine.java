package com.translator.speech;

public interface SttEngine extends AutoCloseable {
    void initialize() throws Exception;

    String transcribe(short[] pcm16mono, int sampleRate, String languageHint) throws Exception;

    void cancel();

    @Override
    void close();
}
