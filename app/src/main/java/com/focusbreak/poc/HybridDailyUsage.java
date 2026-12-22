package com.focusbreak.poc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

final class HybridDailyUsage {
    static final String YOUTUBE_RULE_KEY = "youtube_regular";

    enum XrayKind { NONE, YOUTUBE, CHROME }

    record AppEntry(
            String packageName,
            String displayName,
            long totalMs,
            Domains.Rule rule,
            XrayKind xrayKind,
            long shortsMs,
            long regularYoutubeMs) {}

    final DailyUsage room;
    final long shortsMs;
    final long regularYoutubeMs;
    final long chromeMs;
    final long unknownWebMs;
    final Domains.Rule regularRule;
    final long otherAppsMs;
    final long productiveMs;
    final long wastefulMs;
    final long unclassifiedMs;
    final List<AppEntry> apps;
    final List<AppEntry> otherApps;

    HybridDailyUsage(DailyUsage room, List<AppUsageReader.OsAppUsage> osApps,
            Function<String, Domains.Rule> appRuleLookup) {
        this.room = room;

        long osYoutubeMs = 0L;
        long osBrowserMs = 0L;
        List<AppUsageReader.OsAppUsage> externalApps = new ArrayList<>();
        for (AppUsageReader.OsAppUsage app : osApps) {
            if (MonitoredApps.isYouTube(app.packageName())) {
                osYoutubeMs += app.durationMs();
            } else if (MonitoredApps.isBrowser(app.packageName())) {
                osBrowserMs += app.durationMs();
            } else if (app.durationMs() > 0L) {
                externalApps.add(app);
            }
        }

        this.shortsMs = room.shortsMs;
        long youtubeTotalMs = Math.max(osYoutubeMs, room.shortsMs);
        this.regularYoutubeMs = Math.max(0L, youtubeTotalMs - room.shortsMs);

        this.chromeMs = Math.max(osBrowserMs, room.chromeMs);
        long chromeExtraUnclassifiedMs = Math.max(0L, this.chromeMs - room.chromeMs);

        unknownWebMs = room.unknownChromeMs + chromeExtraUnclassifiedMs;
        long prod = room.productiveMs;
        long waste = room.wastefulMs;
        long unclass = room.unclassifiedMs + chromeExtraUnclassifiedMs;

        Domains.Rule ytRegularRule = appRuleLookup.apply(YOUTUBE_RULE_KEY);
        if (ytRegularRule == null) {
            ytRegularRule = Domains.Rule.UNREGISTERED;
        }
        regularRule = ytRegularRule;
        if (regularYoutubeMs > 0L) {
            if (ytRegularRule == Domains.Rule.PRODUCTIVE) {
                prod += regularYoutubeMs;
            } else if (ytRegularRule == Domains.Rule.WASTEFUL) {
                waste += regularYoutubeMs;
            } else {
                unclass += regularYoutubeMs;
            }
        }

        List<AppEntry> allEntries = new ArrayList<>();
        List<AppEntry> nonXrayEntries = new ArrayList<>();
        long otherSum = 0L;

        for (AppUsageReader.OsAppUsage app : externalApps) {
            Domains.Rule rule = appRuleLookup.apply(app.packageName());
            if (rule == null) {
                rule = Domains.Rule.UNREGISTERED;
            }
            otherSum += app.durationMs();
            if (rule == Domains.Rule.PRODUCTIVE) {
                prod += app.durationMs();
            } else if (rule == Domains.Rule.WASTEFUL) {
                waste += app.durationMs();
            } else {
                unclass += app.durationMs();
            }
            AppEntry entry = new AppEntry(app.packageName(), app.label(), app.durationMs(),
                    rule, XrayKind.NONE, 0L, 0L);
            allEntries.add(entry);
            nonXrayEntries.add(entry);
        }

        if (youtubeTotalMs > 0L) {
            allEntries.add(new AppEntry(YOUTUBE_RULE_KEY, "YouTube", youtubeTotalMs,
                    ytRegularRule, XrayKind.YOUTUBE, shortsMs, regularYoutubeMs));
        }
        if (chromeMs > 0L) {
            allEntries.add(new AppEntry(MonitoredApps.CHROME, "Chrome", chromeMs,
                    Domains.Rule.UNREGISTERED, XrayKind.CHROME, 0L, 0L));
        }

        Comparator<AppEntry> byUsageDesc = Comparator.comparingLong(AppEntry::totalMs).reversed()
                .thenComparing(AppEntry::displayName).thenComparing(AppEntry::packageName);
        allEntries.sort(byUsageDesc);
        nonXrayEntries.sort(byUsageDesc);

        this.otherAppsMs = otherSum;
        this.productiveMs = prod;
        this.wastefulMs = waste;
        this.unclassifiedMs = unclass;
        this.apps = allEntries;
        this.otherApps = nonXrayEntries;
    }

    long totalMs() {
        return shortsMs + regularYoutubeMs + chromeMs + otherAppsMs;
    }

    long otherSourcesMs() {
        return regularYoutubeMs + otherAppsMs;
    }

    boolean hasOtherSources() {
        return otherSourcesMs() > 0L;
    }

    double percentage(long durationMs) {
        return totalMs() == 0L ? 0.0 : durationMs * 100.0 / totalMs();
    }
}
