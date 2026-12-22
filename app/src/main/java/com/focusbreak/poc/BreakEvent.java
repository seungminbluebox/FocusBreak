package com.focusbreak.poc;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "break_events", indices = @Index("day"))
public final class BreakEvent {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public final String day;
    public final long timestampMs;
    @NonNull public final String triggerType;
    @NonNull public final String targetKind;
    @NonNull public final String host;
    @NonNull public final String action;

    public BreakEvent(@NonNull String day, long timestampMs, @NonNull String triggerType,
            @NonNull String targetKind, @NonNull String host, @NonNull String action) {
        this.day = day;
        this.timestampMs = timestampMs;
        this.triggerType = triggerType;
        this.targetKind = targetKind;
        this.host = host;
        this.action = action;
    }
}
