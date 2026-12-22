package com.focusbreak.poc;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Entity(tableName = "daily_reflections")
public final class DailyReflection {
    static final List<String> TAGS = List.of("habit", "pause", "search", "balance");
    static final List<String> KEYS = List.of("tired", "habit", "delay", "pause", "search", "balance");

    @PrimaryKey @NonNull public final String day;
    @NonNull public final String tags;
    @NonNull public final String note;
    public final long updatedAtMs;

    public DailyReflection(@NonNull String day, @NonNull String tags, @NonNull String note, long updatedAtMs) {
        this.day = day;
        this.tags = tags;
        this.note = note;
        this.updatedAtMs = updatedAtMs;
    }

    static String encode(Collection<String> selected) {
        Set<String> keys = new LinkedHashSet<>(KEYS);
        keys.retainAll(selected);
        return String.join(",", keys);
    }

    String selectedTag() {
        return selectedTags().stream().filter(TAGS::contains).findFirst().orElse("");
    }

    DailyReflection toggle(String tag) {
        String next = tag.equals(selectedTag()) ? "" : encode(List.of(tag));
        return new DailyReflection(day, next, note, System.currentTimeMillis());
    }

    Set<String> selectedTags() {
        Set<String> selected = new LinkedHashSet<>(Arrays.asList(tags.split(",")));
        selected.retainAll(KEYS);
        return selected;
    }
}
