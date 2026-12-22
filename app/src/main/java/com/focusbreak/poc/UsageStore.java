package com.focusbreak.poc;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.room.Room;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class UsageStore {
    record Result(DailyUsage usage, List<AppUsageReader.OsAppUsage> osApps, boolean failed) {
        Result(DailyUsage usage, boolean failed) {
            this(usage, List.of(), failed);
        }
    }

    record ReflectionResult(WeeklyUsage week, Map<String, Integer> rests,
            Map<String, DailyReflection> reflections) {
        int restedWeek() {
            return rests.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    private static UsageStore instance;
    private final Context appContext;
    private final UsageDatabase database;
    private final Map<String, UsageEntry> pending = new LinkedHashMap<>();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean writeFailed;

    static synchronized UsageStore get(Context context) {
        if (instance == null) {
            instance = new UsageStore(context.getApplicationContext());
        }
        return instance;
    }

    private UsageStore(Context context) {
        appContext = context.getApplicationContext();
        database = Room.databaseBuilder(appContext, UsageDatabase.class, "focusbreak-usage.db")
                .addMigrations(UsageDatabase.MIGRATION_1_2, UsageDatabase.MIGRATION_2_3).build();
        worker.scheduleWithFixedDelay(this::flush, 1, 1, TimeUnit.SECONDS);
    }

    void save(List<UsageEntry> entries, boolean flushSoon) {
        if (entries.isEmpty()) {
            return;
        }
        synchronized (pending) {
            for (UsageEntry entry : entries) {
                pending.put(key(entry), entry);
            }
        }
        if (flushSoon) {
            worker.execute(this::flush);
        }
    }

    void loadDay(LocalDate date, Consumer<Result> callback) {
        worker.execute(() -> {
            flush();
            Result result;
            try {
                String day = date.toString();
                DailyUsage roomUsage = database.usage().summaryForDay(day);
                List<AppUsageReader.OsAppUsage> osApps = AppUsageReader.readDay(appContext, date);
                result = new Result(roomUsage, osApps, writeFailed);
            } catch (RuntimeException error) {
                Log.e(FocusAccessibilityService.TAG, "usage_read_failed", error);
                result = new Result(null, List.of(), true);
            }
            Result loaded = result;
            main.post(() -> callback.accept(loaded));
        });
    }

    void loadWeek(LocalDate end, Consumer<ReflectionResult> callback) {
        worker.execute(() -> {
            flush();
            String start = end.minusDays(6).toString();
            String day = end.toString();
            UsageDao dao = database.usage();
            try {
                if (writeFailed) {
                    main.post(() -> callback.accept(null));
                    return;
                }
                WeeklyUsage week = new WeeklyUsage(end, dao.totalsBetween(start, day),
                        date -> AppUsageReader.readDay(appContext, date), new FocusSettings(appContext)::appRuleFor);
                ReflectionResult result = new ReflectionResult(week, dao.restsByDay(start, day),
                        dao.reflectionsBetween(start, day));
                main.post(() -> callback.accept(result));
            } catch (RuntimeException error) {
                Log.e(FocusAccessibilityService.TAG, "week_read_failed", error);
                main.post(() -> callback.accept(null));
            }
        });
    }

    void saveReflection(DailyReflection reflection, Consumer<Boolean> callback) {
        worker.execute(() -> {
            try {
                database.usage().saveReflection(reflection);
                main.post(() -> callback.accept(true));
            } catch (RuntimeException error) {
                Log.e(FocusAccessibilityService.TAG, "reflection_write_failed", error);
                main.post(() -> callback.accept(false));
            }
        });
    }

    void insertEvent(BreakEvent event, Runnable done) {
        worker.execute(() -> {
            try {
                database.usage().insertEvent(event);
            } catch (RuntimeException error) {
                Log.e(FocusAccessibilityService.TAG, "event_write_failed", error);
            } finally {
                if (done != null) done.run();
            }
        });
    }

    void checkGoal(LocalDate date, FocusSettings settings, Consumer<Long> callback) {
        worker.execute(() -> {
            flush();
            try {
                UsageDao dao = database.usage();
                String day = date.toString();
                if (dao.goalNotified(day)) {
                    main.post(() -> callback.accept(null));
                    return;
                }
                HybridDailyUsage usage = new HybridDailyUsage(dao.summaryForDay(day),
                        AppUsageReader.readDay(appContext, date), settings::appRuleFor);
                main.post(() -> callback.accept(usage.wastefulMs));
            } catch (RuntimeException error) {
                Log.e(FocusAccessibilityService.TAG, "goal_read_failed", error);
            }
        });
    }

    void reclassifyUnregisteredForDay(LocalDate date, String host, Domains.Rule rule, Runnable onDone) {
        if (rule == Domains.Rule.UNREGISTERED) {
            main.post(onDone);
            return;
        }
        worker.execute(() -> {
            flush();
            try {
                database.usage().reclassifyUnregisteredForDay(date.toString(), host, rule.name());
            } catch (RuntimeException error) {
                Log.e(FocusAccessibilityService.TAG, "usage_reclassify_failed", error);
            }
            main.post(onDone);
        });
    }

    private void flush() {
        List<UsageEntry> snapshot;
        synchronized (pending) {
            snapshot = new ArrayList<>(pending.values());
        }
        if (snapshot.isEmpty()) {
            return;
        }
        try {
            database.runInTransaction(() -> database.usage().save(snapshot));
            synchronized (pending) {
                for (UsageEntry entry : snapshot) {
                    pending.remove(key(entry), entry);
                }
            }
            writeFailed = false;
        } catch (RuntimeException error) {
            if (!writeFailed) {
                Log.e(FocusAccessibilityService.TAG, "usage_write_failed; will retry", error);
            }
            writeFailed = true;
        }
    }

    private String key(UsageEntry entry) {
        return entry.segmentId + "/" + entry.day;
    }
}
