package com.justawesome360.comingsoon;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

final class Alerts {
    static final String DUE = "com.justawesome360.comingsoon.DUE";
    static final String SNOOZE = "com.justawesome360.comingsoon.SNOOZE";
    static final String COMPLETE = "com.justawesome360.comingsoon.COMPLETE";
    static final String ID = "signal";
    private static final String ALERT_CHANNEL = "hour_back_alerts";
    private static final String PLAYBACK_CHANNEL = "hour_back_playback";
    private static final String NOTIFICATION_TAG = "scheduled";
    static final int SERVICE_ID = 1;
    private static final int ACTION_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;

    private Alerts() {}

    static boolean exactAllowed(Context context) {
        return Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static boolean fullScreenAllowed(Context context) {
        return Build.VERSION.SDK_INT < 34 || manager(context).canUseFullScreenIntent();
    }

    private static int channelImportance(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = manager(context).getNotificationChannel(ALERT_CHANNEL);
            if (channel != null) {
                return channel.getImportance();
            }
        }
        // On first use channels() creates the alert channel at high importance.
        return NotificationManager.IMPORTANCE_HIGH;
    }

    static boolean channelEnabled(Context context) {
        return channelImportance(context) != NotificationManager.IMPORTANCE_NONE;
    }

    static boolean channelCanPopUp(Context context) {
        return channelImportance(context) >= NotificationManager.IMPORTANCE_HIGH;
    }

    static void openAlertChannel(Activity activity) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        Intent settings = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName())
            .putExtra(Settings.EXTRA_CHANNEL_ID, ALERT_CHANNEL);
        try {
            activity.startActivity(settings);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity, "Check Reminder and alarm alerts in Android notification settings.",
                Toast.LENGTH_LONG).show();
        }
    }

    static void requestFullScreen(Activity activity) {
        if (Build.VERSION.SDK_INT < 34) {
            return;
        }
        Intent settings = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            Uri.fromParts("package", activity.getPackageName(), null));
        try {
            activity.startActivity(settings);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity, "Check full-screen alerts under Special app access in Android settings.",
                Toast.LENGTH_LONG).show();
        }
    }

    static boolean lockScreenEnabled(Store store, Signal signal) {
        return store.showAllOnLockScreen || signal.showOnLockScreen;
    }

    static boolean wakeEnabled(Store store, Signal signal) {
        return store.wakeForAll || signal.wakeScreen;
    }

    private static void onDue(Context context, Signal signal) {
        Store store = Store.get(context);
        PowerManager power = context.getSystemService(PowerManager.class);
        boolean interactive = power.isInteractive();
        boolean wake = wakeEnabled(store, signal);
        boolean locked = context.getSystemService(KeyguardManager.class).isKeyguardLocked();
        if (LockScreenAlert.eligible(lockScreenEnabled(store, signal), wake, interactive, locked)
                && notificationsAllowed(context) && fullScreenAllowed(context) && channelCanPopUp(context)) {
            // Post from the exact alarm receiver. Playback can start late, fail,
            // or finish before Android has processed a short chime's notification.
            channels(context);
            if (post(context, signal, true)) {
                signal.lockAlert = new LockScreenAlert(signal);
                if (!interactive && wake) checkWake(store, signal, power);
                return;
            }
        }
        if (!interactive && wake) wakeDisplay(power);
    }

    private static void checkWake(Store store, Signal signal, PowerManager power) {
        // Posting successfully doesn't guarantee Android opened the activity.
        // Give it first chance to wake the phone, then honor Wake screen once.
        LockScreenAlert delivery = signal.lockAlert;
        long deadline = SystemClock.elapsedRealtime() + 4000;
        PowerManager.WakeLock cpu = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HourBack:AlertDelivery");
        cpu.setReferenceCounted(false);
        try {
            cpu.acquire(4000);
        } catch (SecurityException denied) {
            Log.w("HourBack", "Could not keep CPU awake for alert delivery", denied);
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (cpu.isHeld()) cpu.release();
            if (SystemClock.elapsedRealtime() <= deadline && store.signals.get(signal.id) == signal
                    && delivery.needsWake(signal, wakeEnabled(store, signal), power.isInteractive())) {
                wakeDisplay(power);
            }
        }, 1500);
    }

    @SuppressWarnings("deprecation")
    static void wakeDisplay(PowerManager power) {
        try {
            PowerManager.WakeLock wake = power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "HourBack:WakeAlert");
            wake.acquire(4_000L);
        } catch (SecurityException unavailable) {
            Log.w("HourBack", "Android denied screen wake", unavailable);
        }
    }

    static boolean schedule(Context context, Signal signal) {
        if (signal.timer != null && !signal.timer.running) {
            cancel(context, signal);
            return true;
        }
        if (!Profiles.includes(context, signal) || (signal.scheduled() && signal.conditional())
            || (!signal.scheduled() && signal.retryAt == 0)) {
            cancel(context, signal);
            return true;
        }
        if (!exactAllowed(context)) {
            return false;
        }
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        long due = Math.max(signal.scheduled() ? signal.dueAt : signal.retryAt, System.currentTimeMillis() + 1);
        PendingIntent trigger = action(context, signal.id, DUE);
        try {
            if (signal.alarm) {
                manager.setAlarmClock(new AlarmManager.AlarmClockInfo(due, open(context, signal.id)), trigger);
                if (signal.timer != null) Timers.checkShortInterval(context, signal);
            } else {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, trigger);
            }
            return true;
        } catch (SecurityException unavailable) {
            Log.w("HourBack", "Exact alarm access was revoked", unavailable);
            return false;
        }
    }

    static void restore(Context context) {
        restore(context, false);
    }

    static void restore(Context context, boolean reboot) {
        boolean save = false;
        for (Signal signal : Store.get(context).signals.values()) {
            if (signal.timer == null) schedule(context, signal);
            else save |= Timers.restore(context, signal, reboot);
        }
        if (save) Store.get(context).saveSignals();
    }

    static void cancel(Context context, Signal signal) {
        context.getSystemService(AlarmManager.class).cancel(action(context, signal.id, DUE));
    }

    static void clear(Context context, Signal signal) {
        manager(context).cancel(NOTIFICATION_TAG, signal.id);
        if (signal.timer != null) TimerNotice.cancel(context, signal.id);
    }

    static void onApp(Context context, String pkg, long elapsedMillis, boolean entering) {
        Store store = Store.get(context);
        long now = System.currentTimeMillis();
        for (Signal signal : store.signals.values()) {
            if (!signal.scheduled() || signal.dependency != 0 || signal.snoozes != 0
                || signal.app.isEmpty() || !signal.app.equals(pkg) || signal.dueAt > now
                || !Profiles.includes(context, signal)) continue;
            if (signal.usageMinutes == 0 && !entering) continue;
            signal.usageMillis += Math.max(0, Math.min(elapsedMillis, now - signal.dueAt));
            if (signal.usageMillis >= signal.usageMinutes * Limiter.MINUTE) {
                deliver(context, signal);
            } else if (now - signal.lastCheckpoint >= 15000 || entering) {
                store.saveSignals();
                signal.lastCheckpoint = now;
            }
        }
    }

    static void due(Context context, Signal signal) {
        if (signal.timer != null) {
            Timers.due(context, signal);
            return;
        }
        if (!Profiles.includes(context, signal)) return;
        long now = System.currentTimeMillis();
        if (signal.scheduled()) {
            if (signal.conditional()) return;
            if (signal.dueAt > now) {
                schedule(context, signal);
                return;
            }
        } else {
            if (signal.retryAt == 0 || signal.retryAt > now) return;
            // Never interrupt a confirmation countdown or a dismissal challenge.
            if (signal.state == Signal.CONFIRMING) {
                signal.retryAt = now + signal.retryMinutes * Limiter.MINUTE;
                Store.get(context).saveSignals();
                schedule(context, signal);
                return;
            }
            if (signal.escalating) signal.stage = Math.min(2, signal.stage + 1);
        }
        deliver(context, signal);
    }

    private static void deliver(Context context, Signal signal) {
        deliver(context, signal, false);
    }

    static void deliver(Context context, Signal signal, boolean notificationOnly) {
        signal.fire();
        if (signal.retryMinutes > 0 && !signal.ringing()) {
            signal.retryAt = System.currentTimeMillis() + signal.retryMinutes * Limiter.MINUTE;
            schedule(context, signal);
        } else {
            signal.retryAt = 0;
        }
        Store.get(context).saveSignals();
        if (!signal.test) Stats.event(context, "fired", signal);
        // A repeated notification should be visible again even if the first was dismissed.
        manager(context).cancel(NOTIFICATION_TAG, signal.id);
        if (!signal.escalating || signal.stage > 0) onDue(context, signal);
        if (notificationOnly) publish(context);
        else AlertService.start(context, signal.ringing() ? 0 : signal.id);
    }

    static int test(Context context, Signal source, boolean delayed) {
        Store store = Store.get(context);
        long due = System.currentTimeMillis() + (delayed ? 20_000L : 0L);
        Signal test = source.testCopy(store.allocateSignalId(), due);
        if (delayed && !schedule(context, test)) return 0;
        store.signals.put(test.id, test);
        if (delayed) store.saveSignals();
        else deliver(context, test);
        return test.id;
    }

    static void complete(Context context, Signal signal) {
        Store store = Store.get(context);
        long now = System.currentTimeMillis();
        if (store.signals.get(signal.id) != signal || !signal.canComplete(now)) return;
        if (!signal.test) Stats.event(context, "completed", signal);
        if (signal.timer != null) {
            Timers.reset(context, signal);
            return;
        }
        for (Signal child : store.signals.values()) {
            if (child.dependency != signal.id) continue;
            child.dependency = 0;
            schedule(context, child);
        }
        if (signal.followup && !signal.early) {
            Signal check = signal.copy();
            check.resetOccurrence();
            check.id = store.allocateSignalId();
            check.followup = false;
            check.title = "Still awake? · " + signal.title;
            check.dueAt = check.anchor = now + 10 * Limiter.MINUTE;
            check.repeat = check.randomMinutes = check.dependency = 0;
            check.app = check.holidays = check.weekend = check.holiday = "";
            store.signals.put(check.id, check);
            schedule(context, check);
        }
        TrashBin bin = null;
        if (!signal.test && signal.trashOnComplete) {
            bin = Trash.read(store);
            bin.addSignal(signal, true, now);
        } else if (!signal.test) {
            // Snapshot this occurrence before afterCompletion advances its schedule.
            store.completed.recordCompletion(signal, now);
            store.completedDirty = true;
        }
        if (AlertSchedule.afterCompletion(signal, now)) {
            reschedule(context, signal, bin);
        } else {
            remove(context, signal, bin);
        }
    }

    static boolean skip(Context context, Signal signal) {
        if (!AlertSchedule.next(signal, System.currentTimeMillis(), false)) return false;
        reschedule(context, signal, null);
        return true;
    }

    private static void reschedule(Context context, Signal signal, TrashBin bin) {
        Store store = Store.get(context);
        manager(context).cancel(NOTIFICATION_TAG, signal.id);
        schedule(context, signal);
        store.saveSignals(bin == null ? store.preferences.edit() : Trash.write(store, bin));
        changed(context);
    }

    static TrashBin.Entry trash(Context context, Signal signal) {
        Store store = Store.get(context);
        if (store.signals.get(signal.id) != signal || store.allLocked()) return null;
        TrashBin bin = Trash.read(store);
        TrashBin.Entry entry = bin.addSignal(signal, false, System.currentTimeMillis());
        remove(context, signal, bin);
        return entry;
    }

    private static void remove(Context context, Signal signal, TrashBin bin) {
        cancel(context, signal);
        Store store = Store.get(context);
        store.signals.remove(signal.id);
        store.saveSignals(bin == null ? store.preferences.edit() : Trash.write(store, bin));
        if (bin == null && (!signal.media.isEmpty() || !signal.sound.isEmpty())) {
            Trash.releaseUnused(store, Trash.read(store),
                new java.util.HashSet<>(java.util.Arrays.asList(signal.sound, signal.media)));
        }
        clear(context, signal);
        changed(context);
    }

    static boolean snooze(Context context, Signal signal, int minutes) {
        if (minutes < 1 || minutes > 10080) return false;
        return snoozeUntil(context, signal, System.currentTimeMillis() + minutes * Limiter.MINUTE);
    }

    static boolean snoozeUntil(Context context, Signal signal, long dueAt) {
        long requestedAt = System.currentTimeMillis();
        if (!exactAllowed(context) || signal.state != Signal.FIRED || !signal.canSnooze() || dueAt <= System.currentTimeMillis()
            || Store.get(context).signals.get(signal.id) != signal) {
            return false;
        }
        boolean previousScan = signal.scanned;
        long previousRetry = signal.retryAt;
        long previousDue = signal.dueAt;
        LockScreenAlert previousDelivery = signal.lockAlert;
        int previousState = signal.state;
        boolean previousQuiet = signal.quiet;
        long previousConfirmation = signal.confirmAt;
        TimerState previous = signal.timer;
        if (previous != null) {
            signal.timer = previous.copy();
            signal.timer.snooze(dueAt - requestedAt, requestedAt, android.os.SystemClock.elapsedRealtime(), Timers.boot(context));
        }
        signal.snoozeUntil(dueAt);
        if (!schedule(context, signal)) {
            signal.timer = previous;
            signal.scanned = previousScan;
            signal.snoozes--;
            signal.retryAt = previousRetry;
            signal.dueAt = previousDue;
            signal.lockAlert = previousDelivery;
            signal.state = previousState;
            signal.quiet = previousQuiet;
            signal.confirmAt = previousConfirmation;
            return false;
        }
        if (!signal.test) Stats.snoozed(context, signal, dueAt - requestedAt);
        Store.get(context).saveSignals();
        manager(context).cancel(NOTIFICATION_TAG, signal.id);
        if (signal.timer != null) TimerNotice.update(context, signal);
        changed(context);
        return true;
    }

    static void changed(Context context) {
        AlertService.refreshIfRunning();
        publish(context);
    }

    static void silence(Context context) {
        BlockSoundService.silence();
        Store store = Store.get(context);
        for (Signal signal : store.signals.values()) {
            if (signal.state != Signal.WAITING) {
                signal.cancelCompletion();
                if (signal.state != Signal.WAITING) {
                    signal.quiet = true;
                    signal.retryAt = 0;
                    cancel(context, signal);
                } else {
                    schedule(context, signal);
                }
            }
        }
        store.saveSignals();
        changed(context);
    }

    static boolean overlayAvailable(Context context) {
        return Settings.canDrawOverlays(context)
            && context.getSystemService(PowerManager.class).isInteractive()
            && !context.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    static boolean notificationsAllowed(Context context) {
        return (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
            && (Build.VERSION.SDK_INT < 24 || manager(context).areNotificationsEnabled());
    }

    static void publish(Context context) {
        if (!notificationsAllowed(context)) {
            return;
        }
        channels(context);
        Store store = Store.get(context);
        for (Signal signal : store.signals.values()) {
            if (signal.scheduled()) {
                continue;
            }
            boolean overlay = signal.popupNow() && AlertService.showing(signal.id);
            if (!signal.notification && !signal.escalating && overlay) {
                signal.lockAlert = null;
                manager(context).cancel(NOTIFICATION_TAG, signal.id);
                continue;
            }
            if (signal.lockAlert != null && signal.lockAlert.unchanged(signal, lockScreenEnabled(store, signal))) {
                continue;
            }
            signal.lockAlert = null;
            post(context, signal, false);
        }
    }

    private static boolean post(Context context, Signal signal, boolean launch) {
        String message = signal.state == Signal.CONFIRMING ? "Open Hour Back to confirm"
            : signal.timer != null ? "Timer finished" : signal.alarm ? "Alarm" : "Reminder";
        if (!signal.media.isEmpty()) message += " · Tap to view attachment";
        boolean lockScreen = lockScreenEnabled(Store.get(context), signal);
        PendingIntent open = lockScreen ? lockControls(context, signal.id) : open(context, signal.id);
        Notification.Builder alert = builder(context, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_hour_back).setContentTitle(signal.title)
            .setContentText(message).setContentIntent(open)
            .setCategory(signal.alarm ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
            .setVisibility(lockScreen ? Notification.VISIBILITY_PUBLIC : Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(!launch).setPriority(launch ? Notification.PRIORITY_MAX : Notification.PRIORITY_HIGH)
            .setOngoing(signal.ringing());
        if (signal.canSnooze() && signal.state == Signal.FIRED) {
            alert.addAction(new Notification.Action.Builder(null, "Snooze " + signal.snoozeMinutes + " min",
                action(context, signal.id, SNOOZE)).build());
            alert.addAction(new Notification.Action.Builder(null, "More times", open).build());
        }
        if (signal.state == Signal.CONFIRMING || !signal.ready() || signal.challenge != 0) {
            alert.addAction(new Notification.Action.Builder(null, "Review", open).build());
        } else {
            alert.addAction(new Notification.Action.Builder(null, signal.timer != null ? "Stop" : "Completed",
                action(context, signal.id, COMPLETE)).build());
        }
        if (launch) {
            alert.setFullScreenIntent(open, true);
        }
        try {
            manager(context).notify(NOTIFICATION_TAG, signal.id, alert.build());
            return true;
        } catch (SecurityException unavailable) {
            Log.w("HourBack", "Android denied the alert notification", unavailable);
            if (launch && notificationsAllowed(context)) {
                post(context, signal, false);
            }
            return false;
        }
    }

    static Notification serviceNotification(Context context) {
        channels(context);
        return builder(context, PLAYBACK_CHANNEL).setSmallIcon(R.drawable.ic_hour_back)
            .setContentTitle("Hour Back").setContentText("Open active alerts")
            .setContentIntent(open(context, 0)).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).build();
    }

    private static NotificationManager manager(Context context) {
        return context.getSystemService(NotificationManager.class);
    }

    private static void channels(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel alerts = new NotificationChannel(ALERT_CHANNEL, "Reminder and alarm alerts",
                NotificationManager.IMPORTANCE_HIGH);
            alerts.setSound(null, null);
            alerts.enableVibration(false);
            manager(context).createNotificationChannel(alerts);
            manager(context).createNotificationChannel(new NotificationChannel(PLAYBACK_CHANNEL,
                "Alert controls", NotificationManager.IMPORTANCE_LOW));
        }
    }

    static Notification.Builder builder(Context context, String channel) {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Notification.Builder(context, channel);
        }
        return new Notification.Builder(context);
    }

    static PendingIntent open(Context context, int id) {
        Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(ID, id);
        return PendingIntent.getActivity(context, id, intent, ACTION_FLAGS);
    }

    private static PendingIntent lockControls(Context context, int id) {
        Intent intent = new Intent(context, AlertActivity.class).putExtra(ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, id, intent, ACTION_FLAGS);
    }

    private static PendingIntent action(Context context, int id, String action) {
        Intent intent = new Intent(context, AlertReceiver.class).setAction(action).putExtra(ID, id);
        return PendingIntent.getBroadcast(context, id, intent, ACTION_FLAGS);
    }
}
