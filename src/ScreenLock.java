package com.justawesome360.comingsoon;

import java.util.HashMap;
import java.util.Map;

// Main-thread state. Only the settings persist. Reconnecting to an existing block
// must never look like a fresh activation, even when the device was restarted.
final class ScreenLock {
    private static final class Session {
        final Limiter rule;
        long saved;
        long deadline;

        Session(Limiter rule) {
            this.rule = rule;
        }
    }

    private final Map<String, Session> sessions = new HashMap<>();

    // Observe every rule, including when other apps are open or a pass is active.
    // An extended break, a pause or an edit is still part of the same block.
    Limiter observe(Map<String, Limiter> rules, long now, String foreground, boolean home, String recentsFrom) {
        sessions.keySet().retainAll(rules.keySet());
        Limiter first = null;
        for (Limiter rule : rules.values()) {
            if (!rule.enabled || rule.end() <= now) {
                sessions.remove(rule.id);
                continue;
            }
            Session previous = sessions.get(rule.id);
            if (previous == null || previous.rule != rule) sessions.put(rule.id, new Session(rule));
            if (previous != null || foreground == null || first != null || !rule.autoLock || !rule.blocked(now)) continue;
            boolean applies = home ? rule.blockHome : Limiter.RECENTS.equals(foreground)
                ? recentsFrom != null && rule.countRecents && rule.packages.contains(recentsFrom)
                : rule.packages.contains(foreground);
            if (applies) first = rule;
        }
        return first;
    }

    // Use a monotonic clock for time spent in the focused popup. No running
    // deadline survives a trip to a different screen.
    long remaining(Limiter rule, long elapsed) {
        Session session = sessions.get(rule.id);
        if (session == null || session.rule != rule || !rule.autoLock) return -1;
        if (session.deadline == 0) {
            session.deadline = elapsed + (session.saved > 0 ? session.saved : rule.relockSeconds * 1000L);
            session.saved = 0;
        }
        return Math.max(0, session.deadline - elapsed);
    }

    void pause(Limiter rule, long elapsed) {
        Session session = sessions.get(rule.id);
        if (session == null || session.rule != rule || session.deadline == 0) return;
        // Restore the last second the user saw. Even a last-moment exit must
        // give them time to act when they return.
        long left = Math.max(1, session.deadline - elapsed);
        session.saved = rule.resumeRelock ? ((left + 999) / 1000) * 1000 : 0;
        session.deadline = 0;
    }

    void reset(Limiter rule) {
        Session session = sessions.get(rule.id);
        if (session != null && session.rule == rule) session.saved = session.deadline = 0;
    }
}
