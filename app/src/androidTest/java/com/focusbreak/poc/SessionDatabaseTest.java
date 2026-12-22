package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class SessionDatabaseTest {
    private static final String DAY = "2026-11-14";
    private static final long START = Instant.parse("2026-11-14T01:00:00Z").toEpochMilli();
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final UsageRecorder.Target SHORTS = new UsageRecorder.Target("shorts", "", "WASTEFUL");
    private Context context;
    private String name;
    private UsageDatabase database;
    private UsageRecorder recorder;

    @Before
    public void openIsolatedDatabase() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        name = "session-test-" + UUID.randomUUID() + ".db";
        recorder = new UsageRecorder();
        reopen();
    }

    @After
    public void removeIsolatedDatabase() {
        database.close();
        context.deleteDatabase(name);
    }

    @Test
    public void shortGapIsOnePersistedSessionWithoutAbsenceOrDuplicateCheckpoints() {
        record(SHORTS, 0);
        record(null, 1_000);
        String id = longest(DAY).sessionId;
        record(SHORTS, 20_999);
        record(SHORTS, 22_999);
        List<UsageEntry> finalCheckpoint = recorder.observe(null, 23_999, START + 23_999, ZONE);
        database.usage().save(finalCheckpoint);
        database.usage().save(finalCheckpoint);
        assertEquals(4_000, database.usage().summaryForDay(DAY).totalMs());
        assertEquals(id, longest(DAY).sessionId);
        assertEquals(4_000, longest(DAY).durationMs);
        assertEquals(1, sessionCount());
        database.close();
        reopen();
        assertEquals(id, longest(DAY).sessionId);
        assertEquals(4_000, longest(DAY).durationMs);
    }

    @Test
    public void exactlyTwentySecondGapPersistsTwoSessions() {
        assertLongGap(20_000);
    }

    @Test
    public void twentyFiveSecondGapPersistsTwoSessions() {
        assertLongGap(25_000);
    }

    @Test
    public void categoryChangesCombineForLongestButUnknownChromeDoesNot() {
        UsageRecorder.Target productive = new UsageRecorder.Target("chrome", "example.com", "PRODUCTIVE");
        UsageRecorder.Target wasteful = new UsageRecorder.Target("chrome", "example.com", "WASTEFUL");
        record(productive, 0);
        record(wasteful, 2_000);
        record(new UsageRecorder.Target("chrome", "", "UNREGISTERED"), 5_000);
        record(wasteful, 15_000);
        record(null, 17_000);
        DailyUsage usage = database.usage().summaryForDay(DAY);
        assertEquals(17_000, usage.totalMs());
        assertEquals(2_000, usage.productiveMs);
        assertEquals(5_000, usage.wastefulMs);
        assertEquals(10_000, usage.unclassifiedMs);
        assertEquals(7_000, usage.longestSession.durationMs);
        assertEquals("example.com", usage.longestSession.host);
        assertEquals(1, sessionCount());
    }

    @Test
    public void midnightUsesOnlyEachDaysPartOfTheSameSession() {
        long start = Instant.parse("2026-11-14T14:59:59Z").toEpochMilli();
        recorder.observe(SHORTS, 0, start, ZONE);
        database.usage().save(recorder.observe(null, 3_000, start + 3_000, ZONE));
        assertEquals(1_000, longest(DAY).durationMs);
        assertEquals(2_000, longest("2026-11-15").durationMs);
        assertEquals(longest(DAY).sessionId, longest("2026-11-15").sessionId);
        assertNull(longest("2026-11-16"));
    }

    @Test
    public void recorderRestartPreservesOldLongestAndStartsADifferentSession() {
        record(SHORTS, 0);
        record(null, 4_000);
        String oldId = longest(DAY).sessionId;
        database.close();
        reopen();
        recorder = new UsageRecorder();
        record(SHORTS, 5_000);
        List<UsageEntry> fresh = recorder.observe(null, 8_000, START + 8_000, ZONE);
        database.usage().save(fresh);
        assertNotEquals(oldId, fresh.get(0).sessionId);
        assertEquals(7_000, database.usage().summaryForDay(DAY).totalMs());
        assertEquals(oldId, longest(DAY).sessionId);
        assertEquals(4_000, longest(DAY).durationMs);
        assertEquals(2, sessionCount());
    }

    @Test
    public void migrationPreservesEveryLegacyFieldAndNewSessionsCanBeAdded() throws Exception {
        database.close();
        context.deleteDatabase(name);
        createLegacyDatabase(1);
        reopen();
        DailyUsage migrated = database.usage().summaryForDay(DAY);
        assertEquals(10_000, migrated.totalMs());
        assertEquals(4_000, migrated.productiveMs);
        assertEquals(6_000, migrated.wastefulMs);
        assertNull(migrated.longestSession);
        try (Cursor rows = database.query("SELECT segmentId, day, kind, host, category, durationMs, sessionId "
                + "FROM usage_entries ORDER BY segmentId", new Object[0])) {
            assertEquals(3, rows.getCount());
            assertRow(rows, "old-chrome", DAY, "chrome", "example.com", "PRODUCTIVE", 4_000);
            assertRow(rows, "old-previous", "2026-11-13", "chrome", "other.test", "UNREGISTERED", 2_000);
            assertRow(rows, "old-shorts", DAY, "shorts", "", "WASTEFUL", 6_000);
        }
        record(SHORTS, 0);
        record(null, 3_000);
        database.close();
        reopen();
        assertEquals(13_000, database.usage().summaryForDay(DAY).totalMs());
        assertEquals(4_000, database.usage().summaryForDay(DAY).productiveMs);
        assertEquals(3_000, longest(DAY).durationMs);
        assertEquals(2_000, database.usage().summaryForDay("2026-11-13").unclassifiedMs);
        assertEquals(1, sessionCount());
    }

    @Test
    public void versionTwoKeepsSessionAndSupportsEventsAndReflectionUpsert() throws Exception {
        database.close();
        context.deleteDatabase(name);
        createLegacyDatabase(2);
        reopen();
        UsageDao dao = database.usage();
        assertEquals("session-v2", longest(DAY).sessionId);
        assertEquals(6_000, longest(DAY).durationMs);
        assertEquals(10_000, dao.summaryForDay(DAY).totalMs());
        assertEquals(2, dao.totalsBetween("2026-11-13", DAY).size());
        try (Cursor row = database.query("SELECT * FROM usage_entries WHERE segmentId = 'old-chrome'"
                + " AND day = '2026-11-14' AND kind = 'chrome' AND host = 'example.com'"
                + " AND category = 'PRODUCTIVE' AND durationMs = 4000 AND sessionId IS NULL", new Object[0])) {
            assertEquals(1, row.getCount());
        }
        assertTrue(!dao.goalNotified(DAY));
        dao.insertEvent(new BreakEvent(DAY, START, "DAILY_GOAL", "daily_goal", "", "NOTIFIED"));
        dao.insertEvent(new BreakEvent(DAY, START, "SESSION", "shorts", "", "RESTED"));
        dao.insertEvent(new BreakEvent(DAY, START, "SESSION", "shorts", "", "SNOOZED"));
        dao.insertEvent(new BreakEvent("2026-11-08", START, "SESSION", "chrome", "example.com", "RESTED"));
        dao.saveReflection(new DailyReflection(DAY, "habit", "first", START));
        dao.saveReflection(new DailyReflection(DAY, "balance", "second", START + 1));
        database.close();
        reopen();
        dao = database.usage();
        assertTrue(dao.goalNotified(DAY));
        assertEquals(1, dao.restedOn(DAY));
        assertEquals(2, dao.restedBetween("2026-11-08", DAY));
        assertEquals("balance", dao.reflectionOn(DAY).tags);
        assertEquals("second", dao.reflectionOn(DAY).note);
        assertEquals(START + 1, dao.reflectionOn(DAY).updatedAtMs);
        assertNull(dao.reflectionOn("2026-11-13"));
    }

    private void createLegacyDatabase(int version) throws Exception {
        JSONObject schema;
        try (InputStream input = InstrumentationRegistry.getInstrumentation().getContext().getAssets()
                .open("com.focusbreak.poc.UsageDatabase/" + version + ".json")) {
            schema = new JSONObject(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getJSONObject("database");
        }
        try (SQLiteDatabase old = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)) {
            JSONObject entity = schema.getJSONArray("entities").getJSONObject(0);
            old.execSQL(entity.getString("createSql").replace("${TABLE_NAME}", "usage_entries"));
            JSONArray indices = entity.getJSONArray("indices");
            for (int index = 0; index < indices.length(); index++) {
                old.execSQL(indices.getJSONObject(index).getString("createSql").replace("${TABLE_NAME}", "usage_entries"));
            }
            JSONArray setup = schema.getJSONArray("setupQueries");
            for (int index = 0; index < setup.length(); index++) {
                old.execSQL(setup.getString(index));
            }
            old.execSQL("INSERT INTO usage_entries (segmentId,day,kind,host,category,durationMs) VALUES (?, ?, ?, ?, ?, ?)",
                    new Object[]{"old-chrome", DAY, "chrome", "example.com", "PRODUCTIVE", 4_000});
            old.execSQL("INSERT INTO usage_entries (segmentId,day,kind,host,category,durationMs) VALUES (?, ?, ?, ?, ?, ?)",
                    new Object[]{"old-shorts", DAY, "shorts", "", "WASTEFUL", 6_000});
            old.execSQL("INSERT INTO usage_entries (segmentId,day,kind,host,category,durationMs) VALUES (?, ?, ?, ?, ?, ?)",
                    new Object[]{"old-previous", "2026-11-13", "chrome", "other.test", "UNREGISTERED", 2_000});
            if (version == 2) {
                old.execSQL("UPDATE usage_entries SET sessionId = 'session-v2' WHERE kind = 'shorts'");
            }
            old.setVersion(version);
        }
    }

    private void assertRow(Cursor cursor, String id, String day, String kind, String host, String category, long ms) {
        assertTrue(cursor.moveToNext());
        assertEquals(id, cursor.getString(0));
        assertEquals(day, cursor.getString(1));
        assertEquals(kind, cursor.getString(2));
        assertEquals(host, cursor.getString(3));
        assertEquals(category, cursor.getString(4));
        assertEquals(ms, cursor.getLong(5));
        assertTrue(cursor.isNull(6));
    }

    private void assertLongGap(long gapMs) {
        record(SHORTS, 0);
        record(null, 1_000);
        String first = longest(DAY).sessionId;
        record(SHORTS, 1_000 + gapMs);
        record(null, 4_000 + gapMs);
        assertNotEquals(first, longest(DAY).sessionId);
        assertEquals(4_000, database.usage().summaryForDay(DAY).totalMs());
        assertEquals(3_000, longest(DAY).durationMs);
        assertEquals(2, sessionCount());
    }

    private int sessionCount() {
        try (Cursor cursor = database.query("SELECT COUNT(DISTINCT sessionId) FROM usage_entries", new Object[0])) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }

    private void record(UsageRecorder.Target target, long elapsed) {
        database.usage().save(recorder.observe(target, elapsed, START + elapsed, ZONE));
    }

    private SessionUsage longest(String day) {
        return database.usage().longestSessionForDay(day);
    }

    private void reopen() {
        database = Room.databaseBuilder(context, UsageDatabase.class, name)
                .addMigrations(UsageDatabase.MIGRATION_1_2, UsageDatabase.MIGRATION_2_3).build();
    }
}
