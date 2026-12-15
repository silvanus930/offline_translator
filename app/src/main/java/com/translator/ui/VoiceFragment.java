package com.translator.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.translator.R;
import com.translator.viewmodel.VoiceViewModel;

public class VoiceFragment extends Fragment {
    private VoiceViewModel vm;
    private ActivityResultLauncher<String> micPermission;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        micPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) {
                        vm.startRecording();
                    } else {
                        Toast.makeText(requireContext(), R.string.permission_mic, Toast.LENGTH_LONG).show();
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_voice, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(requireActivity()).get(VoiceViewModel.class);
        Spinner source = view.findViewById(R.id.sourceLang);
        Spinner target = view.findViewById(R.id.targetLang);
        TextView transcript = view.findViewById(R.id.transcriptText);
        TextView output = view.findViewById(R.id.outputText);
        TextView vad = view.findViewById(R.id.vadIndicator);
        TextView error = view.findViewById(R.id.errorText);
        ProgressBar progress = view.findViewById(R.id.progress);

        LangSpinnerHelper.bind(requireContext(), source, target,
                vm.getSourceLang().getValue(), vm.getTargetLang().getValue());
        source.setOnItemSelectedListener(new SimpleSelect(i ->
                vm.setSourceLang(LangSpinnerHelper.codeAt(i))));
        target.setOnItemSelectedListener(new SimpleSelect(i ->
                vm.setTargetLang(LangSpinnerHelper.codeAt(i))));

        view.findViewById(R.id.btnSwap).setOnClickListener(v -> {
            vm.swapLanguages();
            LangSpinnerHelper.bind(requireContext(), source, target,
                    vm.getSourceLang().getValue(), vm.getTargetLang().getValue());
        });
        view.findViewById(R.id.btnRecord).setOnClickListener(v -> ensureMicAndRecord());
        view.findViewById(R.id.btnStop).setOnClickListener(v -> vm.stopRecording());
        view.findViewById(R.id.btnSpeak).setOnClickListener(v -> vm.speakResult());

        vm.getTranscript().observe(getViewLifecycleOwner(), transcript::setText);
        vm.getResult().observe(getViewLifecycleOwner(), output::setText);
        vm.getVadState().observe(getViewLifecycleOwner(), vad::setText);
        vm.getBusy().observe(getViewLifecycleOwner(), b ->
                progress.setVisibility(Boolean.TRUE.equals(b) ? View.VISIBLE : View.GONE));
        vm.getError().observe(getViewLifecycleOwner(), e -> {
            error.setVisibility(e == null || e.isEmpty() ? View.GONE : View.VISIBLE);
            error.setText(e);
        });
    }

    private void ensureMicAndRecord() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            vm.startRecording();
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private interface IntConsumer {
        void accept(int v);
    }

    private static final class SimpleSelect implements AdapterView.OnItemSelectedListener {
        private final IntConsumer c;

        SimpleSelect(IntConsumer c) {
            this.c = c;
        }

        @Override
        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            c.accept(position);
        }

        @Override
        public void onNothingSelected(AdapterView<?> parent) {
        }
    }
}
