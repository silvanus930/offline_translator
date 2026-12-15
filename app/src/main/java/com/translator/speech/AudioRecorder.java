package com.translator.speech;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 16 kHz mono PCM16 capture with optional VAD-based segmentation.
 */
public final class AudioRecorder {
    private static final String TAG = "AudioRecorder";
    public static final int SAMPLE_RATE = 16000;
    private static final int FRAME_SAMPLES = 512;

    public interface Listener {
        void onVadState(boolean speech);

        void onUtterance(short[] pcm);

        void onError(Exception e);
    }

    private final VadEngine vad;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread worker;

    public AudioRecorder(VadEngine vad) {
        this.vad = vad;
    }

    public void start(Listener listener) {
        if (running.getAndSet(true)) {
            return;
        }
        worker = new Thread(() -> captureLoop(listener), "audio-recorder");
        worker.start();
    }

    public void stop() {
        running.set(false);
        if (worker != null) {
            try {
                worker.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            worker = null;
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    private void captureLoop(Listener listener) {
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuf <= 0) {
            listener.onError(new IllegalStateException("AudioRecord buffer size invalid"));
            running.set(false);
            return;
        }
        AudioRecord record = null;
        try {
            record = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, FRAME_SAMPLES * 4));
            if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IllegalStateException("AudioRecord not initialized");
            }
            vad.initialize();
            record.startRecording();

            short[] buf = new short[FRAME_SAMPLES];
            List<Short> utterance = new ArrayList<>();
            boolean inSpeech = false;
            int silenceFrames = 0;
            final int endSilenceFrames = 15; // ~480ms at 512/16k

            while (running.get()) {
                int n = record.read(buf, 0, buf.length);
                if (n <= 0) {
                    continue;
                }
                float[] frame = new float[n];
                for (int i = 0; i < n; i++) {
                    frame[i] = buf[i] / 32768.0f;
                }
                boolean speech = vad.isSpeech(frame);
                listener.onVadState(speech);

                if (speech) {
                    inSpeech = true;
                    silenceFrames = 0;
                    for (int i = 0; i < n; i++) {
                        utterance.add(buf[i]);
                    }
                } else if (inSpeech) {
                    silenceFrames++;
                    for (int i = 0; i < n; i++) {
                        utterance.add(buf[i]);
                    }
                    if (silenceFrames >= endSilenceFrames) {
                        emit(utterance, listener);
                        utterance.clear();
                        inSpeech = false;
                        silenceFrames = 0;
                    }
                }
            }

            if (!utterance.isEmpty()) {
                emit(utterance, listener);
            }
        } catch (Exception e) {
            Log.e(TAG, "capture failed", e);
            listener.onError(e);
        } finally {
            if (record != null) {
                try {
                    record.stop();
                } catch (Exception ignored) {
                }
                record.release();
            }
            running.set(false);
        }
    }

    private static void emit(List<Short> utterance, Listener listener) {
        if (utterance.size() < SAMPLE_RATE / 5) {
            return; // ignore <200ms
        }
        short[] pcm = new short[utterance.size()];
        for (int i = 0; i < utterance.size(); i++) {
            pcm[i] = utterance.get(i);
        }
        listener.onUtterance(pcm);
    }
}
