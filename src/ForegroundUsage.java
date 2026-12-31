package com.justawesome360.comingsoon;

/**
 * Only a confirmed window can earn usage time. Keep the last visit separately
 * so returning from a system panel or unlocking doesn't spend a second launch.
 * All timestamps are in Android uptime, the clock used by AccessibilityEvent.
 */
final class ForegroundUsage {
    // The service normally samples once a second. After a long stall we
    // cannot know which screen was in front during the missing samples.
    private static final long MAX_GAP = 3_000;
    private String current;
    private String lastVisit;
    private long lastWindowAt;
    private long sampledAt;

    String current() { return current; }

    boolean outdated(long eventAt) {
        return eventAt < lastWindowAt;
    }

    boolean delayed(long eventAt, long now) {
        return eventAt > now || now - eventAt > MAX_GAP;
    }

    // Call only for an ordered, verified app, launcher or system transition.
    boolean enter(String next, long eventAt, long now) {
        boolean opening = !next.equals(lastVisit);
        current = lastVisit = next;
        lastWindowAt = eventAt;
        sampledAt = now;
        return opening;
    }

    void suspend(long at) {
        current = null;
        lastWindowAt = Math.max(lastWindowAt, at);
        sampledAt = at;
    }

    // A delayed switch belongs to the old app only up to the event itself.
    // Never attribute dispatch latency to either app or carry it forward.
    long take(long now, long through) {
        long previous = sampledAt;
        sampledAt = now;
        if (current == null || now - previous > MAX_GAP) return 0;
        return Math.max(0, Math.min(now, through) - previous);
    }
}
