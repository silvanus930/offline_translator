package com.translator.speech;

public interface TtsEngine extends AutoCloseable {
    void initialize() throws Exception;

    void speak(String text, String language) throws Exception;

    void stop();

    @Override
    void close();
}
