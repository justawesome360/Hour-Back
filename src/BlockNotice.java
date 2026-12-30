package com.justawesome360.comingsoon;

import org.json.JSONException;
import org.json.JSONObject;

/** Live state for one continuous block. The limiter owns the saved preference. */
final class BlockNotice {
    // Keep the original wire values. A saved 1 meant a one-off chime in 2.7.
    // It now means to use the saved alert, falling back to that same chime.
    private static final int DEFAULT = -1, MUTE = 0, NOTIFY = 1;
    // A delayed wakeup can still be useful. Never sound an old timer hours later.
    private static final long MAX_LATE = 5 * Limiter.MINUTE;
    private int override = DEFAULT;
    long at;

    void clear() {
        at = 0;
        override = DEFAULT;
    }

    void copyFrom(BlockNotice other) {
        at = other.at;
        override = other.override;
    }

    int mode(Limiter rule) {
        if (override == NOTIFY) return rule.alertMode();
        return override == MUTE ? Limiter.END_OFF : rule.endMode;
    }

    void toggle(Limiter rule) {
        // Second tap restores the saved choice, including a timed alarm.
        if (override != DEFAULT) override = DEFAULT;
        else override = rule.endMode == Limiter.END_OFF ? NOTIFY : MUTE;
    }

    // Called after refreshing every source of blocking, so an overlapping
    // schedule, extended break or paused timer can move the effective end.
    int advance(Limiter rule, long now) {
        long end = rule.end();
        if (rule.enabled && end > now && end > rule.pauseUntil) {
            // A phone may reboot during a later block, having missed the old
            // timer entirely. Carry a one-off choice across an overlapping
            // schedule, but never across an actual gap between blocks.
            if (override != DEFAULT && at != 0 && now > at && !rule.scheduleBridges(at)) clear();
            at = mode(rule) != Limiter.END_OFF || override != DEFAULT ? end : 0;
            return Limiter.END_OFF;
        }
        int due = rule.enabled && !rule.paused(now) && at > 0 && now >= at && now - at <= MAX_LATE
            ? mode(rule) : Limiter.END_OFF;
        clear();
        return due;
    }

    long next(Limiter rule) {
        if (!rule.enabled) return 0;
        // A muted block still has a boundary. Retire the override there so
        // the next scheduled block can use the saved sound.
        return at != 0 ? at : rule.nextSchedule();
    }

    void write(JSONObject item) throws JSONException {
        if (at > 0) item.put("noticeAt", at).put("noticeOverride", override);
    }

    void restore(JSONObject item) {
        clear();
        long saved = item.optLong("noticeAt", 0);
        int choice = item.optInt("noticeOverride", DEFAULT);
        if (saved > 0 && (choice == DEFAULT || choice == NOTIFY || choice == MUTE)) {
            at = saved;
            override = choice;
        }
    }
}
