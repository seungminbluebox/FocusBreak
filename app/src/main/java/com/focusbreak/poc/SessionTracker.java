package com.focusbreak.poc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class SessionTracker {
    private static final long SESSION_GAP_MS = 20_000;

    private final Map<String, Session> paused = new HashMap<>();
    private Session active;
    private long nextId = 1;

    void observe(String target, long now) {
        if (active == null && target == null) {
            return;
        }
        if (active != null) {
            if (active.target.equals(target)) {
                return;
            }
            active.pause(now);
            paused.put(active.target, active);
        }

        paused.values().removeIf(session -> now - session.pausedAt >= SESSION_GAP_MS);
        active = target == null ? null : paused.remove(target);
        if (target != null) {
            if (active == null) {
                active = new Session(nextId++, target);
            }
            active.activeSince = now;
        }
    }

    // The notification shade can temporarily pause the matching session.
    void snooze(String storageId, long now, long delayMs) {
        if (active != null && active.storageId.equals(storageId)) {
            active.snoozeUntilMs = active.usageAt(now) + delayMs;
            return;
        }
        for (Session session : paused.values()) {
            if (session.storageId.equals(storageId) && now - session.pausedAt < SESSION_GAP_MS) {
                session.snoozeUntilMs = session.usedMs + delayMs;
                return;
            }
        }
    }

    Session active() {
        return active;
    }

    static final class Session {
        final long id;
        final String storageId = UUID.randomUUID().toString();
        final String target;
        private long activeSince = -1;
        private long pausedAt = -1;
        private long usedMs;
        private long snoozeUntilMs = -1;
        private long lastAlertUsageMs = -1;

        private Session(long id, String target) {
            this.id = id;
            this.target = target;
        }

        private void pause(long now) {
            usedMs = usageAt(now);
            activeSince = -1;
            pausedAt = now;
        }

        long pausedAt() {
            return pausedAt;
        }

        long usageAt(long now) {
            return activeSince < 0 ? usedMs : usedMs + (now - activeSince);
        }

        boolean alertDue(long now, long firstMs, long repeatMs) {
            if (activeSince < 0) {
                return false;
            }
            long usage = usageAt(now);
            if (snoozeUntilMs >= 0) return usage >= snoozeUntilMs;
            return lastAlertUsageMs < 0 ? usage >= firstMs : usage - lastAlertUsageMs >= repeatMs;
        }

        void recordAlert(long now) {
            snoozeUntilMs = -1;
            lastAlertUsageMs = usageAt(now);
        }
    }
}
