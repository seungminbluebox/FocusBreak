package com.focusbreak.poc;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.MapColumn;
import java.util.Map;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Upsert;
import androidx.annotation.Nullable;
import java.util.List;

@Dao
public interface UsageDao {
    @Upsert
    void save(List<UsageEntry> entries);

    @Query("SELECT kind, host, category, SUM(durationMs) AS durationMs FROM usage_entries "
            + "WHERE day = :day GROUP BY kind, host, category ORDER BY durationMs DESC, host ASC")
    List<UsageTotal> totalsForDay(String day);

    @Nullable
    @Query("SELECT sessionId, kind, host, SUM(durationMs) AS durationMs FROM usage_entries "
            + "WHERE day = :day AND sessionId IS NOT NULL "
            + "AND (kind = 'shorts' OR (kind = 'chrome' AND host != '')) "
            + "GROUP BY sessionId, kind, host "
            + "ORDER BY durationMs DESC, kind ASC, host ASC, sessionId ASC LIMIT 1")
    SessionUsage longestSessionForDay(String day);

    @Query("UPDATE usage_entries SET category = :category "
            + "WHERE day = :day AND kind = 'chrome' AND host = :host AND category = 'UNREGISTERED'")
    int reclassifyUnregisteredForDay(String day, String host, String category);

    @Insert
    void insertEvent(BreakEvent event);

    @Query("SELECT COUNT(*) FROM break_events WHERE day BETWEEN :start AND :end AND action = 'RESTED'")
    int restedBetween(String start, String end);

    @Query("SELECT day, COUNT(*) AS rests FROM break_events WHERE day BETWEEN :start AND :end "
            + "AND action = 'RESTED' GROUP BY day")
    Map<@MapColumn(columnName = "day") String, @MapColumn(columnName = "rests") Integer>
            restsByDay(String start, String end);

    default int restedOn(String day) {
        return restedBetween(day, day);
    }

    @Query("SELECT EXISTS(SELECT 1 FROM break_events WHERE day = :day "
            + "AND triggerType = 'DAILY_GOAL' AND action = 'NOTIFIED')")
    boolean goalNotified(String day);

    @Upsert
    void saveReflection(DailyReflection reflection);

    @Nullable
    @Query("SELECT * FROM daily_reflections WHERE day = :day")
    DailyReflection reflectionOn(String day);

    @Query("SELECT * FROM daily_reflections WHERE day BETWEEN :start AND :end")
    Map<@MapColumn(columnName = "day") String, DailyReflection> reflectionsBetween(String start, String end);

    @Query("SELECT day, kind, host, category, SUM(durationMs) AS durationMs FROM usage_entries "
            + "WHERE day BETWEEN :start AND :end GROUP BY day, kind, host, category")
    Map<@MapColumn(columnName = "day") String, List<UsageTotal>> totalsBetween(String start, String end);

    @Query("SELECT COALESCE(MAX(total), 0) FROM (SELECT SUM(durationMs) AS total FROM usage_entries "
            + "WHERE day = :day AND kind = 'shorts' AND sessionId IS NOT NULL GROUP BY sessionId)")
    long longestShorts(String day);

    @Transaction
    default DailyUsage summaryForDay(String day) {
        DailyUsage usage = new DailyUsage(day, totalsForDay(day), longestSessionForDay(day));
        usage.longestShortsMs = longestShorts(day);
        usage.rests = restedOn(day);
        return usage;
    }
}
