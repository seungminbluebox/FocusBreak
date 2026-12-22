package com.focusbreak.poc;

public final class SessionUsage {
    public final String sessionId;
    public final String kind;
    public final String host;
    public final long durationMs;

    public SessionUsage(String sessionId, String kind, String host, long durationMs) {
        this.sessionId = sessionId;
        this.kind = kind;
        this.host = host;
        this.durationMs = durationMs;
    }
}
