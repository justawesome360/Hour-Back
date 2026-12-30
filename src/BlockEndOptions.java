package com.justawesome360.comingsoon;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

/** Per-limiter defaults. A popup override never changes the values shown here. */
final class BlockEndOptions {
    private static final int SINGLE = 0, COUNT = 1, REPEAT = 2, TIMED = 3, ONCE = 4;
    private final MainActivity activity;
    private final CheckBox enabled, onLock, wake, hold;
    private final Spinner sound, display;
    private final EditText seconds, count, dismiss;
    private final Button test;
    private final BlockSound preview;
    private final AlertSound selection;
    private final String original, pending;
    private boolean playing;

    BlockEndOptions(MainActivity a, LinearLayout form, Limiter current, Runnable requestExact) {
        activity = a;
        preview = new BlockSound(a);
        Limiter rule = current == null ? new Limiter() : current;
        original = rule.endSound;
        pending = LimitOptions.pendingSound(rule);
        int initial = rule.endMode == Limiter.END_ALARM ? (rule.endPlays == 1 ? ONCE : TIMED)
            : rule.endMode == Limiter.END_REPEAT ? (rule.endPlays > 0 ? COUNT : REPEAT) : SINGLE;
        enabled = Forms.check(form, "Notify when this block is done", rule.endMode != Limiter.END_OFF);
        LinearLayout options = Ui.column(a);
        int pad = Ui.dp(a, 12);
        options.setPadding(pad, 0, pad, 0);
        Ui.add(form, options, 0);
        sound = Forms.spinner(options, "Sound at the end", new String[]{
            "Single chime", "Chime a set number of times", "Chime every second",
            "Alarm for a set duration", "Alarm · play the whole file once"
        }, initial);
        LinearLayout timed = Ui.column(a), counted = Ui.column(a);
        Ui.add(options, timed, 0);
        Ui.add(options, counted, 0);
        seconds = Forms.field(timed, "Sound duration in seconds (1–60)", "" + rule.endSeconds, true);
        count = Forms.field(counted, "Number of chimes (1–9,999)", "" + (initial == COUNT ? rule.endPlays : 3), true);
        hint(counted, "Each chime finishes before the next one starts. Short chimes start a second apart.");
        selection = new AlertSound(a, options, original, "Use the phone’s default chime or alarm");
        test = Ui.button(a, "Test sound", this::test);
        Ui.add(options, test, 3);
        display = Forms.spinner(options, "Completion message", new String[]{
            "Sound only", "Notification", "Popup", "Notification and popup"
        }, (rule.endNotification ? 1 : 0) + (rule.endPopup ? 2 : 0));
        LinearLayout visual = Ui.column(a);
        Ui.add(options, visual, 0);
        onLock = Forms.check(visual, "Show on lock screen", rule.endOnLock);
        wake = Forms.check(visual, "Turn on the screen", rule.endWake);
        wake.setVisibility(rule.endOnLock ? View.VISIBLE : View.GONE);
        onLock.setOnCheckedChangeListener((v, checked) -> wake.setVisibility(checked ? View.VISIBLE : View.GONE));
        hold = Forms.check(visual, "Keep the message until I tap OK", rule.endDismissSeconds == 0);
        LinearLayout expiry = Ui.column(a);
        Ui.add(visual, expiry, 0);
        dismiss = Forms.field(expiry, "Hide after seconds (1–3,600)", "" + (rule.endDismissSeconds == 0 ? 5 : rule.endDismissSeconds), true);
        expiry.setVisibility(hold.isChecked() ? View.GONE : View.VISIBLE);
        hold.setOnCheckedChangeListener((v, checked) -> expiry.setVisibility(checked ? View.GONE : View.VISIBLE));
        hint(visual, "OK also silences the sound. Automatic hiding leaves the sound on its own timer. Lock-screen messages show the limiter name.");
        hint(options, "Use the blocker popup to change just the current block.");
        if (!Alerts.exactAllowed(a)) {
            hint(options, "For on-time alerts when your phone is asleep, allow Alarms & reminders.");
            Ui.add(options, Ui.button(a, "Allow scheduling", requestExact), 0);
        }
        options.setVisibility(enabled.isChecked() ? View.VISIBLE : View.GONE);
        enabled.setOnCheckedChangeListener((button, checked) -> {
            stop();
            options.setVisibility(checked ? View.VISIBLE : View.GONE);
            if (checked) Advanced.reveal(options);
        });
        Runnable update = () -> {
            int index = sound.getSelectedItemPosition();
            counted.setVisibility(index == COUNT ? View.VISIBLE : View.GONE);
            timed.setVisibility(index == TIMED || index == REPEAT ? View.VISIBLE : View.GONE);
            visual.setVisibility(display.getSelectedItemPosition() > 0 ? View.VISIBLE : View.GONE);
        };
        update.run();
        AdapterView.OnItemSelectedListener listener = new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                if (parent == sound) stop();
                update.run();
            }
        };
        sound.setOnItemSelectedListener(listener);
        display.setOnItemSelectedListener(listener);
    }

    private void hint(LinearLayout box, String text) {
        Ui.add(box, Ui.label(activity, text, 13, Ui.MUTED, false), 4);
    }

    private boolean readSound(Limiter rule) {
        int index = sound.getSelectedItemPosition();
        rule.endMode = index == SINGLE ? Limiter.END_CHIME : (index == TIMED || index == ONCE)
            ? Limiter.END_ALARM : Limiter.END_REPEAT;
        rule.endSound = selection.value();
        rule.endPlays = index == ONCE ? 1 : index == COUNT ? Ui.number(count, 1, 9999) : 0;
        if (index == REPEAT || index == TIMED) rule.endSeconds = Ui.number(seconds, 1, 60);
        EditText invalid = rule.endPlays < 0 ? count : rule.endSeconds < 0 ? seconds : null;
        if (invalid == null) return true;
        invalid.requestFocus();
        Advanced.reveal(invalid);
        return false;
    }

    private void test() {
        if (playing) { stop(); return; }
        Limiter draft = new Limiter();
        if (!readSound(draft)) return;
        playing = true;
        test.setText("Stop test");
        preview.play(draft, this::stop);
    }

    void stop() {
        if (!playing) return;
        playing = false;
        preview.stop();
        test.setText("Test sound");
    }

    void close() {
        stop();
        Store store = Store.get(activity);
        selection.releaseUnused(store);
        Trash.releaseSound(store, original);
        Trash.releaseSound(store, pending);
    }

    boolean applyTo(Limiter rule) {
        if (!enabled.isChecked()) {
            rule.endMode = Limiter.END_OFF;
            rule.endPlays = 0;
            return true;
        }
        if (!readSound(rule)) return false;
        int visuals = display.getSelectedItemPosition();
        rule.endNotification = (visuals & 1) != 0;
        rule.endPopup = (visuals & 2) != 0;
        rule.endOnLock = visuals != 0 && onLock.isChecked();
        rule.endWake = rule.endOnLock && wake.isChecked();
        if (visuals == 0) return true;
        rule.endDismissSeconds = hold.isChecked() ? 0 : Ui.number(dismiss, 1, 3600);
        if (rule.endDismissSeconds < 0) {
            dismiss.requestFocus();
            Advanced.reveal(dismiss);
            return false;
        }
        if ((rule.endNotification || rule.endOnLock) && !Alerts.notificationsAllowed(activity)) {
            activity.requestNotifications();
            return false;
        }
        if (rule.endPopup && !Settings.canDrawOverlays(activity)) {
            Toast.makeText(activity, "Allow Hour Back to display over other apps, then save again.", Toast.LENGTH_LONG).show();
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.fromParts("package", activity.getPackageName(), null)));
            return false;
        }
        if (rule.endOnLock && !Alerts.fullScreenAllowed(activity)) Alerts.requestFullScreen(activity);
        return true;
    }

    static String description(int mode, Limiter rule) {
        if (mode == Limiter.END_ALARM) return rule.endPlays == 1 ? "Alarm · play once" : "Alarm and vibration · " + rule.endSeconds + " sec";
        if (mode == Limiter.END_REPEAT) return rule.endPlays > 0 ? "Chimes · " + rule.endPlays : "Chime every second · " + rule.endSeconds + " sec";
        return "Single chime";
    }
}
