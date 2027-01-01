package com.justawesome360.comingsoon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class AlertReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (TimerNotice.ACTION.equals(action)) {
            TimerNotice.handle(context, intent);
            return;
        }
        if (!Alerts.DUE.equals(action) && !Alerts.SNOOZE.equals(action) && !Alerts.COMPLETE.equals(action)) {
            Trash.sweep(Store.get(context));
            if (Trash.SWEEP.equals(action)) return;
            Alerts.restore(context, Intent.ACTION_BOOT_COMPLETED.equals(action));
            Alerts.publish(context);
            return;
        }
        Store store = Store.get(context);
        Signal signal = store.signals.get(intent.getIntExtra(Alerts.ID, 0));
        if (signal == null) {
            return;
        }
        if (Alerts.DUE.equals(action)) {
            Alerts.due(context, signal);
        } else if (Alerts.SNOOZE.equals(action)) {
            Alerts.snooze(context, signal, signal.snoozeMinutes);
        } else if (signal.ready() && signal.challenge == 0) {
            signal.startCompletion(System.currentTimeMillis());
            if (signal.timer != null && signal.confirmSeconds == 0) {
                Alerts.complete(context, signal);
                return;
            }
            store.saveSignals();
            Alerts.changed(context);
        }
    }
}
