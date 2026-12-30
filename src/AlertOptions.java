package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import static com.justawesome360.comingsoon.Forms.*;

final class AlertOptions {
    private final Activity context;
    private final boolean alarm;
    private final Store store;
    private Spinner repeat, dependency, challenge;
    private EditText intervalHours;
    private CheckBox afterCompletion;
    private CheckBox escalate, followup, unlimited;
    private EditText interval, random, weekend, holidays, holiday, retries, minutes, tasks, limit,
        fade, vibration, phrase;
    private final ArrayList<Integer> dependencies = new ArrayList<>();
    private String app, qr;
    private final AlertSound selectedSound;
    private final AlertMedia.Editor media;
    final Advanced advanced;
    private final Section attachment;
    private Button chooseApp, scan;
    private CheckBox trashOnComplete;
    private final Signal initial;

    // Collapse the views in place so drafts and existing options survive a toggle.
    private static final class Section extends LinearLayout {
        private final String name;
        private final Button toggle;

        Section(LinearLayout parent, String name) {
            super(parent.getContext());
            this.name = name;
            setOrientation(VERTICAL);
            toggle = Ui.button(getContext(), name, () -> {
                expand(getVisibility() == GONE);
                if (getVisibility() == VISIBLE) Advanced.reveal(this);
            });
            expand(false);
            Ui.add(parent, toggle, 6);
            Ui.add(parent, this, 0);
        }

        void expand(boolean open) {
            setVisibility(open ? VISIBLE : GONE);
            toggle.setText(name);
            toggle.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
            Ui.arrow(toggle, open);
            toggle.setContentDescription(name + (open ? ", expanded" : ", collapsed"));
        }
    }

    private void reveal(View field) {
        Section section = field instanceof Section ? (Section) field
            : field.getParent() instanceof Section ? (Section) field.getParent() : null;
        if (section != null) {
            advanced.show();
            section.expand(true);
        }
        if (field instanceof EditText) field.requestFocus();
        Advanced.reveal(field);
    }

    void showConditions() {
        if (!alarm) reveal(chooseApp);
    }

    private void hint(LinearLayout box, String text) {
        Ui.add(box, Ui.label(context, text, 13, Ui.MUTED, false), 4);
    }

    private void pickApp(Button button) {
        Map<String, String> apps = Apps.selectable(context);
        ArrayList<String> labels = new ArrayList<>(apps.values());
        ArrayList<String> packages = new ArrayList<>(apps.keySet());
        labels.add(0, "No app condition");
        packages.add(0, "");
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("After using an app")
            .setItems(labels.toArray(new String[0]), (d, which) -> {
                app = packages.get(which);
                button.setText(which == 0 ? "Choose an app" : labels.get(which));
            }).setNegativeButton("Cancel", null).show();
        Backdrop.style(dialog);
    }

    private boolean cycle(int parentId) {
        for (int count = 0; parentId != 0; count++) {
            if (parentId == initial.id || count > store.signals.size()) return true;
            Signal parent = store.signals.get(parentId);
            if (parent == null) break;
            parentId = parent.dependency;
        }
        return false;
    }

    AlertOptions(Activity context, LinearLayout form, LinearLayout repeatGroup, Signal current, boolean alarm) {
        this.context = context;
        this.alarm = alarm;
        store = Store.get(context);
        initial = current == null ? new Signal() : current;
        Signal s = initial;
        int repeatMode = AlertSchedule.editorMode(s);
        repeat = spinner(repeatGroup, "Repeat", AlertSchedule.MODES, repeatMode);
        LinearLayout minuteFields = Ui.column(context);
        interval = field(minuteFields, "Minutes between repeats", repeatMode == AlertSchedule.CUSTOM
            ? String.valueOf(s.interval) : "1", true);
        Ui.add(repeatGroup, minuteFields, 0);
        LinearLayout hourFields = Ui.column(context);
        intervalHours = field(hourFields, "Hours between repeats", repeatMode == AlertSchedule.HOURS
            ? String.valueOf(s.interval / 60) : "1", true);
        Ui.add(repeatGroup, hourFields, 0);
        LinearLayout timing = Ui.column(context);
        if (!alarm) {
            afterCompletion = check(timing, "Repeat after completion", s.afterCompletion);
            hint(timing, "Start the interval when you confirm completion. Leave this off to keep the original schedule.");
            Ui.add(repeatGroup, timing, 0);
        }
        repeat.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                minuteFields.setVisibility(index == AlertSchedule.CUSTOM ? View.VISIBLE : View.GONE);
                hourFields.setVisibility(index == AlertSchedule.HOURS ? View.VISIBLE : View.GONE);
                timing.setVisibility(index >= AlertSchedule.CUSTOM ? View.VISIBLE : View.GONE);
            }
        });
        selectedSound = new AlertSound(context, new Section(form, "Sound selection"), s, alarm);
        advanced = new Advanced(form, alarm
            ? "Snooze limits, pictures, video, vibration and dismissal challenges"
            : "Conditions, checklists, snooze limits, pictures and video");
        LinearLayout schedule = new Section(advanced.body, "Timing and exceptions");
        random = field(schedule, "Random window after each time in minutes", "" + s.randomMinutes, true);
        hint(schedule, "For a random time from 9 to 10, choose 9:00 and enter 60. Use 0 for an exact time.");
        weekend = field(schedule, "Weekend time", s.weekend, false);
        holidays = field(schedule, "Holiday dates · MM-DD, MM-DD", s.holidays, false);
        holiday = field(schedule, "Holiday time", s.holiday, false);
        hint(schedule, "Enter 24-hour times like 08:30, type skip, or leave blank. Holidays repeat yearly and take priority. Exceptions apply to calendar schedules only.");

        LinearLayout behavior = new Section(advanced.body, alarm ? "Snooze and wake-up check" : "Repeats and snoozing");
        unlimited = check(behavior, "Unlimited snoozes", s.maxSnoozes < 0);
        limit = field(behavior, "Snoozes per occurrence · 0 disables", "" + Math.max(0, s.maxSnoozes), true);
        limit.setEnabled(!unlimited.isChecked());
        unlimited.setOnCheckedChangeListener((v, value) -> limit.setEnabled(!value));
        trashOnComplete = check(behavior, "Move to Trash after completion", s.trashOnComplete);
        hint(behavior, "Leave off to keep finished items in Completed. Repeating alerts keep their next scheduled time.");
        if (alarm) {
            followup = check(behavior, "Check I’m awake 10 minutes after completion", s.followup);
        } else {
            retries = field(behavior, "Repeat until completed · minutes, 0 for off", "" + s.retryMinutes, true);
            escalate = check(behavior, "Escalate from notification to popup to ringing", s.escalating);
            hint(behavior, "Each step uses the retry interval above. Escalation plays the selected sound once at first, then repeats it at the ringing stage.");
            LinearLayout conditions = new Section(advanced.body, "Conditions and checklist");
            hint(conditions, "After the scheduled time, wait for these conditions. App triggers need the Hour Back app limiter accessibility service.");
            app = s.app;
            chooseApp = Ui.button(context, app.isEmpty() ? "Choose an app" : app, () -> pickApp(chooseApp));
            Ui.add(conditions, chooseApp, 5);
            minutes = field(conditions, "Minutes in app · 0 for when opened", "" + s.usageMinutes, true);
            ArrayList<String> names = new ArrayList<>();
            names.add("No prerequisite");
            dependencies.add(0);
            for (Signal other : store.signals.values()) {
                if (other.alarm || other.test || cycle(other.id)) continue;
                dependencies.add(other.id);
                names.add(other.title);
            }
            dependency = spinner(conditions, "Wait for one completion of", names.toArray(new String[0]),
                Math.max(0, dependencies.indexOf(s.dependency)));
            tasks = field(conditions, "Checklist · one item per line", s.checklist, false);
            tasks.setSingleLine(false);
            tasks.setMinLines(2);
            tasks.setMaxLines(6);
        }
        attachment = new Section(advanced.body, "Picture or video");
        media = new AlertMedia.Editor(context, attachment, s);
        if (alarm) {
            LinearLayout audio = new Section(advanced.body, "Volume and vibration");
            fade = field(audio, "Gradual volume increase · seconds, 0 for off", "" + s.fadeSeconds, true);
            vibration = field(audio, "Vibration pattern · milliseconds", s.vibration, false);
            hint(audio, "Use 300,200,300 for two pulses and a pause. Each value can be 20–5000 ms. Leave blank for none.");
            LinearLayout dismiss = new Section(advanced.body, "Dismissal challenge");
            challenge = spinner(dismiss, "Before completion", new String[]{"None", "Solve an addition problem",
                "Type a phrase", "Scan a QR code"}, s.challenge);
            phrase = field(dismiss, "Phrase to type", s.challenge == Signal.TYPE ? s.answer : "I am awake", false);
            qr = s.challenge == Signal.QR ? s.answer : "";
            scan = Ui.button(context, qr.isEmpty() ? "Set QR code" : "Replace QR code", () -> {});
            scan.setOnClickListener(v -> AlertSetupActivity.launch(context, true, value -> {
                qr = value;
                scan.setText("Replace QR code");
            }));
            Ui.add(dismiss, scan, 4);
            hint(dismiss, "QR requires an installed ZXing-compatible scanner. Unlock your phone to scan. Emergency unlock still works.");
        }
    }

    boolean escalates() { return !alarm && escalate.isChecked(); }

    private boolean error(View field, String message) {
        reveal(field);
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        return false;
    }

    boolean apply(Signal s, long now, boolean immediate) {
        int mode = repeat.getSelectedItemPosition();
        s.repeat = mode == AlertSchedule.HOURS ? AlertSchedule.CUSTOM : mode;
        s.interval = mode == AlertSchedule.HOURS ? Ui.number(intervalHours, 1, 8760) * 60
            : mode == AlertSchedule.CUSTOM ? Ui.number(interval, 1, 525600) : initial.interval;
        s.afterCompletion = !alarm && s.repeat == AlertSchedule.CUSTOM && afterCompletion.isChecked();
        s.trashOnComplete = trashOnComplete.isChecked();
        s.randomMinutes = Ui.number(random, 0, 10080);
        if (s.interval < 1) return error(mode == AlertSchedule.HOURS ? intervalHours : interval,
            "Choose a valid repeat interval.");
        if (s.randomMinutes < 0) return error(random, "Choose a random window from 0 to 10080 minutes.");
        if (s.repeat == AlertSchedule.CUSTOM && s.randomMinutes >= s.interval
            || s.repeat == 1 && s.randomMinutes >= 1440) {
            return error(random, "Use a random window shorter than the interval.");
        }
        s.weekend = weekend.getText().toString().trim().toLowerCase(Locale.ROOT);
        s.holidays = holidays.getText().toString().replace(" ", "");
        s.holiday = holiday.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (!AlertSchedule.validClock(s.weekend)) return error(weekend, "Use HH:mm or skip.");
        if (!AlertSchedule.validClock(s.holiday)) return error(holiday, "Use HH:mm or skip.");
        if (!AlertSchedule.validHolidays(s.holidays)) return error(holidays, "Use MM-DD holiday dates.");
        if (s.repeat == AlertSchedule.CUSTOM && (!s.weekend.isEmpty() || !s.holiday.isEmpty())) {
            return error(s.weekend.isEmpty() ? holiday : weekend,
                "Clear weekend and holiday times for minute or hour repeats.");
        }
        s.maxSnoozes = unlimited.isChecked() ? -1 : Ui.number(limit, 0, 100);
        if (!unlimited.isChecked() && s.maxSnoozes < 0) return error(limit, "Choose 0–100 snoozes.");
        if (alarm) {
            s.fadeSeconds = Ui.number(fade, 0, 600);
            s.vibration = vibration.getText().toString().replace(" ", "");
            s.followup = followup.isChecked();
            if (s.fadeSeconds < 0) return error(fade, "Choose a fade between 0 and 600 seconds.");
            if (!s.vibration.isEmpty() && AlertSchedule.pattern(s.vibration) == null) {
                return error(vibration, "Enter alternating pulses and pauses, ending with a pulse. Use up to 15 values.");
            }
            s.challenge = challenge.getSelectedItemPosition();
            if (s.challenge == Signal.TYPE) {
                s.answer = phrase.getText().toString().trim();
                if (s.answer.isEmpty()) return error(phrase, "Enter a phrase to type.");
            } else if (s.challenge == Signal.QR) {
                s.answer = qr;
                if (qr.isEmpty() || !AlertSetupActivity.scannerAvailable(context)) {
                    return error(scan, "Set a code with an installed ZXing-compatible QR scanner.");
                }
            }
        } else {
            s.retryMinutes = Ui.number(retries, 0, 10080);
            s.escalating = escalates();
            if (s.retryMinutes < 0 || s.escalating && s.retryMinutes == 0) {
                return error(retries, "Choose 1–10080 minutes between escalation steps.");
            }
            s.app = app;
            s.usageMinutes = app.isEmpty() ? 0 : Ui.number(minutes, 0, 10080);
            if (s.usageMinutes < 0) return error(minutes, "Check the app usage minutes.");
            s.dependency = dependencies.get(dependency.getSelectedItemPosition());
            if (s.dependency != 0 && (!store.signals.containsKey(s.dependency) || cycle(s.dependency))) {
                return error(dependency, "Choose an available prerequisite.");
            }
            StringBuilder list = new StringBuilder();
            for (String line : tasks.getText().toString().split("\\n")) {
                if (line.trim().isEmpty()) continue;
                if (list.length() > 0) list.append('\n');
                list.append(line.trim());
            }
            s.checklist = list.toString();
            if (s.tasks().length > 100) return error(tasks, "Use up to 100 checklist items.");
        }
        if (!alarm && immediate && !s.conditional()) return error(chooseApp, "Choose an app or prerequisite in Conditions and checklist.");
        // Keep the existing occurrence and original calendar anchor on unrelated edits.
        // In particular, editing a title in February must not turn the 31st into the 28th.
        boolean sameTime = s.dueAt / Limiter.MINUTE == AlertSchedule.editorTime(initial) / Limiter.MINUTE
            || (immediate && initial.conditional() && initial.dueAt <= now);
        if (initial.id != 0 && sameTime && s.repeat == initial.repeat && s.interval == initial.interval
            && s.randomMinutes == initial.randomMinutes && s.weekend.equals(initial.weekend)
            && s.holidays.equals(initial.holidays) && s.holiday.equals(initial.holiday)
            && s.app.equals(initial.app) && s.usageMinutes == initial.usageMinutes
            && s.dependency == initial.dependency) {
            s.dueAt = initial.dueAt;
            s.anchor = initial.anchor;
            s.occurrence = initial.occurrence;
            s.snoozes = initial.snoozes;
            s.usageMillis = initial.usageMillis;
            if (s.checklist.equals(initial.checklist)) s.checked.addAll(initial.checked);
            return applyMedia(s);
        }
        s.anchor = s.dueAt;
        if (!AlertSchedule.next(s, immediate ? now - 1 : now, true)) {
            return error(weekend, "No upcoming time matches these exceptions.");
        }
        return applyMedia(s);
    }

    void close() {
        selectedSound.releaseUnused(store);
        media.releaseUnused(store);
    }

    private boolean applyMedia(Signal s) {
        if (!media.apply(s)) {
            reveal(attachment);
            return false;
        }
        selectedSound.apply(s);
        return true;
    }
}
