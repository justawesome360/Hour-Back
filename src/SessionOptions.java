package com.justawesome360.comingsoon;

import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

/** How a limiter's shared allowance behaves between visits. */
final class SessionOptions {
    private final Spinner mode;
    private final LinearLayout delay;
    private final EditText minutes;
    private final TextView hint;

    SessionOptions(LinearLayout form, Limiter current) {
        Limiter rule = current == null ? new Limiter() : current;
        mode = Forms.spinner(form, "How to count time", new String[]{
            "Add up visits", "Reset on exit", "Reset after time away", "Refill while away"
        }, rule.sessionMode);
        delay = Ui.column(form.getContext());
        Ui.add(form, delay, 0);
        minutes = Forms.field(delay, "Minutes away before reset", String.valueOf(rule.resetAfterMinutes), true);
        hint = Ui.note(form.getContext(), "");
        Ui.add(form, hint, 4);
        update(rule.sessionMode);
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                update(position);
            }
        });
    }

    private void update(int choice) {
        delay.setVisibility(choice == Limiter.RESET_AFTER ? View.VISIBLE : View.GONE);
        switch (choice) {
            case Limiter.RESET_ON_EXIT:
                hint.setText("One session across all selected apps. Leave them all to reset the timer. Daily limits still apply.");
                break;
            case Limiter.RESET_AFTER:
                hint.setText("Stay out of all selected apps for this long to reset the timer. Daily limits still apply.");
                break;
            case Limiter.REFILL:
                hint.setText("Each second away from all selected apps gives you one second back, up to the full timer. Daily limits still apply.");
                break;
            default:
                hint.setText("All selected apps share one timer. Each visit picks up where you left off.");
        }
    }

    boolean applyTo(Limiter rule) {
        rule.sessionMode = mode.getSelectedItemPosition();
        // Remember a valid delay even when another mode is saved. An unfinished
        // value in the hidden field must never block saving a different mode.
        int value = Ui.number(minutes, 1, 10_080);
        if (value > 0) rule.resetAfterMinutes = value;
        return value > 0 || rule.sessionMode != Limiter.RESET_AFTER;
    }
}
