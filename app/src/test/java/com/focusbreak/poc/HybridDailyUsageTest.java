package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.Test;

public class HybridDailyUsageTest {
    @Test
    public void withoutOsAppsPreservesExactRoomTotalsAndShares() {
        DailyUsage room = new DailyUsage("2026-12-10", List.of(
                new UsageTotal("shorts", "", "WASTEFUL", 30_000),
                new UsageTotal("chrome", "github.com", "PRODUCTIVE", 50_000),
                new UsageTotal("chrome", "new.site", "UNREGISTERED", 20_000)), null);

        HybridDailyUsage hybrid = new HybridDailyUsage(room, List.of(), pkg -> Domains.Rule.UNREGISTERED);
        assertEquals(100_000L, hybrid.totalMs());
        assertEquals(50_000L, hybrid.productiveMs);
        assertEquals(30_000L, hybrid.wastefulMs);
        assertEquals(20_000L, hybrid.unclassifiedMs);
        assertEquals(0L, hybrid.regularYoutubeMs);
        assertEquals(0L, hybrid.otherAppsMs);
        assertFalse(hybrid.hasOtherSources());
        assertTrue(hybrid.otherApps.isEmpty());
    }

    @Test
    public void mergesOsAppsAndDissectsYoutubeIntoShortsAndRegular() {
        DailyUsage room = new DailyUsage("2026-12-10", List.of(
                new UsageTotal("shorts", "", "WASTEFUL", 40_000),
                new UsageTotal("chrome", "github.com", "PRODUCTIVE", 30_000),
                new UsageTotal("chrome", "reddit.com", "WASTEFUL", 10_000)), null);

        List<AppUsageReader.OsAppUsage> osApps = List.of(
                new AppUsageReader.OsAppUsage("com.google.android.youtube", "YouTube", 90_000),
                new AppUsageReader.OsAppUsage("com.android.chrome", "Chrome", 50_000),
                new AppUsageReader.OsAppUsage("notion.id", "Notion", 60_000),
                new AppUsageReader.OsAppUsage("com.game.fun", "Game", 20_000),
                new AppUsageReader.OsAppUsage("com.kakao.talk", "KakaoTalk", 30_000)
        );
        Map<String, Domains.Rule> rules = Map.of(
                HybridDailyUsage.YOUTUBE_RULE_KEY, Domains.Rule.PRODUCTIVE,
                "notion.id", Domains.Rule.PRODUCTIVE,
                "com.game.fun", Domains.Rule.WASTEFUL
        );

        HybridDailyUsage hybrid = new HybridDailyUsage(room, osApps,
                pkg -> rules.getOrDefault(pkg, Domains.Rule.UNREGISTERED));

        assertEquals(250_000L, hybrid.totalMs());
        assertEquals(40_000L, hybrid.shortsMs);
        assertEquals(50_000L, hybrid.regularYoutubeMs);
        assertEquals(50_000L, hybrid.chromeMs);
        assertEquals(110_000L, hybrid.otherAppsMs);
        // Productive: github 30k + regular YT 50k + Notion 60k = 140k
        assertEquals(140_000L, hybrid.productiveMs);
        // Wasteful: shorts 40k + reddit 10k + Game 20k = 70k
        assertEquals(70_000L, hybrid.wastefulMs);
        // Unclassified: extra Chrome 10k + KakaoTalk 30k = 40k
        assertEquals(40_000L, hybrid.unclassifiedMs);
        assertEquals(hybrid.totalMs(), hybrid.productiveMs + hybrid.wastefulMs + hybrid.unclassifiedMs);
        assertTrue(hybrid.hasOtherSources());
        assertEquals(3, hybrid.otherApps.size());
        assertEquals("Notion", hybrid.otherApps.get(0).displayName());
    }

    @Test
    public void shortsExceedingOsYoutubeNeverProducesNegativeRegularTime() {
        DailyUsage room = new DailyUsage("2026-12-10", List.of(
                new UsageTotal("shorts", "", "WASTEFUL", 50_000)), null);
        List<AppUsageReader.OsAppUsage> osApps = List.of(
                new AppUsageReader.OsAppUsage("app.morphe.android.youtube", "YouTube", 45_000));

        HybridDailyUsage hybrid = new HybridDailyUsage(room, osApps, pkg -> Domains.Rule.UNREGISTERED);
        assertEquals(50_000L, hybrid.totalMs());
        assertEquals(50_000L, hybrid.shortsMs);
        assertEquals(0L, hybrid.regularYoutubeMs);
    }

    @Test
    public void browserPackagesAreSummedBeforeComparingWithPrecision() {
        var apps = List.of(new AppUsageReader.OsAppUsage("com.android.chrome", "Chrome", 10),
                new AppUsageReader.OsAppUsage("com.sec.android.app.sbrowser", "Samsung", 21),
                new AppUsageReader.OsAppUsage("com.microsoft.emmx", "Edge", 30));
        for (long precise : List.of(40L, 80L)) {
            DailyUsage room = new DailyUsage("2026-12-22", List.of(
                    new UsageTotal("chrome", "github.com", "PRODUCTIVE", precise),
                    new UsageTotal("chrome", "", "UNREGISTERED", 5)), null);
            HybridDailyUsage day = new HybridDailyUsage(room, apps, key -> null);
            assertEquals(Math.max(61L, precise + 5), day.totalMs());
            assertEquals(day.totalMs(), day.chromeMs);
            assertEquals(day.totalMs() - precise, day.unknownWebMs);
            assertEquals(day.unclassifiedMs, day.unknownWebMs);
            assertTrue(day.otherApps.isEmpty());
        }
    }
}
