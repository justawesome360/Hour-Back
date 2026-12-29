package com.justawesome360.comingsoon;

import java.util.Calendar;
import java.util.Random;
import java.util.Locale;

/** Wall-clock recurrence uses the original date so a short month cannot shift future dates. */
final class AlertSchedule {
    static final String[] MODES = {"Once", "Daily", "Weekly", "Monthly", "Yearly", "Every X minutes", "Every X hours"};
    // Both editor choices use the original custom interval format (total minutes).
    static final int CUSTOM = 5, HOURS = 6;
    private static final Random random = new Random();

    static boolean validClock(String value) {
        return value.isEmpty() || "skip".equals(value) || value.matches("([01]\\d|2[0-3]):[0-5]\\d");
    }

    static boolean validHolidays(String value) {
        if (value.isEmpty()) return true;
        int[] days = {0,31,29,31,30,31,30,31,31,30,31,30,31};
        for (String date : value.split(",", -1)) {
            if (!date.matches("(0[1-9]|1[012])-(0[1-9]|[12][0-9]|3[01])")) return false;
            if (Integer.parseInt(date.substring(3)) > days[Integer.parseInt(date.substring(0, 2))]) return false;
        }
        return true;
    }

    static long[] pattern(String value) {
        if (value.isEmpty()) return null;
        String[] pulses = value.split(",", -1);
        if (pulses.length > 15 || pulses.length % 2 == 0) return null;
        long[] result = new long[pulses.length + 2];
        for (int i = 0; i < pulses.length; i++) {
            if (!pulses[i].matches("[0-9]{1,4}")) return null;
            result[i + 1] = Long.parseLong(pulses[i]);
            if (result[i + 1] < 20 || result[i + 1] > 5000) return null;
        }
        result[result.length - 1] = 900;
        return result;
    }

    static long editorTime(Signal s) {
        if (s.snoozes > 0 || s.anchor <= 0) return s.dueAt;
        return at(s, s.occurrence, false);
    }

    static int editorMode(Signal s) {
        return s.repeat == CUSTOM && s.interval % 60 == 0 ? HOURS : s.repeat;
    }

    static String summary(Signal s) {
        if (s.repeat != CUSTOM) return MODES[s.repeat];
        boolean hours = editorMode(s) == HOURS;
        int amount = hours ? s.interval / 60 : s.interval;
        String unit = hours ? "hour" : "minute";
        String duration = amount + " " + unit + (amount == 1 ? "" : "s");
        if (s.afterCompletion && !s.alarm) return duration + " after completion";
        return "Every " + (amount == 1 ? unit : duration);
    }

    private static long at(Signal s, int occurrence, boolean exceptions) {
        if (s.repeat == CUSTOM) return s.anchor + occurrence * (s.interval * Limiter.MINUTE);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(s.anchor);
        if (s.repeat > 0) {
            int[] units = {0, Calendar.DATE, Calendar.WEEK_OF_YEAR, Calendar.MONTH, Calendar.YEAR};
            c.add(units[s.repeat], occurrence);
        }
        if (!exceptions || s.weekend.isEmpty() && s.holiday.isEmpty()) return c.getTimeInMillis();
        int day = c.get(Calendar.DAY_OF_WEEK);
        String override = day == Calendar.SATURDAY || day == Calendar.SUNDAY ? s.weekend : "";
        if (!s.holidays.isEmpty()) {
            String date = String.format(Locale.ROOT, "%02d-%02d", c.get(Calendar.MONTH) + 1, c.get(Calendar.DATE));
            if (("," + s.holidays + ",").contains("," + date + ",")) override = s.holiday;
        }
        if ("skip".equals(override)) return -1;
        if (!override.isEmpty() && validClock(override)) {
            c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(override.substring(0,2)));
            c.set(Calendar.MINUTE, Integer.parseInt(override.substring(3)));
        }
        return c.getTimeInMillis();
    }

    // Called only after confirmation. A snooze, retry, skip or restore is not a completion.
    static boolean afterCompletion(Signal s, long now) {
        if (!s.alarm && s.repeat == CUSTOM && s.afterCompletion) {
            s.anchor = now;
            s.occurrence = 0;
        }
        return next(s, now, false);
    }

    static boolean next(Signal s, long after, boolean first) {
        if (!first && s.repeat == 0) return false;
        int index = first ? 0 : s.occurrence + 1;
        // A first alert less than one interval away still belongs at the selected
        // time. Integer division of a negative fraction would skip straight to #2.
        if (s.repeat == CUSTOM && after >= s.anchor) {
            index = (int)Math.max(index, (after - s.anchor) / (s.interval * Limiter.MINUTE) + 1);
        }
        // Bound stale restores and impossible series (e.g. every Sunday, with weekends skipped).
        for (int attempts = 0; attempts < 3660; attempts++, index++) {
            long base = at(s, index, true);
            if (base > after) {
                s.dueAt = base + random.nextInt(s.randomMinutes + 1) * Limiter.MINUTE;
                s.occurrence = index;
                s.resetOccurrence();
                return true;
            }
            if (s.repeat == 0 || (s.repeat == 2 && attempts >= 52)
                || (s.repeat == 4 && attempts >= 28)) return false;
        }
        return false;
    }
}
