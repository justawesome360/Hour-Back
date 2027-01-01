package com.justawesome360.comingsoon;

/** One live delivery, never restored from disk or shared by two reminders. */
final class LockScreenAlert {
    private final boolean ready;
    boolean opened;

    LockScreenAlert(Signal signal) {
        ready = signal.ready();
    }

    static boolean eligible(boolean show, boolean wake, boolean interactive, boolean locked) {
        // Android may wake the screen simply by launching a full-screen intent.
        return show && (interactive ? locked : wake);
    }

    // A service refresh must not replace the original notification while Android
    // is deciding whether to launch it. Real changes to its actions still win.
    boolean unchanged(Signal signal, boolean show) {
        return signal.lockAlert == this && show && signal.state == Signal.FIRED
            && !signal.quiet && ready == signal.ready();
    }

    boolean needsWake(Signal signal, boolean wake, boolean interactive) {
        return signal.lockAlert == this && !opened && wake && !interactive
            && signal.state == Signal.FIRED && !signal.quiet;
    }
}
