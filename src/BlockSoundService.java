package com.justawesome360.comingsoon;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.ScrollView;
import org.json.JSONException;
import org.json.JSONObject;

/** A block message and its sound have independent lifetimes. OK ends both. */
public final class BlockSoundService extends Service {
    private static final int ID = 260;
    private static final String CHANNEL = "block_timer_controls";
    private static final String MESSAGES = "block_timer_messages";
    private static final String FALLBACK = "block_timer_fallback";
    static final String ACK = "com.justawesome360.comingsoon.BLOCK_ACK";
    private static final int FLAGS = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    private static BlockSoundService current;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refresh;
    private BlockSound sound;
    private ScrollView overlay;
    private Limiter alert;
    private long token, expires, waitForLockScreen;
    private boolean playing, visible, failedOverlay;
    private int start;

    static void start(Context c, Limiter alert) {
        try {
            Intent play = new Intent(c, BlockSoundService.class)
                .putExtra("alert", Store.exportLimiter(alert).toString());
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(play);
            else c.startService(play);
        } catch (RuntimeException | JSONException restricted) {
            fallback(c, alert);
        }
    }

    private static String tag(long token) { return "block_completed_" + token; }

    static void acknowledge(Context c, long token) {
        if (current != null && current.token == token) current.finish();
        c.getSystemService(NotificationManager.class).cancel(tag(token), ID);
    }

    static void silence() {
        if (current != null) current.finish();
    }

    static boolean active() {
        return current != null && (current.playing || current.visible);
    }

    static Limiter message(long token) {
        return current != null && current.token == token && current.visible && !current.expired()
            ? current.alert : null;
    }

    static String text() { return "Your timer has finished. You can return to what you were doing."; }

    @SuppressWarnings("deprecation")
    private static Notification.Builder notification(Context c, Limiter alert, long token,
            boolean message, boolean launch, boolean fallback) {
        boolean prominent = message && alert.endOnLock;
        String id = fallback ? FALLBACK : prominent ? MESSAGES : CHANNEL;
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(id, fallback ? "Block completion notifications"
                : prominent ? "Lock-screen block messages" : "Block timer controls",
                fallback ? NotificationManager.IMPORTANCE_DEFAULT
                    : prominent ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW);
            if (!fallback) {
                channel.setSound(null, null);
                channel.enableVibration(false);
            }
            c.getSystemService(NotificationManager.class).createNotificationChannel(channel);
            builder = new Notification.Builder(c, id);
        } else {
            builder = new Notification.Builder(c);
            if (fallback) builder.setDefaults(Notification.DEFAULT_SOUND);
        }
        int request = (int) token;
        Intent main = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Intent ack = new Intent(c, BlockEnds.class).setAction(ACK).putExtra("token", token);
        PendingIntent done = PendingIntent.getBroadcast(c, request, ack, FLAGS);
        if (launch) {
            Intent full = new Intent(c, BlockEndActivity.class).putExtra("token", token);
            builder.setFullScreenIntent(PendingIntent.getActivity(c, request, full, FLAGS), true);
        }
        if (Build.VERSION.SDK_INT >= 31 && !fallback)
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return builder.setContentTitle(alert.title).setContentText(message ? text() : "Block timer sound")
            .setSmallIcon(R.drawable.ic_hour_back).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(prominent ? Notification.PRIORITY_HIGH : Notification.PRIORITY_LOW)
            .setVisibility(prominent ? Notification.VISIBILITY_PUBLIC : Notification.VISIBILITY_PRIVATE)
            .setContentIntent(message ? done : PendingIntent.getActivity(c, ID, main, FLAGS))
            .setDeleteIntent(done)
            .addAction(new Notification.Action.Builder(null, message ? "OK" : "Stop", done).build());
    }

    private static void fallback(Context c, Limiter alert) {
        try {
            long token = SystemClock.elapsedRealtimeNanos();
            Notification.Builder builder = notification(c, alert, token, true, false, true);
            if (Build.VERSION.SDK_INT >= 26 && alert.endDismissSeconds > 0)
                builder.setTimeoutAfter(alert.endDismissSeconds * 1000L);
            c.getSystemService(NotificationManager.class).notify(tag(token), ID, builder.setAutoCancel(true).build());
        } catch (RuntimeException denied) {
            Log.w("HourBack", "Android did not allow a block completion notification.", denied);
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        SettingsExtras.init(this);
        sound = new BlockSound(this);
        current = this;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        clear();
        start = startId;
        if (intent == null || "stop".equals(intent.getAction())) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        try {
            alert = Store.importLimiter(new JSONObject(intent.getStringExtra("alert")));
        } catch (JSONException | RuntimeException invalid) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        token = SystemClock.elapsedRealtimeNanos();
        visible = alert.endNotification || alert.endPopup;
        expires = alert.endDismissSeconds == 0 ? 0 : SystemClock.elapsedRealtime() + alert.endDismissSeconds * 1000L;
        PowerManager power = getSystemService(PowerManager.class);
        boolean asleep = !power.isInteractive();
        boolean launch = visible && alert.endOnLock && Alerts.fullScreenAllowed(this) && Alerts.notificationsAllowed(this)
            && (asleep ? alert.endWake : locked());
        // A short chime can finish before Android launches the lock-screen activity.
        waitForLockScreen = launch ? SystemClock.elapsedRealtime() + 4000 : 0;
        playing = true;
        if (!promote(launch)) {
            fallback(this, alert);
            finish();
            return START_NOT_STICKY;
        }
        if (asleep && alert.endWake && !launch) Alerts.wakeDisplay(power);
        sound.play(alert, () -> {
            playing = false;
            if (visible && alert.endPopup && !expired() && Build.VERSION.SDK_INT >= 34) promote(false);
            refresh();
        });
        refresh();
        return START_NOT_STICKY;
    }

    private boolean promote(boolean launch) {
        try {
            Notification notice = notification(this, alert, token, visible, launch, false)
                .setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= 29) {
                int types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
                if (Build.VERSION.SDK_INT >= 34 && visible) {
                    types = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
                    if (playing) types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
                }
                startForeground(ID, notice, types);
            } else startForeground(ID, notice);
            return true;
        } catch (RuntimeException denied) {
            if (launch) return promote(false);
            return false;
        }
    }

    private boolean locked() { return getSystemService(KeyguardManager.class).isKeyguardLocked(); }

    private boolean expired() { return expires > 0 && SystemClock.elapsedRealtime() >= expires; }

    private void refresh() {
        handler.removeCallbacks(update);
        if (visible && expired()) {
            visible = false;
            removeOverlay();
            if (playing) promote(false);
        }
        if (!visible) {
            if (!playing) finish();
            return;
        }
        if (alert.endPopup && !failedOverlay && Settings.canDrawOverlays(this) && !locked()
                && getSystemService(PowerManager.class).isInteractive() && !BlockEndActivity.showing(token)
                && !AlertService.popupVisible()) {
            showOverlay();
        } else removeOverlay();

        if (!playing && (!alert.endPopup || failedOverlay || !Settings.canDrawOverlays(this))
                && !BlockEndActivity.showing(token) && SystemClock.elapsedRealtime() >= waitForLockScreen
                && (expires == 0 || Build.VERSION.SDK_INT >= 26)) {
            // A drawer-only message can outlive the audio without keeping
            // a service or wake lock running. Android owns its expiration.
            Notification.Builder builder = notification(this, alert, token, true, false, false).setAutoCancel(true);
            if (expires > 0 && Build.VERSION.SDK_INT >= 26)
                builder.setTimeoutAfter(Math.max(1, expires - SystemClock.elapsedRealtime()));
            try {
                getSystemService(NotificationManager.class).notify(tag(token), ID, builder.build());
            } catch (RuntimeException denied) {
                Log.w("HourBack", "Block message unavailable.", denied);
            }
            finish();
            return;
        }
        handler.postDelayed(update, expires == 0 ? 1000 : Math.max(1, Math.min(500, expires - SystemClock.elapsedRealtime())));
    }

    private void showOverlay() {
        if (overlay != null) return;
        Context themed = new ContextThemeWrapper(this, Ui.theme());
        overlay = OverlayWindows.panel(themed);
        Backdrop.apply(overlay);
        overlay.addView(BlockEndActivity.card(themed, alert.title, token));
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(OverlayWindows.width(this), -2,
            OverlayWindows.type(this), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.CENTER;
        try {
            getSystemService(WindowManager.class).addView(overlay, params);
        } catch (RuntimeException denied) {
            overlay = null;
            failedOverlay = true;
        }
    }

    private void removeOverlay() {
        if (overlay == null) return;
        try { getSystemService(WindowManager.class).removeViewImmediate(overlay); }
        catch (IllegalArgumentException detached) { /* The system already removed it. */ }
        overlay = null;
    }

    private void clear() {
        handler.removeCallbacks(update);
        removeOverlay();
        sound.stop();
        playing = visible = failedOverlay = false;
    }

    private void finish() {
        clear();
        stopSelf(start);
    }

    @Override public void onDestroy() {
        clear();
        if (current == this) current = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
