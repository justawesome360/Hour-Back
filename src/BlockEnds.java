package com.justawesome360.comingsoon;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;

/** A single system wakeup covers the next boundary across all limiters. */
public final class BlockEnds extends BroadcastReceiver {
    private static long armed = -1;

    static int mode(Store store, Limiter rule) {
        Limiter current = store.limiters.get(rule.id);
        return current == null ? Limiter.END_OFF : current.notice.mode(current);
    }

    static void toggle(Store store, Limiter rule) {
        if (store.limiters.get(rule.id) != rule || !rule.blocked(System.currentTimeMillis())) return;
        rule.notice.toggle(rule);
        store.saveLimiters();
        if (mode(store, rule) != Limiter.END_OFF && !Alerts.exactAllowed(store.context)) {
            Toast.makeText(store.context, "Alert set. Allow Alarms & reminders for precise timing while asleep.",
                Toast.LENGTH_LONG).show();
        }
    }

    // All callers are on the main thread. A receiver and the foreground tick
    // may see the same boundary, so consume each deadline before playing.
    static boolean sync(Store store, long now) {
        boolean changed = false;
        long next = 0;
        int mode = Limiter.END_OFF, seconds = 0, count = 0;
        String name = null;
        for (Limiter rule : store.limiters.values()) {
            BlockNotice notice = rule.notice;
            long previous = notice.at;
            int due = notice.advance(rule, now);
            changed |= previous != notice.at;
            long at = notice.next(rule);
            if (at > now && (next == 0 || at < next)) next = at;
            if (due == Limiter.END_OFF) continue;
            count++;
            // Coalesce simultaneous completions into one sound. A timed
            // alarm takes priority over a repeating chime, then a single chime.
            if (mode == Limiter.END_OFF || due == Limiter.END_ALARM
                    || (mode == Limiter.END_CHIME && due == Limiter.END_REPEAT)) {
                if (mode != due) seconds = 0;
                mode = due;
                name = rule.title;
            }
            if (mode == due) seconds = Math.max(seconds, rule.endSeconds);
        }
        schedule(store.context, next);
        if (count > 0) BlockSoundService.start(store.context, mode, seconds,
            count > 1 ? count + " blocks complete" : "Block complete · " + name);
        return changed;
    }

    private static void schedule(Context context, long next) {
        if (next == armed) return;
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        Intent intent = new Intent(context, BlockEnds.class);
        int flags = PendingIntent.FLAG_IMMUTABLE | (next == 0 ? PendingIntent.FLAG_NO_CREATE : PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, intent, flags);
        try {
            if (next == 0) {
                if (alarm != null) manager.cancel(alarm);
            } else if (Alerts.exactAllowed(context)) {
                try {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
                } catch (SecurityException revoked) {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
                }
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
            }
            armed = next;
        } catch (RuntimeException unavailable) {
            // The active limiter service still checks deadlines every second.
            Log.w("HourBack", "Could not schedule the next block alert", unavailable);
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        armed = -1;
        Store store = Store.get(context);
        for (Limiter rule : store.limiters.values()) rule.invalidateSchedule();
        store.refresh(System.currentTimeMillis());
    }
}
