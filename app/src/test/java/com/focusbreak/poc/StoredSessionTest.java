package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.Test;

public class StoredSessionTest {
    private static final long START = Instant.parse("2026-11-14T01:00:00Z").toEpochMilli();
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final UsageRecorder.Target SHORTS = new UsageRecorder.Target("shorts", "", "WASTEFUL");
    private static final UsageRecorder.Target EXAMPLE =
            new UsageRecorder.Target("chrome", "example.com", "PRODUCTIVE");
    private final UsageRecorder recorder = new UsageRecorder();

    @Test
    public void nineteenPointNineNineNineSecondGapKeepsIdButExcludesAbsence() {
        observe(SHORTS, 0);
        UsageEntry first = observe(null, 1_000).get(0);
        observe(SHORTS, 20_999);
        UsageEntry resumed = observe(null, 23_999).get(0);
        assertNotNull(first.sessionId);
        assertEquals(first.sessionId, resumed.sessionId);
        assertNotEquals(first.segmentId, resumed.segmentId);
        assertEquals(1_000, first.durationMs);
        assertEquals(3_000, resumed.durationMs);
    }

    @Test
    public void exactlyTwentySecondGapCreatesAnotherStoredSession() {
        assertNewSessionAfterGap(20_000);
    }

    @Test
    public void twentyFiveSecondGapCreatesAnotherStoredSession() {
        assertNewSessionAfterGap(25_000);
    }

    @Test
    public void anotherDomainHasItsOwnSessionAndTime() {
        UsageRecorder.Target other = new UsageRecorder.Target("chrome", "other.test", "WASTEFUL");
        observe(EXAMPLE, 0);
        UsageEntry first = observe(other, 1_000).get(0);
        UsageEntry second = observe(EXAMPLE, 11_000).get(0);
        UsageEntry resumed = observe(null, 13_000).get(0);
        assertNotNull(first.sessionId);
        assertEquals(first.sessionId, resumed.sessionId);
        assertNotEquals(first.sessionId, second.sessionId);
        assertEquals(1_000, first.durationMs);
        assertEquals(10_000, second.durationMs);
        assertEquals(2_000, resumed.durationMs);
    }

    @Test
    public void categoryChangeSplitsUsageRowsButPreservesTheSession() {
        observe(EXAMPLE, 0);
        UsageEntry productive = observe(new UsageRecorder.Target("chrome", "example.com", "WASTEFUL"), 2_000).get(0);
        UsageEntry wasteful = observe(null, 5_000).get(0);
        assertNotNull(productive.sessionId);
        assertEquals(productive.sessionId, wasteful.sessionId);
        assertNotEquals(productive.segmentId, wasteful.segmentId);
        assertEquals("PRODUCTIVE", productive.category);
        assertEquals("WASTEFUL", wasteful.category);
        assertEquals(2_000, productive.durationMs);
        assertEquals(3_000, wasteful.durationMs);
    }

    @Test
    public void unknownChromeIsRecordedWithoutInventingASession() {
        observe(EXAMPLE, 0);
        UsageEntry first = observe(new UsageRecorder.Target("chrome", "", "UNREGISTERED"), 1_000).get(0);
        UsageEntry unknown = observe(EXAMPLE, 11_000).get(0);
        UsageEntry resumed = observe(null, 13_000).get(0);
        assertNotNull(first.sessionId);
        assertNull(unknown.sessionId);
        assertEquals(10_000, unknown.durationMs);
        assertEquals(first.sessionId, resumed.sessionId);
        assertEquals(2_000, resumed.durationMs);
    }

    @Test
    public void midnightKeepsOneSessionWhileSplittingDailyDurations() {
        long midnightStart = Instant.parse("2026-11-14T14:59:59Z").toEpochMilli();
        recorder.observe(SHORTS, 0, midnightStart, ZONE);
        List<UsageEntry> parts = recorder.observe(null, 3_000, midnightStart + 3_000, ZONE);
        assertNotNull(parts.get(0).sessionId);
        assertEquals(parts.get(0).sessionId, parts.get(1).sessionId);
        assertEquals("2026-11-14", parts.get(0).day);
        assertEquals("2026-11-15", parts.get(1).day);
        assertEquals(1_000, parts.get(0).durationMs);
        assertEquals(2_000, parts.get(1).durationMs);
    }

    @Test
    public void restartingTheRecorderCreatesANewIdAndExcludesDowntime() {
        observe(EXAMPLE, 0);
        UsageEntry old = observe(null, 1_000).get(0);
        UsageRecorder restarted = new UsageRecorder();
        restarted.observe(EXAMPLE, 2_000, START + 2_000, ZONE);
        UsageEntry fresh = restarted.observe(null, 5_000, START + 5_000, ZONE).get(0);
        assertNotNull(old.sessionId);
        assertNotNull(fresh.sessionId);
        assertNotEquals(old.sessionId, fresh.sessionId);
        assertEquals(1_000, old.durationMs);
        assertEquals(3_000, fresh.durationMs);
    }

    private void assertNewSessionAfterGap(long gapMs) {
        observe(SHORTS, 0);
        UsageEntry first = observe(null, 1_000).get(0);
        observe(SHORTS, 1_000 + gapMs);
        UsageEntry fresh = observe(null, 4_000 + gapMs).get(0);
        assertNotNull(first.sessionId);
        assertNotNull(fresh.sessionId);
        assertNotEquals(first.sessionId, fresh.sessionId);
        assertEquals(3_000, fresh.durationMs);
    }

    private List<UsageEntry> observe(UsageRecorder.Target target, long elapsed) {
        return recorder.observe(target, elapsed, START + elapsed, ZONE);
    }
}
