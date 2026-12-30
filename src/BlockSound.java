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
    // Guard against an endless stream or missing completion callback.
    private static final long MAX_CLIP = 30 * 60_000L;
    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::update;
    private final Runnable finish = this::complete;
    private final Runnable nextClip = this::startClip;
    private final Runnable clipEnded = this::clipFinished;
    private final AudioAttributes alarm = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM).build();
    private AlertPlayer player;
    private ToneGenerator fallback;
    private PowerManager.WakeLock wake;
    private Vibrator vibrator;
    private Runnable done;
    private final Signal sound = new Signal();
    private int mode, playsLeft;
    private long until, next, clipStart, clipLimit, buzzingUntil;

    BlockSound(Context context) {
        this.context = context.getApplicationContext();
    }

    void play(int mode, int seconds, Runnable onFinished) {
        play(mode, seconds, "", 0, onFinished);
    }

    void play(Limiter rule, Runnable onFinished) {
        play(rule.endMode, rule.endSeconds, rule.endSound, rule.endPlays, onFinished);
    }

    private void play(int mode, int seconds, String uri, int plays, Runnable onFinished) {
        stop();
        this.mode = mode;
        done = onFinished;
        if ((mode != Limiter.END_CHIME && mode != Limiter.END_REPEAT && mode != Limiter.END_ALARM)
                || ringing()) {
            handler.post(finish);
            return;
        }
        if (seconds < 1 || seconds > Limiter.MAX_END_SECONDS) seconds = Limiter.DEFAULT_END_SECONDS;
        boolean custom = uri != null && uri.startsWith("content://");
        sound.sound = custom ? uri : RingtoneManager.getDefaultUri(mode == Limiter.END_ALARM
            ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION).toString();
        // Positive counts wait for each complete clip. Zero keeps the original
        // duration-based behavior, including a fresh chime every second.
        playsLeft = mode == Limiter.END_CHIME ? 1 : mode == Limiter.END_ALARM ? (plays == 1 ? 1 : 0)
            : plays >= 1 && plays <= 9999 ? plays : 0;
        clipLimit = mode == Limiter.END_CHIME && !custom ? 5000L : MAX_CLIP;
        next = SystemClock.elapsedRealtime();
        if (playsLeft > 0) startClip();
        else setDeadline(seconds * 1000L);
        update();
    }

    private void setDeadline(long duration) {
        // A foreground service alone does not keep the clock running across
        // silent gaps between chimes when the screen is off.
        try {
            if (wake == null) {
                wake = context.getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HourBack:BlockEnd");
                wake.setReferenceCounted(false);
            } else if (wake.isHeld()) {
                wake.release();
            }
            wake.acquire(duration + 1000);
        } catch (RuntimeException unavailable) {
            wake = null;
        }
        until = SystemClock.elapsedRealtime() + duration;
        handler.removeCallbacks(finish);
        handler.postDelayed(finish, duration);
    }

    private void startClip() {
        if (ringing()) {
            complete();
            return;
        }
        clipStart = SystemClock.elapsedRealtime();
        setDeadline(clipLimit);
        playFile();
    }

    private void playFile() {
        if (fallback != null) {
            beep();
            return;
        }
        boolean ring = mode == Limiter.END_ALARM;
        player = new AlertPlayer(context, handler, sound, ring, ring && playsLeft == 0,
            clipEnded, this::beep);
    }

    private void clipFinished() {
        closePlayer();
        if (playsLeft == 0) return;
        if (--playsLeft == 0) {
            complete();
        } else {
            long elapsed = SystemClock.elapsedRealtime() - clipStart;
            handler.postDelayed(nextClip, Math.max(0, 1000L - elapsed));
        }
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
        // Android's remote ringtone player reports completion only by polling.
        if (player != null) player.update();
        if (done == null) return;
        if (now >= next) {
            boolean ring = mode == Limiter.END_ALARM;
            if (ring) buzz(Math.min(450L, until - now));
            if (playsLeft == 0 && (player == null || mode == Limiter.END_REPEAT)) {
                // Only timed repeats cut a long clip short to maintain cadence.
                closePlayer();
                playFile();
            }
            // Use the original cadence, skipping missed ticks without a burst.
            next += (1 + (now - next) / 1000) * 1000;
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
        closePlayer();
        boolean ring = mode == Limiter.END_ALARM;
        try {
            if (fallback == null) {
                int type = ring ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION;
                if (RingtoneManager.getActualDefaultRingtoneUri(context, type) == null) {
                    // The user chose Silent. Alarm vibration can still continue.
                    if (!ring) handler.post(finish);
                    else if (playsLeft > 0) handler.postDelayed(finish, 450);
                    return;
                }
                fallback = new ToneGenerator(ring ? AudioManager.STREAM_ALARM
                    : AudioManager.STREAM_NOTIFICATION, 65);
            }
            fallback.startTone(ring ? ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
                : ToneGenerator.TONE_PROP_ACK, 380);
            if (playsLeft > 0) handler.postDelayed(clipEnded, 450);
        } catch (RuntimeException unavailable) {
            if (!ring || playsLeft > 0) handler.post(finish);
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
        handler.removeCallbacks(clipEnded);
        handler.removeCallbacks(nextClip);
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
