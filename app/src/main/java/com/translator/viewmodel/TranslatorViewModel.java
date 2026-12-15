package com.translator.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.translator.TranslatorApp;
import com.translator.data.Translation;
import com.translator.data.TranslationRepository;
import com.translator.engine.TranslationEngine;
import com.translator.speech.TtsEngine;

import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

public class TranslatorViewModel extends AndroidViewModel {
    private final TranslationEngine engine;
    private final TtsEngine tts;
    private final TranslationRepository repo;
    private final TranslatorApp app;

    private final MutableLiveData<String> result = new MutableLiveData<>("");
    private final MutableLiveData<String> status = new MutableLiveData<>("Ready");
    private final MutableLiveData<String> error = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<String> sourceLang = new MutableLiveData<>("en");
    private final MutableLiveData<String> targetLang = new MutableLiveData<>("ja");

    private final AtomicInteger requestId = new AtomicInteger();
    private Future<?> running;

    public TranslatorViewModel(@NonNull Application application) {
        super(application);
        app = (TranslatorApp) application;
        engine = app.getTranslationEngine();
        tts = app.getTtsEngine();
        repo = app.getRepository();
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
        String t = targetLang.getValue();
        sourceLang.setValue(t);
        targetLang.setValue(s);
    }

    public void translate(String text) {
        cancel();
        error.setValue(null);
        busy.setValue(true);
        status.setValue("Translating…");
        final int id = requestId.incrementAndGet();
        final String src = sourceLang.getValue();
        final String tgt = targetLang.getValue();
        running = app.getInferenceExecutor().submit(() -> {
            try {
                engine.initialize();
                String out = engine.translate(text, src, tgt);
                if (id != requestId.get()) {
                    return;
                }
                result.postValue(out);
                repo.save(new Translation(text, out, src, tgt, "text"));
                if (app.getPreferences().isAutoSpeak() && out != null && !out.isEmpty()) {
                    status.postValue("Speaking…");
                    tts.initialize();
                    tts.speak(out, tgt);
                }
                if (id == requestId.get()) {
                    status.postValue("Ready");
                }
            } catch (InterruptedException e) {
                status.postValue("Cancelled");
            } catch (Exception e) {
                if (id == requestId.get()) {
                    error.postValue(e.getMessage() == null ? e.toString() : e.getMessage());
                    status.postValue("Error");
                }
            } finally {
                if (id == requestId.get()) {
                    busy.postValue(false);
                }
            }
        });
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
                status.postValue("Speaking…");
                tts.speak(text, lang);
                status.postValue("Ready");
            } catch (Exception e) {
                error.postValue(e.getMessage());
            }
        });
    }

    public void cancel() {
        requestId.incrementAndGet();
        engine.cancel();
        tts.stop();
        if (running != null) {
            running.cancel(true);
        }
        busy.setValue(false);
        status.setValue("Ready");
    }

    public void clearOutput() {
        result.setValue("");
        error.setValue(null);
    }
}
