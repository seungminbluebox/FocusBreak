package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class UsageDatabaseTest {
    private static final String DAY = "2026-11-14";
    private Context context;
    private String name;
    private UsageDatabase database;

    @Before
    public void openTestDatabase() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        name = "usage-test-" + UUID.randomUUID() + ".db";
        reopen();
    }

    @After
    public void removeTestDatabase() {
        database.close();
        context.deleteDatabase(name);
    }

    @Test
    public void retryAndUpdateOfOneCheckpointDoesNotDoubleCount() {
        UsageEntry first = entry("segment-a", DAY, "chrome", "example.com", 1_000);
        database.usage().save(List.of(first));
        database.usage().save(List.of(first));
        assertEquals(1_000, today(DAY).chromeMs);
        database.usage().save(List.of(entry("segment-a", DAY, "chrome", "example.com", 3_000)));
        assertEquals(3_000, today(DAY).chromeMs);
    }

    @Test
    public void reopeningDatabaseAndStartingRecorderPreservesEarlierUsage() {
        long start = Instant.parse("2026-11-14T01:00:00Z").toEpochMilli();
        ZoneId zone = ZoneId.of("Asia/Seoul");
        UsageRecorder.Target target = new UsageRecorder.Target("shorts", "", "WASTEFUL");
        UsageRecorder original = new UsageRecorder();
        original.observe(target, 0, start, zone);
        database.usage().save(original.observe(null, 4_000, start + 4_000, zone));
        database.close();
        reopen();
        assertEquals(4_000, today(DAY).shortsMs);
        UsageRecorder restarted = new UsageRecorder();
        assertTrue(restarted.observe(target, 60_000, start + 60_000, zone).isEmpty());
        database.usage().save(restarted.observe(null, 63_000, start + 63_000, zone));
        assertEquals(7_000, today(DAY).shortsMs);
    }

    @Test
    public void queryReturnsOnlyTheRequestedDay() {
        database.usage().save(List.of(
                entry("midnight", DAY, "shorts", "", 2_000),
                entry("midnight", "2026-11-15", "shorts", "", 3_000)));
        assertEquals(2_000, today(DAY).shortsMs);
        assertEquals(3_000, today("2026-11-15").shortsMs);
        assertEquals(0, today("2026-11-16").totalMs());
    }

    @Test
    public void queryGroupsHostsAndIncludesUnknownTimeInChromeOnly() {
        database.usage().save(List.of(
                entry("shorts", DAY, "shorts", "", 5_000),
                entry("first", DAY, "chrome", "example.com", 4_000),
                entry("second", DAY, "chrome", "example.com", 6_000),
                entry("unknown", DAY, "chrome", "", 2_000)));
        DailyUsage result = today(DAY);
        assertEquals(17_000, result.totalMs());
        assertEquals(12_000, result.chromeMs);
        assertEquals(2_000, result.unknownChromeMs);
        assertEquals(1, result.domains.size());
        assertEquals(10_000, result.domains.get(0).durationMs());
    }

    @Test
    public void dayWithoutRecordsHasZeroDurationsAndFiniteZeroShares() {
        database.usage().save(List.of(
                new UsageEntry("productive", DAY, "chrome", "example.com", "PRODUCTIVE", 5_000, null),
                entry("shorts", DAY, "shorts", "", 2_000)));
        assertEquals(7_000, today(DAY).totalMs());
        DailyUsage empty = today("2026-11-12");
        assertEquals("2026-11-12", empty.day);
        assertEquals(0, empty.totalMs());
        assertEquals(0, empty.shortsMs);
        assertEquals(0, empty.chromeMs);
        assertEquals(0, empty.productiveMs);
        assertEquals(0, empty.wastefulMs);
        assertEquals(0, empty.unclassifiedMs);
        assertEquals(0.0, empty.percentage(empty.productiveMs), 0.0);
        assertEquals(0.0, empty.percentage(empty.wastefulMs), 0.0);
        assertEquals(0.0, empty.percentage(empty.unclassifiedMs), 0.0);
        assertTrue(empty.domains.isEmpty());
    }

    @Test
    @SuppressLint("ApplySharedPref")
    public void changingAndRemovingRulesPreservesEarlierCategoriesAfterReopening() {
        String prefix = "test-rules-" + UUID.randomUUID() + "-";
        FocusSettings settings = new FocusSettings(new ContextWrapper(context) {
            @Override
            public SharedPreferences getSharedPreferences(String preferenceName, int mode) {
                return context.getSharedPreferences(prefix + preferenceName, mode);
            }
        });
        try {
            ZoneId zone = ZoneId.of("Asia/Seoul");
            long previousStart = Instant.parse("2026-11-13T01:00:00Z").toEpochMilli();
            long dayOffset = 86_400_000;
            UsageRecorder recorder = new UsageRecorder();
            settings.setRule("example.com", Domains.Rule.PRODUCTIVE);
            recorder.observe(target(settings), 0, previousStart, zone);
            database.usage().save(recorder.observe(null, 3_000, previousStart + 3_000, zone));

            long start = previousStart + dayOffset;
            recorder.observe(target(settings), dayOffset, start, zone);
            settings.setRule("example.com", Domains.Rule.WASTEFUL);
            database.usage().save(recorder.observe(target(settings), dayOffset + 2_000,
                    start + 2_000, zone));
            assertEquals(3_000, today("2026-11-13").productiveMs);
            assertEquals(2_000, today(DAY).productiveMs);
            database.usage().save(recorder.observe(target(settings), dayOffset + 6_000,
                    start + 6_000, zone));

            settings.setRule("example.com", Domains.Rule.UNREGISTERED);
            assertEquals(Domains.Rule.UNREGISTERED, settings.ruleFor("example.com"));
            database.usage().save(recorder.observe(target(settings), dayOffset + 6_000,
                    start + 6_000, zone));
            database.usage().save(recorder.observe(null, dayOffset + 7_000,
                    start + 7_000, zone));
            database.close();
            reopen();

            DailyUsage previous = today("2026-11-13");
            assertEquals(3_000, previous.productiveMs);
            assertEquals(0, previous.wastefulMs);
            assertEquals(0, previous.unclassifiedMs);
            assertEquals(100.0, previous.percentage(previous.productiveMs), 0.0);
            DailyUsage current = today(DAY);
            assertEquals(7_000, current.totalMs());
            assertEquals(2_000, current.productiveMs);
            assertEquals(4_000, current.wastefulMs);
            assertEquals(1_000, current.unclassifiedMs);
            assertEquals(1, current.domains.size());
            assertEquals(7_000, current.domains.get(0).durationMs());
        } finally {
            // Wait for pending apply() writes before deleting the isolated test preferences.
            context.getSharedPreferences(prefix + "domain_rules", Context.MODE_PRIVATE)
                    .edit().clear().commit();
            context.deleteSharedPreferences(prefix + "domain_rules");
            context.deleteSharedPreferences(prefix + "alert_settings");
        }
    }

    @Test
    public void reclassifyingUnregisteredTodayUpdatesOnlyMatchingUnregisteredRows() {
        database.usage().save(List.of(
                new UsageEntry("prev-unreg", "2026-11-13", "chrome", "example.com", "UNREGISTERED", 3_000, null),
                new UsageEntry("today-prod", DAY, "chrome", "example.com", "PRODUCTIVE", 2_000, null),
                new UsageEntry("today-unreg", DAY, "chrome", "example.com", "UNREGISTERED", 4_000, null),
                new UsageEntry("today-other", DAY, "chrome", "other.com", "UNREGISTERED", 5_000, null)));

        int updated = database.usage().reclassifyUnregisteredForDay(DAY, "example.com", "WASTEFUL");
        assertEquals(1, updated);

        DailyUsage previous = today("2026-11-13");
        assertEquals(3_000, previous.unclassifiedMs);
        assertEquals(0, previous.wastefulMs);

        DailyUsage current = today(DAY);
        assertEquals(2_000, current.productiveMs);
        assertEquals(4_000, current.wastefulMs);
        assertEquals(5_000, current.unclassifiedMs);
    }

    private UsageRecorder.Target target(FocusSettings settings) {
        return new UsageRecorder.Target("chrome", "example.com", settings.ruleFor("example.com").name());
    }

    private void reopen() {
        database = Room.databaseBuilder(context, UsageDatabase.class, name)
                .addMigrations(UsageDatabase.MIGRATION_1_2, UsageDatabase.MIGRATION_2_3).build();
    }

    private DailyUsage today(String day) {
        return database.usage().summaryForDay(day);
    }

    private UsageEntry entry(String id, String day, String kind, String host, long ms) {
        return new UsageEntry(id, day, kind, host, "UNREGISTERED", ms, null);
    }
}
