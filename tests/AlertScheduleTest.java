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

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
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
