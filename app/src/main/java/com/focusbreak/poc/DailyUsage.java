package com.focusbreak.poc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class DailyUsage {
    record DomainUsage(String host, long durationMs, boolean hasUnregistered) {}

    record DomainPart(String host, long durationMs, Domains.Rule rule) {}
    final List<DomainPart> parts = new ArrayList<>();
    long longestShortsMs;
    int rests;
    final String day;
    final SessionUsage longestSession;
    long shortsMs;
    long chromeMs;
    long unknownChromeMs;
    long productiveMs;
    long wastefulMs;
    long unclassifiedMs;
    final List<DomainUsage> domains = new ArrayList<>();

    DailyUsage(String day, List<UsageTotal> entries, SessionUsage longestSession) {
        this.day = day;
        this.longestSession = longestSession;
        Map<String, Long> domainTotals = new HashMap<>();
        Set<String> unregisteredHosts = new HashSet<>();
        for (UsageTotal entry : entries) {
            if (entry.kind.equals("shorts")) {
                shortsMs += entry.durationMs;
                wastefulMs += entry.durationMs;
            } else if (entry.kind.equals("chrome")) {
                chromeMs += entry.durationMs;
                if (entry.host.isEmpty()) {
                    unknownChromeMs += entry.durationMs;
                    unclassifiedMs += entry.durationMs;
                } else {
                    parts.add(new DomainPart(entry.host, entry.durationMs, Domains.Rule.valueOf(entry.category)));
                    domainTotals.merge(entry.host, entry.durationMs, Long::sum);
                    if (entry.category.equals("PRODUCTIVE")) {
                        productiveMs += entry.durationMs;
                    } else if (entry.category.equals("WASTEFUL")) {
                        wastefulMs += entry.durationMs;
                    } else {
                        unclassifiedMs += entry.durationMs;
                        if (entry.durationMs > 0) {
                            unregisteredHosts.add(entry.host);
                        }
                    }
                }
            }
        }
        parts.sort(Comparator.comparingLong(DomainPart::durationMs).reversed().thenComparing(DomainPart::host));
        domainTotals.forEach((host, duration) -> domains.add(
                new DomainUsage(host, duration, unregisteredHosts.contains(host))));
        domains.sort(Comparator.comparingLong(DomainUsage::durationMs).reversed()
                .thenComparing(DomainUsage::host));
    }

    long totalMs() {
        return shortsMs + chromeMs;
    }

    double percentage(long durationMs) {
        return totalMs() == 0 ? 0 : durationMs * 100.0 / totalMs();
    }
}
