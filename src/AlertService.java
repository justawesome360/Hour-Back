package com.justawesome360.comingsoon;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.ScrollView;

public final class AlertService extends Service {
    private static AlertService instance;
    private static final String CHIME = "chime";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refresh;
    private final Runnable finishChime = () -> {
        stopChime();
        handler.post(update);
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
    private AlertPlayer alarmPlayer;
    private AlertPlayer chimePlayer;
    private ToneGenerator alarmTone;
    private ToneGenerator tone;
    private int chimeId;
    private long cueEnd;
    private int foregroundTypes;
    private boolean foreground;
    private Signal playing;
    private Vibrator vibrator;

    static void start(Context context, int chimeId) {
        start(context, chimeId, 0);
    }

    static void cue(Context context, Signal s) {
        start(context, s.id, s.timer.elapsedEnd);
    }

    private static void start(Context context, int chimeId, long end) {
        Intent intent = new Intent(context, AlertService.class).putExtra(CHIME, chimeId).putExtra("cueEnd", end);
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

    static boolean popupVisible() {
        return instance != null && instance.overlay != null;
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
        long end = intent == null ? 0 : intent.getLongExtra("cueEnd", 0);
        if (canPlay(chime, end)) {
            stopChime();
            chimeId = requested;
            cueEnd = end;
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

    private static boolean canPlay(Signal signal, long end) {
        if (signal == null || signal.quiet) return false;
        if (end == 0) return signal.state == Signal.FIRED;
        return signal.timer != null && signal.timer.running && signal.timer.cue && signal.timer.elapsedEnd == end;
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
        if (!canPlay(chime, cueEnd) || ring) {
            stopChime();
        }
        boolean keepPopup = popup != null && android.provider.Settings.canDrawOverlays(this);
        boolean sound = ring || chimeId != 0
            || (keepPopup && popup.videoAudio && popup.mediaType.startsWith("video/"));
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
        if (alarmPlayer != null) alarmPlayer.update();
        if (chimePlayer != null) chimePlayer.update();
        if (chimeId != 0 && tone == null && chimePlayer == null) {
            if (cueEnd != 0 || chime.sound.isEmpty()) fallbackChime();
            else chimePlayer = new AlertPlayer(this, handler, chime, false, finishChime, this::fallbackChime);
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
        alarmPlayer = new AlertPlayer(this, handler, signal, true, this::fallbackAlarm, this::fallbackAlarm);
    }

    private void fallbackAlarm() {
        alarmPlayer = null;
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
        handler.removeCallbacks(repeatAlarmTone);
        if (alarmTone != null) {
            alarmTone.release();
            alarmTone = null;
        }
        if (alarmPlayer != null) {
            alarmPlayer.close();
            alarmPlayer = null;
        }
    }

    private void fallbackChime() {
        chimePlayer = null;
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
        cueEnd = 0;
        if (chimePlayer != null) {
            chimePlayer.close();
            chimePlayer = null;
        }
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
            overlay = OverlayWindows.panel(themed);
            Backdrop.apply(overlay);
            overlay.setAlpha(1 - Ui.preferences(this).getInt("transparency", 0) / 100f);
            overlay.addView(panel.view);
            int width = OverlayWindows.width(this);
            int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(width, -2, type,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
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
        // A player may still post its cleanup after a slow document finishes opening.
        handler.removeCallbacks(update);
        removePopup();
        stopAlarm();
        stopChime();
        Alerts.publish(this);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
