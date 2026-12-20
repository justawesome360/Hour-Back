package com.justawesome360.comingsoon;

import java.util.LinkedHashSet;
import java.util.Set;

final class Limiter {
    static final long MINUTE = 60_000L;
    String id;
    String title;
    Set<String> packages = new LinkedHashSet<>();
    int allowanceMinutes;
    int blockMinutes;
    boolean strict;
    boolean enabled = true;
    long usedMillis;
    long blockUntil;
    long pauseUntil;

    boolean paused(long now) {
        return enabled && pauseUntil > now;
    }

    boolean blocked(long now) {
        return enabled && !paused(now) && blockUntil > now;
    }

    boolean locked(long now) {
        return strict && blocked(now);
    }

    boolean count(String foreground, long elapsed, long now) {
        if (!enabled || paused(now) || blocked(now) || !packages.contains(foreground) || elapsed <= 0) {
            return false;
        }
        usedMillis += elapsed;
        if (usedMillis >= allowanceMinutes * MINUTE) {
            usedMillis = 0;
            blockUntil = now + blockMinutes * MINUTE;
        }
        return true;
    }

    boolean pause(int minutes, long now) {
        if (!enabled || locked(now)) {
            return false;
        }
        long nextPause = now + minutes * MINUTE;
        if (blockUntil > now) {
            blockUntil += nextPause - Math.max(now, pauseUntil);
        }
        pauseUntil = nextPause;
        return true;
    }

    boolean setEnabled(boolean value, long now) {
        if (locked(now)) {
            return false;
        }
        enabled = value;
        clearUsage();
        return true;
    }

    void clearUsage() {
        usedMillis = 0;
        blockUntil = 0;
        pauseUntil = 0;
    }
}
