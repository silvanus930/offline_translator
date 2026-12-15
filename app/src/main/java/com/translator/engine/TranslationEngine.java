package com.translator.engine;

public interface TranslationEngine extends AutoCloseable {
    void initialize() throws Exception;

    String translate(String text, String sourceLanguage, String targetLanguage) throws Exception;

    void cancel();

    @Override
    void close();
}
