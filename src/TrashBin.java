package com.justawesome360.comingsoon;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// An alert can be in Trash more than once while the next occurrence is active.
final class TrashBin {
    static final int DEFAULT_DAYS = 30, MAX_DAYS = 3650;
    static final long DAY = 86400000L;
    static final String ALERT = "alert", COMPLETED = "completed", LIMITER = "limiter",
        PROFILE = "profile", TASK = "task", HISTORY = "history", STATS = "stats",
        BACKGROUND = "background", SITES = "sites", ART = "art", FILES = "files";

    static final class Entry {
        final String key, kind, title;
        final long removed;
        final JSONObject item;

        Entry(String key, String kind, String title, long removed, JSONObject item) {
            this.key = key;
            this.kind = kind;
            this.title = title;
            this.removed = removed;
            this.item = item;
        }

        long expires(int days) { return removed + DAY * days; }

        String label() {
            switch (kind) {
                case ALERT: return item.has("timer") ? "Timer" : item.optBoolean("alarm") ? "Alarm" : "Reminder";
                case COMPLETED: return item.optBoolean("alarm") ? "Completed alarm" : "Completed reminder";
                case LIMITER: return "Time limiter";
                case PROFILE: return "Focus profile";
                case TASK: return "Reward task";
                case HISTORY: return "Emergency history";
                case STATS: return "Statistics";
                case BACKGROUND: return "Background";
                case SITES: return "Website filter";
                case ART: return "Blocker pictures";
                case FILES: return "Alert media";
                default: return "Item";
            }
        }

        String images() {
            if (BACKGROUND.equals(kind)) return item.optString("photo");
            return LIMITER.equals(kind) || ART.equals(kind) ? item.optString("image") : "";
        }

        boolean alert() { return ALERT.equals(kind) || COMPLETED.equals(kind); }

        Signal restoreAlert() {
            Signal s = Signal.fromJson(item);
            if (s.timer != null) {
                s.resetOccurrence();
                s.timer.reset();
                s.dueAt = s.anchor = 0;
            }
            if (COMPLETED.equals(kind)) {
                s.resetOccurrence();
                s.occurrence = s.repeat = s.randomMinutes = 0;
                s.afterCompletion = false;
                // The user picked a fresh time for this one-off reminder.
                s.app = "";
                s.dependency = s.usageMinutes = 0;
                s.weekend = s.holidays = s.holiday = "";
            }
            return s;
        }
    }

    final Map<String, Entry> entries = new LinkedHashMap<>();

    TrashBin(String raw) {
        try {
            JSONArray list = new JSONArray(raw);
            for (int i = 0; i < list.length(); i++) {
                JSONObject obj = list.optJSONObject(i);
                if (obj == null || obj.optJSONObject("item") == null || obj.optString("key").isEmpty()) continue;
                Entry e = new Entry(obj.optString("key"), obj.optString("kind"), obj.optString("title"),
                    obj.optLong("removed"), obj.optJSONObject("item"));
                entries.put(e.key, e);
            }
        } catch (JSONException invalid) {
            // Avoid affecting live reminders if saved Trash data is damaged.
        }
    }

    Entry add(String kind, String title, JSONObject item, long now) {
        Entry e = new Entry(UUID.randomUUID().toString(), kind, title, now, item);
        entries.put(e.key, e);
        return e;
    }

    Entry addSignal(Signal signal, boolean completed, long now) {
        if (signal.test || completed && !signal.trashOnComplete) return null;
        return snapshot(signal, completed, now);
    }

    Entry recordCompletion(Signal signal, long now) {
        return signal.test || signal.trashOnComplete ? null : snapshot(signal, true, now);
    }

    private Entry snapshot(Signal signal, boolean completed, long now) {
        try {
            return add(completed ? COMPLETED : ALERT, signal.title, signal.toJson(), now);
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    long nextExpiry(int days) {
        long next = Long.MAX_VALUE;
        for (Entry e : entries.values()) next = Math.min(next, e.expires(days));
        return next;
    }

    List<Entry> expire(long now, int days) {
        List<Entry> expired = new ArrayList<>();
        Iterator<Entry> iterator = entries.values().iterator();
        while (iterator.hasNext()) {
            Entry e = iterator.next();
            if (e.expires(days) <= now) {
                expired.add(e);
                iterator.remove();
            }
        }
        return expired;
    }

    String encode() {
        JSONArray list = new JSONArray();
        try {
            for (Entry e : entries.values()) {
                list.put(new JSONObject().put("key", e.key).put("kind", e.kind).put("title", e.title)
                    .put("removed", e.removed).put("item", e.item));
            }
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
        return list.toString();
    }
}
