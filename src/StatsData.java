package com.justawesome360.comingsoon;

import java.util.Calendar;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

// Keep the stored bits stable. Existing users retain only what they already recorded.
final class StatsData {
    static final int TIME = 1, OPENS = 2, FOCUS = 4, ALERTS = 8, EMERGENCY = 16;
    static final int SESSIONS = 32, LOCKS = 64, UNLOCKS = 128, FAILED = 256;
    static final int LEGACY = TIME | OPENS | FOCUS | ALERTS | EMERGENCY;
    static final int HISTORY = SESSIONS | LOCKS | UNLOCKS | FAILED;
    static final int ALL = LEGACY | HISTORY;
    static final int ACCESSIBILITY = TIME | OPENS | FOCUS | SESSIONS | LOCKS | UNLOCKS;

    private StatsData() {}

    static int selected(boolean enabled, int flags) {
        return enabled ? flags & ALL : 0;
    }

    static String key(Calendar date) {
        return String.format(Locale.US, "day%04d%02d%02d", date.get(Calendar.YEAR),
            date.get(Calendar.MONTH) + 1, date.get(Calendar.DATE));
    }

    static long midnight(Calendar date) {
        Calendar start = (Calendar) date.clone();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        return start.getTimeInMillis();
    }

    static void add(JSONObject data, String key, long value) throws JSONException {
        data.put(key, data.optLong(key) + value);
    }

    private static JSONObject counts(JSONObject day, String key) throws JSONException {
        JSONObject result = day.optJSONObject(key);
        if (result == null) day.put(key, result = new JSONObject());
        return result;
    }

    static void usage(JSONObject day, int mask, String pkg, long elapsed, boolean entering,
                      boolean away) throws JSONException {
        if (entering && (mask & OPENS) != 0) add(counts(day, "opens"), pkg, 1);
        if (elapsed <= 0) return;
        if ((mask & TIME) != 0) add(day, "time", elapsed);
        if ((mask & FOCUS) != 0 && away) add(day, "away", elapsed);
        if ((mask & SESSIONS) != 0) add(counts(day, "appTime"), pkg, elapsed);
    }

    static boolean phone(JSONObject day, int mask, boolean locked) throws JSONException {
        if ((mask & (locked ? LOCKS : UNLOCKS)) == 0) return false;
        add(day, locked ? "phoneLocks" : "phoneUnlocks", 1);
        return true;
    }

    static boolean failedUnlock(JSONObject day, int mask, boolean admin, boolean sameUser) throws JSONException {
        if ((mask & FAILED) == 0 || !admin || !sameUser) return false;
        add(day, "failedUnlocks", 1);
        return true;
    }

    static boolean eventEnabled(int mask, String type) {
        switch (type) {
            case "blocked": return (mask & FOCUS) != 0;
            case "snooze": case "completed": case "fired": return (mask & ALERTS) != 0;
            case "emergency": return (mask & EMERGENCY) != 0;
            default: return false;
        }
    }
}
