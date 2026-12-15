package com.translator.tokenizer;

/**
 * JNI wrapper around SentencePieceProcessor.
 * Native library: liboffline_translator.so (see cpp/CMakeLists.txt).
 */
public final class SentencePiece implements AutoCloseable {
    static {
        System.loadLibrary("offline_translator");
    }

    private long nativeHandle;
    private boolean closed;

    public SentencePiece(String modelPath) {
        nativeHandle = nativeLoad(modelPath);
        if (nativeHandle == 0L) {
            throw new IllegalStateException("Failed to load SentencePiece model: " + modelPath);
        }
    }

    public synchronized int[] encode(String text) {
        ensureOpen();
        return nativeEncode(nativeHandle, text == null ? "" : text);
    }

    public synchronized String decode(int[] ids) {
        ensureOpen();
        return nativeDecode(nativeHandle, ids == null ? new int[0] : ids);
    }

    public synchronized String[] encodeAsPieces(String text) {
        ensureOpen();
        return nativeEncodePieces(nativeHandle, text == null ? "" : text);
    }

    @Override
    public synchronized void close() {
        if (!closed && nativeHandle != 0L) {
            nativeClose(nativeHandle);
            nativeHandle = 0L;
            closed = true;
        }
    }

    private void ensureOpen() {
        if (closed || nativeHandle == 0L) {
            throw new IllegalStateException("SentencePiece closed");
        }
    }

    private static native long nativeLoad(String modelPath);

    private static native void nativeClose(long handle);

    private static native int[] nativeEncode(long handle, String text);

    private static native String nativeDecode(long handle, int[] ids);

    private static native String[] nativeEncodePieces(long handle, String text);
}
