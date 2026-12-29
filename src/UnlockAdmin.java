package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.widget.Toast;

// This receiver only watches login events. Granting admin access in Android
// settings alone does not opt anyone in to collecting statistics.
public final class UnlockAdmin extends DeviceAdminReceiver {
    static final int REQUEST = 2501;
    // Android may finish revocation after the UI has redrawn. Invalidate the
    // Stats tab on the callback without polling DevicePolicyManager every tick.
    static int revision;

    private static ComponentName component(Context c) {
        return new ComponentName(c, UnlockAdmin.class);
    }

    private static DevicePolicyManager manager(Context c) {
        return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    static boolean supported(Context c) {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN);
    }

    // Android 6 and 7 omit the affected user. Don't attribute a shared
    // credential failure to the wrong profile on these versions.
    static boolean canIdentifyUser(Context c) {
        if (Build.VERSION.SDK_INT >= 26) return true;
        try {
            UserManager users = (UserManager) c.getSystemService(Context.USER_SERVICE);
            return users.getUserProfiles().size() == 1;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean active(Context c) {
        try {
            return supported(c) && manager(c).isAdminActive(component(c));
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static void request(Activity a) {
        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(a))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, a.getString(R.string.unlock_admin_description));
        try {
            a.startActivityForResult(intent, REQUEST);
        } catch (RuntimeException unavailable) {
            Toast.makeText(a, "Android could not offer administrator access. Failed unlock logging stays off.",
                Toast.LENGTH_LONG).show();
        }
    }

    static void result(Activity a, int result) {
        boolean approved = result == Activity.RESULT_OK && active(a);
        if (approved && canIdentifyUser(a) && !Store.get(a).allLocked()) {
            Stats.configure(a, Stats.selected(a) | StatsData.FAILED);
            Toast.makeText(a, "Failed unlock logging enabled.", Toast.LENGTH_SHORT).show();
        } else {
            if (approved) remove(a);
            Toast.makeText(a, "Failed unlock logging stays off.", Toast.LENGTH_SHORT).show();
        }
    }

    static void reconcile(Context c) {
        if ((Stats.selected(c) & StatsData.FAILED) == 0) return;
        if (!active(c)) stop(c);
        else if (!canIdentifyUser(c)) remove(c);
    }

    private static void stop(Context c) {
        Stats.configure(c, Stats.selected(c) & ~StatsData.FAILED);
    }

    static void remove(Context c) {
        stop(c);
        if (!active(c)) return;
        try {
            manager(c).removeActiveAdmin(component(c));
        } catch (RuntimeException unavailable) {
            Toast.makeText(c, "Logging is off. Deactivate Hour Back in Android Settings under Device admin apps.",
                Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onDisabled(Context context, Intent intent) {
        stop(context);
        revision++;
    }

    private void record(Context c, boolean sameUser) {
        if (Stats.failedUnlock(c, sameUser)) {
            // Keep the receiver alive until the background timeline insert finishes.
            PendingResult pending = goAsync();
            if (pending != null) StatsHistory.afterWrites(pending::finish);
        }
    }

    @Override public void onPasswordFailed(Context context, Intent intent) {
        record(context, canIdentifyUser(context));
    }

    @Override public void onPasswordFailed(Context context, Intent intent, UserHandle user) {
        record(context, Process.myUserHandle().equals(user));
    }
}
