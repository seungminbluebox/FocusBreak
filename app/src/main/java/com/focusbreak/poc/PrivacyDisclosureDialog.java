package com.focusbreak.poc;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;
import androidx.appcompat.app.AlertDialog;

final class PrivacyDisclosureDialog {
    private PrivacyDisclosureDialog() {}

    static AlertDialog showForAccessibilitySettings(Activity activity) {
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.privacy_dialog_title)
                .setMessage(R.string.privacy_dialog_body)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.privacy_proceed_settings, (d, which) ->
                        activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .create();
        dialog.show();
        return dialog;
    }

    static AlertDialog showInfoOnly(Activity activity) {
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.privacy_dialog_title)
                .setMessage(R.string.privacy_dialog_body)
                .setPositiveButton(R.string.close_help, null)
                .create();
        dialog.show();
        return dialog;
    }
}
