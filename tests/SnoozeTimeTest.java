package com.justawesome360.comingsoon;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.TimeZone;
import static com.justawesome360.comingsoon.SnoozeTime.*;

public final class SnoozeTimeTest {
    private static void presetOrder() {
        ArrayList<String> keys = new ArrayList<>(parse("0/5,1/2,3/600,2/1").keySet());
        assert move(keys, "3/600", -1) == 1;
        assert move(keys, "3/600", -1) == 0;
        assert move(keys, "3/600", -1) == -1;
        assert move(keys, "1/2", 1) == 3;
        assert move(keys, "1/2", 1) == -1;
        assert move(keys, "0/99", 1) == -1;
        assert move(keys, "3/600", 2) == -1;
        String saved = String.join(",", keys);
        assert saved.equals("3/600,0/5,2/1,1/2");
        assert new ArrayList<>(parse(saved).keySet()).equals(keys);

        keys.clear();
        assert move(keys, "0/5", 1) == -1;
        keys.add("0/5");
        assert move(keys, "0/5", 1) == -1 && move(keys, "0/5", -1) == -1;
        assert keys.size() == 1 && keys.get(0).equals("0/5");
    }

    private static long date(int y, int m, int d, int h, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, h, minute);
        return c.getTimeInMillis();
    }

    public static void main(String[] args) throws Exception {
        TimeZone old = TimeZone.getDefault();
        try {
            presetOrder();
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            long now = date(2026, 12, 31, 23, 59) + 12998;
            LinkedHashMap<String, SnoozeTime> presets = parse(DEFAULTS);
            assert presets.size() == 8;
            assert presets.get("0/1").due(now) == now + 60000;
            for (int h : new int[]{1, 2, 10}) {
                assert presets.get("1/" + h).due(now) == now + h * 3600000L;
            }
            assert presets.get("2/1").due(now) == date(2027, 1, 1, 23, 59) + 12998;
            for (int h : new int[]{10, 11, 20}) {
                assert presets.get("3/" + h * 60).due(now) == date(2027, 1, 1, h, 0);
            }
            assert new SnoozeTime(TOMORROW, 0).due(now) == date(2027, 1, 1, 0, 0);
            assert new SnoozeTime(TOMORROW, 1439).due(now) == date(2027, 1, 1, 23, 59);
            assert at(now, 2027, 2, 29, 0) == -1;
            assert at(now, 2028, 2, 29, 734) == date(2028, 2, 29, 12, 14);
            assert at(now, 2026, 12, 31, 1439) == -1;
            assert at(now, 2027, 1, 1, 1440) == -1;
            assert parse("").isEmpty();
            assert parse("3/0,3/0,0/-2,0/0,1/0,2/0,3/1440,4/7,0/word,12,1/3,-1/3").size() == 2;
            for (int unit = MINUTES; unit <= TOMORROW; unit++) {
                SnoozeTime max = new SnoozeTime(unit, SnoozeTime.max(unit));
                assert parse(max.key()).get(max.key()).due(now) == max.due(now);
                assert new SnoozeTime(unit, max.amount + 1).due(now) == -1;
            }

            long spring = date(2026, 3, 7, 12, 0), fall = date(2026, 10, 31, 12, 0);
            assert new SnoozeTime(DAYS, 1).due(spring) == spring + 23 * 3600000L;
            assert new SnoozeTime(HOURS, 24).due(spring) == spring + 24 * 3600000L;
            assert new SnoozeTime(TOMORROW, 150).due(spring) == -1;
            assert new SnoozeTime(TOMORROW, 600).due(spring) == date(2026, 3, 8, 10, 0);
            assert new SnoozeTime(DAYS, 1).due(fall) == fall + 25 * 3600000L;
            assert new SnoozeTime(TOMORROW, 1200).due(fall) == date(2026, 11, 1, 20, 0);

            for (boolean alarm : new boolean[]{false, true}) {
                Signal s = new Signal();
                s.alarm = alarm;
                s.state = Signal.FIRED;
                s.anchor = s.dueAt = now;
                s.maxSnoozes = 1;
                s.snoozeMinutes = 7;
                s.scanned = true;
                s.retryAt = now + 1000;
                long target = at(now, 2027, 3, 1, 615);
                s.snoozeUntil(target);
                assert s.dueAt == target && s.anchor == now && s.state == Signal.WAITING;
                assert !s.canSnooze() && !s.scanned && s.retryAt == 0 && s.snoozeMinutes == 7;
                Signal saved = Signal.fromJson(s.toJson());
                assert saved.dueAt == target && saved.snoozes == 1 && saved.snoozeMinutes == 7;
            }
            System.out.println("Snooze presets, exact dates, daylight saving, alarm and reminder state passed");
        } finally {
            TimeZone.setDefault(old);
        }
    }
}
