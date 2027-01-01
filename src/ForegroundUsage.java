package com.justawesome360.comingsoon;

/**
 * Only a confirmed window can earn usage time. Keep the last visit separately
 * so returning from a system panel or unlocking doesn't spend a second launch.
 * Android events use uptime, which pauses during deep sleep. Compare it with
 * elapsed realtime separately so a missed screen-off cannot hide a long nap.
 */
final class ForegroundUsage {
    // The service normally samples once a second. After a long stall we
    // cannot know which screen was in front during the missing samples.
    private static final long MAX_GAP = 3_000;
    private static final long WAKE_WINDOW = 1_500;
    private static final String OTHER_RECENTS = ":other-recents";
    private String current;
    private String lastVisit;
    private String recentsFrom;
    private long lastWindowAt;
    private long sampledAt;
    private long lastUptime = -1, lastElapsed;
    private long wakeUntil;
    private long homeEchoUntil = -1;

    String current() { return current; }

    // Overview does not report which preview is on screen. Only a direct
    // transition from a selected app can extend that limiter's session.
    String recentsFrom() { return recentsFrom; }

    String screenFor(Limiter rule) {
        if (Limiter.RECENTS.equals(current) && (!rule.countRecents || recentsFrom == null
                || !rule.packages.contains(recentsFrom))) return OTHER_RECENTS;
        return current;
    }

    boolean lostContinuity(long uptime, long elapsed) {
        long awake = uptime - lastUptime;
        long real = elapsed - lastElapsed;
        boolean lost = lastUptime >= 0 && (real > MAX_GAP || awake > MAX_GAP
            || real - awake > 250 || awake < 0 || real < 0);
        lastUptime = uptime;
        lastElapsed = elapsed;
        return lost;
    }

    void wake(long now) {
        suspend(now);
        wakeUntil = now + WAKE_WINDOW;
    }

    boolean settling(long at) { return at < wakeUntil; }

    boolean outdated(long eventAt) {
        return eventAt < lastWindowAt;
    }

    boolean delayed(long eventAt, long now) {
        return eventAt > now || now - eventAt > MAX_GAP;
    }

    // Removing a focused overlay for the Recents key can briefly give focus
    // back to the launcher underneath. Only that unconfirmed handoff can
    // produce an echo. A Home key or confirmed Overview goes through enter()
    // and ends the guard immediately, even on a very fast return.
    void leavingHomePopup(long now) {
        if (Limiter.RECENTS.equals(current)) homeEchoUntil = now + 750;
    }

    boolean homeEcho(String next, long eventAt) {
        return ScreenContext.HOME.equals(next) && eventAt <= homeEchoUntil;
    }

    // Call only for an ordered, verified app, launcher or system transition.
    boolean enter(String next, long eventAt, long now) {
        homeEchoUntil = -1;
        boolean opening = !next.equals(lastVisit);
        if (!Limiter.RECENTS.equals(next)) {
            recentsFrom = null;
        } else if (!Limiter.RECENTS.equals(current)) {
            recentsFrom = current != null && !current.startsWith(":") ? current : null;
        }
        current = lastVisit = next;
        lastWindowAt = eventAt;
        sampledAt = now;
        return opening;
    }

    void suspend(long at) {
        homeEchoUntil = -1;
        current = null;
        recentsFrom = null;
        lastWindowAt = Math.max(lastWindowAt, at);
        sampledAt = at;
    }

    // A delayed switch belongs to the old app only up to the event itself.
    // Never attribute dispatch latency to either app or carry it forward.
    long take(long now, long through) {
        long previous = sampledAt;
        sampledAt = now;
        if (current == null) return 0;
        if (now - previous > MAX_GAP || now < previous) {
            // Skipping one sample is insufficient. The following tick would
            // otherwise resume charging a window Android never reconfirmed.
            if (!current.startsWith(":") || Limiter.RECENTS.equals(current)) suspend(now);
            return 0;
        }
        return Math.max(0, Math.min(now, through) - previous);
    }
}
