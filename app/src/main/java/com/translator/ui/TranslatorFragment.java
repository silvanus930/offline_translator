package com.translator.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.translator.R;
import com.translator.viewmodel.TranslatorViewModel;

public class TranslatorFragment extends Fragment {
    private TranslatorViewModel vm;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_translator, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(requireActivity()).get(TranslatorViewModel.class);

        Spinner source = view.findViewById(R.id.sourceLang);
        Spinner target = view.findViewById(R.id.targetLang);
        EditText input = view.findViewById(R.id.inputText);
        TextView output = view.findViewById(R.id.outputText);
        TextView error = view.findViewById(R.id.errorText);
        ProgressBar progress = view.findViewById(R.id.progress);

        LangSpinnerHelper.bind(requireContext(), source, target,
                vm.getSourceLang().getValue(), vm.getTargetLang().getValue());

        source.setOnItemSelectedListener(new SimpleSelect(i -> vm.setSourceLang(LangSpinnerHelper.codeAt(i))));
        target.setOnItemSelectedListener(new SimpleSelect(i -> vm.setTargetLang(LangSpinnerHelper.codeAt(i))));

        view.findViewById(R.id.btnSwap).setOnClickListener(v -> {
            vm.swapLanguages();
            LangSpinnerHelper.bind(requireContext(), source, target,
                    vm.getSourceLang().getValue(), vm.getTargetLang().getValue());
        });
        view.findViewById(R.id.btnTranslate).setOnClickListener(v ->
                vm.translate(input.getText().toString()));
        view.findViewById(R.id.btnCancel).setOnClickListener(v -> vm.cancel());
        view.findViewById(R.id.btnClear).setOnClickListener(v -> {
            input.setText("");
            vm.clearOutput();
        });
        view.findViewById(R.id.btnCopy).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) requireContext()
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && output.getText() != null) {
                cm.setPrimaryClip(ClipData.newPlainText("translation", output.getText()));
                Toast.makeText(requireContext(), R.string.copied, Toast.LENGTH_SHORT).show();
            }
        });
        view.findViewById(R.id.btnSpeak).setOnClickListener(v -> vm.speakResult());

        vm.getResult().observe(getViewLifecycleOwner(), output::setText);
        vm.getBusy().observe(getViewLifecycleOwner(), b ->
                progress.setVisibility(Boolean.TRUE.equals(b) ? View.VISIBLE : View.GONE));
        vm.getError().observe(getViewLifecycleOwner(), e -> {
            if (e == null || e.isEmpty()) {
                error.setVisibility(View.GONE);
            } else {
                error.setVisibility(View.VISIBLE);
                error.setText(e);
            }
        });
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private static final class SimpleSelect implements AdapterView.OnItemSelectedListener {
        private final IntConsumer consumer;

        SimpleSelect(IntConsumer consumer) {
            this.consumer = consumer;
        }

        @Override
        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            consumer.accept(position);
        }

        @Override
        public void onNothingSelected(AdapterView<?> parent) {
        }
    }
}
