package com.justawesome360.comingsoon;

import java.util.Calendar;
import java.util.TimeZone;

// Run with assertions enabled. Uses local days including the US spring DST transition.
public class LimiterTest {
    private static final long M = Limiter.MINUTE;

    private static long at(int day, int hour, int minute) {
        Calendar date = Calendar.getInstance();
        date.clear();
        date.set(2026, Calendar.MARCH, day, hour, minute);
        return date.getTimeInMillis();
    }

    private static Limiter rule() {
        Limiter r = new Limiter();
        r.title = "Reading";
        r.packages.add("books");
        r.packages.add("browser");
        r.allowanceMinutes = 60;
        r.blockMinutes = 5;
        return r;
    }

    private static void countdown(long now) {
        Limiter r = rule();
        r.allowanceMinutes = 1;
        r.usedMillis = 30_000;
        assert r.countdownSeconds("books", now) == -1;
        assert !r.setCountdown(0, 0);
        assert !r.setCountdown(10, 10);
        assert !r.setCountdown(10, 11);
        assert !r.setCountdown(10, -1);
        assert !r.setCountdown(Limiter.MAX_COUNTDOWN + 1, 0);
        assert r.setCountdown(30, 5);
        assert r.countdownSeconds("books", now) == 30;
        assert r.countdownSeconds("other", now) == -1;
        assert r.countdownSeconds(Limiter.RECENTS, now) == -1;
        r.countRecents = true;
        assert r.countdownSeconds(Limiter.RECENTS, now) == 30;
        assert r.takeWarning() == null;
        r.count("books", 25_000, now);
        assert r.countdownSeconds("browser", now) == 5;
        r.count("browser", 1_000, now);
        assert r.countdownSeconds("books", now) == -1 && r.remaining() == 4_000;
        assert r.setCountdown(30, 0);
        r.warningSeconds = new int[] {3};
        r.count("books", 1_000, now);
        assert r.takeWarning().contains("3 sec") && r.countdownSeconds("books", now) == 3;
        r.count("books", 2_750, now);
        assert r.countdownSeconds("books", now) == 0 && !r.blocked(now);
        r.count("books", 250, now);
        assert r.blocked(now) && r.countdownSeconds("books", now) == -1;

        r = rule();
        r.setCountdown(30, 0);
        r.dailyMinutes = 1;
        r.refresh(now);
        r.dailyUsed = 29_000;
        assert r.countdownSeconds("books", now) == -1;
        r.dailyUsed = 40_000;
        assert r.countdownSeconds("books", now) == 20;
        r.pauseUntil = now + M;
        assert r.countdownSeconds("books", now) == -1;
        r.enabled = false;
        assert r.countdownSeconds("books", now + M) == -1;
        r.enabled = true;
        assert r.countdownSeconds("books", now + M) == 20;
        r.setCountdown(0, 0);
        assert r.countdownSeconds("books", now + M) == -1;

        r = rule();
        r.intend(1);
        r.setCountdown(30, 0);
        r.count("books", 33_000, now);
        assert r.countdownSeconds("books", now) == 27;
        // A queued edit uses current progress but retains the draft's display preferences.
        Limiter draft = rule();
        draft.setCountdown(60, 10);
        draft.inheritProgress(r, now);
        assert draft.countdownStart == 60 && draft.countdownEnd == 10;
        assert draft.usedMillis == r.usedMillis;
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        Limiter r = rule();
        r.dailyMinutes = 20;
        r.rolloverLimit = 10;
        r.resetMinute = 360;
        r.refresh(at(7,6,0));
        assert r.dayEnd - r.dayStart == 23 * 60 * M;
        r.count("books", 5*M, at(7,8,0));
        r.refresh(at(8,6,0));
        assert r.dailyRemaining() == 30*M;
        r.count("browser", 30*M, at(8,8,0));
        assert r.blocked(at(9,5,59)) && r.end() == at(9,6,0);
        r.refresh(at(9,6,0));
        assert !r.blocked(at(9,6,0)) && r.dailyRemaining() == 20*M;

        r = rule();
        r.weekdays = 2; // Monday
        r.startMinute = 22*60;
        r.endMinute = 7*60;
        r.refresh(at(9,21,59));
        assert !r.blocked(at(9,21,59));
        r.refresh(at(9,22,0));
        assert r.end() == at(10,7,0);
        r.refresh(at(10,2,0));
        assert r.blocked(at(10,2,0));
        r.refresh(at(10,7,0));
        assert !r.blocked(at(10,7,0));
        Limiter longer = rule();
        longer.weekdays = 2;
        longer.startMinute = 21*60;
        longer.endMinute = 8*60;
        assert !longer.weakerThan(r) && r.weakerThan(longer);
        r.focusUntil = at(10,8,0);
        assert r.blocked(at(10,7,30)) && r.end() == r.focusUntil;

        long t = at(9,9,0);
        countdown(t);
        r = rule();
        r.maxLaunches = 2;
        r.hourly = true;
        r.opened("books",t);
        r.opened("other",t+M);
        r.opened("browser",t+2*M);
        assert !r.blocked(t+2*M);
        r.opened("books",t+3*M);
        assert r.blocked(t+3*M) && r.end() == t+60*M;
        r.opened("books",t+60*M);
        assert !r.blocked(t+60*M) && r.launches == 1;

        // The first and second 01:00 hours in New York count separately.
        long firstHour = 1_793_509_200_000L; // 2026-11-01 05:00 UTC
        r.opened("books",firstHour);
        r.opened("books",firstHour+M);
        assert r.launches == 2 && r.launchEnd == firstHour + 60*M;
        r.opened("books",firstHour+60*M);
        assert r.launches == 1;

        r = rule();
        r.penaltyMinutes = 3;
        r.breakMinutes = 4;
        r.allowanceMinutes = 2;
        r.count("books", 2*M, t);
        assert r.end() == t+5*M;
        r.opened("browser", t+3*M);
        assert r.end() == t+7*M;
        r.count("books", 2*M, t+9*M);
        assert r.end() == t+17*M;

        r = rule();
        r.intend(6);
        r.warningSeconds = new int[] {300,30};
        r.count("books", M, t);
        assert r.takeWarning().contains("5 min") && r.takeWarning() == null;
        r.count("books", 4*M + M/2, t+5*M);
        assert r.takeWarning().contains("30 sec");
        r.count("books", M/2, t+6*M);
        assert r.end() == t+11*M;
        Limiter draft = rule();
        assert !draft.weakerThan(r);
        draft.packages.remove("books");
        assert draft.weakerThan(r);
        draft.inheritProgress(r,t+6*M);
        assert draft.end() == r.end();
        System.out.println("Limiter checks passed");
    }
}
