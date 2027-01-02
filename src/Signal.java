package com.justawesome360.comingsoon;

import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class Signal {
    static final int WAITING = 0;
    static final int FIRED = 1;
    static final int CONFIRMING = 2;
    static final int MATH = 1, TYPE = 2, QR = 3;

    int id;
    String title = "";
    boolean alarm;
    TimerState timer;
    boolean timerPinned;
    long dueAt;
    boolean notification = true;
    boolean popup;
    boolean showOnLockScreen;
    boolean wakeScreen;
    transient LockScreenAlert lockAlert;
    boolean looping;
    int snoozeMinutes = 5;
    int confirmSeconds = 3;
    int state;
    boolean quiet;
    long confirmAt;

    // The calendar anchor never moves with a snooze, a late confirmation or a random offset.
    long anchor;
    int occurrence;
    int repeat;
    int interval = 60;
    boolean afterCompletion;
    boolean trashOnComplete;
    int randomMinutes;
    String weekend = "", holiday = "", holidays = "";
    int retryMinutes;
    boolean escalating;
    int stage;
    long retryAt;
    String app = "";
    int usageMinutes;
    long usageMillis;
    int dependency;
    int snoozes, maxSnoozes = -1;
    String checklist = "";
    final Set<Integer> checked = new HashSet<>();
    String sound = "", vibration = "";
    String media = "", mediaType = "";
    boolean mediaLoop, videoAudio;
    transient boolean mediaPlayed;
    int fadeSeconds;
    boolean followup;
    int challenge;
    String answer = "";
    boolean early, test;
    transient boolean scanned;
    transient long lastCheckpoint;

    boolean ringing() {
        return state == FIRED && !quiet && (escalating ? stage >= 2 : looping);
    }

    boolean popupNow() {
        return escalating ? stage >= 1 : popup;
    }

    boolean canSnooze() {
        return maxSnoozes < 0 || snoozes < maxSnoozes;
    }

    String[] tasks() {
        return checklist.isEmpty() ? new String[0] : checklist.split("\\n");
    }

    boolean ready() {
        int count = tasks().length;
        for (int i = 0; i < count; ++i) {
            if (!checked.contains(i)) return false;
        }
        return true;
    }

    // Starting early completion must never cancel delivery if the user leaves before confirming.
    boolean scheduled() {
        return state == WAITING || early;
    }

    boolean conditional() {
        return dependency != 0 || !app.isEmpty() && snoozes == 0;
    }

    void fire() {
        lockAlert = null;
        mediaPlayed = false;
        state = FIRED;
        quiet = false;
        early = false;
    }

    Signal testCopy(int testId, long due) {
        Signal testSignal = copy();
        testSignal.resetOccurrence();
        testSignal.id = testId;
        testSignal.title = "Test · " + title;
        testSignal.dueAt = testSignal.anchor = due;
        testSignal.app = "";
        testSignal.dependency = testSignal.repeat = testSignal.retryMinutes = 0;
        testSignal.test = true;
        testSignal.followup = testSignal.escalating = false;
        return testSignal;
    }

    void snooze(int minutes, long now) {
        snoozeUntil(now + minutes * Limiter.MINUTE);
        snoozeMinutes = minutes;
    }

    void snoozeUntil(long target) {
        state = WAITING;
        lockAlert = null;
        dueAt = target;
        scanned = false;
        ++snoozes;
        quiet = false;
        confirmAt = 0;
        retryAt = 0;
    }

    void resetOccurrence() {
        mediaPlayed = false;
        state = WAITING;
        confirmAt = retryAt = usageMillis = 0;
        lockAlert = null;
        quiet = early = scanned = false;
        snoozes = stage = 0;
        checked.clear();
    }

    void startCompletion(long now) {
        if (state == FIRED) {
            state = CONFIRMING;
            quiet = true;
            confirmAt = now + confirmSeconds * 1_000L;
        }
    }

    boolean canComplete(long now) {
        return state == CONFIRMING && now >= confirmAt && ready();
    }

    void cancelCompletion() {
        if (state == CONFIRMING) {
            state = early ? WAITING : FIRED;
            if (early) quiet = false;
            early = scanned = false;
            confirmAt = 0;
        }
    }

    JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("title", title).put("alarm", alarm).put("due", dueAt)
            .put("notification", notification).put("popup", popup).put("looping", looping)
            .put("lock_screen", showOnLockScreen).put("wake_screen", wakeScreen)
            .put("snooze", snoozeMinutes).put("confirm_seconds", confirmSeconds)
            .put("state", state).put("quiet", quiet).put("confirm_at", confirmAt)
            .put("anchor", anchor).put("occurrence", occurrence).put("repeat", repeat)
            .put("after_completion", afterCompletion).put("trash_on_complete", trashOnComplete)
            .put("interval", interval).put("random_minutes", randomMinutes).put("weekend", weekend)
            .put("holiday", holiday).put("holidays", holidays).put("retry", retryMinutes)
            .put("escalating", escalating).put("stage", stage).put("retry_at", retryAt)
            .put("app", app).put("usage_minutes", usageMinutes).put("usage_millis", usageMillis)
            .put("dependency", dependency).put("snoozes", snoozes).put("max_snoozes", maxSnoozes)
            .put("checklist", checklist).put("checked", new JSONArray(checked))
            .put("sound", sound).put("vibration", vibration).put("fade", fadeSeconds)
            .put("media", media).put("media_type", mediaType)
            .put("media_loop", mediaLoop).put("video_audio", videoAudio)
            .put("followup", followup).put("challenge", challenge).put("answer", answer)
            .put("early", early).put("test", test)
            .put("timer", timer == null ? null : timer.toJson())
            .put("timer_pinned", timer != null && timerPinned ? Boolean.TRUE : null);
    }

    private static int number(JSONObject item, String key, int fallback, int min, int max) {
        int value = item.optInt(key, fallback);
        return value < min || value > max ? fallback : value;
    }

    static Signal fromJson(JSONObject item) {
        Signal s = new Signal();
        s.id = item.optInt("id");
        s.title = item.optString("title");
        s.alarm = item.optBoolean("alarm");
        s.dueAt = item.optLong("due");
        s.notification = item.optBoolean("notification", true);
        s.popup = item.optBoolean("popup");
        s.looping = item.optBoolean("looping");
        s.showOnLockScreen = item.optBoolean("lock_screen");
        s.wakeScreen = item.optBoolean("wake_screen");
        s.snoozeMinutes = number(item, "snooze", 5, 1, 10080);
        s.confirmSeconds = number(item, "confirm_seconds", 3, 0, 600);
        s.state = number(item, "state", WAITING, WAITING, CONFIRMING);
        s.quiet = item.optBoolean("quiet");
        s.confirmAt = item.optLong("confirm_at");
        s.anchor = item.optLong("anchor", s.dueAt);
        s.occurrence = number(item, "occurrence", 0, 0, 100000000);
        s.repeat = number(item, "repeat", 0, 0, 5);
        s.interval = number(item, "interval", 60, 1, 525600);
        s.afterCompletion = !s.alarm && s.repeat == AlertSchedule.CUSTOM && item.optBoolean("after_completion");
        s.trashOnComplete = item.optBoolean("trash_on_complete");
        s.randomMinutes = number(item, "random_minutes", 0, 0, 10080);
        s.weekend = item.optString("weekend");
        s.holiday = item.optString("holiday");
        s.holidays = item.optString("holidays");
        s.retryMinutes = number(item, "retry", 0, 0, 10080);
        s.escalating = item.optBoolean("escalating") && s.retryMinutes > 0;
        s.stage = number(item, "stage", 0, 0, 2);
        s.retryAt = item.optLong("retry_at");
        s.app = item.optString("app");
        s.usageMinutes = number(item, "usage_minutes", 0, 0, 10080);
        s.usageMillis = item.optLong("usage_millis");
        s.dependency = item.optInt("dependency");
        s.snoozes = item.optInt("snoozes");
        s.maxSnoozes = number(item, "max_snoozes", -1, -1, 100);
        s.checklist = item.optString("checklist");
        JSONArray checkedTasks = item.optJSONArray("checked");
        if (checkedTasks != null) {
            for (int i = 0; i < checkedTasks.length(); i++) s.checked.add(checkedTasks.optInt(i, -1));
        }
        String uri = item.optString("sound");
        if (uri.startsWith("content://")) s.sound = uri;
        String media = item.optString("media"), type = item.optString("media_type");
        if (media.startsWith("content://") && (type.startsWith("image/") || type.startsWith("video/"))) {
            s.media = media;
            s.mediaType = type;
            s.mediaLoop = item.optBoolean("media_loop");
            s.videoAudio = type.startsWith("video/") && item.optBoolean("video_audio");
        }
        s.vibration = item.optString("vibration");
        s.fadeSeconds = number(item, "fade", 0, 0, 600);
        s.followup = item.optBoolean("followup");
        s.challenge = number(item, "challenge", 0, 0, QR);
        s.answer = item.optString("answer");
        s.early = s.state == CONFIRMING && item.optBoolean("early");
        s.test = item.optBoolean("test");
        if (item.has("timer")) {
            s.timer = TimerState.fromJson(item.optJSONObject("timer"));
            s.timerPinned = item.optBoolean("timer_pinned");
            s.alarm = true;
            s.repeat = s.occurrence = s.randomMinutes = s.retryMinutes = s.stage = s.challenge = 0;
            s.dependency = s.usageMinutes = 0;
            s.retryAt = s.usageMillis = 0;
            s.weekend = s.holiday = s.holidays = s.app = s.checklist = s.answer = "";
            s.checked.clear();
            s.escalating = s.early = s.test = s.followup = s.trashOnComplete = s.afterCompletion = false;
            // Never reinterpret a damaged countdown as an overdue calendar alarm.
            if (s.timer == null || (s.state != WAITING && (s.timer.running || s.timer.paused))) {
                if (s.timer == null) s.timer = new TimerState(60000, 1, 0);
                s.timer.reset();
                s.resetOccurrence();
            }
            if (s.state == WAITING) s.dueAt = s.timer.deadline;
        }
        return s;
    }

    Signal copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
