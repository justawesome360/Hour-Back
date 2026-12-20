package com.justawesome360.comingsoon;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

final class Store {
    private static Store instance;
    private final SharedPreferences preferences;
    final Map<String, Limiter> limiters = new LinkedHashMap<>();
    final Map<Integer, Signal> signals = new LinkedHashMap<>();
    private int nextId;

    // Activities, receivers and services share the application's main thread.
    static Store get(Context context) {
        if (instance == null) {
            instance = new Store(context.getApplicationContext());
        }
        return instance;
    }

    private Store(Context context) {
        preferences = context.getSharedPreferences("hour_back", Context.MODE_PRIVATE);
        nextId = preferences.getInt("next_signal_id", 1);
        restoreLimiters(array("limiters"));
        restoreSignals(array("signals"));
    }

    private JSONArray array(String key) {
        try {
            return new JSONArray(preferences.getString(key, "[]"));
        } catch (JSONException error) {
            Log.e("HourBack", "Could not read " + key, error);
            return new JSONArray();
        }
    }

    private void restoreLimiters(JSONArray data) {
        for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.optJSONObject(i);
            if (item == null || !item.has("id")) {
                continue;
            }
            Limiter limiter = new Limiter();
            limiter.id = item.optString("id");
            limiter.title = item.optString("title");
            JSONArray packages = item.optJSONArray("packages");
            if (packages != null) {
                for (int j = 0; j < packages.length(); j++) {
                    limiter.packages.add(packages.optString(j));
                }
            }
            limiter.allowanceMinutes = item.optInt("allowance", 20);
            limiter.blockMinutes = item.optInt("block", 10);
            limiter.strict = item.optBoolean("strict");
            limiter.enabled = item.optBoolean("enabled", true);
            limiter.usedMillis = item.optLong("used");
            limiter.blockUntil = item.optLong("blocked");
            limiter.pauseUntil = item.optLong("paused");
            limiters.put(limiter.id, limiter);
        }
    }

    private void restoreSignals(JSONArray data) {
        for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.optJSONObject(i);
            if (item == null || !item.has("id")) {
                continue;
            }
            Signal signal = new Signal();
            signal.id = item.optInt("id");
            signal.title = item.optString("title");
            signal.alarm = item.optBoolean("alarm");
            signal.dueAt = item.optLong("due");
            signal.notification = item.optBoolean("notification", true);
            signal.popup = item.optBoolean("popup");
            signal.looping = item.optBoolean("looping");
            signal.snoozeMinutes = item.optInt("snooze", 5);
            signal.confirmSeconds = item.optInt("confirm_seconds", 3);
            signal.state = item.optInt("state");
            signal.quiet = item.optBoolean("quiet");
            signal.confirmAt = item.optLong("confirm_at");
            signals.put(signal.id, signal);
        }
    }

    int allocateSignalId() {
        return nextId++;
    }

    void saveLimiters() {
        JSONArray data = new JSONArray();
        try {
            for (Limiter limiter : limiters.values()) {
                JSONObject item = new JSONObject();
                item.put("id", limiter.id).put("title", limiter.title)
                    .put("packages", new JSONArray(new ArrayList<>(limiter.packages)))
                    .put("allowance", limiter.allowanceMinutes).put("block", limiter.blockMinutes)
                    .put("strict", limiter.strict).put("enabled", limiter.enabled)
                    .put("used", limiter.usedMillis).put("blocked", limiter.blockUntil).put("paused", limiter.pauseUntil);
                data.put(item);
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        preferences.edit().putString("limiters", data.toString()).apply();
    }

    void saveSignals() {
        JSONArray data = new JSONArray();
        try {
            for (Signal signal : signals.values()) {
                JSONObject item = new JSONObject();
                item.put("id", signal.id).put("title", signal.title)
                    .put("alarm", signal.alarm).put("due", signal.dueAt)
                    .put("notification", signal.notification).put("popup", signal.popup).put("looping", signal.looping)
                    .put("snooze", signal.snoozeMinutes).put("confirm_seconds", signal.confirmSeconds)
                    .put("state", signal.state).put("quiet", signal.quiet).put("confirm_at", signal.confirmAt);
                data.put(item);
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        preferences.edit().putInt("next_signal_id", nextId).putString("signals", data.toString()).apply();
    }
}
