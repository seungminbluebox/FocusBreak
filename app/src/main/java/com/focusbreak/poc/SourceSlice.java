package com.focusbreak.poc;

import java.util.ArrayList;
import java.util.List;

record SourceSlice(Kind kind, long ms, List<HybridDailyUsage.AppEntry> apps, boolean includesRegular) {
    enum Kind { SHORTS, WEB, FIRST, SECOND, REGULAR, OTHER }

    static List<SourceSlice> build(HybridDailyUsage day) {
        List<SourceSlice> result = new ArrayList<>();
        if (day.shortsMs > 0) result.add(new SourceSlice(Kind.SHORTS, day.shortsMs, List.of(), false));
        if (day.chromeMs > 0) result.add(new SourceSlice(Kind.WEB, day.chromeMs, List.of(), false));
        List<HybridDailyUsage.AppEntry> apps = day.otherApps;
        long remaining = day.otherSourcesMs();
        for (int i = 0; i < Math.min(2, apps.size()); i++) {
            var app = apps.get(i);
            result.add(new SourceSlice(i == 0 ? Kind.FIRST : Kind.SECOND, app.totalMs(), List.of(app), false));
            remaining -= app.totalMs();
        }
        if (apps.size() > 2) {
            result.add(new SourceSlice(Kind.OTHER, remaining, apps.subList(2, apps.size()), day.regularYoutubeMs > 0));
        } else if (day.regularYoutubeMs > 0) {
            result.add(new SourceSlice(Kind.REGULAR, remaining, List.of(), true));
        }
        return result;
    }
}
