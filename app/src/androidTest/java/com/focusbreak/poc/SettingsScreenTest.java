package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.provider.Settings;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SettingsScreenTest {
    @Test
    public void standaloneHeaderShowsPrivacyAndBackClosesSettings() {
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(activity -> {
                assertTrue(activity.findViewById(R.id.settings_title).isShown());
                assertTrue(activity.findViewById(R.id.settings_privacy).isShown());
                assertNull(activity.findViewById(R.id.bottom_navigation));
                activity.findViewById(R.id.back_to_statistics).performClick();
                assertTrue(activity.isFinishing());
            });
        }
    }

    @Test
    public void invalidIntervalsStayUnchangedAndFocusTheFirstError() {
        FocusSettings settings = new FocusSettings(InstrumentationRegistry.getInstrumentation().getTargetContext());
        int originalFirst = settings.firstMinutes();
        int originalRepeat = settings.repeatMinutes();
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(activity -> {
                activity.findViewById(R.id.edit_intervals).performClick();
                EditText first = dialogView(R.id.first_minutes);
                first.setText("0");
                clickDialogButton(android.R.id.button1);
                assertNotNull(first.getError());
                assertTrue(first.hasFocus());
                assertEquals(originalFirst, settings.firstMinutes());
                assertEquals(originalRepeat, settings.repeatMinutes());
            });
        }
    }

    @Test
    public void enabledGoalRejectsMoreThanOneDay() {
        FocusSettings settings = new FocusSettings(InstrumentationRegistry.getInstrumentation().getTargetContext());
        int original = settings.goalMinutes();
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(activity -> {
                activity.findViewById(R.id.edit_goal).performClick();
                androidx.appcompat.widget.SwitchCompat enabled = dialogView(R.id.goal_enabled);
                enabled.setChecked(true);
                EditText minutes = dialogView(R.id.goal_minutes);
                assertTrue(minutes.isEnabled());
                minutes.setText("1441");
                clickDialogButton(android.R.id.button1);
                assertNotNull(minutes.getError());
                assertTrue(minutes.hasFocus());
                assertEquals(original, settings.goalMinutes());
            });
        }
    }

    @Test
    public void registeredRuleCanBeSelectedAndDeletionNeedsConfirmation() {
        FocusSettings settings = new FocusSettings(InstrumentationRegistry.getInstrumentation().getTargetContext());
        String host = "ui-" + UUID.randomUUID() + ".example.com";
        settings.setRule(host, Domains.Rule.PRODUCTIVE);
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(activity -> {
                activity.findViewById(R.id.manage_rules).performClick();
                LinearLayout rules = dialogView(R.id.rule_list);
                boolean selected = false;
                for (int i = 0; i < rules.getChildCount(); i++) {
                    View row = rules.getChildAt(i);
                    if (row instanceof android.widget.Button button && button.getText().toString().contains(host)) {
                        button.performClick();
                        selected = true;
                        break;
                    }
                }
                assertTrue("Registered domains must be selectable", selected);
                assertEquals(host, ((EditText) dialogView(R.id.domain)).getText().toString());
                dialogView(R.id.wasteful).performClick();
                assertEquals(Domains.Rule.WASTEFUL, settings.exactRule(host));
                ((EditText) dialogView(R.id.domain)).setText(host);
                dialogView(R.id.remove_rule).performClick();
                assertEquals(Domains.Rule.WASTEFUL, settings.exactRule(host));
                clickDialogButton(android.R.id.button2);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            screen.onActivity(activity -> {
                assertEquals(Domains.Rule.WASTEFUL, settings.exactRule(host));
                dialogView(R.id.remove_rule).performClick();
                clickDialogButton(android.R.id.button1);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertNull(settings.exactRule(host));
        } finally {
            settings.setRule(host, Domains.Rule.UNREGISTERED);
        }
    }

    @Test
    public void accessibilityActionShowsPrivacyDisclosureBeforeOpeningSystemSettings() {
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(activity -> {
                activity.findViewById(R.id.accessibility_settings).performClick();
                android.widget.TextView message = dialogView(android.R.id.message);
                assertTrue(message.getText().toString().contains("Chrome·삼성 인터넷·Edge"));
                clickDialogButton(android.R.id.button2);
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        }
    }

    @Test
    public void previewUsesOnlyTheOverlayWhenAllowedAndExplainsMissingPermission() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var settings = new FocusSettings(context);
        boolean enabled = settings.overlayEnabled();
        settings.setOverlayEnabled(false);
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(activity -> {
                activity.findViewById(R.id.overlay_option).performClick();
                if (!Settings.canDrawOverlays(activity)) {
                    assertEquals(activity.getString(R.string.overlay_permission),
                            ((android.widget.TextView) dialogView(android.R.id.message)).getText().toString());
                    clickDialogButton(android.R.id.button2);
                    return;
                }
                activity.findViewById(R.id.preview_alert).performClick();
                assertNotNull(dialogView(R.id.break_card));
                for (var notification : activity.getSystemService(NotificationManager.class).getActiveNotifications()) {
                    assertTrue(notification.getId() != BreakNotifications.PREVIEW);
                }
                dialogView(R.id.break_delay).performClick();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(BreakOverlayManager::clear);
            settings.setOverlayEnabled(enabled);
        }
    }

    private <T extends View> T dialogView(int id) {
        var windows = WindowInspector.getGlobalWindowViews();
        for (int i = windows.size() - 1; i >= 0; i--) {
            T view = windows.get(i).findViewById(id);
            if (view != null && view.getVisibility() == View.VISIBLE) return view;
        }
        throw new AssertionError("Expected a dialog control " + id);
    }

    private void clickDialogButton(int id) {
        dialogView(id).performClick();
    }
}
