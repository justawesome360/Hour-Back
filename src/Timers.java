package com.justawesome360.comingsoon;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;

/** Timer transitions are serialized on the same main thread as the alert receiver. */
final class Timers {
    private Timers() {}

    static int boot(Context c) {
        return Build.VERSION.SDK_INT < 24 ? -1 : Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    static boolean ready(Signal s) {
        return s.timer != null && s.state == Signal.WAITING && !s.timer.running && !s.timer.paused;
    }

    private static boolean fail(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_LONG).show();
        return false;
    }

    private static boolean allowed(Context c, Signal s) {
        MainActivity a = c instanceof MainActivity ? (MainActivity)c : null;
        if (!Alerts.exactAllowed(c)) {
            if (a != null) a.requestExact();
            else fail(c, "Allow alarms and reminders in Settings to start this timer.");
            return false;
        }
        if (s.notification || s.timer.progress || Alerts.lockScreenEnabled(Store.get(c), s)) {
            if (!Alerts.notificationsAllowed(c)) {
                if (a != null) a.requestNotifications();
                else fail(c, "Enable notifications in Android settings.");
                return false;
            }
            if ((s.notification || Alerts.lockScreenEnabled(Store.get(c), s)) && !Alerts.channelEnabled(c)) {
                if (a != null) Alerts.openAlertChannel(a);
                return fail(c, "Enable reminder and alarm alerts to hear this timer.");
            }
        }
        if (s.popup && !Settings.canDrawOverlays(c)) {
            if (a != null) a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.fromParts("package", c.getPackageName(), null)));
            return fail(c, "Allow Hour Back to display over other apps for timer popups.");
        }
        return true;
    }

    private static boolean arm(Context c, Signal s) {
        s.dueAt = s.timer.deadline;
        return Alerts.schedule(c, s) || fail(c, "Could not schedule the timer. Check Alarms & reminders access.");
    }

    static boolean save(MainActivity a, Signal current, Signal draft, boolean startNow) {
        Store store = Store.get(a);
        if (store.allLocked()) return fail(a, "Changes are locked during this break.");
        if (current != null && (store.signals.get(current.id) != current || !ready(current)))
            return fail(a, "This timer has changed. Reopen it to edit.");
        if (startNow && !allowed(a, draft)) return false;
        draft.id = current == null ? store.allocateSignalId() : current.id;
        if (current != null) {
            draft.timer.finished = current.timer.finished;
            draft.timerPinned = current.timerPinned;
        }
        draft.resetOccurrence();
        draft.timer.reset();
        draft.dueAt = draft.anchor = 0;
        if (startNow) {
            draft.anchor = System.currentTimeMillis();
            draft.timer.start(draft.anchor, SystemClock.elapsedRealtime(), boot(a));
            if (!arm(a, draft)) return false;
        }
        Trash.filesChanged(a, current, draft);
        store.signals.put(draft.id, draft);
        store.saveSignals();
        TimerNotice.update(a, draft);
        if (startNow) a.revealTimer(draft);
        if (Alerts.lockScreenEnabled(store, draft)) {
            if (!Alerts.fullScreenAllowed(a)) Alerts.requestFullScreen(a);
            else if (!Alerts.channelCanPopUp(a)) {
                fail(a, "Set reminder and alarm alerts to High for lock-screen popups.");
                Alerts.openAlertChannel(a);
            }
        }
        return true;
    }

    static void quickSeconds(MainActivity a, int seconds) {
        if (Store.get(a).allLocked() || seconds < 1 || seconds > TimerState.MAX_DURATION / 1000) return;
        String name = TimerQuick.label(seconds) + " timer";
        for (Signal s : Store.get(a).signals.values()) {
            if (ready(s) && !s.timer.custom() && s.title.equals(name)
                    && s.timer.duration == seconds * 1000L && s.timer.rounds == 1) {
                start(a, s);
                if (s.timer.running) a.revealTimer(s);
                return;
            }
        }
        Signal s = new Signal();
        s.title = name;
        s.timer = new TimerState(seconds * 1000L, 1, 0);
        s.alarm = s.looping = true;
        s.confirmSeconds = 0;
        save(a, null, s, true);
    }

    private static boolean waiting(Context c, Signal s) {
        if (Store.get(c).signals.get(s.id) != s || s.timer == null || s.state != Signal.WAITING) return false;
        if (s.timer.running && s.timer.remaining(SystemClock.elapsedRealtime()) == 0) {
            due(c, s);
            return false;
        }
        return true;
    }

    static void start(Context c, Signal s) {
        if (!waiting(c, s) || s.timer.running || !allowed(c, s)) return;
        TimerState previous = s.timer.copy();
        long wall = System.currentTimeMillis();
        s.timer.start(wall, SystemClock.elapsedRealtime(), boot(c));
        if (commit(c, s, previous, previous.paused ? s.anchor : wall)) TimerNotice.update(c, s);
    }

    private static boolean commit(Context c, Signal s, TimerState previous, long anchor) {
        if (!arm(c, s)) {
            s.timer = previous;
            s.dueAt = previous.deadline;
            return false;
        }
        s.anchor = anchor;
        Store.get(c).saveSignals();
        return true;
    }

    static void pause(Context c, Signal s) {
        if (!waiting(c, s) || !s.timer.running) return;
        s.timer.pause(SystemClock.elapsedRealtime());
        if (s.timer.running) { due(c, s); return; }
        s.dueAt = 0;
        Alerts.cancel(c, s);
        Store.get(c).saveSignals();
        TimerNotice.update(c, s);
    }

    static void adjust(Context c, Signal s, long delta) {
        if (!waiting(c, s) || ready(s)) return;
        TimerState previous = s.timer.copy();
        s.timer.adjust(delta, System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot(c));
        if (commit(c, s, previous, s.anchor)) TimerNotice.update(c, s);
    }

    static void skip(Context c, Signal s) {
        if (!waiting(c, s) || ready(s) || !s.timer.hasNext()) return;
        TimerState previous = s.timer.copy();
        if (s.timer.skip(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot(c))
                && commit(c, s, previous, s.anchor)) TimerNotice.update(c, s);
    }

    static void reset(Context c, Signal s) {
        if (Store.get(c).signals.get(s.id) != s) return;
        Alerts.cancel(c, s);
        s.resetOccurrence();
        s.timer.reset();
        s.dueAt = s.anchor = 0;
        Store.get(c).saveSignals();
        Alerts.clear(c, s);
        Alerts.changed(c);
    }

    static boolean repeat(Context c, Signal s) {
        if (Store.get(c).signals.get(s.id) != s || s.state != Signal.FIRED || s.confirmSeconds != 0 || !allowed(c, s))
            return false;
        return beginAgain(c, s, true);
    }

    static void restart(Context c, Signal s) {
        if (waiting(c, s) && !ready(s) && allowed(c, s)) beginAgain(c, s, false);
    }

    private static boolean beginAgain(Context c, Signal s, boolean completed) {
        TimerState next = s.timer.copy();
        next.reset();
        long now = System.currentTimeMillis();
        next.start(now, SystemClock.elapsedRealtime(), boot(c));
        Signal draft = s.copy();
        draft.resetOccurrence();
        draft.timer = next;
        if (!arm(c, draft)) return false;
        if (completed) Stats.event(c, "completed", s);
        s.resetOccurrence();
        s.timer = next;
        s.dueAt = next.deadline;
        s.anchor = now;
        Store.get(c).saveSignals();
        Alerts.clear(c, s);
        Alerts.changed(c);
        TimerNotice.update(c, s);
        return true;
    }

    static void checkDue(Context c, Store store) {
        long elapsed = SystemClock.elapsedRealtime();
        for (Signal s : store.signals.values()) {
            if (s.timer != null && s.timer.running && s.timer.elapsedEnd <= elapsed) due(c, s);
        }
    }

    // AlarmManager can round a near-term alarm up to five seconds. While the
    // process is awake, check the actual boundary too. The system alarm still
    // covers sleep or process death. Ignore callbacks after edits or a pause.
    static void checkShortInterval(Context context, Signal s) {
        long end = s.timer.elapsedEnd;
        long delay = end - SystemClock.elapsedRealtime();
        if (delay <= 0 || delay > 5000) return;
        Context app = context.getApplicationContext();
        int id = s.id;
        new android.os.Handler(app.getMainLooper()).postDelayed(() -> {
            Signal current = Store.get(app).signals.get(id);
            if (current == null || current.timer == null || !current.timer.running
                    || current.timer.elapsedEnd != end || SystemClock.elapsedRealtime() < end) return;
            // On Android 12+ the exact alarm gives a background app permission
            // to start the playback service. Leave the final alert to it.
            if (Build.VERSION.SDK_INT >= 31 && !MainActivity.visible
                    && current.timer.totalRemaining(SystemClock.elapsedRealtime()) == 0) return;
            due(app, current);
        }, delay);
    }

    static boolean restore(Context c, Signal s, boolean reboot) {
        TimerState t = s.timer;
        if (!t.running) {
            if (t.paused) TimerNotice.update(c, s);
            return false;
        }
        long elapsed = SystemClock.elapsedRealtime(), wall = System.currentTimeMillis();
        t.restore(wall, elapsed, boot(c), reboot);
        s.dueAt = t.deadline;
        // Let the exact-alarm receiver deliver late timers. Android 15 forbids
        // starting a media playback service directly from BOOT_COMPLETED.
        if (!Alerts.schedule(c, s)) {
            if (t.elapsedEnd <= elapsed) {
                due(c, s, true);
                return true;
            }
            t.pause(elapsed);
            s.dueAt = 0;
        }
        TimerNotice.update(c, s);
        return true;
    }

    static void due(Context c, Signal s) {
        due(c, s, false);
    }

    private static void due(Context c, Signal s, boolean notificationOnly) {
        TimerState t = s.timer;
        if (!t.running || s.state != Signal.WAITING) return;
        long elapsed = SystemClock.elapsedRealtime(), wall = System.currentTimeMillis();
        boolean boundary = elapsed >= t.elapsedEnd;
        if (t.advance(wall, elapsed, boot(c))) {
            s.dueAt = t.deadline;
            if (!Alerts.schedule(c, s)) {
                t.pause(elapsed);
                s.dueAt = 0;
            }
            Store.get(c).saveSignals();
            TimerNotice.update(c, s);
            if (boundary && t.running && t.cue && !notificationOnly) AlertService.cue(c, s);
            return;
        }
        if (s.snoozes == 0 && t.finished < Integer.MAX_VALUE) t.finished++;
        t.reset();
        Alerts.cancel(c, s);
        TimerNotice.cancel(c, s.id);
        Alerts.deliver(c, s, notificationOnly);
    }
}
