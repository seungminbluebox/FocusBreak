package com.focusbreak.poc;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BreakActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int id = intent.getIntExtra("id", 0);
        String action = intent.getAction();
        if (id == 0 || !("RESTED".equals(action) || "SNOOZED".equals(action))) return;
        if (!BreakNotifications.consume(id, intent.getStringExtra("token"))) return;
        BreakOverlayManager.dismiss(id);
        context.getSystemService(NotificationManager.class).cancel(id);
        if (id == BreakNotifications.PREVIEW) return;
        if ("SNOOZED".equals(action)) {
            FocusAccessibilityService.snooze(intent.getStringExtra("session"), new FocusSettings(context).snoozeMs());
        }
        PendingResult pending = goAsync();
        UsageStore.get(context).insertEvent(BreakNotifications.event(id, intent.getStringExtra("host"), action),
                pending::finish);
    }
}
