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
import java.util.UUID;

final class Store {
    private static Store instance;
    final Context context;
    final SharedPreferences preferences;
    final Map<String, Limiter> limiters = new LinkedHashMap<>();
    final Map<Integer, Signal> signals = new LinkedHashMap<>();
    TrashBin completed;
    boolean completedDirty;
    private int nextId;
    boolean showAllOnLockScreen;
    boolean wakeForAll;
    boolean warnInSettings;
    boolean excludePrivate;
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
        this.context = context;
        preferences = context.getSharedPreferences("hour_back", Context.MODE_PRIVATE);
        reload();
    }

    void reload() {
        limiters.clear();
        signals.clear();
        completed = new TrashBin(preferences.getString("completedItems", "[]"));
        completedDirty = false;
        defaultApps.clear();
        nextId = preferences.getInt("next_signal_id", 1);
        showAllOnLockScreen = preferences.getBoolean("lock_screen_alerts", false);
        wakeForAll = preferences.getBoolean("wake_screen", false);
        warnInSettings = preferences.getBoolean("warn_in_settings", false);
        excludePrivate = preferences.getBoolean("exclude_private", false);
        warning = preferences.getString("settings_message", DEFAULT_WARNING);
        challengeLength = preferences.getInt("challenge_length", 20);
        unlockUntil = preferences.getLong("unlock_until", 0);
        readPackages(array("default_apps"), defaultApps);
        restoreLimiters(array("limiters"));
        restoreSignals(array("signals"));
    }

    private static void readPackages(JSONArray packages, Set<String> target) {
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
            .putBoolean("exclude_private", excludePrivate)
            .putString("settings_message", warning)
            .putInt("challenge_length", challengeLength)
            .putString("default_apps", new JSONArray(defaultApps).toString())
            .apply();
    }

    void refresh(long now) {
        Profiles.sync(context, false);
        LimitOptions.applyDue(this, now);
        updateLimiters(now, null);
    }

    boolean unlocked(long now) {
        return unlockUntil > now;
    }

    boolean passActive(long now) {
        return preferences.getLong("passUntil", 0) > now;
    }

    boolean bypass(Limiter limiter, String pkg, long now) {
        if (unlocked(now)) return true;
        if (passActive(now) && (limiter.id.equals(preferences.getString("passRule", ""))
                || (pkg != null && pkg.equals(preferences.getString("passPkg", ""))))) return true;
        return Rewards.permits(context, limiter, pkg, now);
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
        if (locked(limiter)) return false;
        if (limiter.enabled && LimitOptions.deferDisable(this, limiter, now)) return false;
        if (!limiter.setEnabled(!limiter.enabled, now, unlocked(now))) {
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
            Limiter limiter = importLimiter(item);
            limiter.notice.restore(item);
            limiters.put(limiter.id, limiter);
        }
    }

    static Limiter importLimiter(JSONObject item) {
        Limiter limiter = new Limiter();
        limiter.id = item.optString("id");
        limiter.title = item.optString("title");
        readPackages(item.optJSONArray("packages"), limiter.packages);
        readPackages(item.optJSONArray("shortcuts"), limiter.shortcuts);
        limiter.launcher = item.optInt("launcher", Limiter.LAUNCHER_OFF);
        limiter.countRecents = item.optBoolean("recents");
        limiter.blockRecents = Boolean.TRUE.equals(item.opt("blockRecents"));
        limiter.blockHome = item.optBoolean("home");
        limiter.message = item.optString("message", "");
        limiter.image = item.optString("image", "");
        String tone = item.optString("endSound", "");
        if (tone.startsWith("content://")) limiter.endSound = tone;
        limiter.allowanceMinutes = item.optInt("allowance", 20);
        limiter.blockMinutes = item.optInt("block", 10);
        int previousMode = item.optBoolean("strict") ? Limiter.LOCK_THIS : Limiter.LOCK_NONE;
        limiter.lockMode = item.optInt("lock_mode", previousMode);
        limiter.enabled = item.optBoolean("enabled", true);
        limiter.usedMillis = item.optLong("used");
        limiter.blockUntil = item.optLong("blocked");
        limiter.pauseUntil = item.optLong("paused");
        limiter.folder = item.optString("folder", "");
        limiter.allowRewards = item.optBoolean("allowRewards");
        limiter.focusUntil = item.optLong("focusUntil");
        LimitOptions.restore(limiter, item);
        return limiter;
    }

    static Limiter copy(Limiter rule) {
        try {
            return importLimiter(exportLimiter(rule));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // A duplicate has its own budget and opening limits. Editing or toggling
    // an existing rule must keep those counters.
    static Limiter duplicate(Limiter source) {
        Limiter copy = copy(source);
        copy.id = UUID.randomUUID().toString();
        copy.title = source.title + " (copy)";
        copy.enabled = false;
        copy.clearUsage();
        copy.focusUntil = copy.changeAt = 0;
        copy.change = copy.changeDetails = "";
        copy.dayStart = copy.dayEnd = copy.dailyUsed = copy.carried = 0;
        copy.launchEnd = 0;
        copy.strikes = copy.launches = 0;
        copy.refresh(System.currentTimeMillis());
        return copy;
    }

    private void restoreSignals(JSONArray data) {
        for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.optJSONObject(i);
            if (item == null || !item.has("id")) {
                continue;
            }
            Signal signal = Signal.fromJson(item);
            signals.put(signal.id, signal);
        }
    }

    int allocateSignalId() {
        while (signals.containsKey(nextId)) ++nextId;
        return nextId++;
    }

    int restoredSignalId(TrashBin.Entry entry) {
        // One-offs can keep links to profiles and detached media in Trash.
        // A completed repeat is a new occurrence, independent of its series.
        int id = entry.item.optInt("id");
        boolean occurrence = TrashBin.COMPLETED.equals(entry.kind) && entry.item.optInt("repeat") != 0;
        return occurrence || id <= 0 || signals.containsKey(id) ? allocateSignalId() : id;
    }

    static JSONObject exportLimiter(Limiter limiter) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("id", limiter.id).put("title", limiter.title)
            .put("packages", new JSONArray(limiter.packages))
            .put("allowance", limiter.allowanceMinutes).put("block", limiter.blockMinutes)
            .put("lock_mode", limiter.lockMode).put("enabled", limiter.enabled)
            .put("launcher", limiter.launcher).put("shortcuts", new JSONArray(limiter.shortcuts))
            .put("recents", limiter.countRecents).put("blockRecents", limiter.blockRecents)
            .put("home", limiter.blockHome)
            .put("message", limiter.message).put("image", limiter.image).put("endSound", limiter.endSound)
            .put("used", limiter.usedMillis).put("blocked", limiter.blockUntil).put("paused", limiter.pauseUntil);
        item.put("folder",limiter.folder).put("allowRewards",limiter.allowRewards)
            .put("focusUntil",limiter.focusUntil);
        LimitOptions.write(limiter, item);
        return item;
    }

    void saveLimiters() {
        saveLimiters(preferences.edit());
    }

    void saveLimiters(SharedPreferences.Editor edit) {
        updateLimiters(System.currentTimeMillis(), edit);
    }

    private void updateLimiters(long now, SharedPreferences.Editor edit) {
        boolean changed = false;
        for (Limiter rule : limiters.values()) changed |= rule.refresh(now);
        changed |= BlockEnds.sync(this, now);
        if (edit == null) {
            if (!changed) return;
            edit = preferences.edit();
        }
        JSONArray data = new JSONArray();
        try {
            for (Limiter limiter : limiters.values()) {
                JSONObject item = exportLimiter(limiter);
                // One-off choices belong to this live timer only. Copies,
                // settings backups, queued edits and Trash use exportLimiter.
                limiter.notice.write(item);
                data.put(item);
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        edit.putLong("unlock_until", unlockUntil).putString("limiters", data.toString()).apply();
    }

    void saveSignals() {
        saveSignals(preferences.edit());
    }

    void saveSignals(SharedPreferences.Editor edit) {
        JSONArray data = new JSONArray();
        try {
            for (Signal signal : signals.values()) {
                data.put(signal.toJson());
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        if (completedDirty) {
            edit.putString("completedItems", completed.encode());
            completedDirty = false;
        }
        edit.putInt("next_signal_id", nextId).putString("signals", data.toString()).apply();
    }
}
