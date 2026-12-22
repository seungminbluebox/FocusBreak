package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class SourceSliceTest {
    private AppUsageReader.OsAppUsage app(String pkg, long duration) {
        return new AppUsageReader.OsAppUsage(pkg, pkg, duration);
    }

    private List<SourceSlice> slices(long shorts, AppUsageReader.OsAppUsage... apps) {
        DailyUsage room = new DailyUsage("2026-12-22", List.of(
                new UsageTotal("shorts", "", "WASTEFUL", shorts)), null);
        HybridDailyUsage day = new HybridDailyUsage(room, List.of(apps), key -> Domains.Rule.PRODUCTIVE);
        List<SourceSlice> slices = SourceSlice.build(day);
        assertEquals(day.totalMs(), slices.stream().mapToLong(SourceSlice::ms).sum());
        assertEquals(shorts, day.wastefulMs);
        return slices;
    }

    @Test public void emptyAndZeroSourcesAreOmitted() {
        assertTrue(slices(0, app("zero", 0)).isEmpty());
        var items = slices(0, app("b", 10), app("a", 10));
        assertEquals(2, items.size());
        assertEquals("a", items.get(0).apps().get(0).packageName());
        assertEquals("b", items.get(1).apps().get(0).packageName());
    }

    @Test public void keepsTopTwoAndMapsOnlyRemainderToOther() {
        var items = slices(40, app("com.google.android.youtube", 55), app("com.android.chrome", 10),
                app("small", 2), app("middle", 20), app("tiny", 1), app("large", 30));
        assertEquals(5, items.size());
        assertEquals(SourceSlice.Kind.SHORTS, items.get(0).kind());
        assertEquals(SourceSlice.Kind.WEB, items.get(1).kind());
        assertEquals("large", items.get(2).apps().get(0).packageName());
        assertEquals("middle", items.get(3).apps().get(0).packageName());
        assertEquals(SourceSlice.Kind.OTHER, items.get(4).kind());
        assertEquals(18, items.get(4).ms());
        assertTrue(items.get(4).includesRegular());
        assertEquals(List.of("small", "tiny"), items.get(4).apps().stream()
                .map(HybridDailyUsage.AppEntry::packageName).toList());
    }

    @Test public void regularVideoWithoutOtherRemainderHasItsOwnName() {
        var items = slices(0, app("com.google.android.youtube", 15), app("a", 5));
        assertEquals(2, items.size());
        assertEquals(SourceSlice.Kind.REGULAR, items.get(1).kind());
        assertEquals(15, items.get(1).ms());
    }
}
