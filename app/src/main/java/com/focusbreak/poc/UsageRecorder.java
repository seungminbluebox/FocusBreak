package com.focusbreak.poc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

final class UsageRecorder {
    record Target(String kind, String host, String category) {}

    private final SessionTracker sessions = new SessionTracker();
    private Target current;
    private String sessionId;
    private String segmentId;
    private final Map<String, Long> dailyMs = new HashMap<>();
    private long lastElapsedMs;
    private long lastWallMs;
    private ZoneId lastZone;

    List<UsageEntry> observe(Target next, long elapsedMs, long wallMs, ZoneId zone) {
        String sessionTarget = null;
        if (next != null) {
            if (next.kind().equals("shorts")) {
                sessionTarget = "shorts";
            } else if (next.kind().equals("chrome") && !next.host().isEmpty()) {
                sessionTarget = next.host();
            }
        }
        sessions.observe(sessionTarget, elapsedMs);
        String nextSessionId = sessions.active() == null ? null : sessions.active().storageId;
        List<UsageEntry> changed = new ArrayList<>();
        if (current != null) {
            long remaining = elapsedMs - lastElapsedMs;
            Instant cursor = Instant.ofEpochMilli(lastWallMs);
            while (remaining > 0) {
                LocalDate date = cursor.atZone(lastZone).toLocalDate();
                Instant midnight = date.plusDays(1).atStartOfDay(lastZone).toInstant();
                long portion = Math.min(remaining, midnight.toEpochMilli() - cursor.toEpochMilli());
                String day = date.toString();
                long total = dailyMs.getOrDefault(day, 0L) + portion;
                dailyMs.put(day, total);
                changed.add(new UsageEntry(segmentId, day, current.kind(), current.host(),
                        current.category(), total, sessionId));
                cursor = cursor.plusMillis(portion);
                remaining -= portion;
            }
        }
        if (!Objects.equals(current, next) || !Objects.equals(sessionId, nextSessionId)) {
            current = next;
            sessionId = nextSessionId;
            segmentId = UUID.randomUUID().toString();
            dailyMs.clear();
        }
        lastElapsedMs = elapsedMs;
        lastWallMs = wallMs;
        lastZone = zone;
        return changed;
    }

    void snooze(String storageId, long now, long delayMs) {
        sessions.snooze(storageId, now, delayMs);
    }

    SessionTracker.Session activeSession() {
        return sessions.active();
    }
}
