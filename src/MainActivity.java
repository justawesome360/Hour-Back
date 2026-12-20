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
import android.widget.ArrayAdapter;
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
    private static final int LIMITERS = 0;
    private static final int REMINDERS = 1;
    private static final int ALARMS = 2;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<AlertPanel> activePanels = new ArrayList<>();
    private final ArrayList<Runnable> meters = new ArrayList<>();
    private final Button[] navigation = new Button[3];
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

        LinearLayout root = Ui.column(this);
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
        Button emergency = Ui.button(this, "Emergency unlock", this::emergency);
        emergency.setTextColor(Ui.AMBER);
        Ui.add(root, emergency, 2);

        LinearLayout nav = new LinearLayout(this);
        String[] names = {"Limiters", "Reminders", "Alarms"};
        for (int i = 0; i < names.length; i++) {
            int selected = i;
            navigation[i] = Ui.button(this, names[i], () -> {
                tab = selected;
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
        scroll.scrollTo(0, 0);
        render();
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

    private void emergency() {
        Alerts.emergency(this);
        render();
        Toast.makeText(this, "All limiters disabled. Active alerts silenced.", Toast.LENGTH_LONG).show();
    }

    private String stateKey() {
        StringBuilder state = new StringBuilder().append(tab);
        long now = System.currentTimeMillis();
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
        if (tab == LIMITERS) {
            renderLimiters();
        } else {
            renderSignals(tab == ALARMS);
        }
        if (previousY > 0) {
            scroll.post(() -> scroll.scrollTo(0, previousY));
        }
    }

    private void renderLimiters() {
        if (!LimiterService.connected) {
            LinearLayout permission = Ui.card(this);
            Ui.add(permission, Ui.label(this, "App limits need accessibility access", 17, Ui.TEXT, true), 0);
            Ui.add(permission, Ui.label(this, "Hour Back uses app names to track foreground time. It cannot read screen contents.",
                14, Ui.MUTED, false), 4);
            Ui.add(permission, Ui.button(this, "Open accessibility settings",
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))), 6);
            Ui.add(content, permission, 12);
        }
        Ui.add(content, Ui.button(this, "Add limiter", () -> editLimiter(null)), 14);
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

            boolean locked = limiter.locked(System.currentTimeMillis());
            if (limiter.strict) {
                Ui.add(card, Ui.label(this, locked ? "Locked until this block ends"
                    : "Changes locked during a block", 13, Ui.MUTED, false), 2);
            }
            Button edit = Ui.button(this, "Edit", () -> editLimiter(limiter));
            Button pause = Ui.button(this, "Temporary pause", () -> pauseLimiter(limiter));
            Button enable = Ui.button(this, limiter.enabled ? "Disable" : "Enable", () -> {
                if (limiter.setEnabled(!limiter.enabled, System.currentTimeMillis())) {
                    store.saveLimiters();
                }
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
        if (limiter.paused(now)) {
            return "Paused for " + Ui.duration(limiter.pauseUntil - now);
        }
        if (limiter.blocked(now)) {
            return "Blocked for " + Ui.duration(limiter.blockUntil - now);
        }
        return Ui.duration(limiter.allowanceMinutes * Limiter.MINUTE - limiter.usedMillis) + " left";
    }

    private void editLimiter(Limiter current) {
        if (current != null && current.locked(System.currentTimeMillis())) {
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
        Ui.add(form, Ui.button(this, "Choose apps", () -> pickApps(selected, selection)), 0);
        CheckBox strict = check(form, "Prevent edits, pauses, and disabling during an active block",
            current != null && current.strict);
        AlertDialog.Builder builder = editor(current == null ? "New limiter" : "Edit limiter", form);
        if (current != null) {
            builder.setNeutralButton("Delete", (dialog, which) -> confirmDelete(current));
        }
        AlertDialog dialog = builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            long now = System.currentTimeMillis();
            if (current != null && current.locked(now)) {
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
            Limiter limiter = current == null ? new Limiter() : current;
            if (current == null) {
                limiter.id = UUID.randomUUID().toString();
            }
            String name = title.getText().toString().trim();
            limiter.title = name.isEmpty() ? "App limiter" : name;
            limiter.allowanceMinutes = usageMinutes;
            limiter.blockMinutes = blockMinutes;
            limiter.packages = new LinkedHashSet<>(selected);
            limiter.strict = strict.isChecked();
            limiter.clearUsage();
            store.limiters.put(limiter.id, limiter);
            store.saveLimiters();
            dialog.dismiss();
            render();
        });
    }

    private void confirmDelete(Limiter limiter) {
        new AlertDialog.Builder(this).setTitle("Delete this limiter?")
            .setNegativeButton("Cancel", null).setPositiveButton("Delete", (dialog, which) -> {
                if (limiter.locked(System.currentTimeMillis())) {
                    toast("This limiter is locked until the block ends.");
                } else {
                    store.limiters.remove(limiter.id);
                    store.saveLimiters();
                }
                render();
            }).show();
    }

    private void pickApps(Set<String> selected, TextView label) {
        Map<String, String> apps = Apps.selectable(this);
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
        new AlertDialog.Builder(this).setTitle("Choose apps")
            .setMultiChoiceItems(names, checked, (dialog, index, enabled) -> checked[index] = enabled)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply", (dialog, action) -> {
                selected.clear();
                for (int i = 0; i < packages.length; i++) {
                    if (checked[i]) {
                        selected.add(packages[i]);
                    }
                }
                label.setText(selected.size() + " apps selected");
            }).show();
    }

    private void pauseLimiter(Limiter limiter) {
        LinearLayout form = form();
        EditText minutes = field(form, "Pause for minutes", "5", true);
        AlertDialog dialog = editor("Temporary pause", form).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Pause");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int duration = Ui.number(minutes, 1, 10_080);
            if (duration < 0) {
                return;
            }
            if (limiter.pause(duration, System.currentTimeMillis())) {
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
        Ui.add(content, Ui.button(this, alarms ? "Add alarm" : "Add reminder", () -> editSignal(null, alarms)), 12);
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
            Ui.add(card, Ui.button(this, "Edit", () -> editSignal(signal, alarms)), 5);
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
        date.setOnClickListener(view -> new DatePickerDialog(this, (picker, year, month, day) -> {
            selected.set(Calendar.DAY_OF_MONTH, 1);
            selected.set(Calendar.YEAR, year);
            selected.set(Calendar.MONTH, month);
            selected.set(Calendar.DAY_OF_MONTH, day);
            showDate.run();
        }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).show());
        time.setOnClickListener(view -> new TimePickerDialog(this, (picker, hour, minute) -> {
            selected.set(Calendar.HOUR_OF_DAY, hour);
            selected.set(Calendar.MINUTE, minute);
            showDate.run();
        }, selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), DateFormat.is24HourFormat(this)).show());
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
        Spinner sound = alarm ? null : spinner(form, "Sound", new String[] {"Simple chime", "Alarm until snoozed or completed"},
            current != null && current.looping ? 1 : 0);
        EditText snooze = field(form, "Default snooze minutes", current == null ? "5" : String.valueOf(current.snoozeMinutes), true);
        EditText confirm = field(form, "Completion countdown seconds", current == null ? "3" : String.valueOf(current.confirmSeconds), true);
        Ui.add(form, Ui.label(this, "Tap Completed to silence the sound, then confirm after the countdown.",
            13, Ui.MUTED, false), 6);
        AlertDialog.Builder builder = editor((current == null ? "New " : "Edit ") + kind, form);
        if (current != null) {
            builder.setNeutralButton("Delete", (dialog, which) -> {
                if (current.state == Signal.WAITING) {
                    Alerts.remove(this, current);
                }
                render();
            });
        }
        AlertDialog dialog = builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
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
            if (notification.isChecked() && !Alerts.notificationsAllowed(this)) {
                requestNotifications();
                return;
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
            signal.looping = alarm || sound.getSelectedItemPosition() == 1;
            signal.snoozeMinutes = snoozeTime;
            signal.confirmSeconds = confirmTime;
            if (!Alerts.schedule(this, signal)) {
                toast("Allow Alarms & reminders access, then save again.");
                return;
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

    private EditText field(LinearLayout parent, String label, String value, boolean numeric) {
        Ui.add(parent, Ui.label(this, label, 14, Ui.MUTED, false), 7);
        EditText input = Ui.field(this, value, numeric);
        input.setContentDescription(label);
        Ui.add(parent, input, 0);
        return input;
    }

    private CheckBox check(LinearLayout parent, String label, boolean value) {
        CheckBox check = new CheckBox(this);
        check.setText(label);
        check.setChecked(value);
        Ui.add(parent, check, 4);
        return check;
    }

    private Spinner spinner(LinearLayout parent, String label, String[] options, int position) {
        Ui.add(parent, Ui.label(this, label, 14, Ui.MUTED, false), 8);
        Spinner spinner = new Spinner(this);
        spinner.setContentDescription(label);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(position);
        spinner.setMinimumHeight(Ui.dp(this, 48));
        Ui.add(parent, spinner, 0);
        return spinner;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
