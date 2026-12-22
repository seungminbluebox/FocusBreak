package com.focusbreak.poc;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;
import java.time.LocalDate;
import java.util.UUID;

final class BreakNotifications {
    private static final String CHANNEL = "usage_reminders_heads_up";
    private static final int SESSION = 1;
    private static final int GOAL = 2;
    static final int PREVIEW = 3;

    private static final String[] actions = new String[PREVIEW + 1];

    // A second tap or a stale action must not count twice.
    static boolean consume(int id, String token) {
        if (id < SESSION || id > PREVIEW || token == null) return false;
        if (actions[id] != null && !actions[id].equals(token)) return false;
        actions[id] = "";
        return true;
    }

    private BreakNotifications() {}

    static boolean session(Context context, FocusSettings settings, SessionTracker.Session session, long now) {
        boolean shorts = session.target.equals("shorts");
        String host = shorts ? "" : session.target;
        String elapsed = elapsed(context, session.usageAt(now));
        String message = shorts ? context.getString(R.string.shorts_alert, elapsed)
                : context.getString(R.string.chrome_alert, host, elapsed);
        return post(context, settings, SESSION, message, host, session.storageId);
    }

    static boolean goal(Context context, FocusSettings settings, SessionTracker.Session session) {
        return post(context, settings, GOAL, context.getString(R.string.goal_alert, settings.goalMinutes()), "",
                session == null ? "" : session.storageId);
    }

    static boolean preview(Context context, FocusSettings settings) {
        return post(context, settings, PREVIEW, context.getString(R.string.shorts_alert,
                elapsed(context, 900_000)), "", "");
    }

    private static String elapsed(Context context, long ms) {
        long seconds = ms / 1000;
        if (seconds < 60) return context.getString(R.string.duration_seconds, seconds);
        if (seconds % 60 == 0) return context.getString(R.string.whole_minutes, seconds / 60);
        return context.getString(R.string.duration_minutes, seconds / 60, seconds % 60);
    }

    static BreakEvent event(int id, String host, String action) {
        return new BreakEvent(LocalDate.now().toString(), System.currentTimeMillis(),
                id == GOAL ? "DAILY_GOAL" : "SESSION",
                id == GOAL ? "daily_goal" : host.isEmpty() ? "shorts" : "chrome", host, action);
    }

    private static boolean post(Context context, FocusSettings settings, int id, String message,
            String host, String sessionId) {
        String token = UUID.randomUUID().toString();
        Intent data = new Intent().putExtra("token", token)
                .putExtra("id", id).putExtra("host", host).putExtra("session", sessionId);
        int delay = settings.testMode() ? R.string.snooze_test : R.string.snooze;
        if (settings.overlayEnabled() && Settings.canDrawOverlays(context)
                && BreakOverlayManager.show(context, data, message, delay)) {
            context.getSystemService(NotificationManager.class).cancel(id);
        } else if (!postBanner(context, id, message, data, delay)) {
            return false;
        }
        actions[id] = token;
        if (id != PREVIEW) UsageStore.get(context).insertEvent(event(id, host, "NOTIFIED"), null);
        return true;
    }

    private static boolean postBanner(Context context, int id, String message, Intent data, int delay) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                context.getString(R.string.alert_settings), NotificationManager.IMPORTANCE_HIGH));
        if (!manager.areNotificationsEnabled()
                || manager.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE) {
            return false;
        }
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_ONE_SHOT;
        PendingIntent rest = PendingIntent.getActivity(context, id,
                new Intent(data).setClass(context, RestActivity.class), flags);
        PendingIntent snooze = PendingIntent.getBroadcast(context, id,
                new Intent(data).setClass(context, BreakActionReceiver.class).setAction("SNOOZED"), flags);
        Notification reminder = new Notification.Builder(context, CHANNEL)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setSmallIcon(R.drawable.ic_focusbreak)
                .setColor(context.getColor(R.color.accent))
                .setContentTitle(context.getString(id == PREVIEW ? R.string.preview_title : R.string.alert_title))
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(new Notification.Action.Builder(null, context.getString(R.string.rest), rest).build())
                .addAction(new Notification.Action.Builder(null, context.getString(delay), snooze).build())
                .build();
        manager.notify(id, reminder);
        return true;
    }
}
