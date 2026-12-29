package com.justawesome360.comingsoon;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.SystemClock;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.ScrollView;
import java.io.IOException;

public final class AlertService extends Service {
    private static AlertService instance;
    private static final String CHIME = "chime";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refresh;
    private final Runnable finishChime = () -> {
        stopChime();
        refresh();
    };
    private final Runnable repeatAlarmTone = new Runnable() {
        @Override
        public void run() {
            if (alarmTone != null) {
                alarmTone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 800);
                handler.postDelayed(this, 1_200);
            }
        }
    };
    private Store store;
    private WindowManager windowManager;
    private ScrollView overlay;
    private AlertPanel panel;
    private int shownSignal;
    private int failedPopup;
    private MediaPlayer player;
    private ToneGenerator alarmTone;
    private ToneGenerator tone;
    private int chimeId;
    private int foregroundTypes;
    private boolean foreground;
    private Signal playing;
    private long startedAt;
    private Vibrator vibrator;

    static void start(Context context, int chimeId) {
        Intent intent = new Intent(context, AlertService.class).putExtra(CHIME, chimeId);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (RuntimeException error) {
            Log.w("HourBack", "Android did not allow alert playback to start", error);
            Alerts.publish(context);
        }
    }

    static void refreshIfRunning() {
        if (instance != null) {
            instance.refresh();
        }
    }

    static void resumeAlerts(Context context) {
        if (instance != null) {
            instance.refresh();
            return;
        }
        for (Signal signal : Store.get(context).signals.values()) {
            if (signal.ringing() || (signal.popupNow() && signal.state != Signal.WAITING && !signal.quiet)) {
                start(context, 0);
                return;
            }
        }
    }

    static boolean showing(int id) {
        return instance != null && instance.shownSignal == id;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        SettingsExtras.init(this);
        vibrator = getSystemService(Vibrator.class);
        store = Store.get(this);
        windowManager = getSystemService(WindowManager.class);
        instance = this;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int requested = intent == null ? 0 : intent.getIntExtra(CHIME, 0);
        Signal chime = store.signals.get(requested);
        if (chime != null && chime.state == Signal.FIRED && !chime.quiet) {
            chimeId = requested;
        }
        // A foreground-service start requires this call even if the alert was handled in the meantime.
        promote(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        refresh();
        Alerts.publish(this);
        return START_STICKY;
    }

    private void promote(int types) {
        if (foreground && foregroundTypes == types) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(Alerts.SERVICE_ID, Alerts.serviceNotification(this), types);
        } else {
            startForeground(Alerts.SERVICE_ID, Alerts.serviceNotification(this));
        }
        foreground = true;
        foregroundTypes = types;
    }

    private void refresh() {
        handler.removeCallbacks(update);
        Signal ringing = null;
        Signal popup = null;
        for (Signal signal : store.signals.values()) {
            if (ringing == null && signal.ringing()) ringing = signal;
            if (popup == null && !signal.early && signal.popupNow() && (signal.state == Signal.CONFIRMING
                || (signal.state == Signal.FIRED && !signal.quiet))) {
                popup = signal;
            }
        }
        boolean ring = ringing != null;
        Signal chime = store.signals.get(chimeId);
        if (chime == null || chime.quiet || chime.state != Signal.FIRED || ring) {
            stopChime();
        }
        boolean keepPopup = popup != null && android.provider.Settings.canDrawOverlays(this);
        boolean sound = ring || chimeId != 0;
        if (sound || keepPopup) {
            int types = sound ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK : 0;
            if (keepPopup && Build.VERSION.SDK_INT >= 34) {
                types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
            }
            promote(types == 0 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK : types);
        }
        if (playing != ringing) {
            stopAlarm();
            if (ring) startAlarm(ringing);
        }
        if (player != null && startedAt != 0 && playing.fadeSeconds > 0) {
            float elapsed = SystemClock.elapsedRealtime() - startedAt;
            float volume = Math.min(1f, .06f + .94f * elapsed / (playing.fadeSeconds * 1000f));
            player.setVolume(volume, volume);
        }
        if (chimeId != 0 && tone == null) {
            startChime();
        }
        boolean canShow = keepPopup && !AlertSetupActivity.busy() && !EmergencyActivity.visible && !AlertActivity.visible
            && !MainActivity.showing(popup) && Alerts.overlayAvailable(this);
        updatePopup(canShow ? popup : null);
        if (sound || keepPopup) {
            handler.postDelayed(update, 400);
        } else {
            if (Build.VERSION.SDK_INT >= 24) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
            foreground = false;
            stopSelf();
        }
    }

    @SuppressWarnings("deprecation")
    private void startAlarm(Signal signal) {
        playing = signal;
        long[] pattern = AlertSchedule.pattern(signal.vibration);
        if (pattern != null && vibrator != null && vibrator.hasVibrator()) {
            try {
                AudioAttributes alarm = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), alarm);
                } else {
                    vibrator.vibrate(pattern, 0, alarm);
                }
            } catch (RuntimeException unavailable) {
                Log.w("HourBack", "Vibration unavailable", unavailable);
            }
        }
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
            Uri uri = signal.sound.startsWith("content://") ? Uri.parse(signal.sound)
                : RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM);
            if (uri == null) {
                uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            }
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.setOnPreparedListener(ready -> {
                if (player == ready) {
                    startedAt = SystemClock.elapsedRealtime();
                    if (signal.fadeSeconds > 0) ready.setVolume(.06f, .06f);
                    ready.start();
                }
            });
            player.setOnErrorListener((failed, what, extra) -> {
                if (player == failed) {
                    fallbackAlarm();
                }
                return true;
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            Log.w("HourBack", "Could not play the device alarm sound", error);
            fallbackAlarm();
        }
    }

    private void fallbackAlarm() {
        if (player != null) {
            player.release();
            player = null;
        }
        try {
            alarmTone = new ToneGenerator(AudioManager.STREAM_ALARM, 90);
            handler.post(repeatAlarmTone);
        } catch (RuntimeException unavailable) {
            Log.w("HourBack", "Could not play an alarm tone", unavailable);
        }
    }

    private void stopAlarm() {
        if (playing != null && !playing.vibration.isEmpty() && vibrator != null) {
            try {
                vibrator.cancel();
            } catch (SecurityException unavailable) {
                Log.w("HourBack", "Could not stop vibration", unavailable);
            }
        }
        playing = null;
        startedAt = 0;
        handler.removeCallbacks(repeatAlarmTone);
        if (alarmTone != null) {
            alarmTone.release();
            alarmTone = null;
        }
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private void startChime() {
        try {
            tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65);
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 380);
            handler.postDelayed(finishChime, 450);
        } catch (RuntimeException error) {
            Log.w("HourBack", "Could not play reminder chime", error);
            stopChime();
        }
    }

    private void stopChime() {
        handler.removeCallbacks(finishChime);
        chimeId = 0;
        if (tone != null) {
            tone.release();
            tone = null;
        }
    }

    private void updatePopup(Signal signal) {
        int id = signal == null ? 0 : signal.id;
        if (id == 0) {
            failedPopup = 0;
        } else if (id == failedPopup) {
            return;
        }
        if (id == shownSignal) {
            if (panel != null) {
                panel.update();
            }
            return;
        }
        removePopup();
        if (signal != null) {
            Context themed = new ContextThemeWrapper(this, Ui.theme());
            panel = new AlertPanel(themed, signal, this::refresh, true);
            overlay = new ScrollView(themed);
            Backdrop.apply(overlay);
            overlay.setAlpha(1 - Ui.preferences(this).getInt("transparency", 0) / 100f);
            overlay.addView(panel.view);
            int width = Math.min(Ui.dp(this, 640), getResources().getDisplayMetrics().widthPixels
                * Ui.preferences(this).getInt("popup_width", 92) / 100);
            int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(width, -2, type,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.CENTER;
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
            try {
                windowManager.addView(overlay, params);
                shownSignal = id;
            } catch (RuntimeException error) {
                Log.w("HourBack", "Could not display reminder popup", error);
                overlay = null;
                panel = null;
                failedPopup = id;
            }
        }
        Alerts.publish(this);
    }

    private void removePopup() {
        if (overlay != null) {
            windowManager.removeViewImmediate(overlay);
            overlay = null;
            panel = null;
        }
        shownSignal = 0;
    }

    @Override
    public void onDestroy() {
        instance = null;
        handler.removeCallbacksAndMessages(null);
        removePopup();
        stopAlarm();
        stopChime();
        Alerts.publish(this);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
