package com.justawesome360.comingsoon;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import static com.justawesome360.comingsoon.Forms.field;
import static com.justawesome360.comingsoon.Forms.check;
import static com.justawesome360.comingsoon.Forms.spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MainActivity extends Activity {
    static boolean visible;
    private static int shownTab;

    static boolean showing(Signal signal) {
        return visible && shownTab == (signal.alarm ? ALARMS : REMINDERS);
    }

    private static final int SETTINGS = 3;
    private LinearLayout root;
    private Backdrop.Picker picker;
    private Button emergency;
    private static final int LIMITERS = 0;
    private static final int REMINDERS = 1;
    private static final int ALARMS = 2;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<AlertPanel> activePanels = new ArrayList<>();
    private final ArrayList<Runnable> meters = new ArrayList<>();
    private final Button[] navigation = new Button[4];
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!renderedState.equals(stateKey())) {
                render();
            } else {
                for (Runnable meter : meters) {
                    meter.run();
                }
                for (AlertPanel panel : activePanels) {
                    panel.update();
                }
            }
            handler.postDelayed(this, 500);
        }
    };
    private Store store;
    private int tab;
    private ScrollView scroll;
    private LinearLayout content;
    private String renderedState = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = Store.get(this);
        tab = state == null ? LIMITERS : state.getInt("tab", LIMITERS);
        openSignal(getIntent());

        picker = new Backdrop.Picker(this);
        root = Ui.column(this);
        root.setBackgroundColor(Ui.BACKGROUND);
        int inset = Ui.dp(this, 16);
        root.setPadding(inset, inset, inset, inset);
        root.setOnApplyWindowInsetsListener((view, padding) -> {
            root.setPadding(inset + padding.getSystemWindowInsetLeft(),
                inset + padding.getSystemWindowInsetTop(), inset + padding.getSystemWindowInsetRight(),
                inset + padding.getSystemWindowInsetBottom());
            return padding.consumeSystemWindowInsets();
        });
        Ui.add(root, Ui.label(this, "Hour Back", 32, Ui.TEXT, true), 0);
        emergency = Ui.button(this, "Emergency unlock", () -> Emergency.request(this));
        emergency.setTextColor(Ui.AMBER);
        Ui.add(root, emergency, 2);

        LinearLayout nav = new LinearLayout(this);
        String[] names = {"Limiters", "Reminders", "Alarms", "Settings"};
        for (int i = 0; i < names.length; i++) {
            int selected = i;
            navigation[i] = Ui.button(this, names[i], () -> {
                tab = selected;
                shownTab = tab;
                AlertService.refreshIfRunning();
                scroll.scrollTo(0, 0);
                render();
            });
            navigation[i].setTextSize(13);
            navigation[i].setMinWidth(0);
            navigation[i].setPadding(0, 0, 0, 0);
            nav.addView(navigation[i], new LinearLayout.LayoutParams(0, -2, 1));
        }
        Ui.add(root, nav, 2);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = Ui.column(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        render();
        root.post(() -> openLimiter(getIntent()));
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt("tab", tab);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openSignal(intent);
        openLimiter(intent);
        scroll.scrollTo(0, 0);
        render();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (!picker.onResult(request, result, data)) {
            super.onActivityResult(request, result, data);
        }
    }

    private void openLimiter(Intent intent) {
        String id = intent.getStringExtra("limiter");
        if (id == null) {
            return;
        }
        intent.removeExtra("limiter");
        Limiter limiter = store.limiters.get(id);
        if (limiter == null) {
            return;
        }
        tab = LIMITERS;
        render();
        if (!store.locked(limiter)) {
            String control = intent.getStringExtra("control");
            if ("edit".equals(control)) {
                editLimiter(limiter);
            } else if ("pause".equals(control)) {
                pauseLimiter(limiter);
            }
        }
    }

    private void openSignal(Intent intent) {
        int id = intent.getIntExtra(Alerts.ID, -1);
        Signal signal = store.signals.get(id);
        if (signal == null && id == 0) {
            for (Signal candidate : store.signals.values()) {
                if (candidate.state != Signal.WAITING) {
                    signal = candidate;
                    break;
                }
            }
        }
        if (signal != null) {
            tab = signal.alarm ? ALARMS : REMINDERS;
        }
        intent.removeExtra(Alerts.ID);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        shownTab = tab;
        Alerts.restore(this);
        AlertService.resumeAlerts(this);
        Alerts.changed(this);
        render();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 500);
    }

    @Override
    protected void onPause() {
        visible = false;
        handler.removeCallbacks(tick);
        AlertService.refreshIfRunning();
        super.onPause();
    }

    private Button changeButton(String name, Runnable action) {
        Button button = Ui.button(this, name, () -> {
            if (allowChanges()) {
                action.run();
            }
        });
        button.setEnabled(!store.allLocked());
        return button;
    }

    private boolean allowChanges() {
        if (store.allLocked()) {
            toast("Changes are locked until the current block ends.");
            return false;
        }
        return true;
    }

    private AlertDialog show(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        Backdrop.style(dialog);
        return dialog;
    }

    private String stateKey() {
        StringBuilder state = new StringBuilder().append(tab);
        long now = System.currentTimeMillis();
        state.append(store.allLocked()).append(store.unlocked(now));
        if (tab == LIMITERS) {
            state.append(LimiterService.connected);
            for (Limiter limiter : store.limiters.values()) {
                state.append(limiter.id).append(limiter.enabled).append(limiter.blocked(now))
                    .append(limiter.paused(now));
            }
        } else {
            state.append(Alerts.exactAllowed(this)).append(Alerts.notificationsAllowed(this))
                .append(Settings.canDrawOverlays(this));
            for (Signal signal : store.signals.values()) {
                if (signal.alarm == (tab == ALARMS)) {
                    state.append('|').append(signal.id).append(':').append(signal.state).append(signal.quiet);
                }
            }
        }
        return state.toString();
    }

    private void render() {
        shownTab = tab;
        Backdrop.apply(root);
        int previousY = scroll.getScrollY();
        renderedState = stateKey();
        content.removeAllViews();
        activePanels.clear();
        meters.clear();
        for (int i = 0; i < navigation.length; i++) {
            navigation[i].setSelected(i == tab);
            navigation[i].setBackground(Ui.background(this, i == tab ? Ui.MINT : Ui.CARD, 12));
            navigation[i].setTextColor(i == tab ? Ui.BACKGROUND : Ui.TEXT);
        }
        if (store.unlocked(System.currentTimeMillis())) {
            Runnable remaining = () -> emergency.setText("Unlocked · " + Ui.duration(store.unlockUntil - System.currentTimeMillis()));
            remaining.run();
            meters.add(remaining);
            Ui.add(content, Ui.button(this, "Relock now", () -> {
                store.unlockFor(0);
                render();
            }), 8);
        } else {
            emergency.setText("Emergency unlock");
        }
        if (store.allLocked()) {
            Ui.add(content, Ui.label(this, "A limiter has locked all changes. Emergency unlock is available.",
                14, Ui.AMBER, false), 12);
        }
        if (tab == SETTINGS) {
            renderSettings();
        } else if (tab == LIMITERS) {
            renderLimiters();
        } else {
            renderSignals(tab == ALARMS);
        }
        if (previousY > 0) {
            scroll.post(() -> scroll.scrollTo(0, previousY));
        }
    }

    private void styleAndShow(android.app.Dialog dialog) {
        dialog.show();
        Backdrop.style(dialog);
    }

    private void renderSettings() {
        LinearLayout alerts = Ui.card(this);
        Ui.add(content, alerts, 12);
        Ui.add(alerts, Ui.label(this, "Alarms and reminders", 18, Ui.TEXT, true), 0);
        Ui.add(alerts, Ui.label(this, "Enable a setting here for every alert, or leave it off and choose for each one.",
            14, Ui.MUTED, false), 6);
        CheckBox showAll = check(alerts, "Show all on lock screen", store.showAllOnLockScreen);
        CheckBox wakeAll = check(alerts, "Wake screen for all", store.wakeForAll);
        Ui.add(alerts, Ui.label(this, "When Wake screen is off, tap the lock-screen notification after waking your phone.",
            14, Ui.MUTED, false), 4);
        showAll.setEnabled(!store.allLocked());
        wakeAll.setEnabled(!store.allLocked());
        showAll.setOnClickListener(v -> {
            if (allowChanges()) {
                store.showAllOnLockScreen = showAll.isChecked();
                store.saveSettings();
                Alerts.changed(this);
            }
            render();
        });
        wakeAll.setOnClickListener(v -> {
            if (allowChanges()) {
                store.wakeForAll = wakeAll.isChecked();
                store.saveSettings();
                Alerts.changed(this);
            }
            render();
        });
        if (!Alerts.notificationsAllowed(this)) {
            Ui.add(alerts, changeButton("Enable notifications", this::requestNotifications), 4);
        } else if (!Alerts.channelCanPopUp(this)) {
            Ui.add(alerts, Ui.label(this, "Lock-screen popups need High importance for Reminder and alarm alerts.",
                14, Ui.AMBER, false), 6);
            Ui.add(alerts, changeButton("Open alert channel settings", () -> Alerts.openAlertChannel(this)), 4);
        }
        if (!Alerts.fullScreenAllowed(this)) {
            Ui.add(alerts, changeButton("Allow full-screen alerts", () -> Alerts.requestFullScreen(this)), 4);
        }

        LinearLayout launch = Ui.card(this);
        Ui.add(content, launch, 12);
        Ui.add(launch, Ui.label(this, "Popup launcher", 18, Ui.TEXT, true), 0);
        TextView count = Ui.label(this, store.defaultApps.size() + " apps selected", 14, Ui.MUTED, false);
        Ui.add(launch, count, 6);
        Ui.add(launch, changeButton("Choose default apps", () -> {
            Set<String> selected = new LinkedHashSet<>(store.defaultApps);
            pickApps(selected, count, true, () -> {
                if (allowChanges()) {
                    store.defaultApps = selected;
                    store.saveSettings();
                }
                render();
            });
        }), 6);

        LinearLayout focus = Ui.card(this);
        Ui.add(content, focus, 12);
        Ui.add(focus, Ui.label(this, "During a block", 18, Ui.TEXT, true), 0);
        CheckBox warn = check(focus, "Show a reminder when I open Android Settings", store.warnInSettings);
        warn.setEnabled(!store.allLocked());
        warn.setOnClickListener(v -> {
            if (allowChanges()) {
                store.warnInSettings = warn.isChecked();
                store.saveSettings();
            }
            render();
        });
        if (store.warnInSettings) {
            Ui.add(focus, Ui.label(this, store.warning, 15, Ui.MUTED, false), 6);
            Ui.add(focus, changeButton("Edit reminder text", this::editWarning), 6);
        }
        Ui.add(focus, Ui.label(this, "Emergency unlock requires " + store.challengeLength + " letters.",
            14, Ui.MUTED, false), 10);
        Ui.add(focus, changeButton("Change unlock requirement", () -> Emergency.configure(this)), 6);
        picker.appearance(content, this::render, () -> !store.allLocked());
    }

    private void editWarning() {
        LinearLayout form = form();
        EditText message = field(form, "Message", store.warning, false);
        message.setSingleLine(false);
        message.setMaxLines(5);
        AlertDialog dialog = show(editor("Android Settings reminder", form));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (allowChanges()) {
                String custom = message.getText().toString().trim();
                store.warning = custom.isEmpty() ? Store.DEFAULT_WARNING : custom;
                store.saveSettings();
            }
            dialog.dismiss();
            render();
        });
    }

    private void renderLimiters() {
        if (!LimiterService.connected) {
            LinearLayout permission = Ui.card(this);
            Ui.add(permission, Ui.label(this, "App limits need accessibility access", 17, Ui.TEXT, true), 0);
            Ui.add(permission, Ui.label(this, "Hour Back uses app names and launcher announcements to track foreground time. It does not inspect screen contents.",
                14, Ui.MUTED, false), 4);
            Ui.add(permission, Ui.button(this, "Open accessibility settings",
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))), 6);
            Ui.add(content, permission, 12);
        }
        Ui.add(content, changeButton("Add limiter", () -> editLimiter(null)), 14);
        if (store.limiters.isEmpty()) {
            Ui.add(content, Ui.label(this, "Set a shared time allowance for the apps you select.", 15, Ui.MUTED, false), 8);
        }
        Map<String, String> apps = Apps.selectable(this);
        for (Limiter limiter : store.limiters.values()) {
            LinearLayout card = Ui.card(this);
            Ui.add(card, Ui.label(this, limiter.title, 21, Ui.TEXT, true), 0);
            ArrayList<String> names = new ArrayList<>();
            for (String pkg : limiter.packages) {
                names.add(apps.containsKey(pkg) ? apps.get(pkg) : pkg);
            }
            Ui.add(card, Ui.label(this, TextUtils.join(", ", names), 14, Ui.MUTED, false), 4);
            Ui.add(card, Ui.label(this, limiter.allowanceMinutes + " min of use · " + limiter.blockMinutes + " min block",
                15, Ui.TEXT, false), 8);
            TextView status = Ui.label(this, "", 14, Ui.MINT, true);
            Runnable update = () -> status.setText(limiterStatus(limiter));
            meters.add(update);
            update.run();
            Ui.add(card, status, 4);

            boolean locked = store.locked(limiter);
            if (limiter.lockMode != Limiter.LOCK_NONE) {
                Ui.add(card, Ui.label(this, locked ? "Locked until this block ends"
                    : limiter.lockMode == Limiter.LOCK_ALL ? "Locks all changes during a block"
                    : "Locks this limiter during a block", 13, Ui.MUTED, false), 2);
            }
            Button edit = Ui.button(this, "Edit", () -> editLimiter(limiter));
            Button pause = Ui.button(this, "Temporary pause", () -> pauseLimiter(limiter));
            Button enable = Ui.button(this, limiter.enabled ? "Disable" : "Enable", () -> {
                store.toggle(limiter);
                render();
            });
            edit.setEnabled(!locked);
            pause.setEnabled(limiter.enabled && !locked);
            enable.setEnabled(!locked);
            Ui.add(card, edit, 6);
            Ui.add(card, pause, 0);
            Ui.add(card, enable, 0);
            Ui.add(content, card, 10);
        }
    }

    private String limiterStatus(Limiter limiter) {
        long now = System.currentTimeMillis();
        if (!limiter.enabled) {
            return "Disabled";
        }
        if (store.unlocked(now)) {
            return "Suspended during emergency unlock";
        }
        if (limiter.paused(now)) {
            return "Paused for " + Ui.duration(limiter.pauseUntil - now);
        }
        if (limiter.blocked(now)) {
            return "Blocked for " + Ui.duration(limiter.blockUntil - now);
        }
        return Ui.duration(limiter.allowanceMinutes * Limiter.MINUTE - limiter.usedMillis) + " left";
    }

    private void editLimiter(Limiter current) {
        if (store.locked(current)) {
            render();
            return;
        }
        LinearLayout form = form();
        EditText title = field(form, "Name", current == null ? "" : current.title, false);
        EditText allowance = field(form, "Minutes of use", current == null ? "20" : String.valueOf(current.allowanceMinutes), true);
        EditText block = field(form, "Minutes to block", current == null ? "10" : String.valueOf(current.blockMinutes), true);
        Set<String> selected = new LinkedHashSet<>();
        if (current != null) {
            selected.addAll(current.packages);
        }
        TextView selection = Ui.label(this, selected.size() + " apps selected", 14, Ui.MUTED, false);
        Ui.add(form, selection, 10);
        Ui.add(form, Ui.button(this, "Choose apps", () -> pickApps(selected, selection, false, null)), 0);
        CheckBox recents = check(form, "Count time in Recents", current != null && current.countRecents);
        Ui.add(form, Ui.label(this, "Counts time in Recents when your launcher reports it. If you hit the limit there, Hour Back takes you Home once. You can reopen Recents.",
            13, Ui.MUTED, false), 0);
        Spinner lockMode = spinner(form, "During a block", new String[] {
            "Lock this limiter", "Lock changes across Hour Back", "Allow changes"
        }, current == null ? Limiter.LOCK_THIS : current.lockMode);
        CheckBox home = check(form, "Block the home screen", current != null && current.blockHome);
        Ui.add(form, Ui.label(this, "While Home is blocked, dismissing the popup brings it right back. Use Open Hour Back to enter the app.",
            13, Ui.MUTED, false), 0);
        Spinner launcher = spinner(form, "Popup launcher", new String[] {
            "Off", "Default apps", "Choose for this limiter", "All installed apps"
        }, current == null ? Limiter.LAUNCHER_OFF : current.launcher);
        Set<String> shortcuts = new LinkedHashSet<>();
        if (current != null) {
            shortcuts.addAll(current.shortcuts);
        }
        LinearLayout customize = Ui.column(this);
        TextView shortcutCount = Ui.label(this, shortcuts.size() + " apps selected", 14, Ui.MUTED, false);
        Ui.add(customize, shortcutCount, 4);
        Ui.add(customize, Ui.button(this, "Choose shortcuts", () -> pickApps(shortcuts, shortcutCount, true, null)), 2);
        Ui.add(form, customize, 0);
        customize.setVisibility(View.GONE);
        launcher.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int index, long id) {
                customize.setVisibility(index == Limiter.LAUNCHER_CUSTOM ? View.VISIBLE : View.GONE);
            }
        });
        home.setOnCheckedChangeListener((button, checked) -> {
            if (checked && launcher.getSelectedItemPosition() == Limiter.LAUNCHER_OFF) {
                launcher.setSelection(store.defaultApps.isEmpty() ? Limiter.LAUNCHER_ALL : Limiter.LAUNCHER_DEFAULT);
            }
        });
        EditText message = field(form, "Popup message (optional)", current == null ? "" : current.message, false);
        message.setSingleLine(false);
        message.setMaxLines(4);
        Backdrop.Selection art = picker.limiter(form, current == null ? "" : current.image);
        AlertDialog.Builder builder = editor(current == null ? "New limiter" : "Edit limiter", form);
        if (current != null) {
            builder.setNeutralButton("Delete", (dialog, which) -> confirmDelete(current));
        }
        AlertDialog dialog = show(builder);
        dialog.setOnDismissListener(ignored -> art.close());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (store.locked(current)) {
                toast("This limiter is locked until the block ends.");
                dialog.dismiss();
                render();
                return;
            }
            int usageMinutes = Ui.number(allowance, 1, 10_080);
            int blockMinutes = Ui.number(block, 1, 10_080);
            if (usageMinutes < 0 || blockMinutes < 0) {
                return;
            }
            if (selected.isEmpty()) {
                toast("Choose at least one app.");
                return;
            }
            if (!art.ready()) {
                toast("Please wait for the image to finish loading.");
                return;
            }
            int launcherMode = launcher.getSelectedItemPosition();
            if (launcherMode == Limiter.LAUNCHER_CUSTOM && shortcuts.isEmpty()) {
                toast("Choose at least one shortcut.");
                return;
            }
            if (launcherMode == Limiter.LAUNCHER_DEFAULT && store.defaultApps.isEmpty()) {
                toast("Choose default apps in Settings first.");
                return;
            }
            Limiter limiter = current == null ? new Limiter() : current;
            if (current == null) {
                limiter.id = UUID.randomUUID().toString();
            }
            String name = title.getText().toString().trim();
            limiter.title = name.isEmpty() ? "App limiter" : name;
            limiter.allowanceMinutes = usageMinutes;
            limiter.blockMinutes = blockMinutes;
            limiter.packages = new LinkedHashSet<>(selected);
            limiter.lockMode = lockMode.getSelectedItemPosition();
            limiter.blockHome = home.isChecked();
            limiter.countRecents = recents.isChecked();
            limiter.launcher = launcherMode;
            limiter.shortcuts = shortcuts;
            limiter.message = message.getText().toString().trim();
            String oldImage = limiter.image;
            limiter.image = art.id();
            store.limiters.put(limiter.id, limiter);
            store.saveLimiters();
            if (!oldImage.equals(limiter.image)) {
                Backdrop.delete(this, oldImage);
            }
            dialog.dismiss();
            render();
        });
    }

    private void confirmDelete(Limiter limiter) {
        show(new AlertDialog.Builder(this).setTitle("Delete this limiter?")
            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (dialog, which) -> {
                if (store.locked(limiter)) {
                    toast("This limiter is locked until the block ends.");
                } else {
                    store.limiters.remove(limiter.id);
                    Backdrop.delete(this, limiter.image);
                    store.saveLimiters();
                }
                render();
            }));
    }

    private void pickApps(Set<String> selected, TextView label, boolean launcher, Runnable onSave) {
        Map<String, String> apps = launcher ? Apps.launchable(this) : Apps.selectable(this);
        for (String packageName : selected) {
            if (!apps.containsKey(packageName)) {
                apps.put(packageName, packageName + " (unavailable)");
            }
        }
        String[] packages = apps.keySet().toArray(new String[0]);
        CharSequence[] names = apps.values().toArray(new CharSequence[0]);
        boolean[] checked = new boolean[packages.length];
        for (int i = 0; i < packages.length; i++) {
            checked[i] = selected.contains(packages[i]);
        }
        show(new AlertDialog.Builder(this).setTitle("Choose apps")
            .setMultiChoiceItems(names, checked, (dialog, index, enabled) -> checked[index] = enabled)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply", (dialog, action) -> {
                selected.clear();
                for (int i = 0; i < packages.length; i++) {
                    if (checked[i]) {
                        selected.add(packages[i]);
                    }
                }
                label.setText(selected.size() + " apps selected");
                if (onSave != null) {
                    onSave.run();
                }
            }));
    }

    private void pauseLimiter(Limiter limiter) {
        LinearLayout form = form();
        EditText minutes = field(form, "Pause for minutes", "5", true);
        AlertDialog dialog = show(editor("Temporary pause", form));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Pause");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int duration = Ui.number(minutes, 1, 10_080);
            if (duration < 0) {
                return;
            }
            long now = System.currentTimeMillis();
            if (!store.locked(limiter) && limiter.pause(duration, now, store.unlocked(now))) {
                store.saveLimiters();
            } else {
                toast("This limiter cannot be paused right now.");
            }
            dialog.dismiss();
            render();
        });
    }

    private void renderSignals(boolean alarms) {
        for (Signal signal : store.signals.values()) {
            if (signal.alarm == alarms && signal.state != Signal.WAITING) {
                AlertPanel panel = new AlertPanel(this, signal, this::render, false);
                activePanels.add(panel);
                Ui.add(content, panel.view, 12);
            }
        }
        if (!Alerts.exactAllowed(this)) {
            permission("Alarms & reminders access", "Allow exact times and snoozes.",
                "Allow scheduling", this::requestExact);
        }
        Ui.add(content, changeButton(alarms ? "Add alarm" : "Add reminder", () -> editSignal(null, alarms)), 12);
        boolean any = false;
        for (Signal signal : store.signals.values()) {
            if (signal.alarm != alarms) {
                continue;
            }
            any = true;
            if (signal.state != Signal.WAITING) {
                continue;
            }
            LinearLayout card = Ui.card(this);
            Ui.add(card, Ui.label(this, signal.title, 20, Ui.TEXT, true), 0);
            Ui.add(card, Ui.label(this, displayDate(signal.dueAt), 15, Ui.MINT, false), 4);
            String presentation = signal.notification && signal.popup ? "Notification and popup"
                : signal.popup ? "Popup" : "Notification";
            Ui.add(card, Ui.label(this, presentation + (signal.looping ? " · Alarm sound" : " · Chime"),
                14, Ui.MUTED, false), 4);
            Ui.add(card, changeButton("Edit", () -> editSignal(signal, alarms)), 5);
            Ui.add(content, card, 10);
        }
        if (!any) {
            Ui.add(content, Ui.label(this, alarms ? "Set a one-time alarm." : "Schedule a reminder for a date or a time from now.",
                15, Ui.MUTED, false), 8);
        }
    }

    private void permission(String name, String details, String button, Runnable action) {
        LinearLayout card = Ui.card(this);
        Ui.add(card, Ui.label(this, name, 17, Ui.TEXT, true), 0);
        Ui.add(card, Ui.label(this, details, 14, Ui.MUTED, false), 4);
        Ui.add(card, Ui.button(this, button, action), 4);
        Ui.add(content, card, 10);
    }

    private void editSignal(Signal current, boolean alarm) {
        LinearLayout form = form();
        String kind = alarm ? "alarm" : "reminder";
        EditText title = field(form, "Name", current == null ? "" : current.title, false);
        Calendar selected = Calendar.getInstance();
        selected.setTimeInMillis(current == null ? System.currentTimeMillis() + 5 * Limiter.MINUTE : current.dueAt);
        selected.set(Calendar.SECOND, 0);
        selected.set(Calendar.MILLISECOND, 0);
        Spinner mode = null;
        if (!alarm) {
            mode = spinner(form, "When", new String[] {"Date and time", "Minutes from now", "Hours from now", "Days from now"}, 0);
        }
        LinearLayout absolute = Ui.column(this);
        Button date = Ui.button(this, "", () -> {});
        Button time = Ui.button(this, "", () -> {});
        Runnable showDate = () -> {
            date.setText(DateFormat.getMediumDateFormat(this).format(selected.getTime()));
            time.setText(DateFormat.getTimeFormat(this).format(selected.getTime()));
        };
        date.setOnClickListener(view -> styleAndShow(new DatePickerDialog(this, (picker, year, month, day) -> {
            selected.set(Calendar.DAY_OF_MONTH, 1);
            selected.set(Calendar.YEAR, year);
            selected.set(Calendar.MONTH, month);
            selected.set(Calendar.DAY_OF_MONTH, day);
            showDate.run();
        }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH))));
        time.setOnClickListener(view -> styleAndShow(new TimePickerDialog(this, (picker, hour, minute) -> {
            selected.set(Calendar.HOUR_OF_DAY, hour);
            selected.set(Calendar.MINUTE, minute);
            showDate.run();
        }, selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), DateFormat.is24HourFormat(this))));
        Ui.add(absolute, date, 4);
        Ui.add(absolute, time, 0);
        Ui.add(form, absolute, 3);
        showDate.run();

        LinearLayout relative = Ui.column(this);
        EditText offset = field(relative, "Amount from now", "5", true);
        Ui.add(form, relative, 0);
        relative.setVisibility(View.GONE);
        Spinner scheduleMode = mode;
        if (mode != null) {
            mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int index, long id) {
                    absolute.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
                    relative.setVisibility(index == 0 ? View.GONE : View.VISIBLE);
                }
            });
        }
        CheckBox notification = check(form, "Notification", current == null || current.notification);
        CheckBox popup = check(form, "Popup over other apps", current != null && current.popup);
        CheckBox lockScreen = check(form, "Show on lock screen", store.showAllOnLockScreen
            || (current != null && current.showOnLockScreen));
        CheckBox wake = check(form, "Wake screen", store.wakeForAll || (current != null && current.wakeScreen));
        lockScreen.setEnabled(!store.showAllOnLockScreen);
        wake.setEnabled(!store.wakeForAll);
        if (store.showAllOnLockScreen || store.wakeForAll) {
            Ui.add(form, Ui.label(this, "Global alert options are controlled in Settings.", 13, Ui.MUTED, false), 4);
        }
        Spinner sound = alarm ? null : spinner(form, "Sound", new String[] {"Simple chime", "Alarm until snoozed or completed"},
            current != null && current.looping ? 1 : 0);
        EditText snooze = field(form, "Default snooze minutes", current == null ? "5" : String.valueOf(current.snoozeMinutes), true);
        EditText confirm = field(form, "Completion countdown seconds", current == null ? "3" : String.valueOf(current.confirmSeconds), true);
        Ui.add(form, Ui.label(this, "Tap Completed to silence the sound, then confirm after the countdown.",
            13, Ui.MUTED, false), 6);
        AlertDialog.Builder builder = editor((current == null ? "New " : "Edit ") + kind, form);
        if (current != null) {
            builder.setNeutralButton("Delete", (dialog, which) -> {
                if (current.state == Signal.WAITING && allowChanges()) {
                    Alerts.remove(this, current);
                }
                render();
            });
        }
        AlertDialog dialog = show(builder);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (!allowChanges()) {
                dialog.dismiss();
                return;
            }
            if (current != null && current.state != Signal.WAITING) {
                toast("This " + kind + " is already due.");
                dialog.dismiss();
                render();
                return;
            }
            int snoozeTime = Ui.number(snooze, 1, 10_080);
            int confirmTime = Ui.number(confirm, 0, 600);
            if (snoozeTime < 0 || confirmTime < 0) {
                return;
            }
            if (!notification.isChecked() && !popup.isChecked()) {
                toast("Choose notification, popup, or both.");
                return;
            }
            int choice = scheduleMode == null ? 0 : scheduleMode.getSelectedItemPosition();
            long now = System.currentTimeMillis();
            long due = selected.getTimeInMillis();
            if (choice != 0) {
                int amount = Ui.number(offset, 1, 10_080);
                if (amount < 0) {
                    return;
                }
                long unit = choice == 1 ? Limiter.MINUTE : choice == 2 ? Limiter.MINUTE * 60 : Limiter.MINUTE * 1_440;
                due = now + amount * unit;
            }
            if (due <= now) {
                toast("Choose a future time.");
                return;
            }
            if (!Alerts.exactAllowed(this)) {
                requestExact();
                return;
            }
            if (notification.isChecked() || lockScreen.isChecked()) {
                if (!Alerts.notificationsAllowed(this)) {
                    requestNotifications();
                    return;
                }
                if (!Alerts.channelEnabled(this)) {
                    toast("Enable Reminder and alarm alerts, then save again.");
                    Alerts.openAlertChannel(this);
                    return;
                }
            }
            if (popup.isChecked() && !Settings.canDrawOverlays(this)) {
                toast("Allow Hour Back to display over other apps, then save again.");
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri()));
                return;
            }
            Signal signal = new Signal();
            signal.id = current == null ? store.allocateSignalId() : current.id;
            String name = title.getText().toString().trim();
            signal.title = name.isEmpty() ? (alarm ? "Alarm" : "Reminder") : name;
            signal.alarm = alarm;
            signal.dueAt = due;
            signal.notification = notification.isChecked();
            signal.popup = popup.isChecked();
            signal.showOnLockScreen = store.showAllOnLockScreen ? current != null && current.showOnLockScreen : lockScreen.isChecked();
            signal.wakeScreen = store.wakeForAll ? current != null && current.wakeScreen : wake.isChecked();
            signal.looping = alarm || sound.getSelectedItemPosition() == 1;
            signal.snoozeMinutes = snoozeTime;
            signal.confirmSeconds = confirmTime;
            if (!Alerts.schedule(this, signal)) {
                toast("Allow Alarms & reminders access, then save again.");
                return;
            }
            if (lockScreen.isChecked() && !Alerts.fullScreenAllowed(this)) {
                Alerts.requestFullScreen(this);
            } else if (lockScreen.isChecked() && !Alerts.channelCanPopUp(this)) {
                toast("Set Reminder and alarm alerts to High for lock-screen popups.");
                Alerts.openAlertChannel(this);
            }
            store.signals.put(signal.id, signal);
            store.saveSignals();
            dialog.dismiss();
            render();
        });
    }

    private void requestExact() {
        if (Build.VERSION.SDK_INT >= 31) {
            toast("Allow Hour Back to set alarms and reminders.");
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri()));
        }
    }

    private void requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            && !getPreferences(MODE_PRIVATE).getBoolean("notification_requested", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notification_requested", true).apply();
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 4);
        } else {
            toast("Allow Hour Back notifications, then save again.");
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()));
        }
    }

    private Uri packageUri() {
        return Uri.fromParts("package", getPackageName(), null);
    }

    private String displayDate(long time) {
        Date date = new Date(time);
        return DateFormat.getMediumDateFormat(this).format(date) + " · " + DateFormat.getTimeFormat(this).format(date);
    }

    private LinearLayout form() {
        LinearLayout form = Ui.column(this);
        int spacing = Ui.dp(this, 20);
        form.setPadding(spacing, spacing / 2, spacing, spacing);
        return form;
    }

    private AlertDialog.Builder editor(String title, LinearLayout form) {
        ScrollView area = new ScrollView(this);
        area.addView(form);
        return new AlertDialog.Builder(this).setTitle(title).setView(area)
            .setNegativeButton("Cancel", null).setPositiveButton("Save", null);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
