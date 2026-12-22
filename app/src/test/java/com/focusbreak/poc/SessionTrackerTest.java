package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SessionTrackerTest {
    private final SessionTracker tracker = new SessionTracker();

    @Test
    public void repeatedObservationsKeepTheSameSession() {
        tracker.observe("shorts", 100);
        SessionTracker.Session first = tracker.active();
        tracker.observe("shorts", 500);
        tracker.observe("shorts", 900);
        assertSame(first, tracker.active());
        assertEquals(800, first.usageAt(900));
    }

    @Test
    public void tenSecondAbsenceIsExcludedFromResumedUsage() {
        tracker.observe("shorts", 100);
        SessionTracker.Session first = tracker.active();
        tracker.observe(null, 1_100);
        assertNull(tracker.active());
        assertEquals(1_000, first.usageAt(11_100));
        tracker.observe("shorts", 11_100);
        assertSame(first, tracker.active());
        assertEquals(1_500, first.usageAt(11_600));
    }

    @Test
    public void justBelowTwentySecondsRetainsTheSession() {
        tracker.observe("shorts", 0);
        SessionTracker.Session first = tracker.active();
        tracker.observe(null, 1_000);
        tracker.observe("shorts", 20_999);
        assertSame(first, tracker.active());
        assertEquals(1_000, first.usageAt(20_999));
    }

    @Test
    public void exactlyTwentySecondsStartsWithZeroUsage() {
        tracker.observe("shorts", 0);
        SessionTracker.Session first = tracker.active();
        tracker.observe(null, 1_000);
        tracker.observe("shorts", 21_000);
        assertNotSame(first, tracker.active());
        assertEquals(0, tracker.active().usageAt(21_000));
    }

    @Test
    public void twentyFiveSecondsStartsWithZeroUsage() {
        tracker.observe("shorts", 0);
        SessionTracker.Session first = tracker.active();
        tracker.observe(null, 1_000);
        tracker.observe(null, 20_000);
        tracker.observe("shorts", 26_000);
        assertNotSame(first, tracker.active());
        assertEquals(0, tracker.active().usageAt(26_000));
    }

    @Test
    public void switchingBetweenDomainsAccountsForEachSeparately() {
        tracker.observe("example.com", 0);
        SessionTracker.Session first = tracker.active();
        tracker.observe("developer.android.com", 1_000);
        SessionTracker.Session second = tracker.active();
        tracker.observe("example.com", 7_000);
        assertSame(first, tracker.active());
        assertEquals(1_000, first.usageAt(7_000));
        assertEquals(6_000, second.usageAt(10_000));
    }

    @Test
    public void missingNodePausesAndResumesTheSameSession() {
        tracker.observe("shorts", 0);
        SessionTracker.Session first = tracker.active();
        tracker.observe(null, 600);
        tracker.observe("shorts", 800);
        assertSame(first, tracker.active());
        assertEquals(600, first.usageAt(800));
    }

    @Test
    public void firstAndRepeatAlertsUseOnlyAccumulatedUsage() {
        tracker.observe("shorts", 0);
        SessionTracker.Session session = tracker.active();
        assertFalse(session.alertDue(9_999, 10_000, 5_000));
        assertTrue(session.alertDue(10_000, 10_000, 5_000));
        session.recordAlert(10_000);
        assertFalse(session.alertDue(10_000, 10_000, 5_000));
        tracker.observe(null, 11_000);
        assertFalse(session.alertDue(20_000, 10_000, 5_000));
        tracker.observe("shorts", 21_000);
        assertFalse(session.alertDue(24_999, 10_000, 5_000));
        assertTrue(session.alertDue(25_000, 10_000, 5_000));
    }

    @Test
    public void snoozeReplacesOneRepeatFromTapThenRestoresInterval() {
        tracker.observe("shorts", 100);
        SessionTracker.Session session = tracker.active();
        session.recordAlert(900_100);
        tracker.snooze(session.storageId, 903_100, 300_000);
        assertFalse(session.alertDue(1_203_099, 900_000, 60_000));
        assertTrue(session.alertDue(1_203_100, 900_000, 60_000));
        assertEquals(1_203_000, session.usageAt(1_203_100));
        session.recordAlert(1_203_100);
        assertFalse(session.alertDue(1_263_099, 900_000, 60_000));
        assertTrue(session.alertDue(1_263_100, 900_000, 60_000));
    }

    @Test
    public void snoozeInNotificationShadeExcludesPausedTime() {
        tracker.observe("example.com", 0);
        SessionTracker.Session session = tracker.active();
        session.recordAlert(10_000);
        tracker.observe(null, 12_000);
        tracker.snooze(session.storageId, 13_000, 10_000);
        tracker.observe("example.com", 18_000);
        assertFalse(session.alertDue(27_999, 10_000, 10_000));
        assertTrue(session.alertDue(28_000, 10_000, 10_000));
        assertEquals(22_000, session.usageAt(28_000));
    }

    @Test
    public void oldNotificationNeverSnoozesNewSessionForSameTarget() {
        tracker.observe("shorts", 0);
        String old = tracker.active().storageId;
        tracker.observe(null, 10_000);
        tracker.observe("shorts", 30_000);
        tracker.snooze(old, 31_000, 300_000);
        assertTrue(tracker.active().alertDue(40_000, 10_000, 10_000));
    }
}
