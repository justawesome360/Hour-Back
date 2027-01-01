package com.justawesome360.comingsoon;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.net.Uri;
import android.widget.Toast;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import static com.justawesome360.comingsoon.TrashBin.*;

final class Trash {
    static final String SWEEP = "com.justawesome360.comingsoon.TRASH_SWEEP";
    private static final String ITEMS = "trashItems", DAYS = "trashDays";

    private Trash() {}

    static int days(Store store) {
        int days = store.preferences.getInt(DAYS, DEFAULT_DAYS);
        return days > 0 && days <= MAX_DAYS ? days : DEFAULT_DAYS;
    }

    static TrashBin read(Store store) {
        return new TrashBin(store.preferences.getString(ITEMS, "[]"));
    }

    // Include both sides of an alert or limiter move in one preference transaction.
    static SharedPreferences.Editor write(Store store, TrashBin bin) {
        schedule(store, bin);
        return store.preferences.edit().putString(ITEMS, bin.encode());
    }

    private static void schedule(Store store, TrashBin bin) {
        Context c = store.context;
        PendingIntent operation = PendingIntent.getBroadcast(c, 0,
            new Intent(c, AlertReceiver.class).setAction(SWEEP), PendingIntent.FLAG_IMMUTABLE);
        AlarmManager manager = c.getSystemService(AlarmManager.class);
        long next = bin.nextExpiry(days(store));
        if (next == Long.MAX_VALUE) manager.cancel(operation);
        else manager.set(AlarmManager.RTC, next, operation);
    }

    static TrashBin sweep(Store store) {
        TrashBin bin = read(store);
        List<Entry> expired = bin.expire(System.currentTimeMillis(), days(store));
        if (!expired.isEmpty()) purge(store, bin, expired);
        else schedule(store, bin);
        return bin;
    }

    static void setDays(Store store, int days) {
        if (days < 1 || days > MAX_DAYS) return;
        store.preferences.edit().putInt(DAYS, days).apply();
        sweep(store);
    }

    static void purge(Store store, TrashBin bin, List<Entry> removed) {
        write(store, bin).apply();
        Set<String> photos = new HashSet<>(), documents = new HashSet<>();
        for (Entry e : removed) {
            if (STATS.equals(e.kind)) Stats.purge(store.context, e.item);
            photos.addAll(Backdrop.files(e.images()));
            if (LIMITER.equals(e.kind)) documents.add(e.item.optString("endSound"));
            if (e.alert() || FILES.equals(e.kind)) {
                documents.add(e.item.optString("sound"));
                documents.add(e.item.optString("media"));
            }
        }
        if (!photos.isEmpty()) Backdrop.delete(store.context, android.text.TextUtils.join(",", photos));
        releaseUnused(store, bin, documents);
    }

    static void releaseSound(Store store, String sound) {
        if (sound.isEmpty()) return;
        releaseUnused(store, read(store), new HashSet<>(Collections.singleton(sound)));
    }

    static void releaseUnused(Store store, TrashBin bin, Set<String> candidates) {
        candidates.remove("");
        if (candidates.isEmpty()) return;
        for (Limiter rule : store.limiters.values()) {
            candidates.remove(rule.endSound);
            candidates.remove(LimitOptions.pendingSound(rule));
        }
        for (Signal signal : store.signals.values()) {
            candidates.remove(signal.sound);
            candidates.remove(signal.media);
        }
        for (Entry e : store.completed.entries.values()) {
            candidates.remove(e.item.optString("sound"));
            candidates.remove(e.item.optString("media"));
        }
        for (Entry e : bin.entries.values()) {
            candidates.remove(e.item.optString("endSound"));
            candidates.remove(e.item.optString("sound"));
            candidates.remove(e.item.optString("media"));
        }
        if (candidates.isEmpty()) return;
        // Only relinquish the app's read grants. The external files are the user's.
        android.content.ContentResolver resolver = store.context.getContentResolver();
        for (UriPermission grant : resolver.getPersistedUriPermissions()) {
            Uri uri = grant.getUri();
            if (grant.isReadPermission() && candidates.contains(uri.toString())) {
                try {
                    resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException revoked) {
                    // The provider already withdrew the grant.
                }
            }
        }
    }

    static Entry limiter(Store store, Limiter rule) {
        if (store.limiters.get(rule.id) != rule) return null;
        String pending = LimitOptions.pendingImage(rule);
        Limiter copy = Store.copy(rule);
        copy.changeAt = 0;
        copy.change = copy.changeDetails = "";
        TrashBin bin = read(store);
        try {
            Entry e = bin.add(LIMITER, rule.title, Store.exportLimiter(copy), System.currentTimeMillis());
            store.limiters.remove(rule.id);
            store.saveLimiters(write(store, bin));
            releaseSound(store, LimitOptions.pendingSound(rule));
            Backdrop.delete(store.context, pending);
            return e;
        } catch (JSONException unexpected) {
            throw new IllegalStateException(unexpected);
        }
    }

    static void add(Context c, String type, String title, JSONObject item) {
        Store store = Store.get(c);
        TrashBin bin = read(store);
        bin.add(type, title, item, System.currentTimeMillis());
        write(store, bin).apply();
    }

    static JSONObject data(String key, Object value) {
        try {
            return new JSONObject().put(key, value);
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
    }

    static void artChanged(Context c, Limiter old, Limiter next) {
        if (old == null || old.image.isEmpty() || old.image.equals(next.image)) return;
        if (Backdrop.files(next.image).containsAll(Backdrop.files(old.image))) return;
        JSONObject art = data("image", old.image);
        try {
            art.put("id", old.id);
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
        add(c, ART, old.title, art);
    }

    static void filesChanged(Context c, Signal old, Signal next) {
        if (old == null) return;
        boolean media = !old.media.isEmpty() && !old.media.equals(next.media);
        boolean sound = !old.sound.isEmpty() && !old.sound.equals(next.sound);
        if (!media && !sound) return;
        try {
            JSONObject files = data("id", old.id);
            if (media) files.put("media", old.media).put("media_type", old.mediaType)
                .put("video_audio", old.videoAudio).put("media_loop", old.mediaLoop);
            if (sound) files.put("sound", old.sound);
            add(c, FILES, old.title, files);
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
    }

    private static boolean fail(Store store, String reason) {
        Toast.makeText(store.context, reason, Toast.LENGTH_LONG).show();
        return false;
    }

    // Reload before acting. A purge or another screen may have changed the list.
    static boolean restore(Store store, String key, int delayMinutes, boolean undo) {
        if (store.allLocked()) return fail(store, "Changes are locked during this break.");
        TrashBin bin = sweep(store);
        Entry e = bin.entries.remove(key);
        if (e == null) return fail(store, "This item is no longer in Trash.");
        JSONObject data = e.item;
        Context c = store.context;
        long now = System.currentTimeMillis();
        SharedPreferences p = store.preferences;
        switch (e.kind) {
            case ALERT:
            case COMPLETED: {
                Signal s = e.restoreAlert();
                s.id = store.restoredSignalId(e);
                if (delayMinutes > 0) {
                    s.resetOccurrence();
                    s.dueAt = s.anchor = now + delayMinutes * Limiter.MINUTE;
                    s.occurrence = 0;
                } else if (s.timer == null && s.dueAt <= now && !s.conditional() && !AlertSchedule.next(s, now, false)) {
                    return fail(store, "Choose a new time in Trash.");
                }
                if (!Alerts.schedule(c, s)) return fail(store, "Allow exact alarms, then restore again.");
                store.signals.put(s.id, s);
                store.saveSignals(write(store, bin));
                Alerts.changed(c);
                return true;
            }
            case LIMITER: {
                Limiter r = Store.importLimiter(data);
                if (store.limiters.containsKey(r.id)) r.id = java.util.UUID.randomUUID().toString();
                if (!undo) {
                    r.enabled = false;
                    r.clearUsage();
                    r.focusUntil = 0;
                }
                store.limiters.put(r.id, r);
                store.saveLimiters(write(store, bin));
                TimeWidget.update(c, true);
                return true;
            }
            case TASK:
            case PROFILE: {
                boolean profile = PROFILE.equals(e.kind);
                String pref = profile ? "profiles" : "rewardTasks";
                JSONArray items = Panel.array(p.getString(pref, "[]"));
                if (profile) {
                    if (!Profiles.status(c).isEmpty()) return fail(store, "End your focus session first.");
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject existing = items.optJSONObject(i);
                        if (existing != null && existing.optString("id").equals(data.optString("id"))) {
                            return fail(store, "That profile is already available.");
                        }
                    }
                }
                items.put(data);
                write(store, bin).putString(pref, items.toString()).apply();
                if (profile) Alerts.restore(c);
                return true;
            }
            case HISTORY:
                write(store, bin).putString("emergencyLog", p.getString("emergencyLog", "") + data.optString("history")).apply();
                return true;
            case STATS:
                if (!Stats.restore(c, data)) return fail(store, "Move the current statistics to Trash first.");
                break;
            case SITES:
                Set<String> sites = new HashSet<>(p.getStringSet("domains", Collections.emptySet()));
                sites.addAll(Panel.set(data.optJSONArray("domains")));
                write(store, bin).putStringSet("domains", sites).apply();
                return true;
            case BACKGROUND:
                String current = Ui.preferences(c).getString("photo", "");
                if (!current.isEmpty() && !current.equals(e.images())) {
                    bin.add(BACKGROUND, "App background", data("photo", current), now);
                }
                Ui.preferences(c).edit().putString("photo", e.images()).apply();
                break;
            case ART: {
                Limiter rule = store.limiters.get(data.optString("id"));
                if (rule == null) return fail(store, "Restore the original limiter first.");
                if (store.locked(rule)) return fail(store, "This limiter is locked.");
                if (!rule.image.isEmpty() && !e.images().equals(rule.image)) {
                    try {
                        bin.add(ART, rule.title, data("id", rule.id).put("image", rule.image), now);
                    } catch (JSONException invalid) { throw new IllegalStateException(invalid); }
                }
                rule.image = e.images();
                store.saveLimiters(write(store, bin));
                return true;
            }
            case FILES: {
                Signal live = store.signals.get(data.optInt("id"));
                if (live == null) return fail(store, "Restore the original alert first.");
                if (live.state != Signal.WAITING) return fail(store, "Finish the current alert first.");
                if (data.has("sound") && !live.sound.isEmpty() || data.has("media") && !live.media.isEmpty()) {
                    return fail(store, "Remove the replacement file from the alert first.");
                }
                Signal files = Signal.fromJson(data);
                if (data.has("media")) {
                    live.media = files.media;
                    live.mediaType = files.mediaType;
                    live.videoAudio = files.videoAudio;
                    live.mediaLoop = files.mediaLoop;
                }
                if (data.has("sound")) live.sound = files.sound;
                store.saveSignals(write(store, bin));
                return true;
            }
            default:
                return fail(store, "This item could not be restored.");
        }
        write(store, bin).apply();
        return true;
    }
}
