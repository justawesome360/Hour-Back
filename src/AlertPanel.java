package com.justawesome360.comingsoon;

import android.content.Context;
import android.widget.Button;
import android.widget.CheckBox;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

final class AlertPanel {
    final LinearLayout view;
    private final Store store;
    private final Signal signal;
    private final TextView status;
    private final AlertAttachment attachment;
    private final LinearLayout snooze;
    private final Button complete;
    private final Button cancel;
    private final CheckBox[] tasks;
    private final LinearLayout challenge;
    private final EditText solution;
    private final String answer;
    private final Button scan;

    AlertPanel(Context context, Signal signal, Runnable onAction, boolean overlay) {
        this.store = Store.get(context);
        this.signal = signal;
        view = Ui.card(context);
        TextView type = Ui.label(context, signal.timer != null ? "Timer finished" : signal.alarm ? "Alarm" : "Reminder", 15, Ui.MINT, true);
        Ui.leading(type, signal.timer != null ? R.drawable.hb_timer : signal.alarm ? R.drawable.hb_alarm : R.drawable.hb_bell, Ui.MINT);
        Ui.add(view, type, 0);
        Ui.add(view, Ui.label(context, signal.title, 23, Ui.TEXT, true), 4);
        status = Ui.label(context, "", 15, Ui.MUTED, false);
        Ui.add(view, status, 6);
        attachment = signal.media.isEmpty() ? null : new AlertAttachment(context, signal);
        if (attachment != null) Ui.add(view, attachment, 8);
        String[] taskList = signal.tasks();
        tasks = new CheckBox[taskList.length];
        for (int i = 0; i < taskList.length; i++) {
            int index = i;
            tasks[i] = Forms.check(view, taskList[i], signal.checked.contains(i));
            tasks[i].setOnCheckedChangeListener((box, checked) -> {
                if (checked) signal.checked.add(index);
                else signal.checked.remove(index);
                store.saveSignals();
                Alerts.publish(context);
            });
        }
        if (!signal.canSnooze()) Ui.add(view, Ui.label(context, "No snoozes left", 14, Ui.AMBER, false), 4);
        snooze = SnoozeOptions.attach(view, signal, onAction);
        challenge = Ui.column(context);
        Ui.add(view, challenge, 0);
        if (signal.challenge == Signal.MATH) {
            java.util.Random random = new java.util.Random();
            int a = 12 + random.nextInt(78), b = 11 + random.nextInt(79);
            answer = Integer.toString(a + b);
            solution = Forms.field(challenge, "Solve to dismiss · " + a + " + " + b, "", true);
        } else if (signal.challenge == Signal.TYPE) {
            answer = signal.answer;
            solution = Forms.field(challenge, "Type to dismiss · " + answer, "", false);
            solution.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        } else {
            answer = "";
            solution = null;
        }
        scan = signal.challenge != Signal.QR ? null : Ui.button(context, "Scan QR code to dismiss", () ->
            AlertSetupActivity.launch(context, true, value -> {
                if (signal.answer.equals(value)) {
                    signal.scanned = true;
                } else {
                    Toast.makeText(context, "That QR code did not match.", Toast.LENGTH_LONG).show();
                }
            }));
        if (scan != null) Ui.add(challenge, scan, 4);
        complete = Ui.primary(context, "Completed", () -> {
            long now = System.currentTimeMillis();
            if (signal.canComplete(now)) {
                Alerts.complete(context, signal);
            } else if (signal.state == Signal.FIRED) {
                if (!signal.ready()) {
                    Toast.makeText(context, "Check off every item first.", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!signal.quiet && solution != null && !answer.equals(solution.getText().toString().trim())) {
                    solution.setError("Please try again.");
                    return;
                }
                if (!signal.quiet && scan != null && !signal.scanned) {
                    Toast.makeText(context, "Scan your saved QR code first.", Toast.LENGTH_SHORT).show();
                    return;
                }
                signal.startCompletion(now);
                if (signal.timer != null && signal.confirmSeconds == 0) {
                    Alerts.complete(context, signal);
                } else {
                    store.saveSignals();
                    Alerts.changed(context);
                }
            }
            update();
            onAction.run();
        });
        Ui.add(view, complete, 8);
        if (signal.timer != null && signal.confirmSeconds == 0) {
            Ui.add(view, Ui.button(context, "Repeat timer", () -> {
                if (Timers.repeat(context, signal)) onAction.run();
            }), 4);
        }
        cancel = Ui.button(context, "Cancel", () -> {
            signal.cancelCompletion();
            Alerts.schedule(context, signal);
            store.saveSignals();
            Alerts.changed(context);
            update();
            onAction.run();
        });
        Ui.add(view, cancel, 5);
        if (overlay || signal.challenge == Signal.QR) {
            Ui.add(view, Ui.button(context, "Emergency unlock", () -> Emergency.request(context)), 4);
        }
        if (overlay) {
            view.setFocusableInTouchMode(true);
            // The overlay already draws the photo behind this card.
            if (!PanelStyle.read(Ui.preferences(context)).custom()) Backdrop.apply(view);
        }
        update();
    }

    void pauseMedia() {
        if (attachment != null) attachment.pause();
    }

    void resumeMedia() {
        if (attachment != null) attachment.resume();
    }

    void update() {
        if (attachment != null) {
            attachment.setVisibility(signal.state == Signal.FIRED && !signal.quiet ? View.VISIBLE : View.GONE);
            attachment.update();
        }
        boolean confirming = signal.state == Signal.CONFIRMING;
        long now = System.currentTimeMillis();
        if (confirming) {
            String question = signal.early ? "Complete the upcoming reminder early?" : "Are you sure?";
            status.setText(now < signal.confirmAt ? question + " Confirm in " + Ui.duration(signal.confirmAt - now)
                : signal.ready() ? question : "Check off the remaining items to confirm.");
        } else {
            status.setText(signal.quiet ? "Silenced" : signal.ringing() ? "Ringing" : "Due now");
        }
        for (int i = 0; i < tasks.length; i++) tasks[i].setChecked(signal.checked.contains(i));
        int visible = confirming || !signal.canSnooze() ? View.GONE : View.VISIBLE;
        challenge.setVisibility(confirming || signal.quiet ? View.GONE : View.VISIBLE);
        if (scan != null) {
            scan.setText(signal.scanned ? "QR code matched" : "Scan QR code to dismiss");
        }
        snooze.setVisibility(visible);
        cancel.setVisibility(confirming ? android.view.View.VISIBLE : android.view.View.GONE);
        complete.setText(signal.timer != null ? confirming ? "Yes, stop" : "Stop timer"
            : confirming ? "Yes, complete" : "Completed");
        complete.setEnabled(!confirming || signal.canComplete(now));
    }
}
