package com.justawesome360.comingsoon;

import java.util.Calendar;
import java.util.TimeZone;

// Run with assertions enabled and Android's android.jar on the classpath for org.json types.
public class AlertScheduleTest {
    private static long at(int year, int month, int day, int hour) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, hour, 0);
        return c.getTimeInMillis();
    }

    private static void intervalChecks() {
        long minute = Limiter.MINUTE;
        long now = at(2024, 1, 1, 9);
        Signal r = new Signal();
        r.repeat = AlertSchedule.CUSTOM;
        r.anchor = now + 5 * minute;
        r.interval = 60;
        assert AlertSchedule.editorMode(r) == AlertSchedule.HOURS;
        assert AlertSchedule.summary(r).equals("Every hour");
        // A first alert five minutes from now must not skip the first hour.
        assert AlertSchedule.next(r, now, true);
        assert r.dueAt == now + 5 * minute;
        long first = r.dueAt;
        assert AlertSchedule.afterCompletion(r, first + 20 * minute);
        assert r.dueAt == first + 60 * minute;
        assert AlertSchedule.afterCompletion(r, first + 180 * minute);
        assert r.dueAt == first + 240 * minute;

        // Clicking Completed quiets the alarm, but the clock starts at confirmation.
        r.afterCompletion = true;
        assert AlertSchedule.summary(r).equals("1 hour after completion");
        assert AlertSchedule.next(r, now, true);
        r.fire();
        r.snooze(15, first);
        r.fire();
        assert r.anchor == first && r.dueAt == first + 15 * minute;
        r.startCompletion(r.dueAt);
        r.cancelCompletion();
        assert r.anchor == first && r.dueAt == first + 15 * minute;
        r.startCompletion(r.dueAt + minute);
        long confirmed = r.dueAt + 2 * minute + 4321;
        assert r.canComplete(confirmed);
        assert AlertSchedule.afterCompletion(r, confirmed);
        assert r.dueAt == confirmed + 60 * minute;
        assert AlertSchedule.editorTime(r) == r.dueAt;
        assert r.state == Signal.WAITING && !r.quiet && r.snoozes == 0;

        // Skip preserves the current series. Confirming early starts a fresh interval.
        assert AlertSchedule.next(r, confirmed + minute, false);
        assert r.dueAt == confirmed + 120 * minute;
        r.state = Signal.FIRED;
        r.early = true;
        r.startCompletion(confirmed + minute);
        long early = confirmed + 2 * minute;
        assert r.canComplete(early) && AlertSchedule.afterCompletion(r, early);
        assert !r.early && r.dueAt == early + 60 * minute;

        r.interval = 1;
        assert AlertSchedule.editorMode(r) == AlertSchedule.CUSTOM;
        assert AlertSchedule.summary(r).equals("1 minute after completion");
        assert AlertSchedule.afterCompletion(r, r.dueAt);
        assert r.dueAt == early + 61 * minute;
        r.interval = 15;
        assert AlertSchedule.summary(r).equals("15 minutes after completion");
        assert AlertSchedule.afterCompletion(r, early + 95 * minute);
        assert r.dueAt == early + 110 * minute;
        r.interval = 120;
        assert AlertSchedule.summary(r).equals("2 hours after completion");
        long spring = at(2024, 3, 10, 1);
        assert AlertSchedule.afterCompletion(r, spring);
        assert r.dueAt == at(2024, 3, 10, 4);

        // A stale flag on an alarm or one-off must not change its repeat policy.
        r.alarm = true;
        assert AlertSchedule.afterCompletion(r, r.dueAt + 15 * minute);
        assert r.dueAt == spring + 240 * minute;
        r.alarm = false;
        r.repeat = 0;
        assert !AlertSchedule.afterCompletion(r, r.dueAt);
    }

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        intervalChecks();
        Signal s = new Signal();
        s.anchor = at(2024, 1, 31, 7);
        s.repeat = 3;
        assert AlertSchedule.next(s, s.anchor - 1, true);
        assert s.dueAt == s.anchor;
        assert AlertSchedule.next(s, s.dueAt, false);
        assert s.dueAt == at(2024, 2, 29, 7);
        s.snooze(30, s.dueAt);
        assert AlertSchedule.next(s, s.dueAt, false);
        assert s.dueAt == at(2024, 3, 31, 7);
        assert s.snoozes == 0;

        s.anchor = at(2024, 3, 8, 7);
        s.repeat = 1;
        s.weekend = "skip";
        s.holidays = "03-11,12-25";
        s.holiday = "10:00";
        assert AlertSchedule.next(s, s.anchor, true);
        assert s.dueAt == at(2024, 3, 11, 10);
        assert AlertSchedule.next(s, s.dueAt, false);
        assert s.dueAt == at(2024, 3, 12, 7);
        s.anchor = at(2024, 3, 9, 7);
        s.repeat = 2;
        assert !AlertSchedule.next(s, s.anchor - 1, true);
        s.weekend = s.holiday = s.holidays = "";
        assert AlertSchedule.next(s, s.anchor + 1, true);
        assert s.dueAt == at(2024, 3, 16, 7);

        s.anchor = at(2024, 2, 29, 7);
        s.repeat = 4;
        assert AlertSchedule.next(s, s.anchor, true);
        assert s.dueAt == at(2025, 2, 28, 7);
        assert AlertSchedule.next(s, at(2027, 3, 1, 7), false);
        assert s.dueAt == at(2028, 2, 29, 7);

        s.repeat = AlertSchedule.CUSTOM;
        s.interval = 30;
        s.randomMinutes = 10;
        for (int i = 0; i < 50; i++) {
            assert AlertSchedule.next(s, s.anchor + 90 * Limiter.MINUTE, true);
            assert s.dueAt >= s.anchor + 120 * Limiter.MINUTE;
            assert s.dueAt <= s.anchor + 130 * Limiter.MINUTE;
        }
        assert AlertSchedule.validClock("23:59");
        assert !AlertSchedule.validClock("24:00");
        assert AlertSchedule.validHolidays("01-01,02-29,12-31");
        assert !AlertSchedule.validHolidays("02-30");
        assert !AlertSchedule.validHolidays("13-01");
        assert AlertSchedule.pattern("100,200,300").length == 5;
        assert AlertSchedule.pattern("100,200") == null;
        assert AlertSchedule.pattern("0") == null;
        assert AlertSchedule.pattern("5001") == null;

        s.checklist = "Water\nStretch";
        s.maxSnoozes = 1;
        s.app = "app";
        assert s.conditional();
        s.fire();
        assert s.canSnooze();
        s.snooze(5, 100);
        assert !s.conditional() && !s.canSnooze();
        s.fire();
        s.startCompletion(100);
        assert !s.canComplete(4000);
        s.checked.add(0);
        s.checked.add(1);
        assert !s.canComplete(3099);
        assert s.canComplete(3100);
        s.resetOccurrence();
        assert s.checked.isEmpty() && s.canSnooze() && s.conditional();
        s.escalating = true;
        s.fire();
        assert !s.ringing() && !s.popupNow();
        s.stage = 1;
        assert !s.ringing() && s.popupNow();
        s.stage = 2;
        assert s.ringing() && s.popupNow();
        s.startCompletion(1000);
        assert !s.ringing();
        s.resetOccurrence();
        s.early = true;
        s.state = Signal.FIRED;
        s.startCompletion(2000);
        assert s.scheduled();
        s.cancelCompletion();
        assert s.state == Signal.WAITING && !s.early;
        System.out.println("Alert scheduling checks passed");
    }
}
