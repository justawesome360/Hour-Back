package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A live view of saved countdowns. Only the visible digits and rings tick. */
final class TimerView {
    private final MainActivity a;
    private final Runnable refresh;
    private final Store store;
    private TrashBin.Entry deleted;
    private StopwatchView stopwatch;
    private Set<Signal> finished = new HashSet<>();

    TimerView(MainActivity a, Runnable refresh) {
        this.a = a;
        this.refresh = refresh;
        store = Store.get(a);
    }

    // While this tab is visible Android can deliver a finish alert inline.
    // Bring new alarms into view without stopping a concurrent stopwatch.
    void revealFinished() {
        Set<Signal> current = new HashSet<>();
        Signal first = null;
        for (Signal s : store.signals.values()) {
            if (s.timer == null || s.state == Signal.WAITING) continue;
            current.add(s);
            if (first == null && !finished.contains(s)) first = s;
        }
        finished = current;
        if (first != null) {
            if (stopwatch != null) stopwatch.close();
            a.revealTimer(first);
        }
    }

    void render(LinearLayout content, int opened, List<Runnable> meters, List<AlertPanel> alerts) {
        List<Signal> active = new ArrayList<>(), saved = new ArrayList<>(), fired = new ArrayList<>();
        List<Signal> pinned = new ArrayList<>();
        for (Signal s : store.signals.values()) {
            if (s.timer == null) continue;
            if (s.state != Signal.WAITING) fired.add(s);
            else if (Timers.ready(s)) (s.timerPinned ? pinned : saved).add(s);
            else active.add(s);
        }
        // Keep the card under the user's finger when pausing and resuming.
        for (List<Signal> group : java.util.Arrays.asList(fired, active, pinned, saved)) {
            Signal selected = store.signals.get(opened);
            if (group.remove(selected)) group.add(0, selected);
        }
        for (Signal s : fired) {
            AlertPanel panel = new AlertPanel(a, s, refresh, false);
            alerts.add(panel);
            Ui.add(content, panel.view, 10);
        }
        if (!Alerts.exactAllowed(a)) {
            LinearLayout help = Ui.card(a);
            Ui.add(help, Ui.heading(a, "Allow alarms and reminders"), 0);
            Ui.add(help, Ui.note(a, "Allow exact alarms to start or resume timers. Running timers pause if this access is lost."), 4);
            Ui.add(help, Ui.button(a, "Allow scheduling", a::requestExact), 8);
            Ui.add(content, help, 10);
        }
        if (deleted != null && deleted.expires(Trash.days(store)) > System.currentTimeMillis()) {
            TrashBin.Entry undo = deleted;
            Ui.add(content, Ui.button(a, "Undo delete · " + undo.title, () ->
                TrashPanel.restore(a, undo, true, () -> { deleted = null; refresh.run(); })), 6);
        }
        LinearLayout tools = Ui.row(a);
        Button watch = Ui.button(a, StopwatchView.summary(a), () ->
            stopwatch = StopwatchView.show(a, () -> { stopwatch = null; refresh.run(); }));
        Ui.leading(watch, R.drawable.hb_timer, Ui.MINT);
        Ui.share(tools, watch, 0);
        if (active.size() > 1) {
            Ui.share(tools, Ui.button(a, "Manage " + active.size() + " timers", () -> groupControls(active)), 6);
        }
        Ui.add(content, tools, 6);
        for (Signal s : active) card(content, s, meters);
        quickStart(content, active.isEmpty() && saved.isEmpty() && pinned.isEmpty() && fired.isEmpty());
        if (!pinned.isEmpty()) Ui.add(content, Ui.heading(a, "Pinned"), 16);
        for (Signal s : pinned) card(content, s, meters);
        if (!saved.isEmpty()) Ui.add(content, Ui.heading(a, "Saved timers"), 16);
        for (Signal s : saved) card(content, s, meters);
    }

    private void groupControls(List<Signal> active) {
        Panel panel = new Panel(a, "Active timers");
        List<Signal> running = new ArrayList<>(), paused = new ArrayList<>();
        for (Signal s : active) (s.timer.running ? running : paused).add(s);
        if (!running.isEmpty()) panel.button("Pause running timers (" + running.size() + ")", () -> {
            panel.close();
            for (Signal s : running) Timers.pause(a, s);
            refresh.run();
        });
        if (!paused.isEmpty()) panel.button("Resume paused timers (" + paused.size() + ")", () -> {
            panel.close();
            for (Signal s : paused) {
                if (!s.timer.paused) continue;
                Timers.start(a, s);
                if (s.timer.paused) break; // One permission prompt at a time.
            }
            refresh.run();
        });
        panel.heading("Open focus display");
        for (Signal s : active) panel.button(s.title, () -> {
            panel.close();
            TimerFocus.show(a, s, refresh);
        });
        panel.open();
    }

    private void quickStart(LinearLayout content, boolean empty) {
        LinearLayout card = Ui.card(a);
        LinearLayout header = Ui.row(a);
        TextView label = Ui.heading(a, "Quick start");
        Ui.share(header, label, 0);
        Button edit = Ui.button(a, "Customize", () -> TimerQuick.edit(a, refresh));
        edit.setEnabled(!store.allLocked());
        header.addView(edit);
        Ui.add(card, header, 0);
        if (empty) Ui.add(card, Ui.note(a, "Tap a time to start a countdown. You can run several at once."), 5);
        TimerQuick.buttons(card, !store.allLocked(), seconds -> {
            Timers.quickSeconds(a, seconds);
            refresh.run();
        });
        Ui.add(content, card, 12);
        if (empty) {
            LinearLayout intro = Ui.card(a);
            Ui.add(intro, Ui.heading(a, "Build a routine"), 0);
            Ui.add(intro, Ui.note(a, "Try a warm-up, a workout and a cool-down. Choose a length for each stage, then repeat the sequence or run it once."), 5);
            Button add = Ui.primary(a, "Create a custom timer", () -> TimerEditor.showRoutine(a, refresh));
            add.setEnabled(!store.allLocked());
            Ui.add(intro, add, 14);
            Ui.add(content, intro, 10);
        }
    }

    private void card(LinearLayout parent, Signal s, List<Runnable> meters) {
        TimerState t = s.timer;
        boolean ready = Timers.ready(s);
        LinearLayout card = Ui.card(a);
        LinearLayout header = Ui.row(a);
        Ui.share(header, Ui.heading(a, s.title), 0);
        int tint = t.paused || t.resting ? Ui.AMBER : Ui.MINT;
        if (!ready) header.addView(Ui.badge(a, t.paused ? "Paused" : s.snoozes > 0 ? "Snoozed"
            : t.resting ? "Rest" : "Running", tint));
        Ui.add(card, header, 0);
        LinearLayout row = Ui.row(a);
        Ring ring = new Ring(a, tint, t.paused);
        int side = Ui.dp(a, ready ? 54 : 72);
        row.addView(ring, new LinearLayout.LayoutParams(side, side));
        LinearLayout times = Ui.column(a);
        long length = ready ? t.totalDuration() : t.span;
        TextView digits = Ui.label(a, "", length >= 3600000 ? 24 : ready ? 26 : 32, tint, true);
        digits.setMaxLines(1);
        float maxSize = digits.getTextSize();
        digits.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) fitDigits(digits, maxSize);
        });
        digits.setFontFeatureSettings("tnum");
        if (!ready && t.custom() && s.snoozes == 0)
            Ui.add(times, Ui.label(a, t.phase(), 16, Ui.TEXT, true), 0);
        Ui.add(times, digits, 0);
        String info;
        if (ready) {
            info = t.custom() ? t.stepCount() + (t.stepCount() == 1 ? " stage" : " stages") : s.looping ? "Alarm" : "Chime";
            if (t.rounds > 1) info += " · " + t.rounds + " rounds";
        } else if (s.snoozes > 0) info = "Snooze remaining";
        else if (t.custom()) info = "Stage " + (t.step + 1) + " of " + t.stepCount()
            + (t.rounds > 1 ? " · Round " + t.round + "/" + t.rounds : "");
        else info = t.rounds > 1 ? t.phase() : t.paused ? "Remaining" : "";
        if (t.running && !t.hasNext()) info += (info.isEmpty() ? "" : " · ") + "Ends "
            + DateFormat.getTimeFormat(a).format(new Date(t.deadline));
        Ui.add(times, Ui.note(a, info), 2);
        Ui.share(row, times, 14);
        Ui.add(card, row, 9);
        TextView total = null;
        if (!ready) {
            row.setOnClickListener(v -> TimerFocus.show(a, s, refresh));
            if (t.hasNext()) {
                Ui.add(card, Ui.note(a, "Next · " + t.nextPhase()), 8);
                total = Ui.note(a, "");
                Ui.add(card, total, 2);
            }
        } else if (t.custom()) {
            StringBuilder sequence = new StringBuilder();
            for (int i = 0; i < Math.min(3, t.steps.size()); i++) {
                if (i > 0) sequence.append(" → ");
                sequence.append(t.steps.get(i).name);
            }
            if (t.steps.size() > 3) sequence.append(" +").append(t.steps.size() - 3);
            Ui.add(card, Ui.note(a, sequence.toString()), 8);
        } else if (t.rounds > 1) {
            Ui.add(card, Ui.note(a, TimerState.format(t.duration) + " each"
                + (t.rest > 0 ? " · " + TimerState.format(t.rest) + " rest" : "")), 8);
        }
        final TextView totalLeft = total;
        Runnable tick = () -> {
            long elapsed = SystemClock.elapsedRealtime();
            long remaining = ready ? t.totalDuration() : t.remaining(elapsed);
            String value = TimerState.format(remaining);
            if (!value.contentEquals(digits.getText())) digits.setText(value);
            if (totalLeft != null) {
                String text = TimerState.format(t.totalRemaining(elapsed)) + " total left";
                if (!text.contentEquals(totalLeft.getText())) totalLeft.setText(text);
            }
            ring.setRemaining(remaining, ready ? remaining : t.span);
        };
        tick.run();
        if (t.running) meters.add(tick);
        if (ready && t.finished > 0) Ui.add(card, Ui.note(a, "Completed " + t.finished + (t.finished == 1 ? " time" : " times")), 6);
        LinearLayout controls = Ui.row(a);
        Button main = Ui.primary(a, ready ? "Start" : t.paused ? "Resume" : "Pause", () -> {
            if (t.running) Timers.pause(a, s); else Timers.start(a, s);
            if (ready && t.running) a.revealTimer(s);
            refresh.run();
        });
        Ui.pad(main, 5, 9);
        Ui.share(controls, main, 0);
        if (ready) {
            Button edit = Ui.button(a, "Edit", () -> TimerEditor.show(a, s, refresh));
            edit.setEnabled(!store.allLocked());
            Ui.share(controls, edit, 6);
            Ui.share(controls, Ui.button(a, "More", () -> menu(s)), 6);
        } else {
            Button add = Ui.button(a, "+1 min", () -> { Timers.adjust(a, s, 60000L); refresh.run(); });
            Ui.pad(add, 3, 9);
            Ui.share(controls, add, 6);
            Ui.share(controls, t.hasNext() ? Ui.button(a, "Skip", () -> {
                Timers.skip(a, s);
                refresh.run();
            }) : Ui.button(a, "Reset", () -> reset(s, false)), 6);
        }
        Ui.add(card, controls, 12);
        if (!ready) {
            LinearLayout more = Ui.row(a);
            Ui.share(more, Ui.button(a, "Focus display", () -> TimerFocus.show(a, s, refresh)), 0);
            Ui.share(more, Ui.button(a, "Adjust time", () -> adjust(s)), 6);
            Ui.share(more, Ui.button(a, "More", () -> menu(s)), 6);
            Ui.add(card, more, 0);
        }
        Ui.add(parent, card, 10);
    }

    private void reset(Signal s, boolean restart) {
        String action = restart ? "Restart" : "Reset";
        long session = s.anchor;
        Backdrop.style(new AlertDialog.Builder(a).setTitle(action + " " + s.title + "?")
            .setMessage(restart ? "Start again from the beginning." : "Stop this countdown and keep its saved settings.")
            .setNegativeButton("Cancel", null).setPositiveButton(action, (d, which) -> {
                if (store.signals.get(s.id) != s || s.state != Signal.WAITING || s.anchor != session) return;
                if (restart) Timers.restart(a, s);
                else Timers.reset(a, s);
                refresh.run();
            }).show());
    }

    private void menu(Signal s) {
        Panel p = new Panel(a, s.title);
        TimerState t = s.timer;
        p.text(t.description() + (s.looping ? " · Alarm" : " · Chime"));
        if (!Timers.ready(s)) {
            p.button("Restart from beginning", () -> { p.close(); reset(s, true); });
            p.button("Reset to saved timer", () -> { p.close(); reset(s, false); });
        }
        p.edit(s.timerPinned ? "Unpin timer" : "Pin to top of saved timers", () -> {
            p.close();
            if (store.signals.get(s.id) != s) return;
            s.timerPinned = !s.timerPinned;
            store.saveSignals();
            refresh.run();
        });
        p.edit("Duplicate", () -> {
            p.close();
            if (store.signals.get(s.id) != s) return;
            Signal copy = s.copy();
            copy.timer.finished = 0;
            copy.timerPinned = false;
            copy.title = s.title + " · Copy";
            if (Timers.save(a, null, copy, false)) refresh.run();
        });
        p.edit("Move to Trash", () -> {
            p.close();
            if (store.signals.get(s.id) != s || s.state != Signal.WAITING) return;
            deleted = Alerts.trash(a, s);
            if (deleted != null) Toast.makeText(a, "Moved to Trash", Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        if (t.custom()) {
            p.heading("Stages");
            for (TimerState.Step stage : t.steps) p.text(TimerState.format(stage.duration) + " · " + stage.name);
        }
        p.open();
    }

    private void adjust(Signal s) {
        LinearLayout form = Ui.column(a);
        Ui.pad(form, 18, 8);
        Ui.add(form, Ui.note(a, "Change this countdown only. Subtracting time leaves at least one second."), 0);
        EditText minutes = Forms.field(form, "Minutes", "0", true);
        EditText seconds = Forms.field(form, "Seconds", "30", true);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Adjust time").setView(form)
            .setNeutralButton("Subtract", null).setNegativeButton("Cancel", null).setPositiveButton("Add", null).show();
        Backdrop.style(dialog);
        for (int direction : new int[]{-1, 1}) {
            dialog.getButton(direction > 0 ? AlertDialog.BUTTON_POSITIVE : AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener(v -> {
                    int m = Ui.number(minutes, 0, 5999), sec = Ui.number(seconds, 0, 59);
                    if (m < 0 || sec < 0) return;
                    if (m == 0 && sec == 0) { seconds.setError("Enter a time to add or subtract."); return; }
                    Timers.adjust(a, s, direction * (m * 60000L + sec * 1000L));
                    dialog.dismiss();
                    refresh.run();
                });
        }
    }

    static void fitDigits(TextView digits, float maxSize) {
        if (digits.getWidth() <= 0 || digits.length() == 0) return;
        // Reserve room for the widest changing digits, including on Android 6.
        String sample = digits.getText().toString().replaceAll("[0-9]", "8");
        float width = digits.getPaint().measureText(sample);
        if (width > 0) digits.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
            Math.min(maxSize, digits.getTextSize() * digits.getWidth() * .96f / width));
    }

    private static final class Ring extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int tint;
        private final Drawable icon;
        private float fraction;

        Ring(Context c, int tint, boolean paused) {
            super(c);
            this.tint = tint;
            icon = Ui.icon(c, paused ? R.drawable.hb_pause : R.drawable.hb_timer, tint, 24);
            paint.setStrokeWidth(Ui.dp(c, 4));
            paint.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setRemaining(long remaining, long span) {
            float value = Math.min(1f, remaining / (float)span);
            if (fraction != value) { fraction = value; invalidate(); }
        }

        @Override protected void onDraw(Canvas canvas) {
            float center = getWidth() / 2f, radius = center - paint.getStrokeWidth() / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.CARD);
            canvas.drawCircle(center, center, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Ui.line());
            canvas.drawCircle(center, center, radius, paint);
            paint.setColor(tint);
            canvas.drawArc(center - radius, center - radius, center + radius, center + radius, -90, 360 * fraction, false, paint);
            float offset = center - icon.getBounds().width() / 2f;
            canvas.translate(offset, offset);
            icon.draw(canvas);
        }
    }
}
