package com.justawesome360.comingsoon;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

/** Short playback, independent of the snooze and completion flow for reminders. */
public final class BlockSoundService extends Service {
    private static final int ID = 260;
    private static final String CHANNEL = "block_timer_controls";
    private static final String FALLBACK = "block_timer_fallback";
    private static final int FLAGS = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    private BlockSound sound;

    static void start(Context c, int mode, int seconds, String title) {
        Intent play = new Intent(c, BlockSoundService.class).putExtra("mode", mode)
            .putExtra("seconds", seconds).putExtra("title", title);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(play);
            else c.startService(play);
        } catch (RuntimeException restricted) {
            // An inexact wakeup on newer Android versions may lack the
            // background playback exemption granted to exact alarms.
            fallback(c, title);
        }
    }

    @SuppressWarnings("deprecation")
    private static Notification.Builder notification(Context c, String title, boolean controls) {
        String id = controls ? CHANNEL : FALLBACK;
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(id,
                controls ? "Block timer controls" : "Block completion notifications",
                controls ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_DEFAULT);
            if (controls) {
                channel.setSound(null, null);
                channel.enableVibration(false);
            }
            c.getSystemService(NotificationManager.class).createNotificationChannel(channel);
            builder = new Notification.Builder(c, id);
        } else {
            builder = new Notification.Builder(c);
            if (!controls) builder.setDefaults(Notification.DEFAULT_SOUND);
        }
        Intent main = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return builder.setContentTitle(title).setSmallIcon(R.drawable.ic_hour_back)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(c, ID, main, FLAGS));
    }

    private static void fallback(Context context, String title) {
        try {
            Notification notice = notification(context, title, false).setAutoCancel(true).build();
            context.getSystemService(NotificationManager.class).notify("block_complete", ID, notice);
        } catch (RuntimeException denied) {
            Log.w("HourBack", "Android did not allow a block completion notification.", denied);
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        sound = new BlockSound(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || "stop".equals(intent.getAction())) {
            sound.stop();
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        String title = intent.getStringExtra("title");
        Intent stop = new Intent(this, BlockSoundService.class).setAction("stop");
        Notification.Builder builder = notification(this, title, true).setOngoing(true).setOnlyAlertOnce(true)
            .setContentText("Your block timer has ended.")
            .addAction(new Notification.Action.Builder(null, "Stop", PendingIntent.getService(this, ID, stop, FLAGS)).build());
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ID, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else startForeground(ID, builder.build());
        } catch (RuntimeException denied) {
            fallback(this, title);
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        sound.play(intent.getIntExtra("mode", Limiter.END_OFF),
            intent.getIntExtra("seconds", Limiter.DEFAULT_END_SECONDS), () -> stopSelf(startId));
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        sound.stop();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
