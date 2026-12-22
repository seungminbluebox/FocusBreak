package com.focusbreak.poc;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class DailyUsageTest {
    @Test
    public void chromeDomainTotalsAreIncludedOnlyOnce() {
        DailyUsage today = new DailyUsage("2026-11-14", List.of(
                new UsageTotal("shorts", "", "WASTEFUL", 5_000),
                new UsageTotal("chrome", "example.com", "PRODUCTIVE", 10_000),
                new UsageTotal("chrome", "developer.android.com", "WASTEFUL", 20_000),
                new UsageTotal("chrome", "", "UNREGISTERED", 3_000)), null);
        assertEquals(5_000, today.shortsMs);
        assertEquals(33_000, today.chromeMs);
        assertEquals(38_000, today.totalMs());
        assertEquals(3_000, today.unknownChromeMs);
        assertEquals(2, today.domains.size());
    }

    @Test
    public void emptyDayShowsZeroUsage() {
        DailyUsage today = new DailyUsage("2026-11-15", List.of(), null);
        assertEquals(0, today.totalMs());
        assertEquals(0, today.unknownChromeMs);
        assertTrue(today.domains.isEmpty());
        assertEquals(0, today.productiveMs);
        assertEquals(0, today.wastefulMs);
        assertEquals(0, today.unclassifiedMs);
        assertEquals(0.0, today.percentage(today.productiveMs), 0.0);
        assertEquals(0.0, today.percentage(today.wastefulMs), 0.0);
        assertEquals(0.0, today.percentage(today.unclassifiedMs), 0.0);
    }

    @Test
    public void categorySharesIncludeShortsAndUnclassifiedChromeInTheDenominator() {
        DailyUsage usage = new DailyUsage("2026-11-14", List.of(
                new UsageTotal("shorts", "", "WASTEFUL", 20_000),
                new UsageTotal("chrome", "work.test", "PRODUCTIVE", 40_000),
                new UsageTotal("chrome", "play.test", "WASTEFUL", 20_000),
                new UsageTotal("chrome", "new.test", "UNREGISTERED", 10_000),
                new UsageTotal("chrome", "", "UNREGISTERED", 10_000)), null);
        assertEquals(100_000, usage.totalMs());
        assertEquals(40_000, usage.productiveMs);
        assertEquals(40_000, usage.wastefulMs);
        assertEquals(20_000, usage.unclassifiedMs);
        assertEquals(40.0, usage.percentage(usage.productiveMs), 0.001);
        assertEquals(40.0, usage.percentage(usage.wastefulMs), 0.001);
        assertEquals(20.0, usage.percentage(usage.unclassifiedMs), 0.001);
    }

    @Test
    public void aHostWithMultipleRecordedCategoriesHasOneCombinedRankedTotal() {
        DailyUsage usage = new DailyUsage("2026-11-14", List.of(
                new UsageTotal("chrome", "other.test", "PRODUCTIVE", 8_000),
                new UsageTotal("chrome", "changed.test", "WASTEFUL", 6_000),
                new UsageTotal("chrome", "changed.test", "PRODUCTIVE", 4_000)), null);
        assertEquals(18_000, usage.totalMs());
        assertEquals(12_000, usage.productiveMs);
        assertEquals(6_000, usage.wastefulMs);
        assertEquals(2, usage.domains.size());
        assertEquals("changed.test", usage.domains.get(0).host());
        assertEquals(10_000, usage.domains.get(0).durationMs());
        assertEquals("other.test", usage.domains.get(1).host());
        assertEquals(List.of(
                new DailyUsage.DomainPart("other.test", 8_000, Domains.Rule.PRODUCTIVE),
                new DailyUsage.DomainPart("changed.test", 6_000, Domains.Rule.WASTEFUL),
                new DailyUsage.DomainPart("changed.test", 4_000, Domains.Rule.PRODUCTIVE)), usage.parts);
    }

    @Test
    public void equalDomainTotalsHaveStableAlphabeticalOrder() {
        DailyUsage usage = new DailyUsage("2026-11-14", List.of(
                new UsageTotal("chrome", "z.test", "PRODUCTIVE", 1_000),
                new UsageTotal("chrome", "a.test", "WASTEFUL", 1_000)), null);
        assertEquals("a.test", usage.domains.get(0).host());
        assertEquals("z.test", usage.domains.get(1).host());
    }

    @Test
    public void percentagesUseMillisecondsBeforeDisplayRounding() {
        DailyUsage usage = new DailyUsage("2026-11-14", List.of(
                new UsageTotal("chrome", "work.test", "PRODUCTIVE", 1),
                new UsageTotal("shorts", "", "WASTEFUL", 2)), null);
        assertEquals(33.333333, usage.percentage(usage.productiveMs), 0.000001);
        assertEquals(66.666667, usage.percentage(usage.wastefulMs), 0.000001);
    }

    @Test
    public void domainSummaryTracksWhetherUnregisteredUsageExists() {
        DailyUsage usage = new DailyUsage("2026-11-14", List.of(
                new UsageTotal("chrome", "mixed.test", "PRODUCTIVE", 4_000),
                new UsageTotal("chrome", "mixed.test", "UNREGISTERED", 2_000),
                new UsageTotal("chrome", "classified.test", "WASTEFUL", 5_000)), null);
        assertEquals("mixed.test", usage.domains.get(0).host());
        assertTrue(usage.domains.get(0).hasUnregistered());
        assertEquals("classified.test", usage.domains.get(1).host());
        assertFalse(usage.domains.get(1).hasUnregistered());
    }
}
