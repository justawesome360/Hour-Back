package com.justawesome360.comingsoon;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.util.Log;
import java.util.Date;

/** A system chronometer updates without a running service or per-second broadcasts. */
final class TimerNotice {
    static final String ACTION = "com.justawesome360.comingsoon.TIMER_CONTROL";
    private static final String CHANNEL = "timer_countdowns";
    private static final int PAUSE = 1, RESUME = 2, ADD = 3, RESET = 4, SKIP = 5;

    private TimerNotice() {}

    static void cancel(Context c, int id) {
        c.getSystemService(NotificationManager.class).cancel(CHANNEL, id);
    }

    private static Notification.Action control(Context c, Signal s, int type, String label) {
        Intent intent = new Intent(c, AlertReceiver.class).setAction(ACTION)
            .putExtra(Alerts.ID, s.id).putExtra("type", type).putExtra("session", s.anchor);
        // Separate intents by phase so a second tap on an old Skip cannot skip twice.
        String phase = phaseKey(s);
        intent.putExtra("phase", phase);
        intent.setData(android.net.Uri.parse("hourback://timers/" + s.id + "/" + s.anchor + "/" + type + "/" + phase));
        PendingIntent pending = PendingIntent.getBroadcast(c, s.id, intent,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(null, label, pending).build();
    }

    private static String phaseKey(Signal s) {
        return s.timer.round + "-" + s.timer.step + "-" + s.timer.resting + "-" + s.snoozes;
    }

    static void handle(Context c, Intent intent) {
        Signal s = Store.get(c).signals.get(intent.getIntExtra(Alerts.ID, -1));
        if (s == null || s.timer == null || s.state != Signal.WAITING
                || intent.getLongExtra("session", -1) != s.anchor
                || !phaseKey(s).equals(intent.getStringExtra("phase"))) return;
        switch (intent.getIntExtra("type", 0)) {
            case PAUSE: Timers.pause(c, s); break;
            case RESUME: if (s.timer.paused) Timers.start(c, s); break;
            case ADD: Timers.adjust(c, s, 60000); break;
            case RESET: if (s.timer.paused) Timers.reset(c, s); break;
            case SKIP: Timers.skip(c, s); break;
            default: break;
        }
    }

    static void update(Context c, Signal s) {
        TimerState t = s.timer;
        if (!t.progress || (!t.running && !t.paused) || !Alerts.notificationsAllowed(c)) {
            cancel(c, s.id);
            return;
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Timer countdowns",
                NotificationManager.IMPORTANCE_LOW);
            channel.setSound(null, null);
            channel.enableVibration(false);
            nm.createNotificationChannel(channel);
        }
        String phase = s.snoozes > 0 ? "Snoozed" : t.phase();
        if (t.custom() && t.rounds > 1 && s.snoozes == 0) phase += " · Round " + t.round + "/" + t.rounds;
        String status = t.paused ? "Paused · " + TimerState.format(t.remaining(SystemClock.elapsedRealtime())) + " left"
            : (t.hasNext() ? "Stage ends " : "Ends ") + DateFormat.getTimeFormat(c).format(new Date(t.deadline));
        if (!phase.isEmpty()) status = phase + " · " + status;
        Notification.Builder notice = Alerts.builder(c, CHANNEL).setSmallIcon(R.drawable.hb_timer)
            .setContentTitle(s.title).setContentText(status).setOnlyAlertOnce(true).setOngoing(t.running)
            .setContentIntent(Alerts.open(c, s.id)).setCategory(Notification.CATEGORY_STATUS)
            .setShowWhen(false).setVisibility(Notification.VISIBILITY_PRIVATE);
        if (t.running) {
            if (Build.VERSION.SDK_INT >= 24) notice.setWhen(t.deadline).setShowWhen(true)
                .setUsesChronometer(true).setChronometerCountDown(true);
            notice.addAction(control(c, s, PAUSE, "Pause"));
        } else notice.addAction(control(c, s, RESUME, "Resume"));
        notice.addAction(control(c, s, ADD, "+1 min"));
        if (t.hasNext()) notice.addAction(control(c, s, SKIP, "Skip"));
        else if (t.paused) notice.addAction(control(c, s, RESET, "Reset"));
        try {
            nm.notify(CHANNEL, s.id, notice.build());
        } catch (SecurityException denied) {
            Log.w("HourBack", "Timer notification unavailable", denied);
        }
    }
}
