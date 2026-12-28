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
    static final int LOCK_THIS = 0;
    static final int LOCK_ALL = 1;
    static final int LOCK_NONE = 2;
    static final int LAUNCHER_OFF = 0;
    static final int LAUNCHER_DEFAULT = 1;
    static final int LAUNCHER_CUSTOM = 2;
    static final int LAUNCHER_ALL = 3;
    static final String RECENTS = ":recents";

    int lockMode = LOCK_THIS;
    boolean countRecents;
    boolean blockHome;
    int launcher;
    Set<String> shortcuts = new LinkedHashSet<>();
    String message = "";
    String image = "";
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
        return lockMode != LOCK_NONE && blocked(now);
    }

    private boolean tracks(String foreground) {
        return RECENTS.equals(foreground) ? countRecents : packages.contains(foreground);
    }

    boolean count(String foreground, long elapsed, long now) {
        if (!enabled || paused(now) || blocked(now) || !tracks(foreground) || elapsed <= 0) {
            return false;
        }
        usedMillis += elapsed;
        if (usedMillis >= allowanceMinutes * MINUTE) {
            usedMillis = 0;
            blockUntil = now + blockMinutes * MINUTE;
        }
        return true;
    }

    boolean pause(int minutes, long now, boolean emergency) {
        if (!enabled || (!emergency && locked(now))) {
            return false;
        }
        long nextPause = now + minutes * MINUTE;
        if (blockUntil > now) {
            blockUntil += nextPause - Math.max(now, pauseUntil);
        }
        pauseUntil = nextPause;
        return true;
    }

    boolean setEnabled(boolean value, long now, boolean emergency) {
        if (!emergency && locked(now)) {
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
