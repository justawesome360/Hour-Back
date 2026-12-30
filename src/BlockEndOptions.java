package com.justawesome360.comingsoon;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

/** Per-limiter defaults. A popup override never changes the values shown here. */
final class BlockEndOptions {
    private static final int SINGLE = 0, COUNT = 1, REPEAT = 2, TIMED = 3, ONCE = 4;
    private final MainActivity activity;
    private final CheckBox enabled, onLock, wake, hold;
    private final Spinner sound, display;
    private final EditText seconds, count, dismiss;
    private final Button test, customize;
    private final LinearLayout options, permissions;
    private final TextView saved;
    private final Runnable requestExact;
    private final BlockSound preview;
    private final AlertSound selection;
    private final String original, pending;
    private boolean playing;

    BlockEndOptions(MainActivity a, LinearLayout form, Limiter current, Runnable requestExact) {
        activity = a;
        this.requestExact = requestExact;
        preview = new BlockSound(a);
        Limiter rule = current == null ? new Limiter() : current;
        original = rule.endSound;
        pending = LimitOptions.pendingSound(rule);
        int mode = rule.alertMode();
        int initial = mode == Limiter.END_ALARM ? (rule.endPlays == 1 ? ONCE : TIMED)
            : mode == Limiter.END_REPEAT ? (rule.endPlays > 0 ? COUNT : REPEAT) : SINGLE;
        Ui.add(form, Ui.heading(a, "End of block"), 16);
        enabled = Forms.check(form, "Notify after every block", rule.endMode != Limiter.END_OFF);
        TextView explanation = Ui.note(a, "");
        Ui.add(form, explanation, 2);
        Runnable explain = () -> explanation.setText(enabled.isChecked()
            ? "Skip an alert once from the blocker popup."
            : "Tap “Notify for this block” on the blocker popup to use your saved alert once.");
        explain.run();
        enabled.setOnCheckedChangeListener((button, checked) -> explain.run());
        LinearLayout group = Ui.column(a);
        group.setBackground(Ui.surface(a, Backdrop.cardColor(a, false), Ui.line(), 16));
        Ui.add(form, group, 10);
        customize = Ui.button(a, "Customize alert", this::toggle);
        customize.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        Ui.textStyle(customize, 16, true);
        customize.setTextColor(Ui.MINT);
        customize.setBackground(Ui.touch(a, 0, 16));
        Ui.leading(customize, R.drawable.hb_bell, Ui.MINT);
        Ui.arrow(customize, false);
        Ui.add(group, customize, 0);
        int inset = Ui.dp(a, 12);
        saved = Ui.note(a, summary(rule));
        saved.setPadding(inset, 0, inset, inset);
        saved.setOnClickListener(v -> customize.performClick());
        Ui.add(group, saved, 0);
        options = Ui.column(a);
        options.setPadding(inset, 0, inset, inset);
        options.setVisibility(View.GONE);
        Ui.add(group, options, 0);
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
        selection = new AlertSound(a, options, original, "Phone default");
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
        onLock.setOnCheckedChangeListener((v, checked) -> {
            wake.setVisibility(checked ? View.VISIBLE : View.GONE);
            refreshPermissions();
        });
        hold = Forms.check(visual, "Keep the message until I tap OK", rule.endDismissSeconds == 0);
        LinearLayout expiry = Ui.column(a);
        Ui.add(visual, expiry, 0);
        dismiss = Forms.field(expiry, "Hide after seconds (1–3,600)", "" + (rule.endDismissSeconds == 0 ? 5 : rule.endDismissSeconds), true);
        expiry.setVisibility(hold.isChecked() ? View.GONE : View.VISIBLE);
        hold.setOnCheckedChangeListener((v, checked) -> expiry.setVisibility(checked ? View.GONE : View.VISIBLE));
        hint(visual, "OK stops the sound. Hiding automatically lets it finish. The lock screen can show the limiter name.");
        permissions = Ui.column(a);
        Ui.add(options, permissions, 0);
        Runnable update = () -> {
            int index = sound.getSelectedItemPosition();
            counted.setVisibility(index == COUNT ? View.VISIBLE : View.GONE);
            timed.setVisibility(index == TIMED || index == REPEAT ? View.VISIBLE : View.GONE);
            visual.setVisibility(display.getSelectedItemPosition() > 0 ? View.VISIBLE : View.GONE);
            refreshPermissions();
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
        Ui.add(box, Ui.note(activity, text), 4);
    }

    private void toggle() {
        if (options.getVisibility() != View.VISIBLE) {
            expand();
            Advanced.reveal(options);
            return;
        }
        stop();
        Limiter draft = new Limiter();
        if (!readAlert(draft)) return;
        options.setVisibility(View.GONE);
        customize.setText("Customize alert");
        Ui.arrow(customize, false);
        saved.setText(summary(draft));
        saved.setVisibility(View.VISIBLE);
        Advanced.reveal(customize);
    }

    private void expand() {
        options.setVisibility(View.VISIBLE);
        customize.setText("Hide alert settings");
        Ui.arrow(customize, true);
        saved.setVisibility(View.GONE);
        refreshPermissions();
    }

    void refreshPermissions() {
        if (options.getVisibility() != View.VISIBLE) return;
        permissions.removeAllViews();
        int visuals = display.getSelectedItemPosition();
        boolean lock = visuals > 0 && onLock.isChecked();
        if (((visuals & 1) != 0 || lock) && !Alerts.notificationsAllowed(activity))
            permission("Allow notifications", activity::requestNotifications);
        if ((visuals & 2) != 0 && !Settings.canDrawOverlays(activity))
            permission("Allow popups over apps", this::requestOverlay);
        if (lock && !Alerts.fullScreenAllowed(activity))
            permission("Allow full-screen alerts", () -> Alerts.requestFullScreen(activity));
        if (!Alerts.exactAllowed(activity))
            permission("Allow precise timing", requestExact);
    }

    private void permission(String label, Runnable action) {
        if (permissions.getChildCount() == 0)
            hint(permissions, "For this alert to work as selected, allow access in Android.");
        Ui.add(permissions, Ui.button(activity, label, action), 4);
    }

    private void requestOverlay() {
        try {
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.fromParts("package", activity.getPackageName(), null)));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity, "Check Display over other apps in Android settings.", Toast.LENGTH_LONG).show();
        }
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
        expand();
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

    private boolean readAlert(Limiter rule) {
        if (!readSound(rule)) return false;
        rule.setEndAlert(rule.endMode, enabled.isChecked());
        int visuals = display.getSelectedItemPosition();
        rule.endNotification = (visuals & 1) != 0;
        rule.endPopup = (visuals & 2) != 0;
        rule.endOnLock = visuals != 0 && onLock.isChecked();
        rule.endWake = rule.endOnLock && wake.isChecked();
        if (visuals == 0) return true;
        rule.endDismissSeconds = hold.isChecked() ? 0 : Ui.number(dismiss, 1, 3600);
        if (rule.endDismissSeconds < 0) {
            expand();
            dismiss.requestFocus();
            Advanced.reveal(dismiss);
            return false;
        }
        return true;
    }

    boolean applyTo(Limiter rule) {
        if (!readAlert(rule)) return false;
        // A saved choice is useful before Android access is granted. Only
        // automatic alerts require a permission decision while saving.
        if (!enabled.isChecked()) return true;
        if ((rule.endNotification || rule.endOnLock) && !Alerts.notificationsAllowed(activity)) {
            expand();
            activity.requestNotifications();
            return false;
        }
        if (rule.endPopup && !Settings.canDrawOverlays(activity)) {
            expand();
            Toast.makeText(activity, "Allow Hour Back to display over other apps, then save again.", Toast.LENGTH_LONG).show();
            requestOverlay();
            return false;
        }
        if (rule.endOnLock && !Alerts.fullScreenAllowed(activity)) Alerts.requestFullScreen(activity);
        return true;
    }

    static String description(int mode, Limiter rule) {
        if (mode == Limiter.END_ALARM) return rule.endPlays == 1 ? "Alarm once" : "Alarm for " + rule.endSeconds + " s";
        if (mode == Limiter.END_REPEAT) {
            if (rule.endPlays == 0) return "Chime every second for " + rule.endSeconds + " s";
            if (rule.endPlays > 1) return rule.endPlays + " chimes";
        }
        return "Single chime";
    }

    static String summary(Limiter rule) {
        String text = description(rule.alertMode(), rule);
        if (!rule.hasEndAlert()) return text;
        if (rule.endPopup) text += rule.endNotification ? " · Popup + notification" : " · Popup";
        else if (rule.endNotification) text += " · Notification";
        return text;
    }
}
