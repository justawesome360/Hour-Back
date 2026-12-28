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
import android.os.PowerManager;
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

    static void onDue(Context context, Signal signal) {
        Store store = Store.get(context);
        PowerManager power = context.getSystemService(PowerManager.class);
        boolean asleep = !power.isInteractive();
        // Android can wake the display before launching any full-screen intent.
        boolean present = asleep ? wakeEnabled(store, signal)
            : context.getSystemService(KeyguardManager.class).isKeyguardLocked();
        signal.offerLockScreen = present && lockScreenEnabled(store, signal)
            && notificationsAllowed(context) && fullScreenAllowed(context) && channelCanPopUp(context);
        // Wake-only alerts leave Android's keyguard in place. Full-screen alerts
        // use their own window flag when Android can launch the activity.
        if (asleep && wakeEnabled(store, signal) && !signal.offerLockScreen) {
            wakeDisplay(power);
        }
    }

    @SuppressWarnings("deprecation")
    private static void wakeDisplay(PowerManager power) {
        try {
            PowerManager.WakeLock wake = power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "HourBack:WakeAlert");
            wake.acquire(4_000L);
        } catch (SecurityException unavailable) {
            Log.w("HourBack", "Android denied screen wake", unavailable);
        }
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
        if (!exactAllowed(context) || signal.state == Signal.WAITING
            || Store.get(context).signals.get(signal.id) != signal) {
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

    static void silence(Context context) {
        Store store = Store.get(context);
        for (Signal signal : store.signals.values()) {
            if (signal.state != Signal.WAITING) {
                signal.cancelCompletion();
                signal.quiet = true;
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
            if (signal.state == Signal.WAITING) {
                continue;
            }
            boolean overlay = signal.popup && AlertService.showing(signal.id);
            if (!signal.notification && overlay) {
                manager(context).cancel(NOTIFICATION_TAG, signal.id);
                continue;
            }
            boolean launch = signal.offerLockScreen && !signal.quiet && lockScreenEnabled(store, signal)
                && (wakeEnabled(store, signal) || context.getSystemService(PowerManager.class).isInteractive());
            signal.offerLockScreen = false;
            post(context, signal, launch);
        }
    }

    private static void post(Context context, Signal signal, boolean launch) {
        String message = signal.state == Signal.CONFIRMING ? "Open Hour Back to confirm"
            : signal.alarm ? "Alarm" : "Reminder";
        boolean lockScreen = lockScreenEnabled(Store.get(context), signal);
        PendingIntent open = lockScreen ? lockControls(context, signal.id) : open(context, signal.id);
        Notification.Builder alert = builder(context, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_hour_back).setContentTitle(signal.title)
            .setContentText(message).setContentIntent(open)
            .setCategory(signal.alarm ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
            .setVisibility(lockScreen ? Notification.VISIBILITY_PUBLIC : Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true).setPriority(Notification.PRIORITY_HIGH).setOngoing(signal.ringing())
            .addAction(new Notification.Action.Builder(null, "Snooze " + signal.snoozeMinutes + " min",
                action(context, signal.id, SNOOZE)).build())
            .addAction(new Notification.Action.Builder(null, "Completed",
                action(context, signal.id, COMPLETE)).build());
        if (launch) {
            alert.setFullScreenIntent(open, true);
        }
        try {
            manager(context).notify(NOTIFICATION_TAG, signal.id, alert.build());
        } catch (SecurityException unavailable) {
            Log.w("HourBack", "Android denied the alert notification", unavailable);
            if (launch && notificationsAllowed(context)) {
                post(context, signal, false);
            }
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
