package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class ReflectionTest {
    private final LocalDate end = LocalDate.of(2026, 1, 2);

    @Test
    public void weekPadsMissingDaysAndCombinesOsWithoutDoubleCountingShorts() {
        WeeklyUsage week = new WeeklyUsage(end, Map.of(
                "2025-12-26", List.of(new UsageTotal("shorts", "", "WASTEFUL", 999_000)),
                "2026-01-01", List.of(new UsageTotal("shorts", "", "PRODUCTIVE", 10_000)),
                "2026-01-02", List.of(new UsageTotal("chrome", "example.com", "WASTEFUL", 5_000))),
                day -> day.equals(end.minusDays(1))
                        ? List.of(new AppUsageReader.OsAppUsage("com.google.android.youtube", "YT", 20_000))
                        : List.of(), key -> Domains.Rule.PRODUCTIVE);
        assertEquals(7, week.days.size());
        assertEquals("2025-12-27", week.days.get(0).room.day);
        assertEquals(0, week.days.get(0).totalMs());
        assertEquals(25_000, week.totalMs);
        assertEquals(60.0, week.wastefulPercent, 0.001);
        assertEquals(-5_000, week.changeMs);
    }

    @Test
    public void emptyWeekHasFinitePercentage() {
        WeeklyUsage week = new WeeklyUsage(end, Map.of(), day -> List.of(), key -> null);
        assertEquals(0L, week.totalMs);
        assertEquals(0.0, week.wastefulPercent, 0.0);
    }

    @Test
    public void dailyGoalRequiresOptInAndIncludesExactThreshold() {
        assertFalse(FocusSettings.goalReached(false, 60, 4_000_000));
        assertFalse(FocusSettings.goalReached(true, 60, 3_599_999));
        assertTrue(FocusSettings.goalReached(true, 60, 3_600_000));
        assertTrue(FocusSettings.goalReached(true, 60, 3_600_001));
    }

    @Test
    public void tagKeysAreStableUniqueAndIndependentOfLabels() {
        String tags = DailyReflection.encode(List.of("balance", "unknown", "tired", "balance"));
        assertEquals("tired,balance", tags);
        assertEquals(Set.of("tired", "balance"), new DailyReflection("day", tags, "", 0).selectedTags());
    }

    @Test
    public void firstVisibleLegacyTagIsShownUntilTheDayIsEdited() {
        var legacy = new DailyReflection("2026-12-20", "tired,unknown,search,habit", "memo", 1);
        assertEquals("search", legacy.selectedTag());
        assertEquals("tired,unknown,search,habit", legacy.tags);
        var changed = legacy.toggle("balance");
        assertEquals("balance", changed.tags);
        assertEquals(legacy.day, changed.day);
        assertEquals("memo", changed.note);
        assertEquals("", changed.toggle("balance").tags);
        assertEquals("", legacy.toggle("search").tags);
    }

    @Test
    public void blankAndUnknownKeysAreIgnored() {
        assertEquals("", DailyReflection.encode(List.of()));
        assertTrue(new DailyReflection("day", ",retired,", "", 0).selectedTags().isEmpty());
    }
}
