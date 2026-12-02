package com.mstw.misterwind.model;

/** A persisted stopwatch; elapsedRealtime includes time spent asleep. */
public final class LogSession {
    public String token;
    public String title;
    public long eventId;
    public long checkinTypeId;
    public long tagId;
    public long startedAt;
    public long startedElapsed;
    public int bootCount;

    public long elapsed(long wallNow, long elapsedNow, int currentBoot) {
        if (bootCount == currentBoot && elapsedNow >= startedElapsed) return elapsedNow - startedElapsed;
        return Math.max(0, wallNow - startedAt);
    }
    public static String formatDuration(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}
