package com.justawesome360.comingsoon;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** One bounded block-end alert. The service owns this object on the main thread. */
final class BlockSound {
    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::update;
    private final Runnable finish = this::complete;
    private final AudioAttributes alarm = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM).build();
    private AlertPlayer player;
    private ToneGenerator fallback;
    private PowerManager.WakeLock wake;
    private Vibrator vibrator;
    private Runnable done;
    private int mode;
    private long until, next, buzzingUntil;

    BlockSound(Context context) {
        this.context = context.getApplicationContext();
    }

    void play(int mode, int seconds, Runnable onFinished) {
        stop();
        this.mode = mode;
        done = onFinished;
        if ((mode != Limiter.END_CHIME && mode != Limiter.END_REPEAT && mode != Limiter.END_ALARM)
                || ringing()) {
            handler.post(finish);
            return;
        }
        if (seconds < 1 || seconds > Limiter.MAX_END_SECONDS) seconds = Limiter.DEFAULT_END_SECONDS;
        long duration = mode == Limiter.END_CHIME ? 5000L : seconds * 1000L;
        // A foreground service alone does not keep the clock running across
        // silent gaps between chimes when the screen is off.
        try {
            wake = context.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HourBack:BlockEnd");
            wake.setReferenceCounted(false);
            wake.acquire(duration + 1000);
        } catch (RuntimeException unavailable) {
            wake = null;
        }
        next = SystemClock.elapsedRealtime();
        until = next + duration;
        handler.postDelayed(finish, duration);
        update();
    }

    private boolean ringing() {
        for (Signal signal : Store.get(context).signals.values()) {
            if (signal.ringing()) return true;
        }
        return false;
    }

    private void update() {
        long now = SystemClock.elapsedRealtime();
        if (now >= until || ringing()) {
            complete();
            return;
        }
        if (now >= next) {
            boolean ring = mode == Limiter.END_ALARM;
            if (ring) buzz(Math.min(450L, until - now));
            if (fallback != null) beep();
            else if (player == null || mode == Limiter.END_REPEAT) {
                // Stop the previous sound even if the chosen notification tone
                // is longer than a second. AlertPlayer also cancels late loads.
                closePlayer();
                Signal sound = new Signal();
                sound.sound = RingtoneManager.getDefaultUri(ring
                    ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION).toString();
                player = new AlertPlayer(context, handler, sound, ring,
                    mode == Limiter.END_CHIME ? finish : this::closePlayer, this::beep);
            }
            // Use the original cadence, skipping missed ticks without a burst.
            next = mode == Limiter.END_CHIME ? until : next + (1 + (now - next) / 1000) * 1000;
        }
        // Yield to a real ringing reminder or alarm, even mid-chime.
        handler.postDelayed(tick, Math.min(250, Math.min(next, until) - now));
    }

    private void closePlayer() {
        if (player != null) {
            player.close();
            player = null;
        }
    }

    private void beep() {
        // The system tone may have been deleted or become unreadable.
        boolean ring = mode == Limiter.END_ALARM;
        try {
            if (fallback == null) {
                int type = ring ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION;
                if (RingtoneManager.getActualDefaultRingtoneUri(context, type) == null) {
                    // The user chose Silent. Alarm vibration can still continue.
                    if (!ring) handler.post(finish);
                    return;
                }
                fallback = new ToneGenerator(ring ? AudioManager.STREAM_ALARM
                    : AudioManager.STREAM_NOTIFICATION, 65);
            }
            fallback.startTone(ring ? ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
                : ToneGenerator.TONE_PROP_ACK, 380);
            if (mode == Limiter.END_CHIME) handler.postDelayed(finish, 450);
        } catch (RuntimeException unavailable) {
            if (!ring) handler.post(finish);
        }
    }

    @SuppressWarnings("deprecation")
    private void buzz(long millis) {
        try {
            vibrator = context.getSystemService(Vibrator.class);
            if (vibrator == null || !vibrator.hasVibrator()) return;
            // Finite pulses cannot leave a vibration running if the service dies.
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE), alarm);
            } else {
                vibrator.vibrate(millis, alarm);
            }
            buzzingUntil = SystemClock.elapsedRealtime() + millis;
        } catch (RuntimeException unavailable) {
            vibrator = null;
        }
    }

    private void complete() {
        Runnable callback = done;
        stop();
        if (callback != null) callback.run();
    }

    void stop() {
        handler.removeCallbacks(finish);
        handler.removeCallbacks(tick);
        done = null;
        closePlayer();
        if (fallback != null) {
            fallback.release();
            fallback = null;
        }
        // Android shares the vibration token with our other alarms.
        if (vibrator != null && SystemClock.elapsedRealtime() < buzzingUntil && !ringing()) {
            try { vibrator.cancel(); } catch (RuntimeException ignored) {}
        }
        vibrator = null;
        buzzingUntil = 0;
        if (wake != null) {
            if (wake.isHeld()) wake.release();
            wake = null;
        }
    }
}
