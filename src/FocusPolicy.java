package com.justawesome360.comingsoon;

final class FocusPolicy {
    private FocusPolicy() {}

    static boolean locked(Iterable<Limiter> rules, Limiter target, long now, long unlockUntil) {
        if (now < unlockUntil) {
            return false;
        }
        for (Limiter rule : rules) {
            if (rule.locked(now) && (rule == target || rule.lockMode == Limiter.LOCK_ALL)) {
                return true;
            }
        }
        return false;
    }

    // Keep the remaining break intact, even if emergency access outlasts it.
    static void adjustBlocks(Iterable<Limiter> rules, long now, long previousEnd, long nextEnd) {
        long heldUntil = Math.max(previousEnd, now);
        for (Limiter rule : rules) {
            if (rule.blocked(now) && rule.blockUntil > heldUntil) {
                rule.blockUntil += nextEnd - heldUntil;
            }
        }
    }

    // Some launchers own both Home and Overview. Counting a visit to Overview
    // has no bearing on access to it after a break has begun.
    static boolean covers(Limiter rule, String foreground, boolean home) {
        if (Limiter.RECENTS.equals(foreground)) return rule.blockRecents;
        return home ? rule.blockHome : rule.packages.contains(foreground);
    }

    static Limiter blocking(Iterable<Limiter> rules, String foreground, boolean home, long now, long unlockUntil) {
        if (now < unlockUntil || foreground == null) {
            return null;
        }
        for (Limiter rule : rules) {
            if (rule.blocked(now) && covers(rule, foreground, home)) {
                return rule;
            }
        }
        return null;
    }
}
