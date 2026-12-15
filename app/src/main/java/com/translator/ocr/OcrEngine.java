package com.translator.ocr;

public interface OcrEngine extends AutoCloseable {
    void initialize() throws Exception;

    String recognize(byte[] imageBytes, String languageHint) throws Exception;

    void cancel();

    @Override
    void close();
}
