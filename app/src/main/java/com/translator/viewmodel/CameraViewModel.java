package com.translator.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.translator.TranslatorApp;
import com.translator.data.AppPreferences;
import com.translator.data.Translation;
import com.translator.engine.TranslationEngine;
import com.translator.ocr.OcrEngine;
import com.translator.speech.TtsEngine;

import java.util.concurrent.atomic.AtomicInteger;

public class CameraViewModel extends AndroidViewModel {
    private final TranslatorApp app;
    private final OcrEngine ocr;
    private final TranslationEngine translationEngine;
    private final TtsEngine tts;

    private final MutableLiveData<String> ocrText = new MutableLiveData<>("");
    private final MutableLiveData<String> result = new MutableLiveData<>("");
    private final MutableLiveData<String> status = new MutableLiveData<>("Ready");
    private final MutableLiveData<String> error = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<String> sourceLang = new MutableLiveData<>("en");
    private final MutableLiveData<String> targetLang = new MutableLiveData<>("ja");
    private final AtomicInteger jobId = new AtomicInteger();

    public CameraViewModel(@NonNull Application application) {
        super(application);
        app = (TranslatorApp) application;
        ocr = app.getOcrEngine();
        translationEngine = app.getTranslationEngine();
        tts = app.getTtsEngine();
    }

    public LiveData<String> getOcrText() {
        return ocrText;
    }

    public LiveData<String> getResult() {
        return result;
    }

    public LiveData<String> getStatus() {
        return status;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<Boolean> getBusy() {
        return busy;
    }

    public LiveData<String> getSourceLang() {
        return sourceLang;
    }

    public LiveData<String> getTargetLang() {
        return targetLang;
    }

    public void setSourceLang(String lang) {
        sourceLang.setValue(lang);
    }

    public void setTargetLang(String lang) {
        targetLang.setValue(lang);
    }

    public void swapLanguages() {
        String s = sourceLang.getValue();
        sourceLang.setValue(targetLang.getValue());
        targetLang.setValue(s);
    }

    public void setOcrText(String text) {
        ocrText.setValue(text);
    }

    public void recognize(byte[] jpeg) {
        final int id = jobId.incrementAndGet();
        final String src = sourceLang.getValue();
        busy.setValue(true);
        status.setValue("Recognizing text…");
        error.setValue(null);
        app.getInferenceExecutor().execute(() -> {
            try {
                ocr.initialize();
                String text = ocr.recognize(jpeg, resolveOcrHint(src));
                if (id != jobId.get()) {
                    return;
                }
                ocrText.postValue(text);
                status.postValue("Ready");
            } catch (Exception e) {
                if (id == jobId.get()) {
                    error.postValue(e.getMessage());
                    status.postValue("Error");
                }
            } finally {
                if (id == jobId.get()) {
                    busy.postValue(false);
                }
            }
        });
    }

    public void translateOcr() {
        String text = ocrText.getValue();
        if (text == null || text.trim().isEmpty()) {
            error.setValue("No OCR text");
            return;
        }
        final int id = jobId.incrementAndGet();
        final String src = sourceLang.getValue();
        final String tgt = targetLang.getValue();
        busy.setValue(true);
        status.setValue("Translating…");
        app.getInferenceExecutor().execute(() -> {
            try {
                translationEngine.initialize();
                String out = translationEngine.translate(text, src, tgt);
                if (id != jobId.get()) {
                    return;
                }
                result.postValue(out);
                app.getRepository().save(new Translation(text, out, src, tgt, "camera"));
                if (app.getPreferences().isAutoSpeak() && out != null && !out.isEmpty()) {
                    status.postValue("Speaking…");
                    tts.initialize();
                    tts.speak(out, tgt);
                }
                if (id == jobId.get()) {
                    status.postValue("Ready");
                }
            } catch (Exception e) {
                if (id == jobId.get()) {
                    error.postValue(e.getMessage());
                    status.postValue("Error");
                }
            } finally {
                if (id == jobId.get()) {
                    busy.postValue(false);
                }
            }
        });
    }

    private String resolveOcrHint(String sourceLang) {
        String mode = app.getPreferences().getOcrLangMode();
        if (AppPreferences.OCR_ENG.equals(mode)
                || AppPreferences.OCR_JPN.equals(mode)
                || AppPreferences.OCR_JPN_VERT.equals(mode)) {
            return mode;
        }
        return sourceLang;
    }

    public void speakResult() {
        String text = result.getValue();
        String lang = targetLang.getValue();
        if (text == null || text.isEmpty()) {
            return;
        }
        app.getInferenceExecutor().execute(() -> {
            try {
                tts.initialize();
                tts.speak(text, lang);
            } catch (Exception e) {
                error.postValue(e.getMessage());
            }
        });
    }

    public void cancel() {
        jobId.incrementAndGet();
        ocr.cancel();
        translationEngine.cancel();
        tts.stop();
        busy.setValue(false);
        status.setValue("Ready");
    }
}
