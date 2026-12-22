package com.focusbreak.poc;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Set;
import java.util.TreeSet;

final class FocusSettings {
    private static final long TEST_INTERVAL_MS = 10_000;
    private final SharedPreferences alerts;
    private final SharedPreferences domains;
    private final SharedPreferences apps;

    FocusSettings(Context context) {
        alerts = context.getSharedPreferences("alert_settings", Context.MODE_PRIVATE);
        domains = context.getSharedPreferences("domain_rules", Context.MODE_PRIVATE);
        apps = context.getSharedPreferences("app_rules", Context.MODE_PRIVATE);
    }

    boolean overlayEnabled() {
        return alerts.getBoolean("overlay_enabled", false);
    }

    void setOverlayEnabled(boolean enabled) {
        alerts.edit().putBoolean("overlay_enabled", enabled).apply();
    }

    int firstMinutes() {
        return alerts.getInt("first_minutes", 15);
    }

    int repeatMinutes() {
        return alerts.getInt("repeat_minutes", 5);
    }

    boolean goalEnabled() {
        return alerts.getBoolean("goal_enabled", false);
    }

    int goalMinutes() {
        return alerts.getInt("goal_minutes", 60);
    }

    static boolean goalReached(boolean enabled, int minutes, long wastefulMs) {
        return enabled && minutes > 0 && wastefulMs >= minutes * 60_000L;
    }

    long snoozeMs() {
        return testMode() ? TEST_INTERVAL_MS : 300_000L;
    }

    void saveIntervals(int firstMinutes, int repeatMinutes, boolean goalEnabled, int goalMinutes) {
        alerts.edit().putInt("first_minutes", firstMinutes)
                .putInt("repeat_minutes", repeatMinutes)
                .putBoolean("goal_enabled", goalEnabled)
                .putInt("goal_minutes", goalMinutes).apply();
    }

    boolean testMode() {
        return alerts.getBoolean("test_mode", false);
    }

    void setTestMode(boolean enabled) {
        alerts.edit().putBoolean("test_mode", enabled).apply();
    }

    long firstAlertMs() {
        return testMode() ? TEST_INTERVAL_MS : firstMinutes() * 60_000L;
    }

    long repeatAlertMs() {
        return testMode() ? TEST_INTERVAL_MS : repeatMinutes() * 60_000L;
    }

    Domains.Rule ruleFor(String host) {
        return Domains.ruleFor(host, this::exactRule);
    }

    Domains.Rule exactRule(String host) {
        String rule = domains.getString(host, null);
        return rule == null ? null : Domains.Rule.valueOf(rule);
    }

    Set<String> registeredHosts() {
        return new TreeSet<>(domains.getAll().keySet());
    }

    void setRule(String host, Domains.Rule rule) {
        SharedPreferences.Editor change = domains.edit();
        if (rule == Domains.Rule.UNREGISTERED) {
            change.remove(host);
        } else {
            change.putString(host, rule.name());
        }
        change.apply();
    }

    Domains.Rule appRuleFor(String packageName) {
        String rule = apps.getString(packageName, null);
        return rule == null ? Domains.Rule.UNREGISTERED : Domains.Rule.valueOf(rule);
    }

    void setAppRule(String packageName, Domains.Rule rule) {
        SharedPreferences.Editor change = apps.edit();
        if (rule == Domains.Rule.UNREGISTERED) {
            change.remove(packageName);
        } else {
            change.putString(packageName, rule.name());
        }
        change.apply();
    }
}
