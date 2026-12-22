package com.focusbreak.poc;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AppUsageReader {
    record OsAppUsage(String packageName, String label, long durationMs) {}

    private AppUsageReader() {}

    static boolean hasUsageAccess(Context context) {
        AppOpsManager appOps = context.getSystemService(AppOpsManager.class);
        if (appOps == null) {
            return false;
        }
        int mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    static List<OsAppUsage> readDay(Context context, LocalDate day) {
        if ((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            String entries = context.getSharedPreferences("debug_os_demo_apps", Context.MODE_PRIVATE)
                    .getString(day.toString(), "");
            if (!entries.isEmpty()) {
                List<OsAppUsage> apps = new ArrayList<>();
                for (String entry : entries.split(";")) {
                    String[] parts = entry.split("\\|");
                    if (parts.length != 3 || parts[0].isEmpty() || parts[1].isEmpty()) continue;
                    try {
                        long ms = Long.parseLong(parts[2]);
                        if (ms > 0) apps.add(new OsAppUsage(parts[0], parts[1], ms));
                    } catch (NumberFormatException ignored) {
                        // Ignore invalid external sample rows.
                    }
                }
                if (!apps.isEmpty()) return apps;
            }
        }
        if (!hasUsageAccess(context)) {
            return List.of();
        }
        UsageStatsManager manager = context.getSystemService(UsageStatsManager.class);
        if (manager == null) {
            return List.of();
        }
        ZoneId zone = ZoneId.systemDefault();
        long startMs = day.atStartOfDay(zone).toInstant().toEpochMilli();
        long endOfDayMs = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long nowMs = System.currentTimeMillis();
        long endMs = day.equals(LocalDate.now(zone)) ? Math.min(endOfDayMs, nowMs) : endOfDayMs;
        if (endMs <= startMs) {
            return List.of();
        }

        UsageEvents raw = manager.queryEvents(startMs, endMs);
        if (raw == null) {
            return List.of();
        }

        List<UsageEventAggregator.Event> events = new ArrayList<>();
        UsageEvents.Event cursor = new UsageEvents.Event();
        while (raw.hasNextEvent()) {
            raw.getNextEvent(cursor);
            int type = cursor.getEventType();
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                events.add(new UsageEventAggregator.Event(cursor.getPackageName(),
                        UsageEventAggregator.EventKind.RESUMED, cursor.getTimeStamp()));
            } else if (type == UsageEvents.Event.ACTIVITY_PAUSED) {
                events.add(new UsageEventAggregator.Event(cursor.getPackageName(),
                        UsageEventAggregator.EventKind.PAUSED, cursor.getTimeStamp()));
            } else if (type == UsageEvents.Event.ACTIVITY_STOPPED) {
                events.add(new UsageEventAggregator.Event(cursor.getPackageName(),
                        UsageEventAggregator.EventKind.STOPPED, cursor.getTimeStamp()));
            }
        }

        Map<String, Long> totals = UsageEventAggregator.aggregateForegroundMs(events, startMs, endMs);
        if (totals.isEmpty()) {
            return List.of();
        }

        PackageManager pm = context.getPackageManager();
        Set<String> ignored = ignoredPackages(context, pm);
        List<OsAppUsage> results = new ArrayList<>();
        for (Map.Entry<String, Long> entry : totals.entrySet()) {
            String pkg = entry.getKey();
            long durationMs = entry.getValue();
            if (durationMs < 1_000L || ignored.contains(pkg)) {
                continue;
            }
            if (!MonitoredApps.isMonitored(pkg) && !isLaunchableOrKnown(pm, pkg)) {
                continue;
            }
            results.add(new OsAppUsage(pkg, resolveLabel(pm, pkg), durationMs));
        }
        return results;
    }

    private static Set<String> ignoredPackages(Context context, PackageManager pm) {
        Set<String> ignored = new HashSet<>();
        ignored.add(context.getPackageName());
        ignored.add("com.android.systemui");
        ignored.add("android");
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo info : pm.queryIntentActivities(home, 0)) {
            if (info.activityInfo != null && info.activityInfo.packageName != null) {
                ignored.add(info.activityInfo.packageName);
            }
        }
        return ignored;
    }

    private static boolean isLaunchableOrKnown(PackageManager pm, String pkg) {
        return pm.getLaunchIntentForPackage(pkg) != null;
    }

    private static String resolveLabel(PackageManager pm, String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(info);
            if (label != null && label.length() > 0) {
                return label.toString();
            }
        } catch (PackageManager.NameNotFoundException ignored) {
            // Fall back to package suffix when app was uninstalled or hidden.
        }
        int lastDot = pkg.lastIndexOf('.');
        return lastDot >= 0 && lastDot < pkg.length() - 1 ? pkg.substring(lastDot + 1) : pkg;
    }
}
