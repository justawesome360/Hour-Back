package com.justawesome360.comingsoon;

import android.app.usage.UsageEvents;

public class PrivateSpaceTest {
    public static void main(String[] args) {
        assert PrivateSpace.container("com.samsung.knox.securefolder", "folder.Home");
        assert PrivateSpace.container("com.motorola.securevault", null);
        assert PrivateSpace.container("com.android.settings",
            "com.android.settings.privatespace.PrivateSpaceAuthenticationActivity");
        assert !PrivateSpace.container("com.android.settings", "com.android.settings.Settings");
        assert !PrivateSpace.container("com.android.launcher3", "com.android.launcher3.Launcher");
        assert !PrivateSpace.container("unrelated.securefolder", "other.PrivateSpaceActivity");

        int resume = UsageEvents.Event.ACTIVITY_RESUMED;
        int pause = UsageEvents.Event.ACTIVITY_PAUSED;
        PrivateSpace.Visit visit = new PrivateSpace.Visit("books", "Reader");
        assert !visit.confirmed();
        visit.event(resume, "other", "Reader");
        assert !visit.confirmed();
        visit.event(resume, "books", "Library");
        assert !visit.confirmed();
        visit.event(resume, "books", "Reader");
        assert visit.confirmed();
        visit.event(pause, "books", "Library");
        visit.event(UsageEvents.Event.USER_INTERACTION, "other", null);
        assert visit.confirmed();
        // A prior local visit is not enough to count an identical private copy.
        visit.event(pause, "books", "Reader");
        assert !visit.confirmed();
        visit.event(resume, "books", "Reader");
        visit.event(resume, "home", "Launcher");
        assert !visit.confirmed();
        visit.event(resume, "books", "Reader");
        assert visit.confirmed();
        visit.event(pause, "books", null);
        assert !visit.confirmed();
        System.out.println("Private container recognition and personal activity matching passed");
    }
}
