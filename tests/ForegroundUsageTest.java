package com.justawesome360.comingsoon;

/** Feed the actual usage clock into a one-minute rule at its threshold. */
public final class ForegroundUsageTest {
    private static final String VIDEO = "example.video";
    private static final String OTHER = "example.notes";
    private static final long DAY = 1_800_000_000_000L;

    private static Limiter nearLimit(boolean recents) {
        Limiter rule = new Limiter();
        rule.id = "test";
        rule.packages.add(VIDEO);
        rule.allowanceMinutes = 1;
        rule.blockMinutes = 5;
        rule.dailyMinutes = 2;
        rule.maxLaunches = 1;
        rule.countRecents = recents;
        rule.refresh(DAY);
        rule.usedMillis = rule.dailyUsed = 59_900;
        return rule;
    }

    private static void enter(ForegroundUsage usage, Limiter rule, String screen, long at) {
        if (usage.enter(screen, at, at)) rule.opened(screen, DAY + at);
    }

    private static void sample(ForegroundUsage usage, Limiter rule, long now) {
        long elapsed = usage.take(now, now);
        rule.count(usage.current(), elapsed, DAY + now);
    }

    public static void main(String[] args) {
        ForegroundUsage usage = new ForegroundUsage();
        Limiter rule = nearLimit(false);
        enter(usage, rule, VIDEO, 1000);
        assert rule.launches == 1;
        // Missing window, keyguard or interruption. The previous app cannot
        // own even one more tick, including after a second screen-off signal.
        usage.suspend(1020);
        usage.suspend(1030);
        assert usage.outdated(1029);
        for (int t = 2000; t <= 122000; t += 1000) sample(usage, rule, t);
        assert !rule.blocked(DAY + 122000) && rule.dailyUsed == 59900 && rule.usedMillis == 59900;
        enter(usage, rule, VIDEO, 123000);
        assert rule.launches == 1 && !rule.blocked(DAY + 123000);
        sample(usage, rule, 123099);
        assert !rule.blocked(DAY + 123099) && rule.remaining() == 1;
        sample(usage, rule, 123100);
        assert rule.blocked(DAY + 123100);

        // Delay before Android delivers a switch belongs to neither app.
        rule = nearLimit(false);
        usage = new ForegroundUsage();
        enter(usage, rule, VIDEO, 1000);
        rule.count(usage.current(), usage.take(1650, 1030), DAY + 1650);
        assert rule.usedMillis == 59930 && !rule.blocked(DAY + 1650);
        enter(usage, rule, OTHER, 1650);
        for (int t = 2000; t <= 80000; t += 1000) sample(usage, rule, t);
        assert rule.usedMillis == 59930 && rule.dailyUsed == 59930;
        assert usage.outdated(1600) && !usage.outdated(80001);
        assert usage.delayed(80001, 100000) && !usage.delayed(99999, 100000);
        enter(usage, rule, VIDEO, 100000);
        assert rule.launches == 2 && rule.blocked(DAY + 100000);

        // Missed timer callbacks cannot spend a whole allowance in one tick.
        rule = nearLimit(false);
        usage = new ForegroundUsage();
        enter(usage, rule, VIDEO, 1000);
        sample(usage, rule, 91000);
        assert rule.remaining() == 100 && !rule.blocked(DAY + 91000);
        sample(usage, rule, 91050);
        assert rule.remaining() == 50;
        for (boolean optIn : new boolean[]{false, true}) {
            rule = nearLimit(optIn);
            usage = new ForegroundUsage();
            enter(usage, rule, Limiter.RECENTS, 1000);
            sample(usage, rule, 1050);
            usage.suspend(1051);
            sample(usage, rule, 2051);
            assert rule.remaining() == (optIn ? 50 : 100);
            enter(usage, rule, Limiter.RECENTS, 3000);
            sample(usage, rule, 3050);
            assert rule.blocked(DAY + 3050) == optIn;
        }
        System.out.println("Foreground changes, stale events, gaps, launch limits and Recents passed");
    }
}
