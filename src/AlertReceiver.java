package com.justawesome360.comingsoon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class AlertReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!Alerts.DUE.equals(action) && !Alerts.SNOOZE.equals(action) && !Alerts.COMPLETE.equals(action)) {
            Alerts.restore(context);
            Alerts.publish(context);
            return;
        }
        Store store = Store.get(context);
        Signal signal = store.signals.get(intent.getIntExtra(Alerts.ID, 0));
        if (signal == null) {
            return;
        }
        if (Alerts.DUE.equals(action)) {
            if (signal.state != Signal.WAITING) {
                return;
            }
            if (signal.dueAt > System.currentTimeMillis()) {
                Alerts.schedule(context, signal);
                return;
            }
            signal.fire();
            store.saveSignals();
            Alerts.onDue(context, signal);
            AlertService.start(context, signal.looping ? 0 : signal.id);
        } else if (Alerts.SNOOZE.equals(action)) {
            Alerts.snooze(context, signal, signal.snoozeMinutes);
        } else {
            signal.startCompletion(System.currentTimeMillis());
            store.saveSignals();
            Alerts.changed(context);
        }
    }
}
