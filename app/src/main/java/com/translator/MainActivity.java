package com.translator;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.translator.ui.CameraFragment;
import com.translator.ui.HistoryFragment;
import com.translator.ui.SettingsFragment;
import com.translator.ui.TranslatorFragment;
import com.translator.ui.VoiceFragment;
import com.translator.viewmodel.TranslatorViewModel;

import androidx.lifecycle.ViewModelProvider;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        TextView status = findViewById(R.id.statusText);
        TranslatorViewModel vm = new ViewModelProvider(this).get(TranslatorViewModel.class);
        vm.getStatus().observe(this, status::setText);

        BottomNavigationView nav = findViewById(R.id.bottomNav);
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            Fragment f;
            if (id == R.id.nav_voice) {
                f = new VoiceFragment();
            } else if (id == R.id.nav_camera) {
                f = new CameraFragment();
            } else if (id == R.id.nav_history) {
                f = new HistoryFragment();
            } else {
                f = new TranslatorFragment();
            }
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, f)
                    .commit();
            return true;
        });

        if (savedInstanceState == null) {
            nav.setSelectedItemId(R.id.nav_text);
        }

        // Warm asset copy / engine init on a background thread (models load lazily later).
        TranslatorApp app = (TranslatorApp) getApplication();
        app.getInferenceExecutor().execute(() -> {
            try {
                app.getTranslationEngine().initialize();
                runOnUiThread(() -> status.setText(getString(R.string.status_ready)));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Models not ready: " + e.getMessage()));
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.toolbar_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_settings) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, new SettingsFragment())
                    .addToBackStack("settings")
                    .commit();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
