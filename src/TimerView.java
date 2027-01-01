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
import java.util.List;

/** A live view of saved countdowns. Only the visible digits and rings tick. */
final class TimerView {
    private final MainActivity a;
    private final Runnable refresh;
    private final Store store;
    private TrashBin.Entry deleted;

    TimerView(MainActivity a, Runnable refresh) {
        this.a = a;
        this.refresh = refresh;
        store = Store.get(a);
    }

    void render(LinearLayout content, int opened, List<Runnable> meters, List<AlertPanel> alerts) {
        List<Signal> active = new ArrayList<>(), saved = new ArrayList<>(), fired = new ArrayList<>();
        for (Signal s : store.signals.values()) {
            if (s.timer == null) continue;
            if (s.state != Signal.WAITING) fired.add(s);
            else if (Timers.ready(s)) saved.add(s);
            else active.add(s);
        }
        // Keep the card under the user's finger when pausing and resuming.
        for (List<Signal> group : java.util.Arrays.asList(fired, active, saved)) {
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
        for (Signal s : active) card(content, s, meters);
        quickStart(content, active.isEmpty() && saved.isEmpty() && fired.isEmpty());
        if (!saved.isEmpty()) Ui.add(content, Ui.heading(a, "Saved timers"), 16);
        for (Signal s : saved) card(content, s, meters);
    }

    private void quickStart(LinearLayout content, boolean empty) {
        LinearLayout card = Ui.card(a);
        TextView label = Ui.heading(a, "Quick start");
        Ui.leading(label, R.drawable.hb_timer, Ui.MINT);
        Ui.add(card, label, 0);
        if (empty) Ui.add(card, Ui.note(a, "Tap a time to start a countdown. You can run several at once."), 5);
        LinearLayout row = Ui.row(a);
        for (int minutes : new int[]{1, 5, 10, 25}) {
            Button b = Ui.button(a, minutes + " min", () -> { Timers.quick(a, minutes); refresh.run(); });
            Ui.pad(b, 3, 7);
            b.setEnabled(!store.allLocked());
            Ui.share(row, b, minutes == 1 ? 0 : 5);
        }
        Ui.add(card, row, 9);
        Ui.add(content, card, 12);
        if (empty) {
            LinearLayout intro = Ui.card(a);
            Ui.add(intro, Ui.heading(a, "Make it your own"), 0);
            Ui.add(intro, Ui.note(a, "Name a timer, choose its sound or build a series of timed rounds with rests in between."), 5);
            Button add = Ui.primary(a, "Create a custom timer", () -> TimerEditor.show(a, null, refresh));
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
        TextView digits = Ui.label(a, "", ready ? 26 : 32, tint, true);
        digits.setFontFeatureSettings("tnum");
        Ui.add(times, digits, 0);
        String phase = t.rounds == 1 ? "" : ready ? t.rounds + " rounds" : s.snoozes > 0 ? "Snoozed"
            : (t.resting ? "Rest after " : "Round ") + t.round + " of " + t.rounds;
        String info = t.running ? "Ends " + DateFormat.getTimeFormat(a).format(new Date(t.deadline))
            : t.paused ? "Remaining" : t.rounds > 1 && t.rest > 0 ? TimerState.format(t.rest) + " rest"
            : s.looping ? "Alarm" : "Chime";
        Ui.add(times, Ui.note(a, phase.isEmpty() ? info : phase + " · " + info), 2);
        Ui.share(row, times, 14);
        Ui.add(card, row, 9);
        Runnable tick = () -> {
            long remaining = t.remaining(SystemClock.elapsedRealtime());
            String value = TimerState.format(remaining);
            if (!value.contentEquals(digits.getText())) digits.setText(value);
            ring.setRemaining(remaining, t.span);
        };
        tick.run();
        if (t.running) meters.add(tick);
        if (ready && t.finished > 0) Ui.add(card, Ui.note(a, "Completed " + t.finished + (t.finished == 1 ? " time" : " times")), 6);
        LinearLayout controls = Ui.row(a);
        Button main = Ui.primary(a, ready ? "Start" : t.paused ? "Resume" : "Pause", () -> {
            if (t.running) Timers.pause(a, s); else Timers.start(a, s);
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
            Ui.share(controls, Ui.button(a, "Reset", () -> {
                if (store.signals.get(s.id) == s && s.state == Signal.WAITING) Timers.reset(a, s);
                refresh.run();
            }), 6);
        }
        Ui.add(card, controls, 12);
        if (!ready) {
            LinearLayout more = Ui.row(a);
            Ui.share(more, Ui.button(a, "Adjust time", () -> adjust(s)), 0);
            Ui.share(more, Ui.button(a, "More", () -> menu(s)), 6);
            Ui.add(card, more, 0);
        }
        Ui.add(parent, card, 10);
    }

    private void menu(Signal s) {
        Panel p = new Panel(a, s.title);
        TimerState t = s.timer;
        p.text(TimerState.format(t.duration) + (t.rounds > 1 ? " × " + t.rounds + " rounds" : "")
            + (t.rest > 0 ? " · " + TimerState.format(t.rest) + " rest" : "")
            + (s.looping ? " · Alarm" : " · Chime"));
        if (!Timers.ready(s)) p.text("Reset to edit the saved timer. Adjust time changes only the current countdown.");
        p.edit("Duplicate", () -> {
            p.close();
            if (store.signals.get(s.id) != s) return;
            Signal copy = s.copy();
            copy.timer.finished = 0;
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
