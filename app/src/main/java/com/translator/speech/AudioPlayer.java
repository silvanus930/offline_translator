package com.translator.speech;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

/**
 * Plays float or PCM16 mono audio via AudioTrack.
 */
public final class AudioPlayer implements AutoCloseable {
    private static final String TAG = "AudioPlayer";
    private AudioTrack track;
    private Thread playThread;

    public synchronized void playFloatPcm(float[] pcm, int sampleRate) {
        stop();
        if (pcm == null || pcm.length == 0) {
            return;
        }
        short[] pcm16 = new short[pcm.length];
        for (int i = 0; i < pcm.length; i++) {
            float v = Math.max(-1f, Math.min(1f, pcm[i]));
            pcm16[i] = (short) (v * 32767f);
        }
        playPcm16(pcm16, sampleRate);
    }

    public synchronized void playPcm16(short[] pcm, int sampleRate) {
        stop();
        int minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setBufferSizeInBytes(Math.max(minBuf, pcm.length * 2))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build();
        track.write(pcm, 0, pcm.length);
        track.play();
        playThread = new Thread(() -> {
            try {
                long durationMs = Math.max(50, (pcm.length * 1000L) / sampleRate + 50);
                Thread.sleep(durationMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                stop();
            }
        }, "audio-player");
        playThread.start();
    }

    public synchronized void stop() {
        if (playThread != null) {
            playThread.interrupt();
            playThread = null;
        }
        if (track != null) {
            try {
                track.pause();
                track.flush();
                track.stop();
            } catch (Exception e) {
                Log.d(TAG, "stop track", e);
            }
            try {
                track.release();
            } catch (Exception ignored) {
            }
            track = null;
        }
    }

    @Override
    public void close() {
        stop();
    }
}
