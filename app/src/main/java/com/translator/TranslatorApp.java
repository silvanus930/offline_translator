package com.translator;

import android.app.Application;

import com.translator.data.AppPreferences;
import com.translator.data.TranslationRepository;
import com.translator.engine.MarianTranslationEngine;
import com.translator.engine.TranslationEngine;
import com.translator.ocr.OcrEngine;
import com.translator.ocr.TesseractOcrEngine;
import com.translator.speech.SherpaTtsEngine;
import com.translator.speech.SileroVadEngine;
import com.translator.speech.SttEngine;
import com.translator.speech.TtsEngine;
import com.translator.speech.VadEngine;
import com.translator.speech.WhisperSttEngine;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Process-wide engines and a shared background executor.
 */
public class TranslatorApp extends Application {
    private AppPreferences preferences;
    private TranslationEngine translationEngine;
    private VadEngine vadEngine;
    private SttEngine sttEngine;
    private TtsEngine ttsEngine;
    private OcrEngine ocrEngine;
    private TranslationRepository repository;
    private ExecutorService inferenceExecutor;

    @Override
    public void onCreate() {
        super.onCreate();
        preferences = new AppPreferences(this);
        inferenceExecutor = Executors.newFixedThreadPool(2);
        translationEngine = new MarianTranslationEngine(this, preferences.getNmtThreads(), 256);
        SileroVadEngine silero = new SileroVadEngine(this);
        silero.setSpeechThreshold(preferences.getVadThreshold());
        vadEngine = silero;
        sttEngine = new WhisperSttEngine(this);
        ttsEngine = new SherpaTtsEngine(this);
        ocrEngine = new TesseractOcrEngine(this);
        repository = new TranslationRepository(this);
    }

    public AppPreferences getPreferences() {
        return preferences;
    }

    public TranslationEngine getTranslationEngine() {
        return translationEngine;
    }

    public VadEngine getVadEngine() {
        return vadEngine;
    }

    public SttEngine getSttEngine() {
        return sttEngine;
    }

    public TtsEngine getTtsEngine() {
        return ttsEngine;
    }

    public OcrEngine getOcrEngine() {
        return ocrEngine;
    }

    public TranslationRepository getRepository() {
        return repository;
    }

    public ExecutorService getInferenceExecutor() {
        return inferenceExecutor;
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        closeQuietly(translationEngine);
        closeQuietly(vadEngine);
        closeQuietly(sttEngine);
        closeQuietly(ttsEngine);
        closeQuietly(ocrEngine);
        if (repository != null) {
            repository.shutdown();
        }
        if (inferenceExecutor != null) {
            inferenceExecutor.shutdownNow();
        }
    }

    private static void closeQuietly(AutoCloseable c) {
        if (c == null) {
            return;
        }
        try {
            c.close();
        } catch (Exception ignored) {
        }
    }
}
