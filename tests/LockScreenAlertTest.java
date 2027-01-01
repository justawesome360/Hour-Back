package com.justawesome360.comingsoon;

/** Run with -ea. Simulates service updates before Android handles a full-screen alert. */
public final class LockScreenAlertTest {
    public static void main(String[] args) throws Exception {
        assert LockScreenAlert.eligible(true, true, false, true);
        assert LockScreenAlert.eligible(true, true, false, false); // Still in the lock delay.
        assert LockScreenAlert.eligible(true, false, true, true);
        assert !LockScreenAlert.eligible(true, false, false, true);
        assert !LockScreenAlert.eligible(true, true, true, false);
        assert !LockScreenAlert.eligible(false, true, false, true);
        assert !LockScreenAlert.eligible(false, true, true, true);

        Signal reminder = new Signal();
        reminder.id = 7;
        reminder.title = "Stretch";
        reminder.dueAt = 300000;
        reminder.showOnLockScreen = reminder.wakeScreen = true;
        reminder.app = "sample";
        reminder.repeat = AlertSchedule.CUSTOM;
        reminder.retryMinutes = 5;
        reminder.escalating = true;
        Signal test = reminder.testCopy(8, 20000);
        test = Signal.fromJson(test.toJson());
        assert test.id == 8 && test.test && test.dueAt == 20000 && test.anchor == 20000;
        assert !test.conditional() && !test.escalating && test.repeat == 0 && test.retryMinutes == 0;
        assert test.showOnLockScreen && test.wakeScreen && test.scheduled();
        assert reminder.id == 7 && reminder.dueAt == 300000 && reminder.conditional() && !reminder.test;
        assert reminder.escalating && reminder.scheduled() && reminder.repeat == AlertSchedule.CUSTOM;

        test.fire();
        LockScreenAlert first = test.lockAlert = new LockScreenAlert(test);
        assert first.unchanged(test, true); // Service start.
        assert first.unchanged(test, true); // Short chime ends.
        assert !first.unchanged(test, false);
        assert first.needsWake(test, true, false);
        assert !first.needsWake(test, false, false);
        assert !first.needsWake(test, true, true);
        assert test.copy().lockAlert == null;
        first.opened = true;
        assert !first.needsWake(test, true, false); // User turned the screen back off.
        test.snoozeUntil(80000);
        assert !first.unchanged(test, true);
        test.fire();
        LockScreenAlert second = test.lockAlert = new LockScreenAlert(test);
        assert !first.unchanged(test, true) && second.unchanged(test, true);
        test.startCompletion(80001);
        assert !second.unchanged(test, true) && !second.needsWake(test, true, false);
        assert !AlertSchedule.afterCompletion(test, 85000);

        reminder.fire();
        reminder.checklist = "Stretch";
        LockScreenAlert live = reminder.lockAlert = new LockScreenAlert(reminder);
        reminder.checked.add(0);
        assert !live.unchanged(reminder, true); // Update the notification's Completed action.
        reminder.quiet = true;
        assert !live.needsWake(reminder, true, false);
        reminder.resetOccurrence();
        assert reminder.lockAlert == null;
        System.out.println("Lock-screen delivery, wake preferences, snooze and isolated test reminders passed");
    }
}
