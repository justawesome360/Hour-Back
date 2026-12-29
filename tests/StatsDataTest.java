package com.justawesome360.comingsoon;

import java.util.Calendar;
import java.util.TimeZone;
import org.json.JSONObject;
import static com.justawesome360.comingsoon.StatsData.*;

public final class StatsDataTest {
    public static void main(String[] args) throws Exception {
        assert selected(false, ALL) == 0;
        assert selected(true, LEGACY) == LEGACY;
        assert (LEGACY & HISTORY) == 0;
        assert selected(true, ~0) == ALL;
        assert selected(true, 0) == 0;
        assert (FAILED & (ACCESSIBILITY | LEGACY)) == 0;
        assert selected(true, 255) == 255; // Every pre-2.5 category, no administrator opt-in.

        // Every combination must record exactly the chosen categories.
        for (int mask = 0; mask <= ALL; mask++) {
            String pkg = "example.clock";
            JSONObject day = new JSONObject();
            usage(day, mask, pkg, 0, true, false);
            usage(day, mask, pkg, 700, false, false);
            usage(day, mask, pkg, 300, false, true);
            assert day.optLong("time") == ((mask & TIME) == 0 ? 0 : 1000);
            assert day.optLong("away") == ((mask & FOCUS) == 0 ? 0 : 300);
            assert day.has("opens") == ((mask & OPENS) != 0);
            assert day.has("appTime") == ((mask & SESSIONS) != 0);
            if (day.has("opens")) assert day.getJSONObject("opens").getInt(pkg) == 1;
            if (day.has("appTime")) assert day.getJSONObject("appTime").getLong(pkg) == 1000;
            assert phone(day, mask, true) == ((mask & LOCKS) != 0);
            assert phone(day, mask, false) == ((mask & UNLOCKS) != 0);
            assert !failedUnlock(day, mask, false, true);
            assert !failedUnlock(day, mask, true, false);
            assert !day.has("failedUnlocks");
            assert failedUnlock(day, mask, true, true) == ((mask & FAILED) != 0);
            assert failedUnlock(day, mask, true, true) == ((mask & FAILED) != 0);
            assert day.optInt("failedUnlocks") == ((mask & FAILED) == 0 ? 0 : 2);
            assert day.has("phoneLocks") == ((mask & LOCKS) != 0);
            assert day.has("phoneUnlocks") == ((mask & UNLOCKS) != 0);
            assert eventEnabled(mask, "emergency") == ((mask & EMERGENCY) != 0);
            assert eventEnabled(mask, "blocked") == ((mask & FOCUS) != 0);
            for (String event : new String[]{"fired", "completed", "snooze"}) {
                assert eventEnabled(mask, event) == ((mask & ALERTS) != 0);
            }
            assert !eventEnabled(mask, "other");
            if ((mask & (SESSIONS | OPENS)) == 0) assert !day.toString().contains(pkg);
            if (mask == 0) assert day.length() == 0;
        }

        // Spring and autumn time changes must preserve local calendar boundaries.
        Calendar date = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        date.clear();
        date.set(2026, Calendar.MARCH, 8, 13, 0);
        assert key(date).equals("day20260308");
        assert date.getTimeInMillis() - midnight(date) == 12 * 3600000L;
        date.set(2026, Calendar.NOVEMBER, 1, 13, 0);
        assert date.getTimeInMillis() - midnight(date) == 14 * 3600000L;
        date.setTimeInMillis(midnight(date) - 1);
        assert key(date).equals("day20261031");
        System.out.println("All 512 statistics category combinations, failed unlock consent and local day checks passed");
    }
}
