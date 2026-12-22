package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.LocalDate;
import org.junit.Test;

public class StatisticsDateTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);
    private final StatisticsDate selection = new StatisticsDate(null);

    @Test
    public void defaultAndRestoredTodayFollowMidnight() {
        assertEquals(TODAY, selection.day(TODAY));
        StatisticsDate restored = new StatisticsDate(selection.savedDay());
        assertEquals(LocalDate.of(2026, 11, 15), restored.day(TODAY.plusDays(1)));
    }

    @Test
    public void selectedPastDaySurvivesMidnightAndRecreation() {
        selection.select(LocalDate.of(2026, 11, 12), TODAY);
        assertEquals(LocalDate.of(2026, 11, 12), selection.day(TODAY.plusDays(1)));
        StatisticsDate restored = new StatisticsDate(selection.savedDay());
        assertEquals(LocalDate.of(2026, 11, 12), restored.day(TODAY.plusDays(1)));
    }

    @Test
    public void previousAndNextCrossLeapDayAndReturnToFollowingToday() {
        LocalDate today = LocalDate.of(2024, 3, 1);
        selection.move(-1, today);
        assertEquals(LocalDate.of(2024, 2, 29), selection.day(today));
        selection.move(-1, today);
        assertEquals(LocalDate.of(2024, 2, 28), selection.day(today));
        selection.move(1, today);
        selection.move(1, today);
        assertNull(selection.savedDay());
        assertEquals(LocalDate.of(2024, 3, 2), selection.day(today.plusDays(1)));
    }

    @Test
    public void futureSelectionAndNextFromTodayStayAtToday() {
        selection.select(LocalDate.of(2026, 11, 12), TODAY);
        selection.select(LocalDate.of(2026, 11, 15), TODAY);
        selection.move(1, TODAY);
        assertEquals(TODAY, selection.day(TODAY));
        assertNull(selection.savedDay());
    }

    @Test
    public void previousStopsAtTheCalendarMinimum() {
        selection.select(LocalDate.of(1900, 1, 1), TODAY);
        selection.move(-1, TODAY);
        assertEquals(LocalDate.of(1900, 1, 1), selection.day(TODAY));
    }

    @Test
    public void movingTheClockBackClampsAFutureSelectionToToday() {
        selection.select(LocalDate.of(2026, 11, 13), TODAY);
        assertEquals(LocalDate.of(2026, 11, 13), selection.day(TODAY));
        assertEquals(LocalDate.of(2026, 11, 12), selection.day(TODAY.minusDays(2)));
        assertNull(selection.savedDay());
    }
}
