package com.justawesome360.comingsoon;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Reminder and alarm controls never dismiss the device lock. */
public final class AlertActivity extends Activity {
    static boolean visible;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refresh;
    private Store store;
    private Signal signal;
    private AlertPanel controls;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        SettingsExtras.init(this);
        store = Store.get(this);
        display(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        display(intent);
        refresh();
    }

    private boolean active() {
        return signal != null && store.signals.get(signal.id) == signal
            && signal.state != Signal.WAITING && Alerts.lockScreenEnabled(store, signal);
    }

    @SuppressWarnings("deprecation")
    private void display(Intent intent) {
        signal = store.signals.get(intent.getIntExtra(Alerts.ID, -1));
        if (!active()) {
            finish();
            return;
        }
        boolean wake = Alerts.wakeEnabled(store, signal) && !signal.quiet;
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(wake);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
            if (wake) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            } else {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            }
        }
        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setFitsSystemWindows(true);
        scroller.setBackgroundColor(Ui.BACKGROUND);
        Backdrop.apply(scroller);
        LinearLayout layout = Ui.column(this);
        int inset = Ui.dp(this, 20);
        layout.setPadding(inset, inset, inset, inset);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        controls = new AlertPanel(this, signal, this::refresh, false);
        Ui.add(layout, controls.view, 0);
        Ui.add(layout, Ui.button(this, "Hide", this::finish), 8);
        scroller.addView(layout);
        setContentView(scroller);
    }

    private void refresh() {
        handler.removeCallbacks(update);
        if (!active() || isFinishing()) {
            finish();
            return;
        }
        controls.update();
        if (visible) {
            // Android can resume this activity before the display lights up.
            // Only suppress the fallback once the alert has actually been on screen.
            if (signal.lockAlert != null && !signal.lockAlert.opened
                    && getSystemService(PowerManager.class).isInteractive()) {
                signal.lockAlert.opened = true;
            }
            handler.postDelayed(update, 500L);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        AlertService.refreshIfRunning();
        if (controls != null) controls.resumeMedia();
        refresh();
    }

    @Override
    protected void onPause() {
        visible = false;
        handler.removeCallbacks(update);
        if (controls != null) controls.pauseMedia();
        AlertService.refreshIfRunning();
        super.onPause();
    }
}
