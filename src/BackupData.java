package com.justawesome360.comingsoon;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/** The archive is an allowlist, never a dump of a user's preferences or runtime history. */
final class BackupData {
    private static final String[] FLAGS = {"lock_screen_alerts", "wake_screen", "warn_in_settings",
        "rewards", "carry", "rewardConfirm", "exclude_private"};
    private static final String[] TEXT = {"settings_message", "tileProfile"};
    private static final String[] SETS = {"rewardApps", "productiveApps", "domains"};
    private static final String[] LISTS = {"default_apps", "rewardTasks", "profiles"};
    private static final String[] TRANSIENT = {"profileStart", "profileId", "phaseEnd", "phaseLabel",
        "passPkg", "passRule", "passUntil", "unlock_until", "rewardPkg", "rewardUntil", "productiveMillis"};
    private static final String[] RUNTIME_LIMITS = {"dayStart", "dayEnd", "dailyUsed", "carried",
        "strikes", "launchEnd", "launches", "breakUntil", "awaySince", "changeAt", "change", "details"};
    private static final String[] LIMIT_FIELDS = {"used", "blocked", "paused", "focusUntil", "endSound"};
    private static final String[] APPEARANCE = {"bokeh", "auto_backup"};
    final JSONObject app = new JSONObject(), style = new JSONObject();
    final JSONArray rules = new JSONArray(), alerts = new JSONArray();
    final Set<String> photos = new LinkedHashSet<>();

    private static void require(boolean valid) throws JSONException {
        if (!valid) throw new JSONException("Invalid Hour Back settings");
    }

    private static void number(JSONObject from, JSONObject target, String key, int min, int max) throws JSONException {
        if (from.has(key)) {
            Object value = from.get(key);
            require(value instanceof Integer && (Integer) value >= min && (Integer) value <= max);
            target.put(key, value);
        }
    }

    private static void fields(JSONObject from, JSONObject target, String[] keys, Class<?> type) throws JSONException {
        for (String key : keys) {
            if (!from.has(key)) continue;
            Object value = from.get(key);
            require(type.isInstance(value));
            target.put(key, value);
        }
    }

    BackupData(JSONObject source, JSONObject appearance, boolean importing) throws JSONException {
        fields(source, app, FLAGS, Boolean.class);
        fields(source, app, TEXT, String.class);
        fields(source, app, SETS, JSONArray.class);
        number(source, app, "siteMode", 0, 2);
        number(source, app, "earnCap", 1, 1440);
        number(source, app, "bankCap", 1, 10080);
        number(source, app, "productiveInterval", 1, 1440);
        number(source, app, "productiveReward", 1, 1440);
        for (int i = 0; i < TimerQuick.COUNT; i++) {
            number(source, app, TimerQuick.KEY + i, 1, (int)(TimerState.MAX_DURATION / 1000));
        }
        for (String key : LISTS) {
            if (!source.has(key)) continue;
            JSONArray list = new JSONArray(source.getString(key));
            if (!key.equals("default_apps")) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject entry = list.getJSONObject(i);
                    int duration = entry.getInt("minutes");
                    require(duration > 0 && duration <= 1440);
                    if (key.equals("profiles")) {
                        require(entry.getInt("cycles") > 0 && entry.getInt("cycles") <= 48);
                        require(entry.optInt("break") >= 0 && entry.optInt("break") <= 240);
                    }
                }
            }
            app.put(key, list.toString());
        }
        fields(appearance, style, APPEARANCE, Boolean.class);
        fields(appearance, style, new String[]{"order", "photo"}, String.class);
        number(appearance, style, "theme", 0, 2);
        number(appearance, style, "accent", 0xff000000, -1);
        number(appearance, style, "font", 0, Ui.FONT_NAMES.length - 1);
        number(appearance, style, "font_size", 80, 140);
        number(appearance, style, "blur", 0, 100);
        number(appearance, style, PanelStyle.MODE, PanelStyle.ORIGINAL, PanelStyle.CONTRAST);
        number(appearance, style, PanelStyle.OPACITY, 0, 100);
        number(appearance, style, PanelStyle.BLUR, 0, 100);
        number(appearance, style, PanelStyle.COLOR, 0xff000000, -1);
        number(appearance, style, PanelStyle.TEXT, 0xff000000, -1);
        number(appearance, style, PanelStyle.OUTLINE, 0xff000000, -1);
        number(appearance, style, PanelStyle.WIDTH, 0, PanelStyle.MAX_WIDTH);
        int panels = style.optInt(PanelStyle.MODE, PanelStyle.ORIGINAL);
        if (panels != PanelStyle.THEME) style.remove(PanelStyle.COLOR);
        if (panels == PanelStyle.ORIGINAL) {
            style.remove(PanelStyle.TEXT);
            style.remove(PanelStyle.OUTLINE);
            style.remove(PanelStyle.WIDTH);
        }
        number(appearance, style, "brightness", -100, 100);
        number(appearance, style, "contrast", 0, 200);
        number(appearance, style, "saturation", 0, 200);
        number(appearance, style, "dim", 0, 100);
        number(appearance, style, "edge_space", 16, 64);
        number(appearance, style, "popup_width", 60, 98);
        number(appearance, style, "transparency", 0, 45);
        number(appearance, style, "columns", 1, 6);
        number(appearance, style, "icon_size", 24, 72);
        if (style.has("photo")) photos.add(style.getString("photo"));

        if (importing) require(source.has("limiters") && source.has("signals"));
        JSONArray limits = new JSONArray(source.optString("limiters", "[]"));
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < limits.length(); i++) {
            JSONObject item = limits.getJSONObject(i);
            for (String key : LIMIT_FIELDS) item.remove(key);
            JSONObject options = item.optJSONObject("limits");
            if (options != null) for (String key : RUNTIME_LIMITS) options.remove(key);
            Limiter rule = Store.importLimiter(item);
            require(rule.id.matches("[a-zA-Z0-9-]{1,64}") && ids.add(rule.id));
            require(rule.allowanceMinutes > 0 && rule.allowanceMinutes <= 10080);
            require(rule.blockMinutes > 0 && rule.blockMinutes <= 10080);
            require(rule.launcher >= 0 && rule.launcher <= Limiter.LAUNCHER_ALL);
            require(rule.lockMode >= 0 && rule.lockMode <= Limiter.LOCK_NONE);
            require(Backdrop.choices(rule.image).size() <= 6 && rule.image.length() <= 400);
            photos.addAll(Backdrop.files(rule.image));
            // Re-serialize via the model to normalize bounds and discard unknown fields.
            JSONObject clean = Store.exportLimiter(rule);
            for (String key : LIMIT_FIELDS) clean.remove(key);
            JSONObject cleanOptions = clean.getJSONObject("limits");
            for (String key : RUNTIME_LIMITS) cleanOptions.remove(key);
            rules.put(clean);
        }
        for (String name : photos) require(name.matches("photo-[0-9a-f-]{36}[.]jpg"));
        JSONArray signals = new JSONArray(source.optString("signals", "[]"));
        long now = System.currentTimeMillis();
        Set<Integer> signalIds = new HashSet<>();
        int nextId = 1;
        for (int i = 0; i < signals.length(); i++) {
            Signal s = Signal.fromJson(signals.getJSONObject(i));
            if (s.test) continue;
            // Private document grants cannot travel with a settings archive.
            s.media = s.mediaType = "";
            s.videoAudio = s.mediaLoop = false;
            s.sound = "";
            require(s.id > 0 && s.id < Integer.MAX_VALUE - 1 && signalIds.add(s.id));
            require(AlertSchedule.validClock(s.weekend) && AlertSchedule.validClock(s.holiday));
            require(AlertSchedule.validHolidays(s.holidays));
            require(s.tasks().length <= 100);
            require(s.vibration.isEmpty() || AlertSchedule.pattern(s.vibration) != null);
            require(s.challenge != Signal.TYPE && s.challenge != Signal.QR || !s.answer.trim().isEmpty());
            require(s.dependency >= 0 && s.dependency != s.id);
            s.resetOccurrence();
            if (s.timer != null) {
                // A backup carries the recipe, never a running deadline from another phone.
                s.timer.reset();
                s.dueAt = s.anchor = 0;
            } else if (importing && s.dueAt <= now && !s.conditional() && !AlertSchedule.next(s, now, false)) continue;
            alerts.put(s.toJson());
            nextId = Math.max(nextId, s.id + 1);
        }
        app.put("next_signal_id", Math.max(nextId, Math.min(1000000000, source.optInt("next_signal_id", 1))));
        app.put("limiters", rules.toString()).put("signals", alerts.toString());
    }

    String json() throws JSONException {
        return new JSONObject().put("hour_back_backup", 1).put("hour_back", app).put("appearance", style).toString();
    }

    void prepare(java.util.Map<String, String> files) throws JSONException {
        for (int i = 0; i < rules.length(); i++) {
            JSONObject item = rules.getJSONObject(i);
            // Never let an imported schedule start a block before the owner reviews it.
            item.put("enabled", false);
            String images = item.optString("image", "");
            for (String old : Backdrop.files(images)) images = images.replace(old, files.get(old));
            item.put("image", images);
        }
        app.put("limiters", rules.toString());
        app.remove("siteMode"); // Browser filtering, like blockers, needs explicit re-enabling.
        if (style.has("photo")) style.put("photo", files.get(style.getString("photo")));
    }

    private static void apply(JSONObject data, SharedPreferences.Editor edit) {
        java.util.Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = data.opt(key);
            if (value instanceof Integer) edit.putInt(key, (Integer)value);
            if (value instanceof Boolean) edit.putBoolean(key, (Boolean)value);
            if (value instanceof String) edit.putString(key, (String)value);
            if (value instanceof JSONArray) edit.putStringSet(key, Panel.set((JSONArray)value));
        }
        edit.apply();
    }

    void restore(SharedPreferences preferences, SharedPreferences appearance) {
        SharedPreferences.Editor edit = preferences.edit();
        // Keep the device's challenge length, activity history and earned balance.
        for (String[] group : new String[][] {FLAGS, TEXT, SETS, LISTS, TRANSIENT}) {
            for (String key : group) edit.remove(key);
        }
        edit.remove("siteMode").remove("earnCap").remove("bankCap").remove("productiveInterval").remove("productiveReward");
        for (int i = 0; i < TimerQuick.COUNT; i++) edit.remove(TimerQuick.KEY + i);
        // A local Trash item can still refer to an ID assigned after this backup.
        int nextId = preferences.getInt("next_signal_id", 1);
        if (nextId > app.optInt("next_signal_id", 1)) {
            app.remove("next_signal_id");
            edit.putInt("next_signal_id", nextId);
        }
        apply(app, edit);
        apply(style, appearance.edit().clear());
    }
}
