package com.translator.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.button.MaterialButton;
import com.translator.TranslatorApp;
import com.translator.data.AppPreferences;
import com.translator.engine.MarianTranslationEngine;
import com.translator.engine.ModelManager;
import com.translator.speech.SileroVadEngine;
import com.translator.speech.VadEngine;

/**
 * Settings: NMT threads, auto-speak, VAD sensitivity, OCR language, clear/unload.
 */
public class SettingsFragment extends Fragment {
    private static final String[] OCR_LABELS = {
            "Auto (follow source language)",
            "English only",
            "Japanese",
            "Japanese + vertical"
    };
    private static final String[] OCR_VALUES = {
            AppPreferences.OCR_AUTO,
            AppPreferences.OCR_ENG,
            AppPreferences.OCR_JPN,
            AppPreferences.OCR_JPN_VERT
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        TranslatorApp app = (TranslatorApp) requireActivity().getApplication();
        AppPreferences prefs = app.getPreferences();

        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(requireContext());
        title.setText("Settings");
        title.setTextSize(20);
        root.addView(title);

        TextView threadsLabel = new TextView(requireContext());
        threadsLabel.setPadding(0, pad, 0, 0);
        root.addView(threadsLabel);

        SeekBar threadsBar = new SeekBar(requireContext());
        threadsBar.setMax(7); // 1..8
        int threads = prefs.getNmtThreads();
        threadsBar.setProgress(threads - 1);
        threadsLabel.setText("NMT CPU threads: " + threads);
        threadsBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = progress + 1;
                threadsLabel.setText("NMT CPU threads: " + value);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int value = seekBar.getProgress() + 1;
                prefs.setNmtThreads(value);
                if (app.getTranslationEngine() instanceof MarianTranslationEngine) {
                    ((MarianTranslationEngine) app.getTranslationEngine()).applyIntraThreads(value);
                }
                Toast.makeText(requireContext(), "Threads set to " + value, Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(threadsBar);

        SwitchCompat autoSpeak = new SwitchCompat(requireContext());
        autoSpeak.setText("Auto-speak translation result");
        autoSpeak.setChecked(prefs.isAutoSpeak());
        autoSpeak.setPadding(0, pad, 0, 0);
        autoSpeak.setOnCheckedChangeListener((buttonView, isChecked) -> prefs.setAutoSpeak(isChecked));
        root.addView(autoSpeak);

        TextView vadLabel = new TextView(requireContext());
        vadLabel.setPadding(0, pad, 0, 0);
        float vad = prefs.getVadThreshold();
        vadLabel.setText(String.format("VAD sensitivity threshold: %.2f", vad));
        root.addView(vadLabel);

        SeekBar vadBar = new SeekBar(requireContext());
        // Map 0.10..0.90 → 0..80
        vadBar.setMax(80);
        vadBar.setProgress(Math.round((vad - 0.10f) * 100f));
        vadBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float value = 0.10f + progress / 100f;
                vadLabel.setText(String.format("VAD sensitivity threshold: %.2f", value));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                float value = 0.10f + seekBar.getProgress() / 100f;
                prefs.setVadThreshold(value);
                VadEngine vadEngine = app.getVadEngine();
                if (vadEngine instanceof SileroVadEngine) {
                    ((SileroVadEngine) vadEngine).setSpeechThreshold(value);
                }
            }
        });
        root.addView(vadBar);

        TextView ocrLabel = new TextView(requireContext());
        ocrLabel.setText("OCR language hint");
        ocrLabel.setPadding(0, pad, 0, 0);
        root.addView(ocrLabel);

        Spinner ocrSpinner = new Spinner(requireContext());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, OCR_LABELS);
        ocrSpinner.setAdapter(adapter);
        String currentOcr = prefs.getOcrLangMode();
        int ocrIndex = 0;
        for (int i = 0; i < OCR_VALUES.length; i++) {
            if (OCR_VALUES[i].equals(currentOcr)) {
                ocrIndex = i;
                break;
            }
        }
        ocrSpinner.setSelection(ocrIndex);
        ocrSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                prefs.setOcrLangMode(OCR_VALUES[position]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        root.addView(ocrSpinner);

        MaterialButton clear = new MaterialButton(requireContext());
        clear.setText("Clear translation history");
        clear.setOnClickListener(v -> {
            app.getRepository().clear();
            Toast.makeText(requireContext(), "History cleared", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clearLp.topMargin = pad;
        clear.setLayoutParams(clearLp);
        root.addView(clear);

        MaterialButton unload = new MaterialButton(requireContext());
        unload.setText("Unload NMT models from memory");
        unload.setOnClickListener(v -> {
            if (app.getTranslationEngine() instanceof MarianTranslationEngine) {
                ModelManager mm = ((MarianTranslationEngine) app.getTranslationEngine()).getModelManager();
                mm.unloadAll();
                Toast.makeText(requireContext(), "Models unloaded", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(unload);

        TextView packInfo = new TextView(requireContext());
        packInfo.setPadding(0, pad, 0, 0);
        java.io.File staging = com.translator.security.ModelPackInstaller.encryptedStagingRoot(
                requireContext());
        java.io.File enEnc = new java.io.File(
                new java.io.File(com.translator.utils.AssetUtils.modelsRoot(requireContext()), "en-ja"),
                "encoder_model.onnx");
        boolean packOk = enEnc.isFile() && enEnc.length() > 0;
        String installedId = com.translator.security.ModelPackInstaller.installedPackId(requireContext());
        String expectedId = com.translator.security.ModelPackInstaller.expectedPackId(requireContext());
        packInfo.setText("Encrypted model pack (app-only key):\n"
                + "Staging: " + staging.getAbsolutePath() + "\n"
                + "Decrypted (private): " + requireContext().getFilesDir().getAbsolutePath() + "\n"
                + "Pack id: " + (installedId.isEmpty() ? "(none)" : installedId)
                + (expectedId.isEmpty() ? "" : " / expected " + expectedId) + "\n"
                + "Status: " + (packOk ? "installed & verified" : "MISSING — ./tools/push_models.sh"));
        root.addView(packInfo);

        TextView note = new TextView(requireContext());
        note.setText("Offline only. Small APK + encrypted model_pack_enc. "
                + "Wrong/poor models fail HMAC or SHA-256 checks. "
                + "Thread changes apply on next model load.");
        note.setPadding(0, pad, 0, 0);
        root.addView(note);
        return root;
    }
}
