package com.translator.engine;

import android.content.Context;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Production TranslationEngine: sentence-split long inputs, cancel between chunks.
 */
public final class MarianTranslationEngine implements TranslationEngine {
    private static final String TAG = "MarianTranslationEngine";
    private static final Pattern SENTENCE_SPLIT =
            Pattern.compile("(?<=[。．！？!?\\.])\\s+|(?<=[\\n])");

    private final ModelManager modelManager;
    private final AtomicBoolean cancelFlag = new AtomicBoolean(false);
    private volatile boolean initialized;

    public MarianTranslationEngine(Context context) {
        this(context, 4, 256);
    }

    public MarianTranslationEngine(Context context, int intraThreads, int maxNewTokens) {
        this.modelManager = new ModelManager(context, cancelFlag, intraThreads, maxNewTokens);
    }

    public ModelManager getModelManager() {
        return modelManager;
    }

    /** Apply Settings thread change; models reload lazily with the new count. */
    public void applyIntraThreads(int threads) {
        modelManager.setIntraThreads(threads);
    }

    @Override
    public synchronized void initialize() throws Exception {
        if (initialized) {
            return;
        }
        modelManager.prepareAssets();
        initialized = true;
        Log.i(TAG, "Translation engine initialized (models load lazily per direction)");
    }

    @Override
    public String translate(String text, String sourceLanguage, String targetLanguage)
            throws Exception {
        if (!initialized) {
            initialize();
        }
        cancelFlag.set(false);
        if (text == null || text.trim().isEmpty()) {
            return "";
        }

        MarianModel model = modelManager.getModel(sourceLanguage, targetLanguage);
        List<String> parts = splitSentences(text.trim());
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (cancelFlag.get()) {
                throw new InterruptedException("Cancelled");
            }
            String part = parts.get(i).trim();
            if (part.isEmpty()) {
                continue;
            }
            String translated = model.translate(part);
            if (out.length() > 0) {
                out.append(needsSpace(sourceLanguage) ? " " : "");
            }
            out.append(translated);
        }
        return out.toString().trim();
    }

    @Override
    public void cancel() {
        cancelFlag.set(true);
    }

    @Override
    public synchronized void close() {
        cancelFlag.set(true);
        modelManager.close();
        initialized = false;
    }

    private static boolean needsSpace(String sourceLanguage) {
        return "en".equals(ModelManager.normalizeLang(sourceLanguage));
    }

    static List<String> splitSentences(String text) {
        List<String> parts = new ArrayList<>();
        // Soft limit: if very long without punctuation, chunk by length.
        final int hardMax = 400;
        if (text.length() <= hardMax) {
            Matcher m = SENTENCE_SPLIT.matcher(text);
            int last = 0;
            while (m.find()) {
                String chunk = text.substring(last, m.end()).trim();
                if (!chunk.isEmpty()) {
                    parts.add(chunk);
                }
                last = m.end();
            }
            if (last < text.length()) {
                String tail = text.substring(last).trim();
                if (!tail.isEmpty()) {
                    parts.add(tail);
                }
            }
            if (parts.isEmpty()) {
                parts.add(text);
            }
            return parts;
        }

        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + hardMax);
            if (end < text.length()) {
                int breakAt = Math.max(text.lastIndexOf('。', end),
                        Math.max(text.lastIndexOf('.', end), text.lastIndexOf('\n', end)));
                if (breakAt > start + 40) {
                    end = breakAt + 1;
                }
            }
            String chunk = text.substring(start, end).trim();
            if (!chunk.isEmpty()) {
                parts.add(chunk);
            }
            start = end;
        }
        return parts;
    }
}
