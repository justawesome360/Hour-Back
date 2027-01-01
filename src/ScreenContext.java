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
    private final Set<String> homeTitles = new HashSet<>();
    private final Set<String> protectedApps;

    ScreenContext(Context context) {
        this.context = context;
        PackageManager pm = context.getPackageManager();
        protectedApps = Apps.protectedPackages(context);
        recentsTitles.add("recent apps");
        recentsTitles.add("recents");
        recentsTitles.add("overview");
        homeTitles.add("home screen");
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
            if (homePackages.contains(pkg)) {
                for (String name : new String[]{"accessibility_home_screen", "home_screen", "accessibility_workspace"}) {
                    int id = resources.getIdentifier(name, "string", pkg);
                    if (id != 0) homeTitles.add(resources.getString(id).toLowerCase(Locale.ROOT));
                }
            }
        } catch (PackageManager.NameNotFoundException | Resources.NotFoundException ignored) {
            // Some system launchers do not publish their labels to apps.
        }
    }

    boolean protectedApp(String pkg) {
        return protectedApps.contains(pkg);
    }

    // Called only for an already confirmed launcher visit. Accessibility windows
    // can sit above the notification shade, so yield to System UI in that case.
    boolean launcherInterruption(AccessibilityEvent event, boolean belowSystemUi) {
        CharSequence source = event.getPackageName();
        String pkg = source == null ? "" : source.toString();
        return homePackages.contains(pkg)
            || (belowSystemUi && (pkg.isEmpty() || "com.android.systemui".equals(pkg)));
    }

    // Quickstep-style launchers can switch panels without changing activities.
    // Only explicit, appearing launcher labels can confirm this kind of return.
    // A disappearing Overview might reveal any app, not necessarily Home.
    static String paneScreen(boolean launcher, boolean systemUi, String current, int changes,
            Iterable<CharSequence> titles, Set<String> homeLabels, Set<String> recentsLabels) {
        if ((!launcher && !systemUi) || (changes & AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED) != 0)
            return null;
        if (current != null && !HOME.equals(current) && !Limiter.RECENTS.equals(current)) return null;
        boolean home = false;
        for (CharSequence title : titles) {
            if (title == null) continue;
            String label = title.toString().trim().toLowerCase(Locale.ROOT);
            if (label.isEmpty()) continue;
            if (recentsLabels.contains(label)) return Limiter.RECENTS;
            if (launcher && homeLabels.contains(label)) home = true;
        }
        return home ? HOME : null;
    }

    // null means a known transient event. UNKNOWN means a real change may
    // have happened, so it is unsafe to keep billing the previous window.
    String identify(AccessibilityEvent event, String current) {
        if (event.getPackageName() == null) return UNKNOWN;
        String pkg = event.getPackageName().toString();
        boolean own = pkg.equals(context.getPackageName());
        boolean launcher = homePackages.contains(pkg);
        boolean systemUi = "com.android.systemui".equals(pkg);
        int changes = event.getContentChangeTypes();
        if ((changes & (AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED
                | AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_TITLE
                | AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED)) != 0) {
            if (!launcher && !systemUi) return null;
            return paneScreen(launcher, systemUi, current, changes, event.getText(), homeTitles, recentsTitles);
        }
        if (event.getClassName() == null) return own ? null : UNKNOWN;
        String name = event.getClassName().toString();
        if (pkg.isEmpty() || name.isEmpty()) return own ? null : UNKNOWN;
        if (name.equals("android.inputmethodservice.SoftInputWindow")
                || name.equals("android.widget.Toast")
                || "com.android.systemui".equals(pkg) && (name.contains("VolumeDialog")
                    || name.endsWith(".VolumePanel"))) return null;
        if (launcher || systemUi || pkg.endsWith(".recents")) {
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
        if (own && !name.startsWith(pkg + ".")) {
            return null;
        }
        try {
            context.getPackageManager().getActivityInfo(component, 0);
            return pkg;
        } catch (PackageManager.NameNotFoundException | SecurityException ignored) {
            // Android reports our dialog's concrete class (e.g. OverlayWindows$1)
            // even while the underlying screen is Home. Only a declared activity
            // such as MainActivity or EmergencyActivity is a switch into Hour Back.
            return own || pkg.equals(current) ? null : UNKNOWN;
        }
    }
}
