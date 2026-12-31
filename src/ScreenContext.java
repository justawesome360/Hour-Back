package com.justawesome360.comingsoon;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

// Only launcher/system window announcements are used to distinguish Home and Recents.
final class ScreenContext {
    static final String HOME = ":home";
    static final String SETTINGS = ":settings";
    static final String UNKNOWN = ":unknown";
    private final Context context;
    private final Set<ComponentName> homeComponents = new HashSet<>();
    private final Set<String> homePackages = new HashSet<>();
    private final Set<String> settingsPackages = new HashSet<>();
    private final Set<String> recentsTitles = new HashSet<>();
    private final Set<String> protectedApps;

    ScreenContext(Context context) {
        this.context = context;
        PackageManager pm = context.getPackageManager();
        protectedApps = Apps.protectedPackages(context);
        recentsTitles.add("recent apps");
        recentsTitles.add("recents");
        recentsTitles.add("overview");
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo handler : pm.queryIntentActivities(home, 0)) {
            ActivityInfo info = handler.activityInfo;
            homeComponents.add(new ComponentName(info.packageName, info.name));
            if (info.targetActivity != null) {
                homeComponents.add(new ComponentName(info.packageName, info.targetActivity));
            }
            if (homePackages.add(info.packageName)) {
                collectTitles(pm, info.packageName);
            }
        }
        collectTitles(pm, "com.android.systemui");
        settingsPackages.add("com.android.settings");
        for (ResolveInfo handler : pm.queryIntentActivities(new Intent(Settings.ACTION_SETTINGS), 0)) {
            settingsPackages.add(handler.activityInfo.packageName);
        }
    }

    private void collectTitles(PackageManager pm, String pkg) {
        try {
            Resources resources = pm.getResourcesForApplication(pkg);
            String[] labels = {"accessibility_recent_apps", "recents_label", "recent_apps"};
            for (String name : labels) {
                int id = resources.getIdentifier(name, "string", pkg);
                if (id != 0) {
                    recentsTitles.add(resources.getString(id).toLowerCase(Locale.ROOT));
                }
            }
        } catch (PackageManager.NameNotFoundException | Resources.NotFoundException ignored) {
            // Some system launchers do not publish their labels to apps.
        }
    }

    boolean protectedApp(String pkg) {
        return protectedApps.contains(pkg);
    }

    // null means a known transient event. UNKNOWN means a real change may
    // have happened, so it is unsafe to keep billing the previous window.
    String identify(AccessibilityEvent event, String current) {
        if (event.getPackageName() == null || event.getClassName() == null) return UNKNOWN;
        String pkg = event.getPackageName().toString();
        String name = event.getClassName().toString();
        if (pkg.isEmpty() || name.isEmpty()) return UNKNOWN;
        // Pane announcements include disappearing views and title changes
        // inside an activity. They are not evidence of an app opening.
        if ((event.getContentChangeTypes() & (AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED
                | AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_TITLE
                | AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED)) != 0) return null;
        // The transient dialog belongs to the underlying screen for enforcement.
        if (BlockActivity.class.getName().equals(name) && pkg.equals(context.getPackageName())) return null;
        if (name.equals("android.inputmethodservice.SoftInputWindow")
                || name.equals("android.widget.Toast")
                || "com.android.systemui".equals(pkg) && (name.contains("VolumeDialog")
                    || name.endsWith(".VolumePanel"))) return null;
        boolean launcher = homePackages.contains(pkg);
        if (launcher || "com.android.systemui".equals(pkg) || pkg.endsWith(".recents")) {
            String type = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            if (type.contains("recents") || type.contains("overview") || type.contains("recentapps")) {
                return Limiter.RECENTS;
            }
            for (CharSequence title : event.getText()) {
                if (title != null && recentsTitles.contains(title.toString().trim().toLowerCase(Locale.ROOT))) {
                    return Limiter.RECENTS;
                }
            }
        }
        ComponentName component = new ComponentName(pkg, name);
        if (homeComponents.contains(component)) {
            return HOME;
        }
        if (settingsPackages.contains(pkg)) {
            return SETTINGS;
        }
        if (pkg.equals(context.getPackageName()) && !name.startsWith(pkg + ".")) {
            return null;
        }
        try {
            context.getPackageManager().getActivityInfo(component, 0);
            return pkg;
        } catch (PackageManager.NameNotFoundException | SecurityException ignored) {
            // A dialog inside the current app need not be a declared activity.
            // Another package may be invisible to PackageManager on Android 11+.
            return pkg.equals(current) ? null : UNKNOWN;
        }
    }
}
