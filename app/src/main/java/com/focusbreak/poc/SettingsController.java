package com.focusbreak.poc;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class SettingsController {
    static final int NOTIFICATION_REQUEST = 1;

    private final Activity activity;
    private final View root;
    private final FocusSettings settings;
    private EditText domain;
    private LinearLayout ruleList;
    private TextView domainFeedback;
    private AlertDialog activeDialog;
    private AlertDialog editor;

    SettingsController(Activity activity, View root) {
        this.activity = activity;
        this.root = root;
        settings = new FocusSettings(activity);
        row(R.id.usage_access_settings, R.string.usage_title, R.string.usage_detail, 0,
                () -> activity.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        row(R.id.accessibility_settings, R.string.precision_title, R.string.precision_detail, 0,
                () -> activeDialog = PrivacyDisclosureDialog.showForAccessibilitySettings(activity));
        row(R.id.notification_permission, R.string.permission_title, R.string.permission_detail, 0,
                () -> activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_REQUEST));
        row(R.id.privacy_summary, R.string.privacy_summary_button, R.string.privacy_detail,
                R.string.more_detail, () -> activeDialog = PrivacyDisclosureDialog.showInfoOnly(activity));
        row(R.id.edit_intervals, R.string.interval_title, R.string.interval_detail, 0, () -> editAlert(false));
        row(R.id.edit_goal, R.string.goal_title, R.string.goal_detail, 0, () -> editAlert(true));
        row(R.id.manage_rules, R.string.manage_title, 0, R.string.edit_rules, this::editRules);
        row(R.id.load_presets, R.string.load_presets, R.string.preset_detail, R.string.preset_value,
                this::openPresetsDialog);
        row(R.id.preview_alert, R.string.preview_alert, R.string.preview_detail, R.string.preview_value,
                this::preview);
        row(R.id.overlay_option, R.string.overlay_title, R.string.overlay_detail, 0, this::toggleOverlay);
        SwitchCompat testMode = root.findViewById(R.id.test_mode);
        testMode.setChecked(settings.testMode());
        testMode.setOnCheckedChangeListener((button, checked) -> settings.setTestMode(checked));
    }

    private void row(int id, int title, int detail, int action, Runnable click) {
        View row = root.findViewById(id);
        ((TextView) row.findViewById(R.id.row_title)).setText(title);
        if (detail != 0) detail(id).setText(detail);
        if (action != 0) value(id).setText(action);
        Motion.attachPressFeedback(row);
        row.setOnClickListener(view -> click.run());
    }

    private TextView detail(int id) {
        return root.findViewById(id).findViewById(R.id.row_detail);
    }

    private TextView value(int id) {
        return root.findViewById(id).findViewById(R.id.row_value);
    }

    private void status(int id, boolean on, int yes, int no) {
        TextView pill = value(id);
        pill.setText(on ? yes : no);
        pill.setTextColor(activity.getColor(on ? R.color.text_primary : R.color.text_secondary));
        pill.setBackgroundResource(on ? R.drawable.status_pill_on : R.drawable.status_pill_off);
        float dp = activity.getResources().getDisplayMetrics().density;
        int x = Math.round(10 * dp);
        int y = Math.round(5 * dp);
        pill.setPadding(x, y, x, y);
    }

    void onResume() {
        status(R.id.usage_access_settings, AppUsageReader.hasUsageAccess(activity), R.string.enabled, R.string.disabled);
        status(R.id.accessibility_settings, ScreenUi.monitoringEnabled(activity), R.string.enabled, R.string.disabled);
        if (!Settings.canDrawOverlays(activity) && settings.overlayEnabled()) settings.setOverlayEnabled(false);
        status(R.id.overlay_option, settings.overlayEnabled(), R.string.enabled, R.string.disabled);
        refreshNotificationButton();
        renderAlerts();
        renderRules();
    }

    private void toggleOverlay() {
        if (!settings.overlayEnabled() && !Settings.canDrawOverlays(activity)) {
            activeDialog = new AlertDialog.Builder(activity)
                    .setTitle(R.string.overlay_title).setMessage(R.string.overlay_permission)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.overlay_open, (dialog, which) -> {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + activity.getPackageName()));
                        try {
                            activity.startActivity(intent);
                            settings.setOverlayEnabled(true);
                        } catch (android.content.ActivityNotFoundException unavailable) {
                            Toast.makeText(activity, R.string.overlay_unavailable, Toast.LENGTH_SHORT).show();
                        }
                    }).show();
            return;
        }
        settings.setOverlayEnabled(!settings.overlayEnabled());
        if (!settings.overlayEnabled()) BreakOverlayManager.clear();
        status(R.id.overlay_option, settings.overlayEnabled(), R.string.enabled, R.string.disabled);
    }

    private void preview() {
        if (!BreakNotifications.preview(activity, settings)) {
            Toast.makeText(activity, R.string.preview_blocked, Toast.LENGTH_SHORT).show();
            activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName()));
        }
    }

    void onRequestPermissionsResult(int requestCode) {
        if (requestCode == NOTIFICATION_REQUEST) refreshNotificationButton();
    }

    void onDestroy() {
        dismissDialog();
        if (editor != null) editor.dismiss();
    }

    private void refreshNotificationButton() {
        boolean allowed = activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        status(R.id.notification_permission, allowed, R.string.notifications_on, R.string.allow_notifications);
        root.findViewById(R.id.notification_permission).setEnabled(!allowed);
    }

    private void renderAlerts() {
        value(R.id.edit_intervals).setText(activity.getString(R.string.interval_value,
                settings.firstMinutes(), settings.repeatMinutes()));
        value(R.id.edit_goal).setText(settings.goalEnabled()
                ? activity.getString(R.string.goal_value, settings.goalMinutes()) : activity.getString(R.string.goal_off));
    }

    private void editAlert(boolean goal) {
        View form = activity.getLayoutInflater().inflate(goal ? R.layout.dialog_goal : R.layout.dialog_interval,
                (ViewGroup) root, false);
        EditText first = form.findViewById(goal ? R.id.goal_minutes : R.id.first_minutes);
        EditText repeat = form.findViewById(R.id.repeat_minutes);
        SwitchCompat enabled = form.findViewById(R.id.goal_enabled);
        first.setText(String.valueOf(goal ? settings.goalMinutes() : settings.firstMinutes()));
        if (goal) {
            enabled.setChecked(settings.goalEnabled());
            first.setEnabled(enabled.isChecked());
            enabled.setOnCheckedChangeListener((button, checked) -> first.setEnabled(checked));
        } else {
            repeat.setText(String.valueOf(settings.repeatMinutes()));
        }
        editor = new AlertDialog.Builder(activity).setTitle(goal ? R.string.goal_title : R.string.interval_title)
                .setView(form).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save_intervals, null).show();
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int minutes = first.isEnabled() ? readMinutes(first) : settings.goalMinutes();
            int interval = goal ? settings.repeatMinutes() : readMinutes(repeat);
            if (minutes < 0 || interval < 0) {
                (minutes < 0 ? first : repeat).requestFocus();
                return;
            }
            settings.saveIntervals(goal ? settings.firstMinutes() : minutes, interval,
                    goal ? enabled.isChecked() : settings.goalEnabled(), goal ? minutes : settings.goalMinutes());
            renderAlerts();
            editor.dismiss();
        });
    }

    private void editRules() {
        View form = activity.getLayoutInflater().inflate(R.layout.dialog_rules, (ViewGroup) root, false);
        ScreenUi.adaptRows(form);
        domain = form.findViewById(R.id.domain);
        ruleList = form.findViewById(R.id.rule_list);
        domainFeedback = form.findViewById(R.id.domain_feedback);
        Motion.attachPressFeedback(form.findViewById(R.id.productive));
        Motion.attachPressFeedback(form.findViewById(R.id.wasteful));
        Motion.attachPressFeedback(form.findViewById(R.id.remove_rule));
        form.findViewById(R.id.productive).setOnClickListener(view -> saveRule(Domains.Rule.PRODUCTIVE));
        form.findViewById(R.id.wasteful).setOnClickListener(view -> saveRule(Domains.Rule.WASTEFUL));
        form.findViewById(R.id.remove_rule).setOnClickListener(view -> confirmRemoval());
        editor = new AlertDialog.Builder(activity).setTitle(R.string.manage_title).setView(form)
                .setNegativeButton(R.string.close_help, null).show();
        editor.setOnDismissListener(dialog -> {
            ruleList = null;
            domain = null;
            domainFeedback = null;
        });
        renderRules();
    }

    private void renderRules() {
        var hosts = settings.registeredHosts();
        long productive = hosts.stream().filter(host -> settings.exactRule(host) == Domains.Rule.PRODUCTIVE).count();
        detail(R.id.manage_rules).setText(activity.getString(R.string.manage_detail, productive, hosts.size() - productive));
        if (ruleList == null) return;
        ruleList.removeAllViews();
        if (hosts.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setTextAppearance(R.style.FocusText_Caption);
            empty.setText(R.string.no_rules);
            ruleList.addView(empty);
        }
        for (String host : hosts) {
            int category = settings.exactRule(host) == Domains.Rule.PRODUCTIVE
                    ? R.string.productive : R.string.wasteful;
            Button row = new Button(activity, null, 0, R.style.FocusButton);
            row.setText(activity.getString(R.string.rule_line, host, activity.getString(category)));
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = Math.round(8 * activity.getResources().getDisplayMetrics().density);
            ruleList.addView(row, params);
            Motion.attachPressFeedback(row);
            row.setOnClickListener(view -> {
                domain.setText(host);
                domain.setSelection(host.length());
                domain.requestFocus();
            });
        }
    }

    private int readMinutes(EditText input) {
        try {
            int minutes = Integer.parseInt(input.getText().toString());
            if (minutes >= 1 && minutes <= 1_440) {
                input.setError(null);
                return minutes;
            }
        } catch (NumberFormatException ignored) {
            // Empty or oversized input gets the same validation message.
        }
        input.setError(activity.getString(R.string.interval_error));
        return -1;
    }

    private String enteredHost() {
        String host = Domains.normalizeHost(domain.getText().toString());
        if (host == null) {
            domain.setError(activity.getString(R.string.invalid_domain));
            domain.requestFocus();
        }
        return host;
    }

    private void saveRule(Domains.Rule rule) {
        String host = enteredHost();
        if (host != null) {
            applyRule(host, rule);
        }
    }

    private void confirmRemoval() {
        String host = enteredHost();
        if (host == null) {
            return;
        }
        if (settings.exactRule(host) == null) {
            domain.setError(activity.getString(R.string.rule_missing));
            domain.requestFocus();
            return;
        }
        dismissDialog();
        activeDialog = new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.confirm_remove_title, host))
                .setMessage(R.string.confirm_remove_body)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm_remove, (dialog, which) ->
                        applyRule(host, Domains.Rule.UNREGISTERED))
                .create();
        activeDialog.show();
        activeDialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(activity.getColor(R.color.danger));
    }

    private void openPresetsDialog() {
        List<DomainPresets.Preset> available = DomainPresets.unregisteredPresets(settings::exactRule);
        if (available.isEmpty()) {
            Toast.makeText(activity, R.string.presets_all_registered, Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] labels = new CharSequence[available.size()];
        boolean[] checked = new boolean[available.size()];
        Arrays.fill(checked, true);
        for (int i = 0; i < available.size(); i++) {
            DomainPresets.Preset preset = available.get(i);
            String category = activity.getString(preset.rule() == Domains.Rule.PRODUCTIVE
                    ? R.string.productive : R.string.wasteful);
            labels[i] = activity.getString(R.string.presets_item_label, preset.host(), category);
        }
        dismissDialog();
        activeDialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.presets_dialog_title)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.presets_apply, (dialog, which) -> {
                    List<DomainPresets.Preset> selected = new ArrayList<>();
                    for (int i = 0; i < available.size(); i++) {
                        if (checked[i]) {
                            selected.add(available.get(i));
                        }
                    }
                    int added = DomainPresets.applySelected(selected, settings::exactRule, settings::setRule);
                    if (added > 0) {
                        Toast.makeText(activity, activity.getString(R.string.presets_added, added), Toast.LENGTH_SHORT).show();
                        renderRules();
                    } else {
                        Toast.makeText(activity, R.string.presets_none_selected, Toast.LENGTH_SHORT).show();
                    }
                })
                .create();
        activeDialog.show();
    }

    private void applyRule(String host, Domains.Rule rule) {
        settings.setRule(host, rule);
        domain.setText("");
        domain.setError(null);
        domain.clearFocus();
        if (domain.getWindowInsetsController() != null) {
            domain.getWindowInsetsController().hide(WindowInsets.Type.ime());
        }
        domainFeedback.setText(rule == Domains.Rule.UNREGISTERED ? R.string.rule_removed : R.string.rule_saved);
        renderRules();
    }

    private void dismissDialog() {
        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }
    }
}
