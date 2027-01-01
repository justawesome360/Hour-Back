package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

final class SettingsExtras {
    private SettingsExtras() {}

    static void init(Context context) {
        Ui.init(context);
    }

    static void add(MainActivity activity, SettingsIndex index) {
        LinearLayout custom = index.group(R.drawable.hb_tune, "Fonts and popup buttons",
            "Import a font or reorder actions", "text appearance launcher arrange TTF OTF");
        change(custom, "Import a font · TTF or OTF", () -> LocalFont.choose(activity));
        change(custom, "Arrange popup buttons", () -> Appearance.arrange(activity));
        LinearLayout data = index.group(R.drawable.hb_backup, "Local backups",
            "Export, import and restore", "ZIP auto save automatic backup settings");
        boolean enabled = Ui.preferences(activity).getBoolean("auto_backup", true);
        CheckBox automatic = Forms.check(data, "Back up when leaving Hour Back", enabled);
        automatic.setEnabled(!Store.get(activity).allLocked());
        automatic.setOnCheckedChangeListener((button, checked) -> {
            if (!Store.get(activity).allLocked()) {
                Ui.preferences(activity).edit().putBoolean("auto_backup", checked).apply();
                if (checked) {
                    backup(activity);
                }
            }
        });
        Ui.add(data, Ui.label(activity, "The last three changed backups stay on this device. Export before uninstalling. Exported ZIPs include your photos and reminders. They are unencrypted, so keep them private.",
            14, Ui.MUTED, false), 4);
        Ui.add(data, Ui.button(activity, "Export settings", () -> Backups.choose(activity, true)), 6);
        change(data, "Import settings", () -> Backups.choose(activity, false));
        change(data, "Restore local backup", () -> Backups.list(activity));


    }

    static void about(MainActivity activity, LinearLayout parent) {
        LinearLayout about = parent;
        Ui.add(about, Ui.button(activity, "What’s new", () -> {
            String notes = "2.10.3\nRemoved Edit, Disable and Temporary pause from the blocker popup. " +
                "You can still manage each limiter in the Limiters tab.\n\n" +
                "2.10.2\nBlockers leave space for Android navigation and edge swipes, including when Home is blocked. " +
                "For wider gesture handles, adjust Space for edge gestures in Settings → Appearance.\n\n" +
                "2.10.1\nBlocker popups no longer create app cards in Recents. " +
                "Opening Recents hides the popup unless you enable Block access to Recents for a limiter. " +
                "Emergency unlock highlights typing mistakes in red.\n\n" +
                "2.10.0\nOpen Timers to run multiple countdowns, save presets and alternate work and rest rounds. " +
                "Pause, resume or add a minute from the notification. Choose a chime, alarm, popup or lock-screen alert.\n\n" +
                "2.9.5\nChoose panel and text colors in Settings → Panels. Add a text outline, " +
                "adjust its width or let Hour Back pick contrasting colors.\n\n" +
                "2.9.4\nOpen Settings → Panels to add a solid backing or blur the photo behind your text. " +
                "Preview changes without dimming the whole background.\n\n" +
                "2.9.3\nUse the arrows in Snooze presets to put your favorite choices first for reminders and alarms.\n\n" +
                "2.9.2\nRecents only counts when you enter it directly from a selected app. " +
                "Hour Back drops stale app reports after sleep or a long delay. Active blocks now show why they started.\n\n" +
                "2.9.1\nFixed an oversized progress bar that could hide Edit, Pause and More " +
                "when you had just one limiter.\n\n" +
                "2.9.0\nEdit a limiter and choose How to count time. Add up visits, start fresh on exit, " +
                "reset after a break or earn back a second for every second away.\n\n" +
                "In Settings, you can exclude Secure Folder and Private Space activity where Android allows it.\n\n" +
                "2.8.0\nChoose Customize alert in a limiter to save your sound and message. " +
                "Leave Notify after every block off to use it only when you tap Notify for this block.\n\n" +
                "The new layout keeps tabs at the bottom. Find a setting by name, check the time left on your limits, " +
                "and browse Stats by timeline or app.\n\n" +
                "2.7.0\nChoose a sound, chime count, notification or lock-screen popup when a block ends. " +
                "Try More snooze options for a delay, an exact date and time or a saved preset. " +
                "Completed reminders and alarms now stay crossed out in their tabs. Uncheck one to schedule it again.\n\n" +
                "2.6.0\nTap Notify when this timer is complete on a blocker for a one-time chime. " +
                "Edit a limiter to set a single chime, timed alarm with vibration or a chime every second. " +
                "Test the sound before saving.\n\n" +
                "2.5.0\nExpand Advanced features in each tab or editor for more controls. " +
                "In Stats, you can now opt in to failed unlock times with Android device administrator access. " +
                "This is off by default.\n\n" +
                "2.4.0\nOpen Stats and choose what gets logged. Review individual app sessions, " +
                "time per app and phone locks and unlocks by day. New detailed logging starts off.\n\n" +
                "2.3.0\nRepeat reminders every few minutes or hours, including after completion. " +
                "Choose phone sounds or local audio, pictures, GIFs and videos for alerts. " +
                "Restore deleted items in Tools → Trash and set how long to keep them.\n\n" +
                "2.2.0\nChoose which limiters lock your screen when a block starts. " +
                "After unlocking, the popup gives you five seconds by default. Change the delay or choose " +
                "to resume the countdown when you return under Advanced features.\n\n" +
                "2.1.0\nLock the screen from a blocker on Android 9 or newer. Leave room for edge gestures, " +
                "choose a countdown independently of warnings, and adjust brightness, contrast, saturation and dimming.\n\n" +
                "2.0.0\nCustom themes, blocker previews, more flexible limits, alarms and earned time. " +
                "Export your settings or restore an automatic backup.\n\n" +
                "1.2.0\nBlocker menus, a shortcut launcher, lock-screen alerts, photo backgrounds and timed emergency unlock.\n\n" +
                "1.1.0\nApp limits, reminders and alarms.\n\n1.0.1\nThe original coming soon button.";
            AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("What’s new").setMessage(notes)
                .setPositiveButton("Close", null).show();
            Backdrop.style(dialog);
        }), 0);
        Ui.add(about, Ui.button(activity, "Check for updates on GitHub", () -> open(activity,
            new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/justawesome360/Hour-Back/releases/latest")))), 0);
    }

    static boolean result(MainActivity activity, int request, int result, Intent data) {
        return LocalFont.result(activity, request, result, data) || Backups.result(activity, request, result, data);
    }

    static void backup(Context context) {
        if (Ui.preferences(context).getBoolean("auto_backup", true)) {
            Backups.automatic(context.getApplicationContext());
        }
    }

    private static void change(LinearLayout parent, String label, Runnable action) {
        Context context = parent.getContext();
        Button button = Ui.button(context, label, () -> {
            if (!Store.get(context).allLocked()) {
                action.run();
            }
        });
        button.setEnabled(!Store.get(context).allLocked());
        Ui.add(parent, button, 4);
    }

    interface OnSave {
        void save(AlertDialog dialog);
    }

    static void form(MainActivity activity, String title, LinearLayout content, OnSave save) {
        ScrollView area = wrap(activity, content);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(title).setView(area)
            .setNegativeButton("Cancel", null).setPositiveButton("Save", null).show();
        Backdrop.style(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (Store.get(activity).allLocked()) {
                dialog.dismiss();
                Toast.makeText(activity, "Changes are locked during this block.", Toast.LENGTH_SHORT).show();
            } else {
                save.save(dialog);
            }
        });
    }

    private static ScrollView wrap(Context context, LinearLayout content) {
        ScrollView area = new ScrollView(context);
        int gap = Ui.dp(context, 18);
        content.setPadding(gap, gap, gap, gap);
        area.addView(content);
        return area;
    }

    static void diagnostics(MainActivity activity) {
        LinearLayout items = Ui.column(activity);
        Uri app = Uri.fromParts("package", activity.getPackageName(), null);
        Runnable appInfo = () -> open(activity, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app));
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Permission diagnostics")
            .setView(wrap(activity, items)).setPositiveButton("Close", null).create();
        check(items, dialog, "App limiter", LimiterService.connected,
            () -> open(activity, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        android.view.accessibility.AccessibilityManager manager =
            activity.getSystemService(android.view.accessibility.AccessibilityManager.class);
        boolean website = false;
        for (android.accessibilityservice.AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (info.getResolveInfo() != null && info.getResolveInfo().serviceInfo != null
                && SiteService.class.getName().equals(info.getResolveInfo().serviceInfo.name)) website = true;
        }
        check(items, dialog, "Optional website filter", website,
            () -> open(activity, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        check(items, dialog, "Notifications", Alerts.notificationsAllowed(activity), appInfo);
        if (Build.VERSION.SDK_INT >= 26) {
            check(items, dialog, "High-priority alerts", Alerts.channelCanPopUp(activity), () -> Alerts.openAlertChannel(activity));
        }
        if (Build.VERSION.SDK_INT >= 31) {
            check(items, dialog, "Exact alarms", Alerts.exactAllowed(activity),
                () -> open(activity, new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app)));
        }
        check(items, dialog, "Display over other apps", Settings.canDrawOverlays(activity),
            () -> open(activity, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)));
        if (Build.VERSION.SDK_INT >= 34) {
            check(items, dialog, "Full-screen alerts", Alerts.fullScreenAllowed(activity), () -> Alerts.requestFullScreen(activity));
        }
        check(items, dialog, "Unrestricted battery use",
            activity.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(activity.getPackageName()), appInfo);
        dialog.show();
        Backdrop.style(dialog);
    }

    private static void check(LinearLayout items, AlertDialog dialog, String name, boolean granted, Runnable open) {
        Ui.add(items, Ui.button(items.getContext(), name + (granted ? " · On" : " · Off"), () -> {
            dialog.dismiss();
            open.run();
        }), 3);
    }

    private static void open(MainActivity activity, Intent intent) {
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity, "This action is unavailable on this device.", Toast.LENGTH_SHORT).show();
        }
    }
}
