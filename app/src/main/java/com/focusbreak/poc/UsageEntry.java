package com.focusbreak.poc;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;

@Entity(tableName = "usage_entries", primaryKeys = {"segmentId", "day"},
        indices = {@Index("day"), @Index(value = {"day", "sessionId"})})
public final class UsageEntry {
    @NonNull public final String segmentId;
    @NonNull public final String day;
    @NonNull public final String kind;
    @NonNull public final String host;
    @NonNull public final String category;
    public final long durationMs;
    @Nullable public final String sessionId;

    public UsageEntry(@NonNull String segmentId, @NonNull String day, @NonNull String kind,
            @NonNull String host, @NonNull String category, long durationMs, @Nullable String sessionId) {
        this.segmentId = segmentId;
        this.day = day;
        this.kind = kind;
        this.host = host;
        this.category = category;
        this.durationMs = durationMs;
        this.sessionId = sessionId;
    }
}
