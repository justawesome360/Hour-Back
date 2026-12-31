package com.justawesome360.comingsoon;

import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

/** A preset describes a delay or tomorrow's local clock time, never a stale timestamp. */
final class SnoozeTime {
    static final int MINUTES = 0, HOURS = 1, DAYS = 2, TOMORROW = 3;
    static final String DEFAULTS = "0/1,1/1,1/2,1/10,2/1,3/600,3/660,3/1200";
    private static final int[] MAX = {3650 * 1440, 3650 * 24, 3650, 1439};
    final int unit, amount;

    SnoozeTime(int unit, int amount) {
        this.unit = unit;
        this.amount = amount;
    }

    String key() { return unit + "/" + amount; }

    static int max(int unit) { return MAX[unit]; }

    private boolean valid() {
        return unit >= MINUTES && unit <= TOMORROW && amount <= max(unit)
            && amount >= (unit == TOMORROW ? 0 : 1);
    }

    static LinkedHashMap<String, SnoozeTime> parse(String saved) {
        LinkedHashMap<String, SnoozeTime> choices = new LinkedHashMap<>();
        for (String row : saved.split(",")) {
            String[] parts = row.split("/", -1);
            if (parts.length != 2) continue;
            try {
                SnoozeTime item = new SnoozeTime(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
                if (item.valid()) choices.put(item.key(), item);
            } catch (NumberFormatException invalid) {
                // Skip just this entry so other saved choices remain usable.
            }
        }
        return choices;
    }

    // Use the preset's key, since another alert can add choices while the editor is open.
    static int move(List<String> keys, String key, int step) {
        int from = keys.indexOf(key);
        int to = from + step;
        if (from < 0 || (step != -1 && step != 1) || to < 0 || to >= keys.size()) return -1;
        Collections.swap(keys, from, to);
        return to;
    }

    long due(long now) {
        if (!valid()) return -1;
        if (unit == MINUTES || unit == HOURS) {
            long end = now + amount * (unit == MINUTES ? Limiter.MINUTE : 60 * Limiter.MINUTE);
            return end > now ? end : -1;
        }
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(now);
        if (unit == DAYS) {
            // A calendar day can be 23 or 25 hours when daylight saving changes.
            day.add(Calendar.DATE, amount);
            return day.getTimeInMillis();
        }
        day.add(Calendar.DATE, 1);
        return at(now, day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DATE), amount);
    }

    // Month is 1–12. Reject impossible dates and spring clock gaps instead of
    // silently rolling the appointment into a different month or hour.
    static long at(long now, int year, int month, int date, int minuteOfDay) {
        if (minuteOfDay < 0 || minuteOfDay >= 1440 || year < 1 || year > 9999) return -1;
        Calendar target = Calendar.getInstance();
        target.clear();
        target.setLenient(false);
        target.set(year, month - 1, date, minuteOfDay / 60, minuteOfDay % 60);
        try {
            long instant = target.getTimeInMillis();
            return instant > now ? instant : -1;
        } catch (IllegalArgumentException unavailable) {
            return -1;
        }
    }
}
