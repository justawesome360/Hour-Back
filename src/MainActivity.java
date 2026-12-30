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

    private static final int STATS = 3, SETTINGS = 4;
    private StatsView stats;
    private LinearLayout root;
    private Backdrop.Picker picker;
    private Button emergency;
    private static final int LIMITERS = 0;
    private static final int REMINDERS = 1;
    private static final int ALARMS = 2;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<AlertPanel> activePanels = new ArrayList<>();
    private int openedSignalId = -1;
    private final ArrayList<Runnable> meters = new ArrayList<>();
    private final Button[] navigation = new Button[5];
    private BlockEndOptions endEditor;
    private boolean[] expanded = new boolean[navigation.length];

    Advanced advanced(LinearLayout parent, String summary) {
        int section = tab;
        return new Advanced(parent, summary, expanded[section], open -> expanded[section] = open);
    }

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
        SettingsExtras.init(this);
        store = Store.get(this);
        stats = new StatsView(this, this::render);
        tab = state == null ? LIMITERS : state.getInt("tab", LIMITERS);
        if (state != null && state.getBooleanArray("expanded") != null) expanded = state.getBooleanArray("expanded");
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
        LinearLayout header = new LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.addView(Ui.label(this, "Hour Back", 28, Ui.TEXT, true), new LinearLayout.LayoutParams(0,-2,1));
        header.addView(Ui.button(this, "Tools", this::tools));
        Ui.add(root, header, 0);
        emergency = Ui.button(this, "Emergency unlock", () -> Emergency.request(this));
        emergency.setTextColor(Ui.AMBER);
        Ui.add(root, emergency, 2);

        android.widget.HorizontalScrollView tabs = new android.widget.HorizontalScrollView(this);
        tabs.setFillViewport(true);
        LinearLayout nav = new LinearLayout(this);
        String[] names = {"Limiters", "Reminders", "Alarms", "Stats", "Settings"};
        for (int i = 0; i < names.length; i++) {
            int selected = i;
            navigation[i] = Ui.button(this, names[i], () -> {
                tab = selected;
                if (tab == STATS) stats.today();
                shownTab = tab;
                AlertService.refreshIfRunning();
                scroll.scrollTo(0, 0);
                render();
            });
            navigation[i].setTextSize(13);
            navigation[i].setLetterSpacing(0);
            navigation[i].setSingleLine();
            navigation[i].setMinWidth(0);
            navigation[i].setMinimumWidth(Ui.dp(this, 48));
            int side = Ui.dp(this, 4);
            navigation[i].setPadding(side, 0, side, 0);
            nav.addView(navigation[i], new LinearLayout.LayoutParams(-2, -2, 1));
        }
        tabs.addView(nav);
        Ui.add(root, tabs, 2);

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
        state.putBooleanArray("expanded", expanded);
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
        if (request == UnlockAdmin.REQUEST) {
            UnlockAdmin.result(this, result);
            return;
        }
        if (AlertMedia.result(this, request, result, data)) return;
        if (!SettingsExtras.result(this, request, result, data) && !picker.onResult(request, result, data)) {
            super.onActivityResult(request, result, data);
        }
    }

    @Override protected void onDestroy() {
        AlertMedia.cancelPicker(this);
        super.onDestroy();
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
        if ("rewards".equals(intent.getStringExtra("control"))) {
            Rewards.open(this);
            return;
        }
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
            openedSignalId = signal.id;
        }
        intent.removeExtra(Alerts.ID);
    }

    @Override
    protected void onResume() {
        super.onResume();
        UnlockAdmin.reconcile(this);
        visible = true;
        shownTab = tab;
        store.refresh(System.currentTimeMillis());
        Trash.sweep(store);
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
        if (endEditor != null) endEditor.stop();
        for (AlertPanel panel : activePanels) panel.pauseMedia();
        handler.removeCallbacks(tick);
        AlertService.refreshIfRunning();
        TimeWidget.update(this, true);
        SettingsExtras.backup(this);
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
        store.refresh(now);
        state.append(store.passActive(now)).append(store.preferences.getLong("phaseEnd",0));
        state.append(store.allLocked()).append(store.unlocked(now)).append(BlockSoundService.active());
        if (tab == LIMITERS) {
            state.append(LimiterService.connected);
            for (Limiter limiter : store.limiters.values()) {
                state.append(limiter.id).append(limiter.changeAt).append(limiter.enabled).append(limiter.blocked(now))
                    .append(limiter.paused(now));
            }
        } else if (tab == STATS) {
            state.append(LimiterService.connected).append(stats.state());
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
        if (tab == STATS) stats.controls(content);
        if (BlockSoundService.active()) {
            Ui.add(content, Ui.button(this, "Dismiss block alert and stop sound", () -> {
                BlockSoundService.silence();
                render();
            }), 8);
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
        if (store.passActive(System.currentTimeMillis())) {
            Button pass = Ui.button(this, "", () -> {
                store.preferences.edit().remove("passUntil").apply();
                render();
            });
            Runnable showPass = () -> pass.setText("Relock pass · " + Ui.duration(store.preferences.getLong("passUntil",0)-System.currentTimeMillis()));
            showPass.run();
            meters.add(showPass);
            Ui.add(content, pass, 4);
        }
        if (!Profiles.status(this).isEmpty()) {
            Button focus = Ui.button(this, Profiles.status(this), () -> Profiles.open(this));
            meters.add(() -> focus.setText(Profiles.status(this)));
            Ui.add(content, focus, 4);
        }
        if (store.allLocked()) {
            Ui.add(content, Ui.label(this, "A limiter has locked all changes. Emergency unlock is available.",
                14, Ui.AMBER, false), 12);
        }
        if (tab == SETTINGS) {
            renderSettings();
        } else if (tab == STATS) {
            stats.render(content);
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

    private void tools() {
        Panel menu = new Panel(this,"Tools");
        menu.button("Focus profiles & Pomodoro", () -> { menu.close(); Profiles.open(this); });
        if (Rewards.enabled(this)) menu.button("Time bank", () -> { menu.close(); Rewards.open(this); });
        menu.button("Stats", () -> { menu.close(); navigation[STATS].performClick(); });
        menu.button("Trash", () -> { menu.close(); openTrash(); });
        menu.button("Settings", () -> {
            menu.close();
            navigation[SETTINGS].performClick();
        });
        LinearLayout more = new Advanced(menu.box, "Website blocking and emergency history").body;
        Ui.add(more, Ui.button(this, "Website blocking", () -> { menu.close(); SiteService.settings(this); }), 6);
        Ui.add(more, Ui.button(this, "Emergency unlock history", () -> {
            menu.close();
            Panel log = new Panel(this,"Emergency history");
            log.text(store.preferences.getString("emergencyLog","No unlocks yet."));
            log.edit("Move history to Trash", () -> {
                String history = store.preferences.getString("emergencyLog", "");
                if (!history.isEmpty()) Trash.add(this, TrashBin.HISTORY, "Emergency unlock log", Trash.data("history", history));
                store.preferences.edit().remove("emergencyLog").apply();
                log.close();
            });
            log.open();
        }), 4);
        menu.open();
    }

    private void openTrash() {
        deletedAlert = null;
        render();
        TrashPanel.open(this, this::render);
    }

    private void renderSettings() {
        Ui.add(content, Ui.button(this, "Trash · manage deleted items", this::openTrash), 8);
        picker.appearance(content, this::render, () -> !store.allLocked());
        LinearLayout extras = Ui.column(this);
        SettingsExtras.add(this, content, extras);
        LinearLayout more = advanced(content, "Time bank, alert defaults, popup launcher, emergency unlock and backups").body;
        Rewards.settings(this, more, this::render);
        alertDefaults(more);
        LinearLayout launch = Ui.card(this);
        Ui.add(more, launch, 12);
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
        Ui.add(more, focus, 12);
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
        Ui.add(focus, Ui.label(this, "Emergency unlock · " + EmergencyActivity.description(this),
            14, Ui.MUTED, false), 10);
        Ui.add(focus, changeButton("Change unlock requirement", () -> Emergency.configure(this)), 6);
        Ui.add(more, extras, 0);
        SettingsExtras.about(this, content);
    }

    private void alertDefaults(LinearLayout parent) {
        LinearLayout alerts = Ui.card(this);
        Ui.add(parent, alerts, 12);
        Ui.add(alerts, Ui.label(this, "Alarms and reminders", 18, Ui.TEXT, true), 0);
        Ui.add(alerts, changeButton("Snooze presets", () -> SnoozeOptions.open(this)), 6);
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

    private String folderFilter = "";

    private void duplicate(Limiter source) {
        if (!allowChanges() || store.locked(source)) return;
        Limiter copy = Store.copy(source);
        copy.title = source.title + " (copy)";
        copy.id = UUID.randomUUID().toString();
        copy.image = Backdrop.copy(this, source.image);
        copy.enabled = false;
        copy.clearUsage();
        copy.focusUntil = copy.changeAt = 0;
        copy.change = copy.changeDetails = "";
        store.limiters.put(copy.id,copy);
        store.saveLimiters();
        render();
    }

    private void makeDraggable(LinearLayout card, TextView title, Limiter target) {
        title.setOnLongClickListener(v -> {
            if (!allowChanges() || store.locked(target)) return false;
            return v.startDrag(android.content.ClipData.newPlainText("Limiter",target.id),
                new View.DragShadowBuilder(v),target,0);
        });
        card.setOnDragListener((v,event) -> {
            if (!(event.getLocalState() instanceof Limiter)) return false;
            switch(event.getAction()) {
                case android.view.DragEvent.ACTION_DRAG_ENTERED: v.setAlpha(.65f); break;
                case android.view.DragEvent.ACTION_DRAG_EXITED:
                case android.view.DragEvent.ACTION_DRAG_ENDED: v.setAlpha(1f); break;
                case android.view.DragEvent.ACTION_DROP:
                    Limiter source=(Limiter) event.getLocalState();
                    if (source==target || store.locked(source) || store.locked(target)) break;
                    ArrayList<Limiter> order = new ArrayList<>(store.limiters.values());
                    int index=order.indexOf(target);
                    if (index<0 || !order.remove(source)) break;
                    order.add(index,source);
                    store.limiters.clear();
                    for (Limiter item:order) store.limiters.put(item.id,item);
                    store.saveLimiters();
                    handler.post(this::render);
                    break;
            }
            return true;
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
        LinearLayout tools = advanced(content, Rewards.enabled(this)
            ? "Focus profiles, website blocking and time bank" : "Focus profiles, Pomodoro and website blocking").body;
        Ui.add(tools, Ui.button(this, "Focus profiles & Pomodoro", () -> Profiles.open(this)), 6);
        Ui.add(tools, Ui.button(this, "Website blocking", () -> SiteService.settings(this)), 4);
        if (Rewards.enabled(this)) Ui.add(tools, Ui.button(this, "Time bank", () -> Rewards.open(this)), 4);
        Set<String> folders = new LinkedHashSet<>();
        for (Limiter r:store.limiters.values()) if (!r.folder.isEmpty()) folders.add(r.folder);
        if (!folders.contains(folderFilter)) folderFilter="";
        if (!folders.isEmpty()) {
            ArrayList<String> all = new ArrayList<>(folders);
            all.add(0,"All folders");
            Ui.add(content,Ui.button(this,folderFilter.isEmpty()?"All folders":folderFilter,()->{
                show(new AlertDialog.Builder(this).setTitle("Folders").setItems(all.toArray(new String[0]),(d,i)->{
                    folderFilter = i==0?"":all.get(i);
                    render();
                }));
            }),4);
        }
        if (store.limiters.size()>1) Ui.add(content,Ui.label(this,"Hold and drag a title to reorder.",13,Ui.MUTED,false),6);
        Map<String, String> apps = Apps.selectable(this);
        for (Limiter limiter : store.limiters.values()) {
            if (!folderFilter.isEmpty()&&!folderFilter.equals(limiter.folder)) continue;
            LinearLayout card = Ui.card(this);
            if (!limiter.folder.isEmpty()) Ui.add(card,Ui.label(this,limiter.folder,13,Ui.MINT,true),0);
            TextView title = Ui.label(this, limiter.title, 21, Ui.TEXT, true);
            Ui.add(card,title,0);
            makeDraggable(card,title,limiter);
            ArrayList<String> names = new ArrayList<>();
            for (String pkg : limiter.packages) {
                names.add(apps.containsKey(pkg) ? apps.get(pkg) : pkg);
            }
            Ui.add(card, Ui.label(this, TextUtils.join(", ", names), 14, Ui.MUTED, false), 4);
            Ui.add(card, Ui.label(this, limiter.allowanceMinutes + " min of use · " + limiter.blockMinutes + " min block",
                15, Ui.TEXT, false), 8);
            TextView status = Ui.label(this, "", 14, Ui.MINT, true);
            Runnable update = () -> {
                String more = LimitOptions.summary(limiter, System.currentTimeMillis());
                int mode = limiter.notice.at > 0 ? limiter.notice.mode(limiter) : limiter.endMode;
                String sound = !limiter.enabled || mode == Limiter.END_OFF ? ""
                    : "\nAt end · " + BlockEndOptions.description(mode, limiter);
                status.setText(limiterStatus(limiter)+sound+(more.isEmpty()?"":"\n"+more));
            };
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
            LinearLayout extras = new LinearLayout(this);
            Button copy = Ui.button(this,"Duplicate",()->duplicate(limiter));
            copy.setEnabled(!locked);
            extras.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            extras.addView(Ui.button(this,"Test",()->BlockPopup.preview(this,limiter)),new LinearLayout.LayoutParams(0,-2,1));
            Ui.add(card,extras,0);
            if (limiter.changeAt>0) Ui.add(card,changeButton("Cancel pending change",()->{
                if (!store.locked(limiter)) LimitOptions.cancel(store,limiter);
                render();
            }),0);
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
            return "Blocked for " + Ui.duration(limiter.end() - now);
        }
        return Ui.duration(limiter.remaining()) + " left";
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
        Spinner lockMode = spinner(form, "During a block", new String[] {
            "Lock this limiter", "Lock changes across Hour Back", "Allow changes"
        }, current == null ? Limiter.LOCK_THIS : current.lockMode);
        BlockEndOptions completion = new BlockEndOptions(this, form, current, this::requestExact);
        endEditor = completion;
        Advanced advanced = new Advanced(form, "Schedules, warnings, screen locking and popup options");
        LinearLayout more = advanced.body;
        EditText folder = field(more, "Folder (optional)", current == null ? "" : current.folder, false);
        CheckBox recents = check(more, "Count time in Recents", current != null && current.countRecents);
        Ui.add(more, Ui.label(this, "Counts time in Recents when your launcher reports it. If you hit the limit there, Hour Back takes you Home once. You can reopen Recents.",
            13, Ui.MUTED, false), 0);
        CheckBox allow = Rewards.enabled(this) ? check(more, "Allow earned time during strict blocks", current != null && current.allowRewards) : null;
        LimitOptions options = new LimitOptions(advanced, current);
        Ui.add(more, Ui.label(this, "Home screen and popup", 16, Ui.MINT, true), 14);
        CheckBox home = check(more, "Block the home screen", current != null && current.blockHome);
        Ui.add(more, Ui.label(this, "While Home is blocked, dismissing the popup brings it right back. Use Open Hour Back to enter the app.",
            13, Ui.MUTED, false), 0);
        Spinner launcher = spinner(more, "Popup launcher", new String[] {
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
        Ui.add(more, customize, 0);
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
        EditText message = field(more, "Popup message · one choice per line", current == null ? "" : current.message, false);
        message.setSingleLine(false);
        message.setMaxLines(4);
        Backdrop.Selection art = picker.limiter(more, current == null ? "" : current.image);
        AlertDialog.Builder builder = editor(current == null ? "New limiter" : "Edit limiter", form);
        if (current != null) {
            builder.setNeutralButton("Delete", (dialog, which) -> confirmDelete(current));
        }
        AlertDialog dialog = show(builder);
        dialog.setOnDismissListener(ignored -> {
            completion.close();
            if (endEditor == completion) endEditor = null;
            art.close();
        });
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
                advanced.show();
                toast("Please wait for the image to finish loading.");
                return;
            }
            int launcherMode = launcher.getSelectedItemPosition();
            if (launcherMode == Limiter.LAUNCHER_CUSTOM && shortcuts.isEmpty()) {
                advanced.show();
                Advanced.reveal(customize);
                toast("Choose at least one shortcut.");
                return;
            }
            if (launcherMode == Limiter.LAUNCHER_DEFAULT && store.defaultApps.isEmpty()) {
                advanced.show();
                Advanced.reveal(launcher);
                toast("Choose default apps in Settings → Advanced features first.");
                return;
            }
            if (current != null && store.limiters.get(current.id) != current) {
                toast("This limiter changed. Open it again.");
                dialog.dismiss();
                return;
            }
            Limiter limiter = current == null ? new Limiter() : Store.copy(current);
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
            limiter.folder = folder.getText().toString().trim();
            if (allow != null) limiter.allowRewards = allow.isChecked();
            if (!completion.applyTo(limiter) || !options.applyTo(limiter)) return;
            String oldImage = limiter.image;
            limiter.image = art.id();
            if (LimitOptions.defer(store,current,limiter,System.currentTimeMillis())) {
                dialog.dismiss();
                render();
                return;
            }
            // applyTo already cleared the pending change on the replacement.
            // Save it before releasing grants that the new settings may reuse.
            String oldPending = current == null ? "" : LimitOptions.pendingImage(current);
            Trash.artChanged(this, current, limiter);
            store.limiters.put(limiter.id, limiter);
            store.saveLimiters();
            if (!oldPending.isEmpty()) Backdrop.delete(this, oldPending);
            if (!oldImage.equals(limiter.image)) {
                Backdrop.delete(this, oldImage);
            }
            dialog.dismiss();
            render();
        });
    }

    private void confirmDelete(Limiter limiter) {
        show(new AlertDialog.Builder(this).setTitle("Move this limiter to Trash?")
            .setNegativeButton("Cancel", null).setPositiveButton("Move to Trash", (dialog, which) -> {
                if (store.locked(limiter)) {
                    toast("This limiter is locked until the block ends.");
                } else if (store.limiters.get(limiter.id) == limiter
                        && !LimitOptions.deferDelete(store, limiter, System.currentTimeMillis())) {
                    TrashBin.Entry e = Trash.limiter(store, limiter);
                    if (e != null) show(new AlertDialog.Builder(this).setTitle("Limiter moved to Trash")
                        .setPositiveButton("Undo", (d,w) -> TrashPanel.restore(this, e, true, this::render))
                        .setNegativeButton("Done", null));
                }
                render();
            }));
    }

    private void pickApps(Set<String> selected, TextView label, boolean launcher, Runnable onSave) {
        Map<String, String> apps = launcher ? Apps.launchable(this) : Apps.selectable(this);
        Panel.select(this,"Choose apps",apps,selected,()->{
            label.setText(selected.size()+" apps selected");
            if (onSave!=null) onSave.run();
        });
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
            if (!store.locked(limiter) && LimitOptions.deferPause(store,limiter,duration,now)) {
                dialog.dismiss();
                render();
                return;
            }
            if (!store.locked(limiter) && limiter.pause(duration, now, store.unlocked(now))) {
                store.saveLimiters();
            } else {
                toast("This limiter cannot be paused right now.");
            }
            dialog.dismiss();
            render();
        });
    }

    private TrashBin.Entry deletedAlert;

    private void trashAlert(Signal signal) {
        deletedAlert = Alerts.trash(this, signal);
        if (deletedAlert != null) toast("Moved to Trash");
    }

    private void renderSignals(boolean alarms) {
        if (deletedAlert != null && deletedAlert.item.optBoolean("alarm") == alarms
                && deletedAlert.expires(Trash.days(store)) > System.currentTimeMillis()) {
            TrashBin.Entry deleted = deletedAlert;
            Ui.add(content, changeButton("Undo delete · " + deleted.title, () ->
                TrashPanel.restore(this, deleted, true, () -> {
                    deletedAlert = null;
                    render();
                })), 6);
        }
        // Show the alert the user opened first, even when other alerts are due.
        Signal opened = store.signals.get(openedSignalId);
        ArrayList<Signal> order = new ArrayList<>(store.signals.values());
        if (opened != null && opened.state != Signal.WAITING && opened.alarm == alarms) {
            order.remove(opened);
            order.add(0, opened);
        }
        for (Signal signal : order) {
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
        alertDefaults(advanced(content, "Snooze presets, lock screen, wake screen and permissions").body);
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
            String dateText = signal.conditional() && signal.dueAt <= System.currentTimeMillis()
                ? "Waiting for condition" : displayDate(signal.dueAt);
            String cadence = AlertSchedule.summary(signal);
            Ui.add(card, Ui.label(this, dateText + " · " + cadence, 15, Ui.MINT, false), 4);
            if (!Profiles.includes(this, signal)) {
                Ui.add(card, Ui.label(this, "Paused by profile", 14, Ui.AMBER, false), 4);
            }
            if (signal.dependency != 0) {
                Signal before = store.signals.get(signal.dependency);
                Ui.add(card, Ui.label(this, before == null ? "Prerequisite removed · edit to reset"
                    : "After completing " + before.title, 14, Ui.MUTED, false), 4);
            }
            if (!signal.app.isEmpty() && signal.snoozes == 0) {
                String rule = signal.usageMinutes == 0 ? "On opening " : "After " + signal.usageMinutes + " min in ";
                Ui.add(card, Ui.label(this, rule + signal.app, 14, Ui.MUTED, false), 4);
            }
            String presentation = signal.notification && signal.popup ? "Notification and popup"
                : signal.popup ? "Popup" : "Notification";
            Ui.add(card, Ui.label(this, signal.escalating ? "Notification → popup → alarm" : presentation + (signal.looping ? " · Alarm sound" : " · Chime"),
                14, Ui.MUTED, false), 4);
            ArrayList<String> extras = new ArrayList<>();
            if (!signal.sound.isEmpty()) extras.add("Custom sound");
            if (!signal.media.isEmpty()) extras.add(signal.mediaType.startsWith("video/") ? "Video"
                : "image/gif".equals(signal.mediaType) ? "GIF" : "Picture");
            if (signal.trashOnComplete) extras.add("Trash after completion");
            if (!extras.isEmpty()) Ui.add(card, Ui.label(this, TextUtils.join(" · ", extras), 14, Ui.MUTED, false), 4);
            LinearLayout actions = new LinearLayout(this);
            actions.addView(changeButton("Edit", () -> editSignal(signal, alarms)), new LinearLayout.LayoutParams(0,-2,1));
            actions.addView(changeButton("More", () -> signalMenu(signal)), new LinearLayout.LayoutParams(0,-2,1));
            Ui.add(card, actions, 5);
            Ui.add(content, card, 10);
        }
        boolean completed = CompletedView.add(this, content, alarms, this::reopen, this::render);
        if (!any && !completed) {
            Ui.add(content, Ui.label(this, alarms ? "Set a one-time or repeating alarm." : "Schedule a reminder for a date or a time from now.",
                15, Ui.MUTED, false), 8);
        }
    }

    private void signalMenu(Signal signal) {
        ArrayList<String> options = new ArrayList<>();
        options.add("Duplicate");
        options.add("Test now");
        if (!signal.alarm) options.add("Complete early");
        if (signal.repeat != 0) options.add("Skip next occurrence");
        options.add("Move to Trash");
        show(new AlertDialog.Builder(this).setTitle(signal.title)
            .setItems(options.toArray(new String[0]), (d, which) -> {
                if (!allowChanges() || signal.state != Signal.WAITING || store.signals.get(signal.id) != signal) return;
                switch (options.get(which)) {
                    case "Duplicate":
                        Signal copy = signal.copy();
                        copy.resetOccurrence();
                        copy.title += " (copy)";
                        copy.id = store.allocateSignalId();
                        store.signals.put(copy.id, copy);
                        store.saveSignals();
                        Alerts.schedule(this, copy);
                        break;
                    case "Test now":
                        openedSignalId = Alerts.test(this, signal);
                        scroll.scrollTo(0, 0);
                        break;
                    case "Complete early":
                        openedSignalId = signal.id;
                        signal.state = Signal.FIRED;
                        signal.early = true;
                        signal.startCompletion(System.currentTimeMillis());
                        store.saveSignals();
                        scroll.scrollTo(0, 0);
                        break;
                    case "Skip next occurrence":
                        if (!Alerts.skip(this, signal)) toast("No later occurrence is available.");
                        break;
                    case "Move to Trash":
                        trashAlert(signal);
                        break;
                }
                render();
            }).setNegativeButton("Cancel", null));
    }

    private void permission(String name, String details, String button, Runnable action) {
        LinearLayout card = Ui.card(this);
        Ui.add(card, Ui.label(this, name, 17, Ui.TEXT, true), 0);
        Ui.add(card, Ui.label(this, details, 14, Ui.MUTED, false), 4);
        Ui.add(card, Ui.button(this, button, action), 4);
        Ui.add(content, card, 10);
    }

    private void editSignal(Signal current, boolean alarm) {
        editSignal(current, alarm, null);
    }

    private void reopen(TrashBin.Entry entry) {
        if (!allowChanges() || store.completed.entries.get(entry.key) != entry) return;
        Signal draft = entry.restoreAlert();
        draft.id = 0;
        draft.dueAt = draft.anchor = System.currentTimeMillis() + 5 * Limiter.MINUTE;
        editSignal(draft, draft.alarm, entry);
    }

    private void editSignal(Signal current, boolean alarm, TrashBin.Entry reopening) {
        LinearLayout form = form();
        String kind = alarm ? "alarm" : "reminder";
        EditText title = field(form, "Name", current == null ? "" : current.title, false);
        Calendar selected = Calendar.getInstance();
        selected.setTimeInMillis(current == null ? System.currentTimeMillis() + 5 * Limiter.MINUTE : AlertSchedule.editorTime(current));
        selected.set(Calendar.SECOND, 0);
        selected.set(Calendar.MILLISECOND, 0);
        Spinner mode = null;
        if (!alarm) {
            mode = spinner(form, "When", new String[] {"Date and time", "Minutes from now", "Hours from now", "Days from now",
                "When condition is met"}, current != null && current.conditional() && current.dueAt <= System.currentTimeMillis() ? 4 : 0);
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
        AlertOptions options = new AlertOptions(this, form, current, alarm);
        EditText confirm = field(options.advanced.body, "Completion countdown seconds", current == null ? "3" : String.valueOf(current.confirmSeconds), true);
        Ui.add(options.advanced.body, Ui.label(this, "Tap Completed to silence the sound, then confirm after the countdown.",
            13, Ui.MUTED, false), 6);
        if (mode != null) {
            mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int index, long id) {
                    if (index == 4) options.showConditions();
                    absolute.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
                    relative.setVisibility(index == 0 || index == 4 ? View.GONE : View.VISIBLE);
                }
            });
        }
        AlertDialog.Builder builder = editor((reopening != null ? "Reopen " : current == null ? "New " : "Edit ") + kind, form);
        if (current != null && reopening == null) {
            builder.setNeutralButton("Delete", (dialog, which) -> {
                if (current.state == Signal.WAITING && allowChanges()) {
                    trashAlert(current);
                }
                render();
            });
        }
        AlertDialog dialog = show(builder);
        dialog.setOnDismissListener(ignored -> options.close());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (!allowChanges()) {
                dialog.dismiss();
                return;
            }
            if (reopening != null && store.completed.entries.get(reopening.key) != reopening) {
                toast("This item is no longer in Completed.");
                dialog.dismiss();
                return;
            }
            if (reopening == null && current != null && (current.state != Signal.WAITING || store.signals.get(current.id) != current)) {
                toast("This " + kind + " is already due.");
                dialog.dismiss();
                render();
                return;
            }
            int snoozeTime = Ui.number(snooze, 1, 10_080);
            int confirmTime = Ui.number(confirm, 0, 600);
            if (snoozeTime < 0 || confirmTime < 0) {
                if (confirmTime < 0) {
                    options.advanced.show();
                    confirm.requestFocus();
                    Advanced.reveal(confirm);
                }
                return;
            }
            if (!notification.isChecked() && !popup.isChecked()) {
                toast("Choose notification, popup, or both.");
                return;
            }
            int choice = scheduleMode == null ? 0 : scheduleMode.getSelectedItemPosition();
            long now = System.currentTimeMillis();
            long due = selected.getTimeInMillis();
            if (choice == 4) {
                due = now;
            } else if (choice != 0) {
                int amount = Ui.number(offset, 1, 10_080);
                if (amount < 0) {
                    return;
                }
                long unit = choice == 1 ? Limiter.MINUTE : choice == 2 ? Limiter.MINUTE * 60 : Limiter.MINUTE * 1_440;
                due = now + amount * unit;
            }
            if (due <= now && choice != 4 && (current == null || current.dueAt <= now
                || due / Limiter.MINUTE != AlertSchedule.editorTime(current) / Limiter.MINUTE)) {
                toast("Choose a future time.");
                return;
            }
            if (!Alerts.exactAllowed(this)) {
                requestExact();
                return;
            }
            if (notification.isChecked() || lockScreen.isChecked() || options.escalates()) {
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
            if ((popup.isChecked() || options.escalates()) && !Settings.canDrawOverlays(this)) {
                toast("Allow Hour Back to display over other apps, then save again.");
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri()));
                return;
            }
            Signal signal = new Signal();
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
            if (!options.apply(signal, now, choice == 4)) return;
            signal.id = reopening != null ? store.restoredSignalId(reopening)
                : current == null ? store.allocateSignalId() : current.id;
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
            if (reopening != null) {
                store.completed.entries.remove(reopening.key);
                store.completedDirty = true;
                current.id = signal.id;
            }
            Trash.filesChanged(this, current, signal);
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

    void requestNotifications() {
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
