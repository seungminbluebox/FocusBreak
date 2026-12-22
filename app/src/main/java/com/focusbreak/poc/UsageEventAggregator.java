package com.focusbreak.poc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class UsageEventAggregator {
    enum EventKind { RESUMED, PAUSED, STOPPED }

    record Event(String packageName, EventKind kind, long timestampMs) {}

    private UsageEventAggregator() {}

    static Map<String, Long> aggregateForegroundMs(List<Event> events, long windowStartMs, long windowEndMs) {
        Map<String, Long> totals = new HashMap<>();
        if (windowEndMs <= windowStartMs) {
            return totals;
        }
        String activePkg = null;
        long activeSince = -1L;

        for (Event event : events) {
            if (event.packageName() == null || event.packageName().isEmpty()) {
                continue;
            }
            long ts = Math.max(windowStartMs, Math.min(windowEndMs, event.timestampMs()));
            if (event.kind() == EventKind.RESUMED) {
                if (activePkg != null && activeSince >= 0L && ts > activeSince) {
                    totals.merge(activePkg, ts - activeSince, Long::sum);
                }
                activePkg = event.packageName();
                activeSince = ts;
            } else if (event.kind() == EventKind.PAUSED || event.kind() == EventKind.STOPPED) {
                if (event.packageName().equals(activePkg) && activeSince >= 0L) {
                    if (ts > activeSince) {
                        totals.merge(activePkg, ts - activeSince, Long::sum);
                    }
                    activePkg = null;
                    activeSince = -1L;
                }
            }
        }
        if (activePkg != null && activeSince >= 0L && windowEndMs > activeSince) {
            totals.merge(activePkg, windowEndMs - activeSince, Long::sum);
        }
        return totals;
    }
}
