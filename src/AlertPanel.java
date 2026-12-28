package com.justawesome360.comingsoon;

import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

final class AlertPanel {
    final LinearLayout view;
    private final Store store;
    private final Signal signal;
    private final TextView status;
    private final TextView snoozeLabel;
    private final EditText snoozeMinutes;
    private final Button snooze;
    private final Button complete;
    private final Button cancel;

    AlertPanel(Context context, Signal signal, Runnable onAction, boolean overlay) {
        this.store = Store.get(context);
        this.signal = signal;
        view = Ui.card(context);
        Ui.add(view, Ui.label(context, signal.alarm ? "Alarm" : "Reminder", 13, Ui.MINT, true), 0);
        Ui.add(view, Ui.label(context, signal.title, 23, Ui.TEXT, true), 4);
        status = Ui.label(context, "", 15, Ui.MUTED, false);
        Ui.add(view, status, 6);
        snoozeLabel = Ui.label(context, "Snooze duration in minutes", 13, Ui.MUTED, false);
        Ui.add(view, snoozeLabel, 8);
        snoozeMinutes = Ui.field(context, String.valueOf(signal.snoozeMinutes), true);
        snoozeMinutes.setContentDescription("Snooze duration in minutes");
        Ui.add(view, snoozeMinutes, 0);
        snooze = Ui.button(context, "Snooze", () -> {
            int minutes = Ui.number(snoozeMinutes, 1, 10_080);
            if (minutes >= 1) {
                if (Alerts.snooze(context, signal, minutes)) {
                    onAction.run();
                } else {
                    Toast.makeText(context, "Enable Alarms & reminders access in Hour Back to snooze.",
                        Toast.LENGTH_LONG).show();
                }
            }
        });
        Ui.add(view, snooze, 4);
        complete = Ui.button(context, "Completed", () -> {
            long now = System.currentTimeMillis();
            if (signal.canComplete(now)) {
                Alerts.remove(context, signal);
            } else if (signal.state == Signal.FIRED) {
                signal.startCompletion(now);
                store.saveSignals();
                Alerts.changed(context);
            }
            update();
            onAction.run();
        });
        Ui.add(view, complete, 0);
        cancel = Ui.button(context, "Cancel", () -> {
            signal.cancelCompletion();
            store.saveSignals();
            Alerts.changed(context);
            update();
            onAction.run();
        });
        Ui.add(view, cancel, 0);
        if (overlay) {
            view.setFocusableInTouchMode(true);
            Backdrop.apply(view);
            Ui.add(view, Ui.button(context, "Emergency unlock", () -> Emergency.request(context)), 4);
        }
        update();
    }

    void update() {
        boolean confirming = signal.state == Signal.CONFIRMING;
        long now = System.currentTimeMillis();
        if (confirming) {
            status.setText(signal.canComplete(now) ? "Are you sure?"
                : "Are you sure? Confirm in " + Ui.duration(signal.confirmAt - now));
        } else {
            status.setText(signal.quiet ? "Silenced" : signal.looping ? "Ringing" : "Due now");
        }
        int visible = confirming ? android.view.View.GONE : android.view.View.VISIBLE;
        snoozeLabel.setVisibility(visible);
        snoozeMinutes.setVisibility(visible);
        snooze.setVisibility(visible);
        cancel.setVisibility(confirming ? android.view.View.VISIBLE : android.view.View.GONE);
        complete.setText(confirming ? "Yes, complete" : "Completed");
        complete.setEnabled(!confirming || signal.canComplete(now));
    }
}
