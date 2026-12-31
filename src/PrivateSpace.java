package com.justawesome360.comingsoon;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;

/**
 * Accessibility reports a package and activity, with no profile identifier.
 * A local package lookup alone would also match a private copy of that app.
 * When allowed, look for a matching foreground visit in the calling profile.
 * No history from the query is stored or passed to Stats.
 */
final class PrivateSpace {
    static final String EXCLUDED = ":private";
    private static final long LOOKBACK = 30_000;

    private PrivateSpace() {}

    static boolean container(String pkg, String name) {
        return "com.samsung.knox.securefolder".equals(pkg)
            || "com.samsung.knox.securefolder.setuppage".equals(pkg)
            || "com.motorola.securevault".equals(pkg)
            || "com.android.settings".equals(pkg) && name != null
                && (name.startsWith("com.android.settings.privatespace.")
                    || name.equals("com.android.settings.Settings$PrivateSpaceBiometricSettingsActivity"));
    }

    static boolean hasAccess(Context context) {
        try {
            AppOpsManager ops = context.getSystemService(AppOpsManager.class);
            return ops != null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (SecurityException unavailable) {
            return false;
        }
    }

    // Follow the most recent foreground transition, not just any recent use
    // of this package. Opening a private copy can immediately follow the public one.
    static final class Visit {
        private final String pkg;
        private final String activity;
        private boolean here;

        Visit(String pkg, String activity) {
            this.pkg = pkg;
            this.activity = activity;
        }

        void event(int type, String other, String name) {
            // Same constants as MOVE_TO_FOREGROUND / BACKGROUND before API 29.
            boolean matches = pkg.equals(other) && (name == null || activity.equals(name));
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) here = matches;
            else if (type == UsageEvents.Event.ACTIVITY_PAUSED && matches) here = false;
        }

        boolean confirmed() { return here; }
    }

    static boolean local(Context context, String pkg, String activity) {
        if (!hasAccess(context)) return false;
        long now = System.currentTimeMillis();
        try {
            UsageStatsManager manager = context.getSystemService(UsageStatsManager.class);
            UsageEvents events = manager == null ? null : manager.queryEvents(now - LOOKBACK, now + 1);
            if (events == null) return false;
            Visit visit = new Visit(pkg, activity);
            UsageEvents.Event event = new UsageEvents.Event();
            while (events.getNextEvent(event)) {
                visit.event(event.getEventType(), event.getPackageName(), event.getClassName());
            }
            return visit.confirmed();
        } catch (RuntimeException unavailable) {
            // A locked user or a permission change may interrupt the query.
            return false;
        }
    }
}
