package com.focusbreak.poc;

public final class UsageTotal {
    public final String kind;
    public final String host;
    public final String category;
    public final long durationMs;

    public UsageTotal(String kind, String host, String category, long durationMs) {
        this.kind = kind;
        this.host = host;
        this.category = category;
        this.durationMs = durationMs;
    }
}
