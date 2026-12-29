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
