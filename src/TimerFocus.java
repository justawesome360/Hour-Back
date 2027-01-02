package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;

/** A larger view of a live timer. All state and scheduling still belong to Timers. */
final class TimerFocus extends Dialog implements Runnable {
    private final MainActivity activity;
    private final Signal signal;
    private final Store store;
    private final Runnable refresh;
    private final Set<Integer> ringing = new HashSet<>();
    private final Dial dial;
    private final TextView phase, next, total;
    private final Button pause, skip;
    private final CheckBox awake;
    private AlertDialog confirmation;

    static void show(MainActivity a, Signal s, Runnable refresh) {
        TimerFocus focus = new TimerFocus(a, s, refresh);
        if (!focus.active()) return;
        focus.show();
        focus.getWindow().setLayout(-1, -1);
        // Paint a base behind changing labels even on older software-rendered windows.
        focus.findViewById(android.R.id.content).setBackgroundColor(Ui.BACKGROUND);
        Backdrop.style(focus);
        focus.run();
    }

    @SuppressWarnings("deprecation")
    private TimerFocus(MainActivity a, Signal s, Runnable refresh) {
        super(a, Ui.theme());
        activity = a;
        signal = s;
        store = Store.get(a);
        this.refresh = refresh;
        for (Signal item : store.signals.values()) {
            if (item.timer != null && item.state != Signal.WAITING) ringing.add(item.id);
        }
        setOwnerActivity(a);
        Window window = getWindow();
        window.setStatusBarColor(a.getWindow().getStatusBarColor());
        window.setNavigationBarColor(a.getWindow().getNavigationBarColor());
        window.getDecorView().setSystemUiVisibility(a.getWindow().getDecorView().getSystemUiVisibility());
        LinearLayout root = Ui.column(a);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        LinearLayout header = Ui.row(a);
        Ui.pad(header, 16, 6);
        TextView title = Ui.heading(a, s.title);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        Ui.share(header, title, 0);
        Button close = Ui.button(a, "Close", this::dismiss);
        close.setContentDescription("Close focus display and leave timer unchanged");
        header.addView(close);
        Ui.add(root, header, 0);

        dial = new Dial(a, s, this);
        LinearLayout controls = Ui.column(a);
        phase = Ui.heading(a, "");
        phase.setGravity(Gravity.CENTER);
        next = Ui.note(a, "");
        next.setGravity(Gravity.CENTER);
        total = Ui.label(a, "", 16, Ui.MINT, true);
        total.setGravity(Gravity.CENTER);
        Ui.add(controls, phase, 0);
        Ui.add(controls, next, 4);
        Ui.add(controls, total, 5);
        pause = Ui.primary(a, "Pause", () -> {
            if (!active()) return;
            if (s.timer.running) Timers.pause(a, s);
            else Timers.start(a, s);
            run();
        });
        Ui.add(controls, pause, 10);
        LinearLayout actions = Ui.row(a);
        Button add = Ui.button(a, "+1 min", () -> { Timers.adjust(a, s, 60_000L); run(); });
        add.setContentDescription("Add one minute");
        skip = Ui.button(a, "Skip", () -> { Timers.skip(a, s); run(); });
        skip.setContentDescription("Skip to the next stage");
        Button reset = Ui.button(a, "Reset", this::confirmReset);
        Ui.share(actions, add, 0);
        Ui.share(actions, skip, 6);
        Ui.share(actions, reset, 6);
        Ui.add(controls, actions, 6);
        awake = Forms.check(controls, "Keep screen on while running", false);
        awake.setOnCheckedChangeListener((v, checked) -> run());
        root.addView(new Board(a, dial, controls), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        setOnDismissListener(ignored -> {
            if (!a.isDestroyed() && !a.isFinishing()) refresh.run();
        });
    }

    private void confirmReset() {
        if (!active()) return;
        confirmation = new AlertDialog.Builder(activity).setTitle("Reset timer?")
            .setMessage("This stops the countdown and returns the timer to the beginning.")
            .setNegativeButton("Cancel", null).setPositiveButton("Reset", (d, which) -> {
                Timers.checkDue(activity, store);
                if (active()) Timers.reset(activity, signal);
                dismiss();
            }).show();
        Backdrop.style(confirmation);
    }

    private boolean active() {
        return store.signals.get(signal.id) == signal && signal.state == Signal.WAITING
            && signal.timer != null && (signal.timer.running || signal.timer.paused);
    }

    private static void text(TextView label, String value) {
        if (!value.contentEquals(label.getText())) label.setText(value);
        int visibility = value.isEmpty() ? View.GONE : View.VISIBLE;
        if (label.getVisibility() != visibility) label.setVisibility(visibility);
    }

    @Override public void run() {
        dial.removeCallbacks(this);
        if (!isShowing()) return;
        if (!active() || activity.isFinishing() || activity.isDestroyed()) {
            dismiss();
            return;
        }
        // MainActivity is showing the Timers tab, so another finished timer's
        // controls can be underneath this dialog instead of in an overlay.
        for (Signal item : store.signals.values()) {
            if (item.timer == null) continue;
            if (item.state == Signal.WAITING) ringing.remove(item.id);
            else if (!ringing.contains(item.id)) { dismiss(); return; }
        }
        TimerState t = signal.timer;
        long now = SystemClock.elapsedRealtime();
        boolean sequence = signal.snoozes == 0 && (t.custom() || t.rounds > 1);
        boolean more = sequence && t.hasNext();
        String detail = "";
        if (sequence && t.custom()) {
            detail = "Stage " + (t.step + 1) + " of " + t.stepCount();
            if (t.rounds > 1) detail += " · Round " + t.round + " of " + t.rounds;
        }
        if (more) detail += (detail.isEmpty() ? "" : "\n") + "Next · " + t.nextPhase();
        text(phase, sequence ? t.phase() : "");
        text(next, detail);
        text(total, sequence ? TimerState.format(t.totalRemaining(now)) + " total left" : "");
        text(pause, t.paused ? "Resume" : "Pause");
        skip.setVisibility(more ? View.VISIBLE : View.GONE);
        dial.setKeepScreenOn(awake.isChecked() && t.running);
        dial.update(now);
        long left = t.remaining(now);
        dial.postDelayed(this, t.running && left > 0 ? Math.min(500, (left - 1) % 1000 + 1) : 500);
    }

    @Override protected void onStop() {
        dial.removeCallbacks(this);
        dial.setKeepScreenOn(false);
        if (confirmation != null && confirmation.isShowing()) confirmation.dismiss();
        super.onStop();
    }

    /** The dial and buttons share a row in landscape. Large text can scroll. */
    private static final class Board extends ScrollView {
        private final LinearLayout body;
        private final View dial, controls;

        Board(Context c, View dial, View controls) {
            super(c);
            this.dial = dial;
            this.controls = controls;
            setFillViewport(true);
            body = Ui.column(c);
            body.setGravity(Gravity.CENTER);
            Ui.pad(body, 16, 12);
            body.addView(dial);
            body.addView(controls);
            addView(body);
        }

        @Override protected void onMeasure(int w, int h) {
            Context c = getContext();
            int width = Math.max(1, MeasureSpec.getSize(w) - Ui.dp(c, 32));
            int height = Math.max(1, MeasureSpec.getSize(h) - Ui.dp(c, 24));
            boolean wide = width > height && width >= Ui.dp(c, 520);
            body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            int gap = Ui.dp(c, 16);
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) controls.getLayoutParams();
            params.width = Math.min(wide ? (width - gap) / 2 : width, Ui.dp(c, 440));
            params.height = -2;
            params.setMarginStart(wide ? gap : 0);
            params.topMargin = wide ? 0 : gap;
            int available = height;
            if (!wide) {
                controls.measure(MeasureSpec.makeMeasureSpec(params.width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                available -= controls.getMeasuredHeight() + gap;
            }
            int side = Math.min(wide ? width - params.width - gap : width,
                Math.max(Ui.dp(c, 192), Math.min(Ui.dp(c, 480), available)));
            dial.getLayoutParams().width = dial.getLayoutParams().height = side;
            super.onMeasure(w, h);
        }
    }

    private static final class Dial extends FrameLayout {
        private final Signal signal;
        private final Runnable tick;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextView status, digits, end;
        private int accent;
        private long lastDeadline = -1;
        private long lastSecond = -1;

        Dial(Context c, Signal signal, Runnable tick) {
            super(c);
            this.signal = signal;
            this.tick = tick;
            setBackground(Ui.background(c, Ui.CARD, 256));
            setWillNotDraw(false);
            line.setStrokeCap(Paint.Cap.ROUND);
            LinearLayout labels = Ui.column(c);
            labels.setGravity(Gravity.CENTER);
            status = Ui.label(c, "", 14, Ui.MINT, true);
            digits = Ui.label(c, "", 64, Ui.TEXT, true);
            digits.setTextDirection(TEXT_DIRECTION_LTR);
            digits.setFontFeatureSettings("tnum");
            digits.setIncludeFontPadding(false);
            end = Ui.note(c, "");
            for (TextView label : new TextView[]{status, digits, end}) {
                label.setGravity(Gravity.CENTER);
                label.setSingleLine();
                Ui.add(labels, label, label == status ? 0 : 6);
            }
            addView(labels, new LayoutParams(-1, -2, Gravity.CENTER));
        }

        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            removeCallbacks(tick);
            if (visibility == VISIBLE) post(tick);
        }

        void update(long now) {
            TimerState t = signal.timer;
            int color = t.paused || t.resting ? Ui.AMBER : Ui.MINT;
            if (color != accent) {
                accent = color;
                status.setTextColor(color);
            }
            text(status, t.paused ? "Paused" : signal.snoozes > 0 ? "Snoozed" : t.resting ? "Rest" : "Running");
            long remaining = t.remaining(now);
            long seconds = (remaining + 999) / 1000;
            if (seconds != lastSecond) {
                lastSecond = seconds;
                digits.setText(TimerState.format(remaining));
            }
            if (lastDeadline != t.deadline) {
                lastDeadline = t.deadline;
                text(end, t.paused ? "Time left" : (t.hasNext() ? "Stage ends " : "Ends ") +
                    DateFormat.getTimeFormat(getContext()).format(new Date(t.deadline)));
            }
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            int size = MeasureSpec.getSize(w);
            fit(digits, size * .76f, size * .24f);
            fit(status, size * .6f, Math.min(size * .08f, Ui.dp(getContext(), 20)));
            fit(end, size * .6f, Math.min(size * .08f, Ui.dp(getContext(), 18)));
            super.onMeasure(w, h);
        }

        private void fit(TextView label, float width, float maxSize) {
            String sample = label.getText().toString();
            if (label == digits) sample = sample.replaceAll("[0-9]", "8");
            float measured = label.getPaint().measureText(sample);
            if (measured > 0) label.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                Math.min(maxSize, width * label.getTextSize() / measured));
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            TimerState timer = signal.timer;
            float center = getWidth() / 2f, stroke = center * .065f, radius = center - stroke;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(stroke);
            line.setColor(Ui.line());
            c.drawCircle(center, center, radius, line);
            long left = timer.remaining(SystemClock.elapsedRealtime());
            float sweep = Math.min(1f, left / (float)timer.span) * 360f;
            line.setColor(accent);
            float inset = center - radius;
            c.drawArc(inset, inset, center + radius, center + radius, -90, sweep, false, line);
            int save = c.save();
            c.rotate(sweep, center, center);
            line.setStyle(Paint.Style.FILL);
            c.drawCircle(center, inset, stroke * .84f, line);
            line.setColor(Ui.CARD);
            c.drawCircle(center, inset, stroke * .37f, line);
            c.restoreToCount(save);
            if (timer.running && left > 0) {
                // Long timers need fewer frames for the same visible motion.
                postInvalidateDelayed(Math.max(32L, Math.min(1000L, timer.span / (12 * getWidth()))));
            }
        }
    }
}
