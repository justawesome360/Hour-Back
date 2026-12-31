package com.justawesome360.comingsoon;

import android.app.Dialog;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class BlockPopup {
    private static final ExecutorService ICONS = Executors.newSingleThreadExecutor();
    private static final String NOTIFY_AT_END = "Notify for this block";
    private final LimiterService service;
    private final Store store;
    private final Context host;
    private final boolean preview;
    // One pending, single-use handoff on the main thread. Closing a block
    // invalidates any delayed start before it can display stale controls.
    private static BlockPopup waiting;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BlockActivity activity;
    private long request;
    private boolean settingsWarning;
    private final Runnable fallback = this::showFallback;
    private Context themed;
    private volatile Dialog dialog;
    private Limiter limiter;
    private TextView time;
    private TextView reason;
    private Button endAlert;
    private TextView endSummary;
    private TextView timer;
    private Button openExit;
    private Button emergencyExit;
    private boolean lockFailed;
    private final Runnable tick = this::updateTimer;
    private Button edit;
    private Button pause;
    private Button disable;

    BlockPopup(LimiterService service, Store store) {
        this.service = service;
        this.store = store;
        host = service;
        preview = false;
    }

    private BlockPopup(MainActivity activity) {
        host = activity;
        preview = true;
        service = null;
        store = Store.get(activity);
    }

    static void preview(MainActivity activity, Limiter rule) {
        new BlockPopup(activity).show(rule, false);
    }

    boolean visible() {
        return waiting == this || (dialog != null && dialog.isShowing());
    }

    void close() {
        pauseTimer();
        timer = null;
        openExit = emergencyExit = null;
        handler.removeCallbacks(fallback);
        if (waiting == this) waiting = null;
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
        if (activity != null) {
            BlockActivity old = activity;
            activity = null;
            if (!old.isFinishing()) old.finish();
        }
        themed = null;
        limiter = null;
        time = null;
        reason = null;
        endAlert = null;
        endSummary = null;
        edit = pause = disable = null;
    }

    void update(long now) {
        if (!visible()) {
            return;
        }
        if (store.limiters.get(limiter.id) != limiter || store.bypass(limiter, null, now) || !limiter.blocked(now)) {
            close();
            return;
        }
        if (dialog == null) return;
        time.setText("Time limit active · " + Ui.duration(limiter.end() - now) + " left");
        if (reason != null && limiter.blockSource(now) == null) {
            String why = limiter.blockReason(now, null);
            if (!why.contentEquals(reason.getText())) reason.setText(why);
        }
        updateEndAlert();
        boolean editable = !store.locked(limiter);
        edit.setEnabled(editable);
        pause.setEnabled(editable);
        disable.setEnabled(editable);
        if (timer != null) updateTimer();
    }

    private void updateEndAlert() {
        if (endAlert == null) return;
        boolean on = (preview ? limiter.endMode : BlockEnds.mode(store, limiter)) != Limiter.END_OFF;
        String label = on ? "Cancel for this block" : NOTIFY_AT_END;
        if (label.contentEquals(endAlert.getText())) return;
        String summary = (on ? "Alert on" : "Alert off") + " · " + BlockEndOptions.summary(limiter);
        endSummary.setText(summary);
        endSummary.setTextColor(on ? Ui.MINT : Ui.MUTED);
        endAlert.setText(label);
        endAlert.setContentDescription(label + ". " + summary);
    }

    void show(Limiter rule, boolean settings) {
        close();
        limiter = rule;
        settingsWarning = settings;
        if (preview) {
            display(host);
            return;
        }
        request = SystemClock.elapsedRealtimeNanos();
        waiting = this;
        // Some phones silently reject background activity starts. Keep controls
        // available there with a bounded, non-modal overlay as a last resort.
        handler.postDelayed(fallback, 2500);
        try {
            host.startActivity(new Intent(host, BlockActivity.class)
                .putExtra("request", request)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (ActivityNotFoundException | SecurityException denied) {
            handler.removeCallbacks(fallback);
            showFallback();
        }
    }

    private void showFallback() {
        if (waiting != this) return;
        // A launch immediately after Home can also be delayed. Accept the
        // original ticket if Android delivers it after this temporary window.
        display(host);
    }

    static BlockPopup attach(BlockActivity screen) {
        BlockPopup owner = waiting;
        if (owner == null || owner.request != screen.getIntent().getLongExtra("request", -1)) return null;
        owner.handler.removeCallbacks(owner.fallback);
        waiting = null;
        if (owner.dialog != null) {
            owner.pauseTimer();
            owner.dialog.dismiss();
            owner.dialog = null;
        }
        owner.activity = screen;
        owner.display(screen);
        return owner;
    }

    void detached(BlockActivity screen) {
        if (activity == screen) close();
    }

    boolean hosted() {
        return activity != null;
    }

    void resize(BlockActivity screen) {
        if (activity == screen && dialog != null) OverlayWindows.fit(dialog.getWindow(), screen);
    }

    private void display(Context context) {
        boolean settings = settingsWarning;
        Limiter rule = limiter;
        themed = new ContextThemeWrapper(context, Ui.theme());
        Dialog next = OverlayWindows.dialog(themed, !preview && activity == null);
        Window window = next.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        ScrollView scroll = OverlayWindows.panel(themed);
        LinearLayout card = Ui.card(themed);
        Backdrop.applyPopup(scroll, rule.image);
        if (!Backdrop.background(rule.image).isEmpty()) {
            card.setBackground(Ui.background(themed, Backdrop.cardColor(themed, true), 18));
        }
        int transparency = Ui.preferences(host).getInt("transparency", 0);
        scroll.setAlpha(1 - transparency / 100f);
        scroll.addView(card);
        time = Ui.label(themed, preview ? "Preview · " + rule.blockMinutes + " min block" : "", 15, Ui.MINT, true);
        Ui.leading(time, R.drawable.hb_limits, Ui.MINT);
        Ui.add(card, time, 0);
        Ui.add(card, Ui.label(themed, rule.title, 22, Ui.TEXT, true), 4);
        if (!preview && !host.getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            long now = System.currentTimeMillis();
            String source = rule.blockSource(now);
            String label = source == null || Limiter.RECENTS.equals(source) ? null : Stats.name(host, source);
            reason = Ui.note(themed, rule.blockReason(now, label));
            Ui.add(card, reason, 4);
        }
        // Keep this next to the timer, above custom images and the app grid.
        // A one-block sound choice never changes a locked limiter's rules.
        if (!settings) {
            endSummary = Ui.note(themed, "");
            Ui.leading(endSummary, R.drawable.hb_bell, Ui.MINT);
            Ui.add(card, endSummary, 8);
            endAlert = control(card, "", () -> {
                if (dialog != next || store.limiters.get(rule.id) != rule
                        || !rule.blocked(System.currentTimeMillis())) return;
                BlockEnds.toggle(store, rule);
                updateEndAlert();
            });
            updateEndAlert();
            endAlert.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        boolean timed = !preview && !settings && rule.autoLock && Build.VERSION.SDK_INT >= 28;
        String message = settings ? store.warning : Backdrop.randomMessage(rule.message);
        if (!message.isEmpty()) {
            Ui.add(card, Ui.label(themed, message, 16, Ui.TEXT, false), 8);
        }

        String image = Backdrop.randomImage(rule.image);
        if (!settings && !image.isEmpty()) {
            Ui.add(card, Backdrop.image(themed, image), 8);
        }
        for (String action : Appearance.order(host)) {
            switch (action) {
                case "dismiss":
                    Ui.add(card, Ui.primary(themed, settings ? "Continue to Settings" : "Dismiss", next::cancel), 9);
                    break;
                case "lock":
                    Button lock = control(card, "Lock screen", () -> {
                        if (timed ? !service.automaticLock(rule) : !service.lockScreen()) {
                            Toast.makeText(host, "Android couldn’t lock the screen.", Toast.LENGTH_SHORT).show();
                        } else if (!timed) {
                            close();
                        }
                    });
                    if (Build.VERSION.SDK_INT < 28) {
                        lock.setEnabled(false);
                        lock.setText("Lock screen · Android 9+");
                    }
                    break;
                case "launcher":
                    if (!settings && rule.launcher != Limiter.LAUNCHER_OFF) {
                        addLauncher(rule, card);
                    }
                    break;
                case "edit":
                    edit = control(card, "Edit", () -> open("edit"));
                    break;
                case "disable":
                    disable = control(card, "Disable", () -> {
                        if (store.toggle(rule)) {
                            close();
                        }
                    });
                    break;
                case "pause":
                    pause = control(card, "Temporary pause", () -> open("pause"));
                    break;
                case "app":
                    if (!timed) control(card, "Open Hour Back", () -> open("view"));
                    break;
                case "rewards":
                    if (Rewards.enabled(host)) {
                        control(card, "Spend earned time", () -> open("rewards"));
                    }
                    break;
                case "emergency":
                    if (!timed) {
                        Button unlock = control(card, "Emergency unlock", this::emergency);
                        if (!preview) unlock.setTextColor(Ui.AMBER);
                    }
                    break;
            }
        }

        if (timed) {
            lockFailed = false;
            next.setContentView(OverlayWindows.withHeader(themed, timerHeader(rule), scroll));
            next.setOnShowListener(ignored -> {
                if (dialog != next) return;
                View decor = window.getDecorView();
                decor.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
                    if (dialog != next) return;
                    if (focused) updateTimer();
                    else pauseTimer();
                });
                updateTimer();
            });
        } else {
            next.setContentView(scroll);
        }
        next.setCanceledOnTouchOutside(true);
        next.setOnCancelListener(ignored -> {
            if (next == dialog) {
                pauseTimer();
                if (!preview && activity != null && !activity.isFinishing() && service.keepHomeBlocked()) {
                    try {
                        next.show();
                        return;
                    } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException | SecurityException ignoredWindow) {
                        // The launcher changed displays or the host was detached.
                    }
                }
                close();
                if (!preview) {
                    service.onPopupDismissed();
                }
            }
        });
        OverlayWindows.fit(window, context);
        try {
            next.show();
            dialog = next;
            if (preview) {
                next.setOnDismissListener(ignored -> close());
            } else {
                update(System.currentTimeMillis());
            }
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException | SecurityException unavailable) {
            close();
            Toast.makeText(host, preview ? "Preview unavailable" : "Time limit active · " + rule.title, Toast.LENGTH_SHORT).show();
        }
    }

    // Keep both exits available even when the message or app grid is very long.
    private LinearLayout timerHeader(Limiter rule) {
        LinearLayout header = Ui.column(themed);
        header.setBackground(Ui.background(themed, Ui.CARD, 18));
        int inset = Ui.dp(themed, 8);
        header.setPadding(inset, inset, inset, inset / 2);
        timer = Ui.label(themed, "", 17, Ui.MINT, true);
        timer.setGravity(Gravity.CENTER);
        showSeconds(rule.relockSeconds);
        Ui.add(header, timer, 0);
        LinearLayout exits = new LinearLayout(themed);
        openExit = Ui.button(themed, "Open Hour Back", () -> open("view"));
        emergencyExit = Ui.button(themed, "Emergency unlock", this::emergency);
        emergencyExit.setTextColor(Ui.AMBER);
        exits.addView(openExit, new LinearLayout.LayoutParams(0, -2, 1));
        exits.addView(emergencyExit, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.add(header, exits, 2);
        return header;
    }

    private void showSeconds(long seconds) {
        String label = "Screen locks in " + seconds + (seconds == 1 ? " second" : " seconds");
        if (!label.contentEquals(timer.getText())) timer.setText(label);
    }

    void pauseTimer() {
        handler.removeCallbacks(tick);
        if (timer != null) service.screenLock.pause(limiter, SystemClock.elapsedRealtime());
    }

    private void updateTimer() {
        handler.removeCallbacks(tick);
        if (timer == null || lockFailed) return;
        // visible() also includes pending windows and hidden Recents hosts.
        if (dialog == null || !dialog.isShowing() || !timer.isShown() || !timer.hasWindowFocus()
                || !service.canRelock(limiter)) {
            pauseTimer();
            return;
        }
        long left = service.screenLock.remaining(limiter, SystemClock.elapsedRealtime());
        if (left < 0) return;
        if (left > 0) {
            showSeconds((left + 999) / 1000);
            handler.postDelayed(tick, (left - 1) % 1000 + 1);
        } else if (openExit.isPressed() || emergencyExit.isPressed()) {
            // A tap that began before zero must get a chance to finish.
            handler.postDelayed(tick, 100);
        } else if (!service.automaticLock(limiter)) {
            lockFailed = true;
            service.screenLock.reset(limiter);
            timer.setText("Android couldn’t lock the screen.");
        }
    }

    private void emergency() {
        if (preview || !visible()) return;
        service.leavePopup(() -> Emergency.request(service));
        close();
    }

    private Button control(LinearLayout parent, String text, Runnable action) {
        Button button = Ui.button(themed, text, () -> { if (!preview && visible()) action.run(); });
        button.setEnabled(!preview);
        Ui.add(parent, button, 2);
        return button;
    }

    private void open(String control) {
        if (preview || limiter == null || (("edit".equals(control) || "pause".equals(control)) && store.locked(limiter))) {
            return;
        }
        String id = limiter.id;
        service.openHourBack(id, control);
        close();
    }

    private void addLauncher(Limiter rule, LinearLayout card) {
        LinearLayout choices = Ui.column(themed);
        choices.setVisibility(View.GONE);
        Button toggle = Ui.button(themed, "Launch an app", () -> {
            if (choices.getChildCount() == 0) {
                int available = card.getWidth() - card.getPaddingLeft() - card.getPaddingRight();
                int columns = Math.min(Ui.preferences(host).getInt("columns", 4), Math.max(1, available / Ui.dp(themed, 48)));
                int icon = Math.min(Ui.dp(themed, Ui.preferences(host).getInt("icon_size", 46)), available / columns - Ui.dp(themed, 10));
                populate(rule, choices, columns, Math.max(1, icon));
            }
            choices.setVisibility(choices.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        Ui.add(card, toggle, 0);
        Ui.add(card, choices, 0);
    }

    private void populate(Limiter rule, LinearLayout choices, int columns, int iconSize) {
        Set<String> selected = rule.launcher == Limiter.LAUNCHER_CUSTOM ? rule.shortcuts : store.defaultApps;
        LinearLayout row = null;
        for (Map.Entry<String, String> app : Apps.launchable(host).entrySet()) {
            String pkg = app.getKey();
            if (rule.launcher != Limiter.LAUNCHER_ALL && !selected.contains(pkg)) {
                continue;
            }
            // Keep a single scroll area and align a partial last row with the rows above it.
            if (row == null || row.getChildCount() == columns) {
                row = new LinearLayout(themed);
                row.setWeightSum(columns);
                Ui.add(choices, row, 4);
            }
            row.addView(shortcut(pkg, app.getValue(), iconSize), new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (row == null) {
            Ui.add(choices, Ui.label(themed, "No shortcuts available", 14, Ui.MUTED, false), 6);
        }
    }

    private Button shortcut(String pkg, String label, int size) {
        Button tile = new Button(themed, null, android.R.attr.borderlessButtonStyle);
        tile.setAllCaps(false);
        tile.setText(label);
        tile.setTextColor(Ui.TEXT);
        Ui.textStyle(tile, 13, false);
        tile.setLines(2);
        tile.setEllipsize(TextUtils.TruncateAt.END);
        tile.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        int gap = Ui.dp(themed, 5);
        tile.setPadding(gap, gap * 2, gap, gap);
        tile.setCompoundDrawablePadding(gap);
        tile.setOnClickListener(v -> launch(pkg));

        tile.setEnabled(!preview);
        Drawable space = new ColorDrawable(Color.TRANSPARENT);
        space.setBounds(0, 0, size, size);
        tile.setCompoundDrawables(null, space, null, null);
        // Load icons off the UI thread and keep only tile-sized copies.
        PackageManager pm = host.getPackageManager();
        Dialog owner = dialog;
        ICONS.execute(() -> {
            if (dialog != owner) {
                return;
            }
            Drawable icon;
            try {
                icon = pm.getApplicationIcon(pkg);
            } catch (PackageManager.NameNotFoundException | SecurityException unavailable) {
                icon = pm.getDefaultActivityIcon();
            }
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, size, size);
            icon.draw(new Canvas(bitmap));
            tile.post(() -> {
                if (dialog != owner) {
                    return;
                }
                Drawable scaled = new BitmapDrawable(tile.getResources(), bitmap);
                scaled.setBounds(0, 0, size, size);
                tile.setCompoundDrawables(null, scaled, null, null);
            });
        });
        return tile;
    }

    private void launch(String pkg) {
        if (preview || !visible()) return;
        Intent intent = service.getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent != null) {
            try {
                service.leavePopup(() -> service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
                close();
                return;
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                // The package may have been disabled since the menu was opened.
            }
        }
        Toast.makeText(service, "This app is unavailable.", Toast.LENGTH_SHORT).show();
    }
}
