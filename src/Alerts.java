package com.justawesome360.comingsoon;

import android.Manifest;
import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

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

    static boolean schedule(Context context, Signal signal) {
        if (!exactAllowed(context)) {
            return false;
        }
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        long due = Math.max(signal.dueAt, System.currentTimeMillis() + 1);
        PendingIntent trigger = action(context, signal.id, DUE);
        try {
            if (signal.alarm) {
                manager.setAlarmClock(new AlarmManager.AlarmClockInfo(due, open(context, signal.id)), trigger);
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
        for (Signal signal : Store.get(context).signals.values()) {
            if (signal.state == Signal.WAITING) {
                schedule(context, signal);
            }
        }
    }

    static void remove(Context context, Signal signal) {
        context.getSystemService(AlarmManager.class).cancel(action(context, signal.id, DUE));
        Store store = Store.get(context);
        store.signals.remove(signal.id);
        store.saveSignals();
        manager(context).cancel(NOTIFICATION_TAG, signal.id);
        changed(context);
    }

    static boolean snooze(Context context, Signal signal, int minutes) {
        if (!exactAllowed(context) || signal.state == Signal.WAITING) {
            return false;
        }
        long previousDue = signal.dueAt;
        int previousMinutes = signal.snoozeMinutes;
        int previousState = signal.state;
        boolean previousQuiet = signal.quiet;
        long previousConfirmation = signal.confirmAt;
        signal.snooze(minutes, System.currentTimeMillis());
        if (!schedule(context, signal)) {
            signal.dueAt = previousDue;
            signal.snoozeMinutes = previousMinutes;
            signal.state = previousState;
            signal.quiet = previousQuiet;
            signal.confirmAt = previousConfirmation;
            return false;
        }
        Store.get(context).saveSignals();
        manager(context).cancel(NOTIFICATION_TAG, signal.id);
        changed(context);
        return true;
    }

    static void changed(Context context) {
        AlertService.refreshIfRunning();
        publish(context);
    }

    static void emergency(Context context) {
        Store store = Store.get(context);
        for (Limiter limiter : store.limiters.values()) {
            limiter.enabled = false;
            limiter.clearUsage();
        }
        for (Signal signal : store.signals.values()) {
            if (signal.state != Signal.WAITING) {
                signal.cancelCompletion();
                signal.quiet = true;
            }
        }
        store.saveLimiters();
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
        for (Signal signal : Store.get(context).signals.values()) {
            if (signal.state == Signal.WAITING) {
                continue;
            }
            boolean overlay = signal.popup && AlertService.showing(signal.id);
            if (!signal.notification && overlay) {
                manager(context).cancel(NOTIFICATION_TAG, signal.id);
                continue;
            }
            String message = signal.state == Signal.CONFIRMING ? "Open Hour Back to confirm"
                : signal.alarm ? "Alarm" : "Reminder";
            Notification notification = builder(context, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.ic_hour_back).setContentTitle(signal.title)
                .setContentText(message).setContentIntent(open(context, signal.id))
                .setCategory(signal.alarm ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true)
                .setPriority(Notification.PRIORITY_HIGH).setOngoing(signal.ringing())
                .addAction(new Notification.Action.Builder(null, "Snooze " + signal.snoozeMinutes + " min",
                    action(context, signal.id, SNOOZE)).build())
                .addAction(new Notification.Action.Builder(null, "Completed",
                    action(context, signal.id, COMPLETE)).build())
                .build();
            manager(context).notify(NOTIFICATION_TAG, signal.id, notification);
        }
    }

    static Notification serviceNotification(Context context) {
        channels(context);
        return builder(context, PLAYBACK_CHANNEL).setSmallIcon(R.drawable.ic_hour_back)
            .setContentTitle("Hour Back").setContentText("Open active alarms and reminders")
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

    private static Notification.Builder builder(Context context, String channel) {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Notification.Builder(context, channel);
        }
        return new Notification.Builder(context);
    }

    private static PendingIntent open(Context context, int id) {
        Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(ID, id);
        return PendingIntent.getActivity(context, id, intent, ACTION_FLAGS);
    }

    private static PendingIntent action(Context context, int id, String action) {
        Intent intent = new Intent(context, AlertReceiver.class).setAction(action).putExtra(ID, id);
        return PendingIntent.getBroadcast(context, id, intent, ACTION_FLAGS);
    }
}
