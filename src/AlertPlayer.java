package com.justawesome360.comingsoon;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.PowerManager;
import android.os.SystemClock;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A single playback request. Completion, cancellation and volume changes run on the main thread. */
final class AlertPlayer {
    private static final ExecutorService LOAD = Executors.newFixedThreadPool(2);
    private final Context context;
    private final Handler handler;
    private final boolean loop;
    private final int fade;
    private final Runnable finished;
    private final Runnable fallback;
    private final AudioAttributes attributes;
    private final Runnable timeout = this::fail;
    private MediaPlayer player;
    private Ringtone tone;
    private long started;
    private volatile boolean stopped;

    AlertPlayer(Context context, Handler handler, Signal signal, boolean ring,
                Runnable finished, Runnable fallback) {
        this(context, handler, signal, ring, ring, finished, fallback);
    }

    // A block timer can play one complete file at alarm volume without looping.
    AlertPlayer(Context context, Handler handler, Signal signal, boolean ring, boolean loop,
                Runnable finished, Runnable fallback) {
        this.context = context.getApplicationContext();
        this.handler = handler;
        this.loop = loop;
        this.finished = finished;
        this.fallback = fallback;
        fade = ring ? signal.fadeSeconds : 0;
        attributes = new AudioAttributes.Builder()
            .setUsage(ring ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        Uri uri = signal.sound.startsWith("content://") ? Uri.parse(signal.sound)
            : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        // Never hold up the popup, snooze or dismissal while a provider opens a file.
        handler.postDelayed(timeout, 5000);
        LOAD.execute(() -> load(uri));
    }

    private void load(Uri uri) {
        if (stopped) return;
        MediaPlayer media = null;
        try {
            media = new MediaPlayer();
            media.setAudioAttributes(attributes);
            media.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK);
            media.setDataSource(context, uri);
            media.prepare();
            media.setLooping(loop);
            MediaPlayer ready = media;
            handler.post(() -> play(ready));
            return;
        } catch (IOException | RuntimeException unavailable) {
            if (media != null) media.release();
        }
        // Android's ringtone service can play a user-added system tone even when
        // its underlying MediaStore file requires library permissions.
        if (!stopped && "media".equals(uri.getAuthority()) && Build.VERSION.SDK_INT >= 28) {
            try {
                Ringtone system = RingtoneManager.getRingtone(context, uri);
                if (system != null) {
                    system.setAudioAttributes(attributes);
                    system.setLooping(loop);
                    handler.post(() -> playSystem(system));
                    return;
                }
            } catch (RuntimeException unavailable) {
                // The entry may have gone away since the user chose it.
            }
        }
        handler.post(this::fail);
    }

    private void play(MediaPlayer ready) {
        if (stopped) {
            ready.release();
            return;
        }
        player = ready;
        handler.removeCallbacks(timeout);
        try {
            ready.setOnErrorListener((p, what, extra) -> {
                fail();
                return true;
            });
            ready.setOnCompletionListener(p -> {
                if (!stopped) {
                    if (loop) {
                        try { p.start(); }
                        catch (RuntimeException unavailable) { fail(); }
                    } else finished.run();
                }
            });
            if (fade > 0) ready.setVolume(.06f, .06f);
            ready.start();
            started = SystemClock.elapsedRealtime();
        } catch (RuntimeException unavailable) {
            fail();
        }
    }

    private void playSystem(Ringtone ready) {
        if (stopped) {
            ready.stop();
            return;
        }
        tone = ready;
        handler.removeCallbacks(timeout);
        try {
            if (fade > 0) ready.setVolume(.06f);
            ready.play();
            started = SystemClock.elapsedRealtime();
        } catch (RuntimeException unavailable) {
            fail();
        }
    }

    void update() {
        if (stopped || started == 0) return;
        long elapsed = SystemClock.elapsedRealtime() - started;
        try {
            // Ringtone has no completion listener. Give remote playback time to start.
            if (tone != null && elapsed >= 1000 && !tone.isPlaying()) {
                if (loop) fail();
                else finished.run();
                return;
            }
            if (fade > 0) {
                float volume = Math.min(1f, .06f + .94f * elapsed / (fade * 1000f));
                if (player != null) player.setVolume(volume, volume);
                else if (tone != null) tone.setVolume(volume);
            }
        } catch (RuntimeException unavailable) {
            fail();
        }
    }

    private void fail() {
        if (stopped) return;
        close();
        fallback.run();
    }

    void close() {
        stopped = true;
        handler.removeCallbacks(timeout);
        if (player != null) {
            player.release();
            player = null;
        }
        if (tone != null) {
            tone.stop();
            tone = null;
        }
    }
}
