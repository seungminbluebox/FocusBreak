package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.Test;

public class UsageEventAggregatorTest {
    @Test
    public void aggregatesResumedToPausedAndAppSwitchesAccurately() {
        List<UsageEventAggregator.Event> events = List.of(
                new UsageEventAggregator.Event("com.app.a", UsageEventAggregator.EventKind.RESUMED, 1_000),
                new UsageEventAggregator.Event("com.app.a", UsageEventAggregator.EventKind.PAUSED, 4_000),
                new UsageEventAggregator.Event("com.app.b", UsageEventAggregator.EventKind.RESUMED, 5_000),
                new UsageEventAggregator.Event("com.app.a", UsageEventAggregator.EventKind.RESUMED, 9_000),
                new UsageEventAggregator.Event("com.app.a", UsageEventAggregator.EventKind.STOPPED, 11_000)
        );
        Map<String, Long> totals = UsageEventAggregator.aggregateForegroundMs(events, 0, 20_000);
        assertEquals(5_000L, (long) totals.get("com.app.a"));
        assertEquals(4_000L, (long) totals.get("com.app.b"));
    }

    @Test
    public void clampsOpenSessionToWindowEndAndIgnoresInvalidWindows() {
        List<UsageEventAggregator.Event> events = List.of(
                new UsageEventAggregator.Event("com.app.a", UsageEventAggregator.EventKind.RESUMED, 8_000)
        );
        Map<String, Long> totals = UsageEventAggregator.aggregateForegroundMs(events, 0, 10_000);
        assertEquals(2_000L, (long) totals.get("com.app.a"));
        assertTrue(UsageEventAggregator.aggregateForegroundMs(events, 10_000, 10_000).isEmpty());
    }
}
