package com.justawesome360.comingsoon;

import android.content.Context;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

/** Per-limiter defaults. A popup override never changes the values shown here. */
final class BlockEndOptions {
    private final CheckBox enabled;
    private final Spinner sound;
    private final EditText seconds;
    private final Button test;
    private final BlockSound preview;
    private final int savedDuration;
    private boolean playing;

    BlockEndOptions(LinearLayout form, Limiter current, Runnable requestExact) {
        Context context = form.getContext();
        preview = new BlockSound(context);
        int mode = current == null ? Limiter.END_OFF : current.endMode;
        savedDuration = current == null ? Limiter.DEFAULT_END_SECONDS : current.endSeconds;
        enabled = Forms.check(form, "Notify when this block is done", mode != Limiter.END_OFF);
        LinearLayout options = Ui.column(context);
        int pad = Ui.dp(context, 12);
        options.setPadding(pad, 0, pad, 0);
        Ui.add(form, options, 0);
        sound = Forms.spinner(options, "When the timer ends", new String[]{
            "Single chime", "Alarm and vibration", "Chime every second"
        }, Math.max(0, mode - 1));
        LinearLayout timed = Ui.column(context);
        Ui.add(options, timed, 0);
        seconds = Forms.field(timed, "Duration in seconds (1–60)", "" + savedDuration, true);
        test = Ui.button(context, "Test sound", this::test);
        Ui.add(options, test, 3);
        Ui.add(options, Ui.label(context, "Applies to every block from this limiter. Use the popup to change just the current one.",
            13, Ui.MUTED, false), 3);
        if (!Alerts.exactAllowed(context)) {
            Ui.add(options, Ui.label(context, "For on-time alerts when your phone is asleep, allow Alarms & reminders.",
                13, Ui.AMBER, false), 4);
            Ui.add(options, Ui.button(context, "Allow scheduling", requestExact), 0);
        }
        options.setVisibility(enabled.isChecked() ? View.VISIBLE : View.GONE);
        enabled.setOnCheckedChangeListener((button, checked) -> {
            stop();
            options.setVisibility(checked ? View.VISIBLE : View.GONE);
            if (checked) Advanced.reveal(options);
        });
        timed.setVisibility(mode > Limiter.END_CHIME ? View.VISIBLE : View.GONE);
        sound.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                stop();
                timed.setVisibility(index == 0 ? View.GONE : View.VISIBLE);
            }
        });
    }

    private int mode() { return enabled.isChecked() ? sound.getSelectedItemPosition() + 1 : Limiter.END_OFF; }

    private int duration() {
        return mode() > Limiter.END_CHIME ? Ui.number(seconds, 1, Limiter.MAX_END_SECONDS) : savedDuration;
    }

    private void test() {
        if (playing) {
            stop();
            return;
        }
        int length = duration();
        if (length < 0) return;
        playing = true;
        test.setText("Stop test");
        preview.play(mode(), length, this::stop);
    }

    void stop() {
        if (!playing) return;
        playing = false;
        preview.stop();
        test.setText("Test sound");
    }

    boolean applyTo(Limiter rule) {
        int length = duration();
        if (length < 0) {
            seconds.requestFocus();
            Advanced.reveal(seconds);
            return false;
        }
        rule.endMode = mode();
        rule.endSeconds = length;
        return true;
    }

    static String description(int mode, int seconds) {
        if (mode == Limiter.END_ALARM) return "Alarm and vibration · " + seconds + " sec";
        if (mode == Limiter.END_REPEAT) return "Chime every second · " + seconds + " sec";
        return "Single chime";
    }
}
