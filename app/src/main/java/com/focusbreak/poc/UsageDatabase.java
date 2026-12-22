package com.focusbreak.poc;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.annotation.NonNull;

@Database(entities = {UsageEntry.class, BreakEvent.class, DailyReflection.class}, version = 3, exportSchema = true)
public abstract class UsageDatabase extends RoomDatabase {
    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE usage_entries ADD COLUMN sessionId TEXT");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_usage_entries_day_sessionId "
                    + "ON usage_entries (day, sessionId)");
        }
    };

    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE break_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "day TEXT NOT NULL, timestampMs INTEGER NOT NULL, triggerType TEXT NOT NULL, "
                    + "targetKind TEXT NOT NULL, host TEXT NOT NULL, action TEXT NOT NULL)");
            database.execSQL("CREATE INDEX index_break_events_day ON break_events(day)");
            database.execSQL("CREATE TABLE daily_reflections (day TEXT NOT NULL PRIMARY KEY, "
                    + "tags TEXT NOT NULL, note TEXT NOT NULL, updatedAtMs INTEGER NOT NULL)");
        }
    };

    public abstract UsageDao usage();
}
