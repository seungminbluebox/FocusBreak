package com.focusbreak.poc;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

final class WeeklyUsage {
    final List<HybridDailyUsage> days = new ArrayList<>(7);
    final long totalMs;
    final double wastefulPercent;
    final long changeMs;

    WeeklyUsage(LocalDate end, Map<String, List<UsageTotal>> totals,
            Function<LocalDate, List<AppUsageReader.OsAppUsage>> osUsage,
            Function<String, Domains.Rule> rules) {
        long total = 0;
        long waste = 0;
        for (int i = 6; i >= 0; i--) {
            LocalDate date = end.minusDays(i);
            String day = date.toString();
            DailyUsage room = new DailyUsage(day, totals.getOrDefault(day, List.of()), null);
            HybridDailyUsage hybrid = new HybridDailyUsage(room, osUsage.apply(date), rules);
            days.add(hybrid);
            total += hybrid.totalMs();
            waste += hybrid.wastefulMs;
        }
        totalMs = total;
        wastefulPercent = total == 0 ? 0 : 100.0 * waste / total;
        changeMs = days.get(6).wastefulMs - days.get(5).wastefulMs;
    }
}
