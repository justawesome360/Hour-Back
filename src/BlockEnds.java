package com.justawesome360.comingsoon;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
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
        if (mode(store, rule) == Limiter.END_OFF) return;
        // Don't launch Settings on top of a running block. The limiter editor
        // offers the permission buttons even if automatic alerts are off.
        Context context = store.context;
        String warning = null;
        boolean configured = rule.hasEndAlert();
        if (configured && (rule.endNotification || rule.endOnLock) && !Alerts.notificationsAllowed(context))
            warning = "Allow notifications for the message.";
        else if (configured && rule.endPopup && !Settings.canDrawOverlays(context))
            warning = "Allow display over other apps for the popup.";
        else if (configured && rule.endOnLock && !Alerts.fullScreenAllowed(context))
            warning = "Allow full-screen alerts for the lock screen.";
        else if (!Alerts.exactAllowed(context))
            warning = "Allow Alarms & reminders for precise timing while asleep.";
        if (warning != null) Toast.makeText(context, "Alert set. " + warning, Toast.LENGTH_LONG).show();
    }

    // All callers are on the main thread. A receiver and the foreground tick
    // may see the same boundary, so consume each deadline before playing.
    static boolean sync(Store store, long now) {
        boolean changed = false;
        long next = 0;
        int count = 0;
        Limiter alert = null;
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
            if (alert == null) alert = new Limiter();
            merge(alert, rule, due);
        }
        schedule(store.context, next);
        if (alert != null) {
            alert.title = count > 1 ? count + " blocks complete" : "Block complete · " + alert.title;
            BlockSoundService.start(store.context, alert);
        }
        return changed;
    }

    static void merge(Limiter alert, Limiter rule, int due) {
        int mode = alert.endMode;
        if (mode == Limiter.END_OFF || (due == Limiter.END_ALARM && mode != due)
                || (mode == Limiter.END_CHIME && due == Limiter.END_REPEAT)
                || (mode == due && rule.endSeconds > alert.endSeconds)) {
            alert.endMode = due;
            alert.title = rule.title;
            alert.endSeconds = rule.endSeconds;
            alert.endPlays = rule.endPlays;
            alert.endSound = rule.hasEndAlert() ? rule.endSound : "";
        }
        if (!rule.hasEndAlert() || (!rule.endNotification && !rule.endPopup)) return;
        if (!alert.endNotification && !alert.endPopup) alert.endDismissSeconds = rule.endDismissSeconds;
        else if (alert.endDismissSeconds == 0 || rule.endDismissSeconds == 0) alert.endDismissSeconds = 0;
        else alert.endDismissSeconds = Math.max(alert.endDismissSeconds, rule.endDismissSeconds);
        alert.endNotification |= rule.endNotification;
        alert.endPopup |= rule.endPopup;
        alert.endOnLock |= rule.endOnLock;
        alert.endWake |= rule.endWake;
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
        if (BlockSoundService.ACK.equals(intent.getAction())) {
            BlockSoundService.acknowledge(context, intent.getLongExtra("token", 0));
            return;
        }
        armed = -1;
        Store store = Store.get(context);
        for (Limiter rule : store.limiters.values()) rule.invalidateSchedule();
        store.refresh(System.currentTimeMillis());
    }
}
