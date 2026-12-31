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
        rule.count(usage.screenFor(rule), elapsed, DAY + now);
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
        assert usage.current() == null;
        for (int t = 92000; t <= 1_891_000; t += 1000) sample(usage, rule, t);
        assert rule.remaining() == 100 && !rule.blocked(DAY + 1_891_000);
        enter(usage, rule, VIDEO, 1_891_000);
        sample(usage, rule, 1_891_050);
        assert rule.remaining() == 50 && rule.launches == 1;

        // Android uptime advances only 10 ms during a simulated 30-minute sleep.
        // The wall clock is not used for foreground time.
        usage = new ForegroundUsage();
        rule = nearLimit(true);
        assert !usage.lostContinuity(1000, 2000);
        enter(usage, rule, VIDEO, 1000);
        assert usage.lostContinuity(1010, 1_802_010);
        usage.wake(1010);
        assert usage.outdated(1009) && !usage.outdated(1010);
        assert usage.settling(1100) && !usage.settling(3000);
        assert !usage.lostContinuity(2010, 1_803_010);
        sample(usage, rule, 2010);
        enter(usage, rule, Limiter.RECENTS, 2020);
        sample(usage, rule, 3020);
        assert rule.remaining() == 100 && usage.recentsFrom() == null;

        // Only the source of this particular Overview visit is eligible.
        // A duplicate window / navigation broadcast must not erase that source.
        for (boolean optIn : new boolean[]{false, true}) {
            rule = nearLimit(optIn);
            usage = new ForegroundUsage();
            enter(usage, rule, VIDEO, 900);
            enter(usage, rule, Limiter.RECENTS, 1000);
            enter(usage, rule, Limiter.RECENTS, 1001);
            assert VIDEO.equals(usage.recentsFrom());
            sample(usage, rule, 1051);
            usage.suspend(1052);
            sample(usage, rule, 2051);
            assert rule.remaining() == (optIn ? 50 : 100);
            enter(usage, rule, Limiter.RECENTS, 3000);
            sample(usage, rule, 3050);
            assert !rule.blocked(DAY + 3050) && usage.recentsFrom() == null;
        }

        for (String source : new String[]{OTHER, ":home", ":settings", ":private"}) {
            rule = nearLimit(true);
            usage = new ForegroundUsage();
            enter(usage, rule, VIDEO, 800);
            enter(usage, rule, source, 900);
            enter(usage, rule, Limiter.RECENTS, 1000);
            enter(usage, rule, Limiter.RECENTS, 1001);
            rule.setCountdown(10, 0);
            assert rule.countdownSeconds(usage.screenFor(rule), DAY + 1001) == -1;
            for (int t = 2000; t <= 61_000; t += 1000) sample(usage, rule, t);
            assert rule.remaining() == 100 && rule.dailyUsed == 59_900;
            assert !rule.blocked(DAY + 61_000);
        }
        rule = nearLimit(true);
        rule.packages.add("example.forum");
        usage = new ForegroundUsage();
        enter(usage, rule, "example.forum", 1000);
        enter(usage, rule, Limiter.RECENTS, 1100);
        Limiter separate = nearLimit(true);
        assert !Limiter.RECENTS.equals(usage.screenFor(separate));
        rule.setCountdown(10, 0);
        assert rule.countdownSeconds(usage.screenFor(rule), DAY + 1100) == 0;
        sample(usage, rule, 1200);
        assert rule.blocked(DAY + 1200) && rule.dailyUsed == 60_000;
        assert Limiter.RECENTS.equals(rule.blockSource(DAY + 1200));

        // The same Recents screen can keep one session alive while another
        // limiter keeps recovering time. Reopening from Home ends the visit.
        usage = new ForegroundUsage();
        rule = nearLimit(true);
        rule.sessionMode = Limiter.RESET_ON_EXIT;
        separate = nearLimit(true);
        separate.packages.clear();
        separate.packages.add(OTHER);
        separate.sessionMode = Limiter.REFILL;
        assert separate.observeScreen(VIDEO, DAY);
        enter(usage, rule, VIDEO, 1000);
        enter(usage, rule, Limiter.RECENTS, 1100);
        assert !rule.observeScreen(usage.screenFor(rule), DAY + 1100);
        separate.observeScreen(usage.screenFor(separate), DAY + 1100);
        assert separate.awaySince == DAY + 1100 && separate.remaining() == 1200;
        separate.refresh(DAY + 1600);
        assert separate.remaining() == 1700 && separate.dailyUsed == 59_900;
        assert rule.remaining() == 100;
        enter(usage, rule, ":home", 1120);
        enter(usage, rule, Limiter.RECENTS, 1150);
        assert rule.observeScreen(usage.screenFor(rule), DAY + 1150);
        assert rule.remaining() == 60_000 && rule.dailyUsed == 59_900;
        System.out.println("Foreground changes, stale events, gaps, launch limits and Recents passed");
    }
}
