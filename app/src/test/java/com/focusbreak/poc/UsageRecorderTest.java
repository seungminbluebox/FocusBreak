package com.focusbreak.poc;

import static org.junit.Assert.*;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.Test;

public class UsageRecorderTest {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final long START = Instant.parse("2026-11-14T01:00:00Z").toEpochMilli();
    private static final UsageRecorder.Target SHORTS =
            new UsageRecorder.Target("shorts", "", "WASTEFUL");
    private static final UsageRecorder.Target EXAMPLE =
            new UsageRecorder.Target("chrome", "example.com", "PRODUCTIVE");
    private final UsageRecorder recorder = new UsageRecorder();

    @Test
    public void repeatedObservationsProduceCumulativeCheckpoints() {
        assertTrue(observe(SHORTS, 0).isEmpty());
        UsageEntry first = observe(SHORTS, 1_000).get(0);
        UsageEntry second = observe(SHORTS, 2_000).get(0);
        assertEquals(first.segmentId, second.segmentId);
        assertEquals(1_000, first.durationMs);
        assertEquals(2_000, second.durationMs);
        assertEquals("2026-11-14", second.day);
    }

    @Test
    public void stoppedTimeIsExcludedAndResumingCreatesDistinctStorageSegment() {
        observe(SHORTS, 0);
        UsageEntry stopped = observe(null, 1_000).get(0);
        assertEquals(1_000, stopped.durationMs);
        assertTrue(observe(null, 11_000).isEmpty());
        assertTrue(observe(SHORTS, 12_000).isEmpty());
        UsageEntry resumed = observe(null, 13_000).get(0);
        assertEquals(1_000, resumed.durationMs);
        assertNotEquals(stopped.segmentId, resumed.segmentId);
    }

    @Test
    public void domainAndUnknownChromeIntervalsStaySeparate() {
        observe(EXAMPLE, 0);
        UsageRecorder.Target unknown = new UsageRecorder.Target("chrome", "", "UNREGISTERED");
        UsageEntry known = observe(unknown, 1_000).get(0);
        UsageEntry missing = observe(null, 4_000).get(0);
        assertEquals("example.com", known.host);
        assertEquals(1_000, known.durationMs);
        assertEquals("", missing.host);
        assertEquals(3_000, missing.durationMs);
        assertNotEquals(known.segmentId, missing.segmentId);
    }

    @Test
    public void midnightSplitsUsageBetweenLocalDates() {
        long start = Instant.parse("2026-11-14T14:59:59Z").toEpochMilli();
        recorder.observe(SHORTS, 100, start, SEOUL);
        List<UsageEntry> entries = recorder.observe(SHORTS, 3_100, start + 3_000, SEOUL);
        assertEquals(2, entries.size());
        assertEquals("2026-11-14", entries.get(0).day);
        assertEquals(1_000, entries.get(0).durationMs);
        assertEquals("2026-11-15", entries.get(1).day);
        assertEquals(2_000, entries.get(1).durationMs);
        assertEquals(entries.get(0).segmentId, entries.get(1).segmentId);
    }

    @Test
    public void wallClockJumpDoesNotCreateExtraUsage() {
        recorder.observe(SHORTS, 0, START, SEOUL);
        UsageEntry before = recorder.observe(SHORTS, 1_000, START - 3_600_000, SEOUL).get(0);
        UsageEntry after = recorder.observe(null, 2_000, START + 86_400_000, SEOUL).get(0);
        assertEquals(1_000, before.durationMs);
        assertEquals(2_000, after.durationMs);
    }

    @Test
    public void daylightSavingDayUsesItsActualMidnight() {
        ZoneId zone = ZoneId.of("America/New_York");
        long start = Instant.parse("2026-03-08T05:00:00Z").toEpochMilli();
        long duration = 23 * 3_600_000L + 1_000;
        recorder.observe(SHORTS, 0, start, zone);
        List<UsageEntry> entries = recorder.observe(null, duration, start + duration, zone);
        assertEquals(23 * 3_600_000L, entries.get(0).durationMs);
        assertEquals("2026-03-09", entries.get(1).day);
        assertEquals(1_000, entries.get(1).durationMs);
    }

    @Test
    public void newRecorderDoesNotCountServiceDowntimeOrReuseIds() {
        observe(EXAMPLE, 0);
        UsageEntry old = observe(null, 1_000).get(0);
        UsageRecorder restarted = new UsageRecorder();
        assertTrue(restarted.observe(EXAMPLE, 60_000, START + 60_000, SEOUL).isEmpty());
        UsageEntry fresh = restarted.observe(null, 61_000, START + 61_000, SEOUL).get(0);
        assertEquals(1_000, fresh.durationMs);
        assertNotEquals(old.segmentId, fresh.segmentId);
    }

    private List<UsageEntry> observe(UsageRecorder.Target target, long elapsed) {
        return recorder.observe(target, elapsed, START + elapsed, SEOUL);
    }
}
