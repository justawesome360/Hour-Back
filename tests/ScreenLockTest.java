package com.justawesome360.comingsoon;

import java.util.LinkedHashMap;
import java.util.Map;

// Run with -ea. Simulated wall time and device uptime advance independently.
public class ScreenLockTest {
    private static Limiter rule(String id) {
        Limiter r = new Limiter();
        r.id = id;
        r.packages.add("video");
        r.allowanceMinutes = 1;
        r.blockMinutes = 1;
        r.autoLock = true;
        return r;
    }

    public static void main(String[] args) {
        long now = 1_850_000_000_000L;
        Map<String, Limiter> rules = new LinkedHashMap<>();
        ScreenLock lock = new ScreenLock();
        Limiter other = rule("plain");
        other.autoLock = false;
        rules.put(other.id, other);
        Limiter r = rule("timed");
        rules.put(r.id, r);

        assert lock.observe(rules, now, "video", false, null) == null;
        other.count("video", Limiter.MINUTE, now);
        r.count("video", Limiter.MINUTE, now);
        assert lock.observe(rules, now, "video", false, null) == r;
        assert lock.observe(rules, now, "video", false, null) == null;
        assert lock.remaining(other, 0) == -1;

        // Unlock always grants the full delay, including consecutive locks.
        lock.reset(r);
        assert lock.remaining(r, 300) == 5000;
        assert lock.remaining(r, 2600) == 2700;
        lock.pause(r, 2600);
        assert lock.observe(rules, now + 9000, "other", false, null) == null;
        assert lock.observe(rules, now + 10000, "video", false, null) == null;
        assert lock.remaining(r, 10300) == 5000;
        assert lock.remaining(r, 15299) == 1;
        assert lock.remaining(r, 15300) == 0;
        lock.reset(r);
        assert lock.remaining(r, 20000) == 5000;

        // Leaving via Hour Back, another app or emergency entry freezes a resumed timer.
        r.resumeRelock = true;
        lock.pause(r, 22200);
        lock.pause(r, 24000);
        assert lock.remaining(r, 100000) == 3000;
        lock.pause(r, 102999);
        assert lock.remaining(r, 200000) == 1000;
        lock.reset(r);
        assert lock.remaining(r, 300000) == 5000;
        r.blockUntil += 60000;
        r.pauseUntil = now + 1000;
        assert lock.observe(rules, now + 100, "video", false, null) == null;
        assert lock.observe(rules, now + 1001, "video", false, null) == null;

        // Previously active blocks on service startup or during sleep and blocks
        // starting while unrelated apps are open never cause an instant lock.
        now = r.blockUntil;
        assert lock.observe(rules, now, "video", false, null) == null;
        assert lock.remaining(r, 300100) == -1;
        r.blockUntil = now + 60000;
        assert lock.observe(rules, now, null, false, null) == null;
        assert lock.observe(rules, now, "video", false, null) == null;
        ScreenLock reconnect = new ScreenLock();
        assert reconnect.observe(rules, now, null, false, null) == null;
        assert reconnect.observe(rules, now, "video", false, null) == null;
        ScreenLock elsewhere = new ScreenLock();
        assert elsewhere.observe(rules, now, "reader", false, null) == null;
        assert elsewhere.observe(rules, now, "video", false, null) == null;

        // Each overlapping rule has its own timer.
        Limiter home = rule("home");
        home.blockHome = true;
        home.focusUntil = now + 60000;
        home.relockSeconds = 45;
        home.resumeRelock = true;
        rules.put(home.id, home);
        assert lock.observe(rules, now, ":home", true, null) == home;
        assert lock.remaining(home, 100) == 45000;
        lock.pause(home, 2500);
        assert lock.remaining(r, 310000) == 5000;
        lock.pause(r, 311000);
        assert lock.remaining(home, 312000) == 43000;
        rules.remove(home.id);
        lock.observe(rules, now, ":home", true, null);
        assert lock.remaining(home, 313000) == -1;

        // Counted Recents, repeated app visits, launch limits and rule replacements.
        r.countRecents = true;
        now = r.blockUntil;
        lock.observe(rules, now, Limiter.RECENTS, false, null);
        Limiter unrelated = rule("unrelated");
        unrelated.countRecents = true;
        unrelated.packages.clear();
        unrelated.packages.add("other");
        unrelated.focusUntil = now + 10_000;
        Map<String, Limiter> others = new LinkedHashMap<>();
        others.put(unrelated.id, unrelated);
        assert new ScreenLock().observe(others, now, Limiter.RECENTS, false, "video") == null;
        r.count(Limiter.RECENTS, 60000, now);
        assert lock.observe(rules, now, Limiter.RECENTS, false, "video") == r;
        assert lock.observe(rules, now, Limiter.RECENTS, false, "video") == null;
        assert lock.remaining(r, 320000) == 5000;
        Limiter replacement = rule("timed");
        replacement.blockUntil = r.blockUntil;
        rules.put(replacement.id, replacement);
        assert lock.observe(rules, now, "video", false, null) == null;
        assert lock.remaining(r, 320500) == -1;
        assert lock.remaining(replacement, 320500) == 5000;
        now = replacement.blockUntil;
        replacement.maxLaunches = 1;
        replacement.opened("video", now);
        assert lock.observe(rules, now, "video", false, null) == null;
        replacement.opened("video", now + 10);
        assert lock.observe(rules, now + 10, "video", false, null) == replacement;
        replacement.enabled = false;
        assert lock.observe(rules, now + 11, "video", false, null) == null;
        assert lock.remaining(replacement, 321000) == -1;
        System.out.println("Screen lock activation and countdown checks passed");
    }
}
