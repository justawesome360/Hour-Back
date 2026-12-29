package com.justawesome360.comingsoon;

/** Deduplicate keyguard readings from broadcasts, window events and the limiter timer. */
final class PhoneState {
    private Boolean lastLocked;

    boolean changed(boolean interactive, boolean locked) {
        // Connecting the service is not a lock/unlock event. Android can turn
        // the display off before its lock delay elapses, or never lock at all.
        if (lastLocked == null) {
            lastLocked = locked;
            return false;
        }
        if (lastLocked == locked) return false;
        // Some devices hide the keyguard briefly while the display is asleep.
        if (!locked && !interactive) return false;
        lastLocked = locked;
        return true;
    }
}
