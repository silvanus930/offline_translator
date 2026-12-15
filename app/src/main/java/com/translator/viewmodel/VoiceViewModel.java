package com.translator.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.translator.TranslatorApp;
import com.translator.data.Translation;
import com.translator.engine.TranslationEngine;
import com.translator.speech.AudioRecorder;
import com.translator.speech.SttEngine;
import com.translator.speech.TtsEngine;
import com.translator.speech.VadEngine;

import java.util.concurrent.atomic.AtomicInteger;

public class VoiceViewModel extends AndroidViewModel {
    private final TranslatorApp app;
    private final TranslationEngine translationEngine;
    private final SttEngine stt;
    private final TtsEngine tts;
    private final VadEngine vad;
    private AudioRecorder recorder;

    private final MutableLiveData<String> transcript = new MutableLiveData<>("");
    private final MutableLiveData<String> result = new MutableLiveData<>("");
    private final MutableLiveData<String> status = new MutableLiveData<>("Ready");
    private final MutableLiveData<String> vadState = new MutableLiveData<>("VAD: idle");
    private final MutableLiveData<String> error = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<String> sourceLang = new MutableLiveData<>("en");
    private final MutableLiveData<String> targetLang = new MutableLiveData<>("ja");
    private final AtomicInteger jobId = new AtomicInteger();

    public VoiceViewModel(@NonNull Application application) {
        super(application);
        app = (TranslatorApp) application;
        translationEngine = app.getTranslationEngine();
        stt = app.getSttEngine();
        tts = app.getTtsEngine();
        vad = app.getVadEngine();
    }

    public LiveData<String> getTranscript() {
        return transcript;
    }

    public LiveData<String> getResult() {
        return result;
    }

    public LiveData<String> getStatus() {
        return status;
    }

    public LiveData<String> getVadState() {
        return vadState;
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

    public void startRecording() {
        stopRecording();
        error.setValue(null);
        status.setValue("Listening…");
        recorder = new AudioRecorder(vad);
        recorder.start(new AudioRecorder.Listener() {
            @Override
            public void onVadState(boolean speech) {
                vadState.postValue(speech ? "VAD: speech" : "VAD: silence");
            }

            @Override
            public void onUtterance(short[] pcm) {
                processUtterance(pcm);
            }

            @Override
            public void onError(Exception e) {
                error.postValue(e.getMessage());
                status.postValue("Error");
            }
        });
    }

    public void stopRecording() {
        if (recorder != null) {
            recorder.stop();
            recorder = null;
        }
        vadState.setValue("VAD: idle");
        if (Boolean.TRUE.equals(busy.getValue())) {
            // keep busy until pipeline finishes
        } else {
            status.setValue("Ready");
        }
    }

    private void processUtterance(short[] pcm) {
        final int id = jobId.incrementAndGet();
        final String src = sourceLang.getValue();
        final String tgt = targetLang.getValue();
        busy.postValue(true);
        status.postValue("Transcribing…");
        app.getInferenceExecutor().execute(() -> {
            try {
                stt.initialize();
                String text = stt.transcribe(pcm, AudioRecorder.SAMPLE_RATE, src);
                if (id != jobId.get()) {
                    return;
                }
                transcript.postValue(text);
                status.postValue("Translating…");
                translationEngine.initialize();
                String out = translationEngine.translate(text, src, tgt);
                if (id != jobId.get()) {
                    return;
                }
                result.postValue(out);
                app.getRepository().save(new Translation(text, out, src, tgt, "voice"));
                if (app.getPreferences().isAutoSpeak() && out != null && !out.isEmpty()) {
                    status.postValue("Speaking…");
                    tts.initialize();
                    tts.speak(out, tgt);
                }
                if (id == jobId.get()) {
                    status.postValue("Ready");
                }
            } catch (InterruptedException e) {
                status.postValue("Cancelled");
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
        stopRecording();
        stt.cancel();
        translationEngine.cancel();
        tts.stop();
        busy.setValue(false);
        status.setValue("Ready");
    }

    @Override
    protected void onCleared() {
        cancel();
        super.onCleared();
    }
}
