package com.justawesome360.comingsoon;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class TimerQuickTest {
    public static void main(String[] args) throws Exception {
        assert TimerQuick.label(1).equals("1 sec");
        assert TimerQuick.label(60).equals("1 min");
        assert TimerQuick.label(90).equals("01:30");
        assert TimerQuick.label(3600).equals("1 hr");
        assert TimerQuick.label(359999).equals("99:59:59");

        Signal timer = new Signal();
        timer.id = 14;
        timer.timer = new TimerState(90000, 1, 0);
        timer.timerPinned = true;
        assert timer.copy().timerPinned;
        Signal reminder = new Signal();
        reminder.timerPinned = true;
        assert !reminder.toJson().has("timer_pinned");

        JSONObject settings = new JSONObject().put("signals", new JSONArray().put(timer.toJson()).toString());
        int[] seconds = {1, 90, 3600, 359999};
        for (int i = 0; i < seconds.length; ++i) settings.put(TimerQuick.KEY + i, seconds[i]);
        BackupData exported = new BackupData(settings, new JSONObject(), false);
        BackupData imported = new BackupData(exported.app, exported.style, true);
        assert Signal.fromJson(imported.alerts.getJSONObject(0)).timerPinned;
        for (int i = 0; i < seconds.length; ++i) assert imported.app.getInt(TimerQuick.KEY + i) == seconds[i];

        for (Object invalid : new Object[]{0, -1, 360000, "60", 60.5}) {
            try {
                new BackupData(exported.app.put(TimerQuick.KEY + 2, invalid), exported.style, true);
                throw new AssertionError("Invalid shortcut accepted " + invalid);
            } catch (JSONException expected) {}
        }
        System.out.println("Timer shortcut labels, pinning and backup round trips passed");
    }
}
