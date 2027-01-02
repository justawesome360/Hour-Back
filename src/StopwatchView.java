package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** The watch runs from a clock anchor, even when no dialog or process is alive. */
final class StopwatchView extends ScrollView {
    private final MainActivity activity;
    private StopwatchState watch;
    private final TextView digits, current;
    private final float maxSize;
    private final Button toggle, mark, reset;
    private final CheckBox keepAwake;
    private final LinearLayout history;
    private final AlertDialog dialog;
    private AlertDialog confirmation;
    private final Runnable tick = this::updateClock;

    private static SharedPreferences preferences(Context c) {
        // Exclude the live session and lap history from settings exports.
        return c.getSharedPreferences("stopwatch", Context.MODE_PRIVATE);
    }

    private static StopwatchState read(Context c) {
        return StopwatchState.read(preferences(c).getString("session", null),
            System.currentTimeMillis(), SystemClock.elapsedRealtime(), Timers.boot(c));
    }

    static String summary(Context c) {
        StopwatchState watch = read(c);
        return watch.empty() ? "Stopwatch" : watch.running() ? "Stopwatch · Running" : "Stopwatch · Paused";
    }

    static void show(MainActivity a) { show(a, () -> {}); }

    static StopwatchView show(MainActivity a, Runnable refresh) {
        return new StopwatchView(a, refresh);
    }

    void close() {
        if (confirmation != null && confirmation.isShowing()) confirmation.dismiss();
        dialog.dismiss();
    }

    private StopwatchView(MainActivity a, Runnable refresh) {
        super(a);
        activity = a;
        watch = read(a);
        // Re-anchor a recovered running watch to this boot's monotonic clock.
        if (watch.running()) save();
        LinearLayout box = Ui.column(a);
        Ui.pad(box, 16, 10);
        addView(box);

        digits = Ui.label(a, "", 44, Ui.MINT, true);
        digits.setFontFeatureSettings("tnum");
        digits.setGravity(Gravity.CENTER);
        digits.setMaxLines(1);
        maxSize = digits.getTextSize();
        digits.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) TimerView.fitDigits(digits, maxSize);
        });
        Ui.add(box, digits, 0);
        current = Ui.note(a, "");
        current.setGravity(Gravity.CENTER);
        current.setFontFeatureSettings("tnum");
        Ui.add(box, current, 2);

        LinearLayout actions = Ui.row(a);
        toggle = Ui.primary(a, "Start", () -> {
            watch.toggle(SystemClock.elapsedRealtime());
            save();
            update();
        });
        mark = Ui.button(a, "Lap", () -> {
            if (watch.mark(SystemClock.elapsedRealtime())) {
                save();
                drawLaps();
                update();
            }
        });
        reset = Ui.button(a, "Reset", this::confirmReset);
        for (Button button : new Button[]{toggle, mark, reset}) {
            Ui.pad(button, 4, 10);
            Ui.share(actions, button, button == toggle ? 0 : 6);
        }
        Ui.add(box, actions, 14);
        keepAwake = Forms.check(box, "Keep screen on while running", false);
        keepAwake.setOnCheckedChangeListener((button, on) -> setKeepScreenOn(on && watch.running()));
        history = Ui.column(a);
        Ui.add(box, history, 4);
        drawLaps();

        dialog = new AlertDialog.Builder(a).setTitle("Stopwatch").setView(this)
            .setNeutralButton("Copy", null).setPositiveButton("Share", null)
            .setNegativeButton("Close", null).create();
        dialog.setOnDismissListener(d -> {
            removeCallbacks(tick);
            if (!a.isFinishing() && !a.isDestroyed()) refresh.run();
        });
        dialog.show();
        Backdrop.style(dialog);
        // Keep Lap under the user's finger as the results list grows.
        int height = Math.min(Ui.dp(a, 620), a.getResources().getDisplayMetrics().heightPixels * 9 / 10);
        dialog.getWindow().setLayout(dialog.getWindow().getAttributes().width, height);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> copy());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> share());
        update();
    }

    private void save() {
        String state = watch.empty() ? null
            : watch.save(System.currentTimeMillis(), SystemClock.elapsedRealtime(), Timers.boot(activity));
        preferences(activity).edit().putString("session", state).apply();
    }

    private void update() {
        toggle.setText(watch.running() ? "Pause" : watch.empty() ? "Start" : "Resume");
        mark.setEnabled(watch.running() && watch.laps() < StopwatchState.MAX_LAPS);
        reset.setEnabled(!watch.empty());
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(!watch.empty());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!watch.empty());
        setKeepScreenOn(keepAwake.isChecked() && watch.running());
        if (watch.empty()) current.setText("Tap Lap to record splits as you go.");
        else if (watch.laps() == 0) current.setText(watch.running() ? "Running · First lap" : "Paused");
        else if (watch.laps() == StopwatchState.MAX_LAPS) {
            current.setText(watch.running() ? "Lap limit reached" : "Paused · Lap limit reached");
        }
        updateClock();
    }

    private void updateClock() {
        removeCallbacks(tick);
        long total = watch.elapsed(SystemClock.elapsedRealtime());
        String value = StopwatchState.format(total);
        boolean resize = digits.length() != value.length();
        digits.setText(value);
        if (resize) TimerView.fitDigits(digits, maxSize);
        if (watch.laps() > 0 && watch.laps() < StopwatchState.MAX_LAPS) {
            current.setText((watch.running() ? "Lap " : "Paused · Lap ") + (watch.laps() + 1) + "  ·  "
                + StopwatchState.format(total - watch.lastSplit()));
        }
        if (watch.running() && isShown() && hasWindowFocus()) postDelayed(tick, 32);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) updateClock();
        else removeCallbacks(tick);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private void confirmReset() {
        confirmation = new AlertDialog.Builder(activity).setTitle("Reset stopwatch?")
            .setMessage("This clears the elapsed time and all recorded laps.")
            .setNegativeButton("Cancel", null).setPositiveButton("Reset", (d, which) -> {
                watch = new StopwatchState();
                save();
                drawLaps();
                update();
            }).show();
        Backdrop.style(confirmation);
    }

    private void drawLaps() {
        history.removeAllViews();
        if (watch.laps() == 0) return;
        Ui.add(history, Ui.heading(activity, "Laps · " + watch.laps()), 2);
        if (watch.laps() > 1) {
            Ui.add(history, Ui.note(activity, "Average  " + StopwatchState.format(watch.lastSplit() / watch.laps())), 2);
        }
        row("Lap", "Time", "Total", Ui.MUTED, true);
        appendLaps(watch.laps());
    }

    private void appendLaps(int end) {
        long fast = watch.extreme(true), slow = watch.extreme(false);
        int start = Math.max(0, end - 20);
        for (int i = end - 1; i >= start; i--) {
            long lap = watch.lap(i);
            boolean best = fast < slow && lap == fast;
            boolean worst = fast < slow && lap == slow;
            row((i + 1) + (best ? " · Fastest" : worst ? " · Slowest" : ""),
                StopwatchState.format(lap), StopwatchState.format(watch.split(i)),
                best ? Ui.MINT : worst ? Ui.AMBER : Ui.TEXT, best || worst);
        }
        if (start > 0) {
            Button older = Ui.button(activity, "Show earlier laps", () -> {});
            older.setOnClickListener(v -> {
                history.removeView(v);
                appendLaps(start);
            });
            Ui.add(history, older, 4);
        }
    }

    private void row(String number, String time, String total, int color, boolean bold) {
        LinearLayout line = Ui.row(activity);
        Ui.share(line, Ui.label(activity, number, 13, color, bold), 0);
        for (String value : new String[]{time, total}) {
            TextView label = Ui.label(activity, value, 14, color, bold);
            label.setFontFeatureSettings("tnum");
            label.setGravity(Gravity.END);
            Ui.share(line, label, 4);
        }
        Ui.pad(line, 0, 6);
        Ui.add(history, line, 0);
    }

    private void copy() {
        ClipboardManager clipboard = activity.getSystemService(ClipboardManager.class);
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("Hour Back stopwatch", watch.report(SystemClock.elapsedRealtime())));
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(activity, "Time copied", Toast.LENGTH_SHORT).show();
        } catch (SecurityException denied) {
            Toast.makeText(activity, "Android blocked clipboard access.", Toast.LENGTH_SHORT).show();
        }
    }

    private void share() {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, watch.report(SystemClock.elapsedRealtime()));
        try {
            activity.startActivity(Intent.createChooser(send, "Share stopwatch results"));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity, "Couldn’t share. Try Copy instead.", Toast.LENGTH_SHORT).show();
        }
    }
}
