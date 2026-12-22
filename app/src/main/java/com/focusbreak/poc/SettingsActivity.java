package com.focusbreak.poc;

import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

public final class SettingsActivity extends AppCompatActivity {
    private SettingsController controller;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_settings);
        ScreenUi.prepare(this, R.id.settings_page);
        Motion.attachPressFeedback(findViewById(R.id.back_to_statistics));
        findViewById(R.id.back_to_statistics).setOnClickListener(view -> finish());
        controller = new SettingsController(this, findViewById(R.id.settings_page));
    }

    @Override
    protected void onResume() {
        super.onResume();
        controller.onResume();
    }

    @Override
    protected void onDestroy() {
        controller.onDestroy();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
            @NonNull int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        controller.onRequestPermissionsResult(requestCode);
    }
}
