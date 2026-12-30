package com.justawesome360.comingsoon;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** The keyguard remains locked. This screen exposes only the name and OK. */
public final class BlockEndActivity extends Activity {
    private static long shown;
    private long token;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::check;

    static boolean showing(long token) { return token != 0 && token == shown; }

    static LinearLayout card(Context c, String title, long token) {
        LinearLayout panel = Ui.card(c);
        Ui.add(panel, Ui.label(c, title, 22, Ui.MINT, true), 0);
        Ui.add(panel, Ui.label(c, BlockSoundService.text(), 16, Ui.TEXT, false), 10);
        Ui.add(panel, Ui.primary(c, "OK, got it", () -> BlockSoundService.acknowledge(c, token)), 12);
        return panel;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        SettingsExtras.init(this);
        display(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        display(intent);
        check();
    }

    @SuppressWarnings("deprecation")
    private void display(Intent intent) {
        token = intent.getLongExtra("token", 0);
        Limiter alert = BlockSoundService.message(token);
        if (alert == null || !alert.endOnLock) {
            finish();
            return;
        }
        shown = token;
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(alert.endWake);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
            if (alert.endWake) getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        ScrollView screen = new ScrollView(this);
        screen.setFillViewport(true);
        screen.setFitsSystemWindows(true);
        screen.setBackgroundColor(Ui.BACKGROUND);
        Backdrop.apply(screen);
        LinearLayout layout = Ui.column(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 20);
        layout.setPadding(pad, pad, pad, pad);
        Ui.add(layout, card(this, alert.title, token), 0);
        screen.addView(layout);
        setContentView(screen);
    }

    private void check() {
        handler.removeCallbacks(update);
        if (BlockSoundService.message(token) == null) finish();
        else if (!isFinishing()) handler.postDelayed(update, 150);
    }

    @Override protected void onResume() {
        super.onResume();
        shown = token;
        check();
    }

    @Override protected void onPause() {
        handler.removeCallbacks(update);
        if (shown == token) shown = 0;
        super.onPause();
    }
}
