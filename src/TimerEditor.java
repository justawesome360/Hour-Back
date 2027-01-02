package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

/** Edit a reusable countdown without changing a timer until Save or Start succeeds. */
final class TimerEditor {
    private final MainActivity activity;
    private final Store store;
    private final Signal current;
    private final Runnable changed;
    private final DurationFields duration, rest;
    private final TimerStepsEditor stages;
    private final EditText name, rounds, snooze, limit, confirm, fade, vibration;
    private final CheckBox custom, repeat, cue, progress, notification, popup, lockScreen, wake, unlimited;
    private final Spinner sound;
    private final AlertSound selectedSound;
    private final AlertMedia.Editor media;
    private final Advanced advanced;
    private final AlertDialog dialog;

    static void show(MainActivity a, Signal current, Runnable changed) {
        new TimerEditor(a, current, changed);
    }

    static void showRoutine(MainActivity a, Runnable changed) {
        TimerEditor editor = new TimerEditor(a, null, changed);
        editor.custom.setChecked(true);
    }

    private TimerEditor(MainActivity a, Signal current, Runnable changed) {
        activity = a;
        store = Store.get(a);
        this.current = current;
        this.changed = changed;
        Signal initial = current == null ? new Signal() : current;
        TimerState t = initial.timer;
        LinearLayout form = Ui.column(a);
        int gap = Ui.dp(a, 16);
        form.setPadding(gap, 0, gap, gap);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(form);
        custom = Forms.check(form, "Use custom stages", t != null && t.custom());
        LinearLayout single = Ui.column(a);
        Ui.add(form, single, 0);
        duration = new DurationFields(single, t == null ? 300000L : t.duration, "");
        TimerQuick.buttons(single, true, seconds -> duration.set(seconds * 1000L));
        stages = new TimerStepsEditor(form, t);
        name = Forms.field(form, "Name", initial.title, false);
        name.setHint("e.g. Tea, stretching, study");
        repeat = Forms.check(form, "Repeat rounds", t != null && t.rounds > 1);
        LinearLayout intervals = Ui.column(a);
        Ui.add(form, intervals, 0);
        rounds = Forms.field(intervals, "Rounds", String.valueOf(t == null ? 2 : Math.max(2, t.rounds)), true);
        LinearLayout breaks = Ui.column(a);
        Ui.add(intervals, breaks, 0);
        Ui.add(breaks, Ui.heading(a, "Rest between rounds"), 10);
        Ui.add(breaks, Ui.note(a, "Rounds start automatically. Leave the rest at zero for back-to-back rounds."), 4);
        rest = new DurationFields(breaks, t == null ? 0 : t.rest, "Rest ");
        cue = Forms.check(form, "Chime between stages", t == null || t.cue);
        TextView total = Ui.label(a, "", 15, Ui.MINT, true);
        Ui.add(form, total, 6);
        Runnable summary = () -> {
            boolean sequence = custom.isChecked(), repeats = repeat.isChecked();
            single.setVisibility(sequence ? View.GONE : View.VISIBLE);
            stages.body.setVisibility(sequence ? View.VISIBLE : View.GONE);
            intervals.setVisibility(repeats ? View.VISIBLE : View.GONE);
            breaks.setVisibility(sequence ? View.GONE : View.VISIBLE);
            cue.setVisibility(sequence || repeats ? View.VISIBLE : View.GONE);
            total.setVisibility(sequence || repeats ? View.VISIBLE : View.GONE);
            long length = sequence ? stages.duration() : duration.read(false);
            int n = repeats ? number(rounds, 1, TimerState.MAX_ROUNDS, false) : 1;
            long pause = !sequence && n > 1 ? rest.read(false) : 0;
            total.setText(length <= 0 || pause < 0 || n < 1 ? "" : "Total time · "
                + TimerState.format(length * n + pause * (n - 1)));
        };
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { summary.run(); }
        };
        duration.watch(watcher);
        rest.watch(watcher);
        rounds.addTextChangedListener(watcher);
        stages.onChange(summary);
        summary.run();
        custom.setOnCheckedChangeListener((v, enabled) -> {
            if (enabled) stages.initialize(duration.read(false), current == null);
            summary.run();
            if (enabled) Advanced.reveal(stages.body);
        });
        repeat.setOnCheckedChangeListener((v, enabled) -> {
            summary.run();
            if (enabled) Advanced.reveal(rounds);
        });
        progress = Forms.check(form, "Show countdown notification", t == null || t.progress);

        Ui.add(form, Ui.heading(a, "When time is up"), 12);
        sound = Forms.spinner(form, "Sound", new String[]{"Single chime", "Ring until stopped"},
            current == null || initial.looping ? 1 : 0);
        notification = Forms.check(form, "Notification", initial.notification);
        popup = Forms.check(form, "Popup over other apps", initial.popup);
        advanced = new Advanced(form, "Sounds, vibration, snooze, lock screen and attachments");
        LinearLayout more = advanced.body;
        Ui.add(more, Ui.heading(a, "Alert sound"), 8);
        selectedSound = new AlertSound(a, more, initial.sound, "Default chime or system alarm");
        Ui.add(more, Ui.note(a, "Fade and vibration apply when you choose Ring until stopped."), 8);
        fade = Forms.field(more, "Fade in · seconds, 0 for off", String.valueOf(initial.fadeSeconds), true);
        vibration = Forms.field(more, "Vibration pattern · milliseconds", initial.vibration, false);
        vibration.setHint("300,200,300");
        Ui.add(more, Ui.note(a, "Alternate pulses and pauses from 20 to 5000 ms. Leave blank for none."), 4);

        Ui.add(more, Ui.heading(a, "Snooze and stop"), 16);
        snooze = Forms.field(more, "Default snooze minutes", String.valueOf(initial.snoozeMinutes), true);
        unlimited = Forms.check(more, "Unlimited snoozes", initial.maxSnoozes < 0);
        limit = Forms.field(more, "Snoozes per timer · 0 disables", String.valueOf(Math.max(0, initial.maxSnoozes)), true);
        limit.setEnabled(!unlimited.isChecked());
        unlimited.setOnCheckedChangeListener((v, value) -> limit.setEnabled(!value));
        confirm = Forms.field(more, "Completion countdown seconds", current == null ? "0" :
            String.valueOf(initial.confirmSeconds), true);
        Ui.add(more, Ui.note(a, "Use zero to stop immediately, or add a delay before confirming."), 4);

        Ui.add(more, Ui.heading(a, "Display"), 16);
        lockScreen = Forms.check(more, "Show on lock screen", store.showAllOnLockScreen || initial.showOnLockScreen);
        wake = Forms.check(more, "Wake screen", store.wakeForAll || initial.wakeScreen);
        lockScreen.setEnabled(!store.showAllOnLockScreen);
        wake.setEnabled(!store.wakeForAll);
        if (store.showAllOnLockScreen || store.wakeForAll) {
            Ui.add(more, Ui.note(a, "Global lock-screen options are controlled in Settings."), 4);
        }
        media = new AlertMedia.Editor(a, more, initial);

        Ui.add(form, Ui.note(a, "Save keeps this timer ready for later. Start saves it and begins the countdown."), 10);
        dialog = new AlertDialog.Builder(a).setTitle(current == null ? "New timer" : "Edit timer")
            .setView(scroll).setNeutralButton("Save", null).setNegativeButton("Cancel", null)
            .setPositiveButton("Start", null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.setOnDismissListener(d -> {
            selectedSound.releaseUnused(store);
            media.releaseUnused(store);
        });
        dialog.show();
        Backdrop.style(dialog);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> save(false));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save(true));
    }

    private void save(boolean startNow) {
        boolean sequence = custom.isChecked();
        long length = sequence ? stages.duration() : duration.read(true);
        if (length < 0) return;
        if (length == 0) {
            duration.seconds.setError("Set a duration of at least one second.");
            duration.seconds.requestFocus();
            Advanced.reveal(duration.seconds);
            return;
        }
        int count = repeat.isChecked() ? number(rounds, 1, TimerState.MAX_ROUNDS, true) : 1;
        if (count < 1) return;
        long pause = !sequence && count > 1 ? rest.read(true) : 0;
        if (pause < 0) return;
        if (!notification.isChecked() && !popup.isChecked()) {
            Toast.makeText(activity, "Choose a notification, a popup or both.", Toast.LENGTH_LONG).show();
            Advanced.reveal(notification);
            return;
        }
        Signal draft = new Signal();
        draft.alarm = true;
        draft.timer = sequence ? stages.build(count) : new TimerState(length, count, pause);
        draft.timer.progress = progress.isChecked();
        draft.timer.cue = cue.isChecked();
        draft.title = name.getText().toString().trim();
        if (draft.title.isEmpty()) draft.title = sequence ? "Routine" : "Timer";
        draft.looping = sound.getSelectedItemPosition() == 1;
        draft.popup = popup.isChecked();
        draft.notification = notification.isChecked();
        draft.showOnLockScreen = store.showAllOnLockScreen ? current != null && current.showOnLockScreen : lockScreen.isChecked();
        draft.wakeScreen = store.wakeForAll ? current != null && current.wakeScreen : wake.isChecked();
        draft.fadeSeconds = advancedNumber(fade, 0, 600);
        if (draft.fadeSeconds < 0) return;
        draft.vibration = vibration.getText().toString().replace(" ", "");
        if (!draft.vibration.isEmpty() && AlertSchedule.pattern(draft.vibration) == null) {
            advanced.show();
            vibration.setError("End with a pulse. Use up to 15 values, such as 300,200,300.");
            vibration.requestFocus();
            Advanced.reveal(vibration);
            return;
        }
        draft.snoozeMinutes = advancedNumber(snooze, 1, 10080);
        if (draft.snoozeMinutes < 1) return;
        if (!unlimited.isChecked()) {
            draft.maxSnoozes = advancedNumber(limit, 0, 100);
            if (draft.maxSnoozes < 0) return;
        }
        draft.confirmSeconds = advancedNumber(confirm, 0, 600);
        if (draft.confirmSeconds < 0) return;
        selectedSound.apply(draft);
        if (!media.apply(draft)) {
            advanced.show();
            Advanced.reveal(wake);
            return;
        }
        if (Timers.save(activity, current, draft, startNow)) {
            dialog.dismiss();
            changed.run();
        }
    }

    private int advancedNumber(EditText field, int min, int max) {
        if (number(field, min, max, false) < 0) advanced.show();
        return number(field, min, max, true);
    }

    private static int number(EditText field, int min, int max, boolean report) {
        if (report) return Ui.number(field, min, max);
        try {
            int n = Integer.parseInt(field.getText().toString());
            return n >= min && n <= max ? n : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static final class DurationFields {
        final EditText hours, minutes, seconds;

        DurationFields(LinearLayout form, long time, String prefix) {
            LinearLayout labels = Ui.row(form.getContext());
            LinearLayout values = Ui.row(form.getContext());
            hours = part(labels, values, prefix + "Hours");
            minutes = part(labels, values, prefix + "Minutes");
            seconds = part(labels, values, prefix + "Seconds");
            Ui.add(form, labels, 10);
            Ui.add(form, values, 4);
            set(time);
        }

        private static EditText part(LinearLayout labels, LinearLayout values, String name) {
            Context c = labels.getContext();
            int gap = values.getChildCount() == 0 ? 0 : 6;
            TextView label = Ui.note(c, name.substring(name.lastIndexOf(' ') + 1));
            label.setGravity(Gravity.CENTER);
            Ui.share(labels, label, gap);
            EditText field = Ui.field(c, "", true);
            field.setGravity(Gravity.CENTER);
            field.setContentDescription(name);
            field.setHint("00");
            Ui.textStyle(field, 23, true);
            Ui.pad(field, 3, 9);
            Ui.share(values, field, gap);
            return field;
        }

        private static String digits(long n) { return n < 10 ? "0" + n : String.valueOf(n); }

        void set(long ms) {
            hours.setText(digits(ms / 3600000));
            minutes.setText(digits(ms / 60000 % 60));
            seconds.setText(digits(ms / 1000 % 60));
        }

        void watch(TextWatcher watcher) {
            hours.addTextChangedListener(watcher);
            minutes.addTextChangedListener(watcher);
            seconds.addTextChangedListener(watcher);
        }

        private int value(EditText part, int max, boolean report) {
            return part.length() == 0 ? 0 : number(part, 0, max, report);
        }

        long read(boolean report) {
            int h = value(hours, 99, report);
            if (h < 0) return -1;
            int m = value(minutes, 59, report);
            if (m < 0) return -1;
            int s = value(seconds, 59, report);
            return s < 0 ? -1 : ((h * 60 + m) * 60 + s) * 1000L;
        }
    }
}
