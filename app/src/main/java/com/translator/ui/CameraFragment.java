package com.translator.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.common.util.concurrent.ListenableFuture;
import com.translator.R;
import com.translator.ocr.CameraCaptureHelper;
import com.translator.viewmodel.CameraViewModel;

import java.util.concurrent.ExecutionException;

public class CameraFragment extends Fragment {
    private CameraViewModel vm;
    private ImageCapture imageCapture;
    private ActivityResultLauncher<String> cameraPermission;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cameraPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) {
                        startCamera();
                    } else {
                        Toast.makeText(requireContext(), R.string.permission_camera, Toast.LENGTH_LONG).show();
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_camera, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(requireActivity()).get(CameraViewModel.class);
        Spinner source = view.findViewById(R.id.sourceLang);
        Spinner target = view.findViewById(R.id.targetLang);
        EditText ocr = view.findViewById(R.id.ocrText);
        TextView output = view.findViewById(R.id.outputText);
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

        ocr.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                vm.setOcrText(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        view.findViewById(R.id.btnCapture).setOnClickListener(v -> capture());
        view.findViewById(R.id.btnTranslateOcr).setOnClickListener(v -> vm.translateOcr());
        view.findViewById(R.id.btnSpeak).setOnClickListener(v -> vm.speakResult());

        vm.getOcrText().observe(getViewLifecycleOwner(), text -> {
            if (text != null && !text.equals(ocr.getText().toString())) {
                ocr.setText(text);
            }
        });
        vm.getResult().observe(getViewLifecycleOwner(), output::setText);
        vm.getBusy().observe(getViewLifecycleOwner(), b ->
                progress.setVisibility(Boolean.TRUE.equals(b) ? View.VISIBLE : View.GONE));
        vm.getError().observe(getViewLifecycleOwner(), e -> {
            error.setVisibility(e == null || e.isEmpty() ? View.GONE : View.VISIBLE);
            error.setText(e);
        });

        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA);
        }
    }

    private void startCamera() {
        PreviewView previewView = requireView().findViewById(R.id.previewView);
        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(requireContext());
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();
                provider.unbindAll();
                provider.bindToLifecycle(getViewLifecycleOwner(), CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, imageCapture);
            } catch (ExecutionException | InterruptedException e) {
                Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void capture() {
        if (imageCapture == null) {
            Toast.makeText(requireContext(), R.string.permission_camera, Toast.LENGTH_SHORT).show();
            return;
        }
        new CameraCaptureHelper(requireContext(), imageCapture).takePicture(new CameraCaptureHelper.Callback() {
            @Override
            public void onJpeg(byte[] jpeg) {
                vm.recognize(jpeg);
            }

            @Override
            public void onError(Exception e) {
                Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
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
