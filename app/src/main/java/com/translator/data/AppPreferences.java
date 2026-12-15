package com.translator.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persistent offline settings (threads, auto-speak, VAD, OCR hint).
 */
public final class AppPreferences {
    private static final String PREFS = "offline_translator_prefs";

    private static final String KEY_NMT_THREADS = "nmt_threads";
    private static final String KEY_AUTO_SPEAK = "auto_speak";
    private static final String KEY_VAD_THRESHOLD = "vad_threshold";
    private static final String KEY_OCR_LANG_MODE = "ocr_lang_mode";

    public static final String OCR_AUTO = "auto";
    public static final String OCR_ENG = "eng";
    public static final String OCR_JPN = "jpn";
    public static final String OCR_JPN_VERT = "jpn_vert";

    private final SharedPreferences prefs;

    public AppPreferences(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public int getNmtThreads() {
        int v = prefs.getInt(KEY_NMT_THREADS, 4);
        return Math.max(1, Math.min(8, v));
    }

    public void setNmtThreads(int threads) {
        prefs.edit().putInt(KEY_NMT_THREADS, Math.max(1, Math.min(8, threads))).apply();
    }

    public boolean isAutoSpeak() {
        return prefs.getBoolean(KEY_AUTO_SPEAK, false);
    }

    public void setAutoSpeak(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_SPEAK, enabled).apply();
    }

    /** Speech probability threshold for Silero VAD (0.1–0.9). */
    public float getVadThreshold() {
        float v = prefs.getFloat(KEY_VAD_THRESHOLD, 0.5f);
        return Math.max(0.1f, Math.min(0.9f, v));
    }

    public void setVadThreshold(float threshold) {
        prefs.edit().putFloat(KEY_VAD_THRESHOLD, Math.max(0.1f, Math.min(0.9f, threshold))).apply();
    }

    public String getOcrLangMode() {
        String mode = prefs.getString(KEY_OCR_LANG_MODE, OCR_AUTO);
        return mode == null ? OCR_AUTO : mode;
    }

    public void setOcrLangMode(String mode) {
        if (mode == null) {
            mode = OCR_AUTO;
        }
        prefs.edit().putString(KEY_OCR_LANG_MODE, mode).apply();
    }
}
