package com.justawesome360.comingsoon;

// Run with -ea. Inputs are display interactivity and KeyguardManager.isKeyguardLocked().
public class PhoneStateTest {
    public static void main(String[] args) {
        PhoneState phone = new PhoneState();
        assert !phone.changed(true, false);   // Connect with the user already present.
        assert !phone.changed(false, false);  // Sleep and wake within the lock delay.
        assert !phone.changed(true, false);
        assert !phone.changed(true, false);   // USER_PRESENT with no previous lock.

        assert !phone.changed(false, false);
        assert phone.changed(false, true);    // Keyguard appears after screen off.
        assert !phone.changed(false, true);
        assert !phone.changed(false, false);  // No unlock while the display is off.
        assert !phone.changed(true, true);    // Wake to the lock screen.
        assert !phone.changed(false, true);   // Sleep without unlocking.
        assert !phone.changed(true, true);
        assert phone.changed(true, false);
        assert !phone.changed(true, false);   // USER_PRESENT and timer agree.

        assert phone.changed(true, true);     // Lock while the display is still lit.
        assert !phone.changed(false, true);
        assert phone.changed(true, false);    // Already dismissed on wake.

        phone = new PhoneState();
        assert !phone.changed(false, true);   // Service reconnects while locked.
        assert !phone.changed(true, true);
        assert phone.changed(true, false);
        System.out.println("Phone lock and unlock transition checks passed");
    }
}
