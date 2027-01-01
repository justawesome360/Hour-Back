package com.justawesome360.comingsoon;

import java.util.Arrays;
import java.util.List;

// Run with assertions enabled. No emulator or Android dependencies required.
public class FocusPolicyTest {
    public static void main(String[] args) {
        long now = 300_000;
        Limiter rule = new Limiter();
        rule.allowanceMinutes = 1;
        rule.blockMinutes = 5;
        rule.packages.add("browser");
        Limiter other = new Limiter();
        List<Limiter> rules = Arrays.asList(rule, other);

        assert rule.lockMode == Limiter.LOCK_THIS;
        assert !rule.count(Limiter.RECENTS, 31_000, now);
        assert rule.count("browser", 30_000, now);
        rule.countRecents = true;
        assert rule.count(Limiter.RECENTS, 30_000, now);
        assert rule.blocked(now);
        assert !rule.count(Limiter.RECENTS, 1_000, now);
        assert FocusPolicy.blocking(rules, "browser", false, now, 0) == rule;
        assert FocusPolicy.blocking(rules, "launcher", true, now, 0) == null;
        rule.blockHome = true;
        assert FocusPolicy.blocking(rules, "launcher", true, now, 0) == rule;
        assert FocusPolicy.blocking(rules, Limiter.RECENTS, true, now, 0) == null;
        other.blockRecents = true;
        assert FocusPolicy.blocking(rules, Limiter.RECENTS, false, now, 0) == null;
        other.blockUntil = now + 2000;
        assert FocusPolicy.blocking(rules, Limiter.RECENTS, false, now, 0) == other;
        assert FocusPolicy.blocking(rules, Limiter.RECENTS, true, now, 0) == other;
        assert FocusPolicy.blocking(rules, "launcher", true, now, 0) == rule;
        assert FocusPolicy.blocking(rules, Limiter.RECENTS, false, now, now + 1) == null;
        assert FocusPolicy.blocking(rules, Limiter.RECENTS, false, now + 2000, 0) == null;
        other.blockUntil = 0;
        assert FocusPolicy.locked(rules, rule, now, 0);
        assert !FocusPolicy.locked(rules, other, now, 0);
        assert !rule.pause(1, now, false) && !rule.setEnabled(false, now, false);

        other.blockUntil = now + 2_000;
        other.lockMode = Limiter.LOCK_ALL;
        rule.lockMode = Limiter.LOCK_NONE;
        assert FocusPolicy.locked(rules, rule, now, 0);
        assert FocusPolicy.locked(rules, null, now, 0);
        long end = now + Limiter.MINUTE;
        FocusPolicy.adjustBlocks(rules, now, 0, end);
        assert !FocusPolicy.locked(rules, null, now, end);
        assert FocusPolicy.blocking(rules, "browser", false, end - 1, end) == null;
        assert FocusPolicy.blocking(rules, "browser", false, end, end) == rule;
        assert other.blocked(end + 1_999) && !other.blocked(end + 2_000);
        assert !FocusPolicy.locked(rules, rule, end + 2_000, end);

        // Shortening or extending an ongoing emergency unlock must not stack held time.
        FocusPolicy.adjustBlocks(rules, now + 1_000, end, end + 30_000);
        long relock = now + 5_000;
        FocusPolicy.adjustBlocks(rules, relock, end + 30_000, relock);
        assert rule.blockUntil == relock + 5 * Limiter.MINUTE;
        assert other.blockUntil == relock + 2_000;
        assert rule.pause(1, relock, false);
        assert !rule.blocked(relock) && rule.blocked(relock + Limiter.MINUTE);
        assert !rule.blocked(relock + 6 * Limiter.MINUTE);
        System.out.println("Focus policy checks passed");
    }
}
