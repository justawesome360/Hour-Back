package com.justawesome360.comingsoon;

// Run with -ea and Android's org.json implementation ahead of the SDK stubs.
public class DuplicateLimiterTest {
    public static void main(String[] args) {
        long now = System.currentTimeMillis();
        long minute = Limiter.MINUTE;
        Limiter source = new Limiter();
        source.id = "reading";
        source.title = "Reading";
        source.packages.add("books");
        source.allowanceMinutes = 20;
        source.blockMinutes = 5;
        source.dailyMinutes = 10;
        source.rolloverLimit = 5;
        source.maxLaunches = 2;
        source.penaltyMinutes = 3;
        source.lockMode = Limiter.LOCK_NONE;
        source.setEndAlert(Limiter.END_ALARM, false);
        source.dayStart = now - 60 * minute;
        source.dayEnd = source.launchEnd = now + 23 * 60 * minute;
        source.carried = 5 * minute;
        source.dailyUsed = source.usedMillis = 15 * minute;
        source.launches = 3;
        source.strikes = 2;
        source.changeAt = now + minute;
        source.change = "disable";
        source.refresh(now);
        assert source.blocked(now);

        Limiter copy = Store.duplicate(source);
        assert !copy.id.equals(source.id) && !copy.enabled;
        assert copy.packages.equals(source.packages) && copy.dailyMinutes == 10;
        assert copy.maxLaunches == 2 && copy.penaltyMinutes == 3;
        assert copy.alertMode() == Limiter.END_ALARM && copy.endMode == Limiter.END_OFF;
        assert copy.changeAt == 0 && copy.change.isEmpty();
        assert copy.usedMillis == 0 && copy.dailyUsed == 0 && copy.carried == 0;
        assert copy.strikes == 0 && copy.launches == 0 && copy.end() == 0;
        copy.packages.clear();
        copy.packages.add("reader");
        assert copy.setEnabled(true, now, false);
        assert !copy.blocked(now) && copy.remaining() == 10 * minute;
        copy.opened("reader", now);
        assert copy.launches == 1 && !copy.blocked(now);

        // Ordinary edits and re-enabling the original still respect its limits.
        Limiter edit = Store.copy(source);
        assert edit.packages.contains("books") && edit.blocked(now);
        assert edit.dailyUsed == 15 * minute && edit.launches == 3;
        assert source.setEnabled(false, now, false) && source.setEnabled(true, now, false);
        source.refresh(now);
        assert source.blocked(now) && source.strikes == 2 && source.dailyRemaining() == 0;
        System.out.println("Duplicate limiters start with independent usage and opening counts");
    }
}
