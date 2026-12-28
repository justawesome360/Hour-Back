package com.justawesome360.comingsoon;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Set;

final class Store {
    private static Store instance;
    private final SharedPreferences preferences;
    final Map<String, Limiter> limiters = new LinkedHashMap<>();
    final Map<Integer, Signal> signals = new LinkedHashMap<>();
    private int nextId;
    boolean showAllOnLockScreen;
    boolean wakeForAll;
    boolean warnInSettings;
    static final String DEFAULT_WARNING = "Your focus break is still running. Give it a little more time.";
    String warning;
    Set<String> defaultApps = new LinkedHashSet<>();
    int challengeLength;
    long unlockUntil;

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
        showAllOnLockScreen = preferences.getBoolean("lock_screen_alerts", false);
        wakeForAll = preferences.getBoolean("wake_screen", false);
        warnInSettings = preferences.getBoolean("warn_in_settings", false);
        warning = preferences.getString("settings_message", DEFAULT_WARNING);
        challengeLength = preferences.getInt("challenge_length", 20);
        unlockUntil = preferences.getLong("unlock_until", 0);
        readPackages(array("default_apps"), defaultApps);
        restoreLimiters(array("limiters"));
        restoreSignals(array("signals"));
    }

    private void readPackages(JSONArray packages, Set<String> target) {
        if (packages != null) {
            for (int i = 0; i < packages.length(); i++) {
                target.add(packages.optString(i));
            }
        }
    }

    void saveSettings() {
        preferences.edit()
            .putBoolean("lock_screen_alerts", showAllOnLockScreen)
            .putBoolean("wake_screen", wakeForAll)
            .putBoolean("warn_in_settings", warnInSettings)
            .putString("settings_message", warning)
            .putInt("challenge_length", challengeLength)
            .putString("default_apps", new JSONArray(defaultApps).toString())
            .apply();
    }

    boolean unlocked(long now) {
        return unlockUntil > now;
    }

    boolean locked(Limiter target) {
        return FocusPolicy.locked(limiters.values(), target, System.currentTimeMillis(), unlockUntil);
    }

    boolean allLocked() {
        return locked(null);
    }

    void unlockFor(long duration) {
        long now = System.currentTimeMillis();
        long nextEnd = now + duration;
        FocusPolicy.adjustBlocks(limiters.values(), now, unlockUntil, nextEnd);
        unlockUntil = duration == 0 ? 0 : nextEnd;
        saveLimiters();
    }

    boolean toggle(Limiter limiter) {
        long now = System.currentTimeMillis();
        if (locked(limiter) || !limiter.setEnabled(!limiter.enabled, now, unlocked(now))) {
            return false;
        }
        saveLimiters();
        return true;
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
            readPackages(item.optJSONArray("packages"), limiter.packages);
            readPackages(item.optJSONArray("shortcuts"), limiter.shortcuts);
            limiter.launcher = item.optInt("launcher", Limiter.LAUNCHER_OFF);
            limiter.countRecents = item.optBoolean("recents");
            limiter.blockHome = item.optBoolean("home");
            limiter.message = item.optString("message", "");
            limiter.image = item.optString("image", "");
            limiter.allowanceMinutes = item.optInt("allowance", 20);
            limiter.blockMinutes = item.optInt("block", 10);
            int previousMode = item.optBoolean("strict") ? Limiter.LOCK_THIS : Limiter.LOCK_NONE;
            limiter.lockMode = item.optInt("lock_mode", previousMode);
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
            signal.showOnLockScreen = item.optBoolean("lock_screen");
            signal.wakeScreen = item.optBoolean("wake_screen");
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
                    .put("packages", new JSONArray(limiter.packages))
                    .put("allowance", limiter.allowanceMinutes).put("block", limiter.blockMinutes)
                    .put("lock_mode", limiter.lockMode).put("enabled", limiter.enabled)
                    .put("launcher", limiter.launcher).put("shortcuts", new JSONArray(limiter.shortcuts))
                    .put("recents", limiter.countRecents).put("home", limiter.blockHome)
                    .put("message", limiter.message).put("image", limiter.image)
                    .put("used", limiter.usedMillis).put("blocked", limiter.blockUntil).put("paused", limiter.pauseUntil);
                data.put(item);
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        preferences.edit().putLong("unlock_until", unlockUntil).putString("limiters", data.toString()).apply();
    }

    void saveSignals() {
        JSONArray data = new JSONArray();
        try {
            for (Signal signal : signals.values()) {
                JSONObject item = new JSONObject();
                item.put("id", signal.id).put("title", signal.title)
                    .put("alarm", signal.alarm).put("due", signal.dueAt)
                    .put("notification", signal.notification).put("popup", signal.popup).put("looping", signal.looping)
                    .put("lock_screen", signal.showOnLockScreen).put("wake_screen", signal.wakeScreen)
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
