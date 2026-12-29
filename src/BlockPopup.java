package com.justawesome360.comingsoon;

import android.app.Dialog;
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
        edit = pause = disable = null;
    }

    void update(long now) {
        if (!visible()) {
            return;
        }
        if (store.limiters.get(limiter.id) != limiter || store.unlocked(now) || !limiter.blocked(now)) {
            close();
            return;
        }
        if (dialog == null) return;
        time.setText("Time limit active · " + Ui.duration(limiter.end() - now) + " left");
        boolean editable = !store.locked(limiter);
        edit.setEnabled(editable);
        pause.setEnabled(editable);
        disable.setEnabled(editable);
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
        Ui.add(card, time, 0);
        Ui.add(card, Ui.label(themed, rule.title, 22, Ui.TEXT, true), 4);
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
                    Ui.add(card, Ui.button(themed, settings ? "Continue to Settings" : "Dismiss", next::cancel), 6);
                    break;
                case "lock":
                    Button lock = control(card, "Lock screen", () -> {
                        if (service.lockScreen()) {
                            close();
                        } else {
                            Toast.makeText(host, "Android couldn’t lock the screen.", Toast.LENGTH_SHORT).show();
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
                    control(card, "Open Hour Back", () -> open("view"));
                    break;
                case "rewards":
                    if (Rewards.enabled(host)) {
                        control(card, "Spend earned time", () -> open("rewards"));
                    }
                    break;
                case "emergency":
                    Button unlock = control(card, "Emergency unlock", () -> {
                        close();
                        service.leavingPopup();
                        Emergency.request(service);
                    });
                    if (!preview) {
                        unlock.setTextColor(Ui.AMBER);
                    }
                    break;
            }
        }

        next.setContentView(scroll);
        next.setCanceledOnTouchOutside(true);
        next.setOnCancelListener(ignored -> {
            if (next == dialog) {
                if (!preview && activity != null && !activity.isFinishing() && service.keepHomeBlocked()) {
                    next.show();
                    return;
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

    private Button control(LinearLayout parent, String text, Runnable action) {
        Button button = Ui.button(themed, text, () -> { if (!preview && visible()) action.run(); });
        button.setEnabled(!preview);
        Ui.add(parent, button, 0);
        return button;
    }

    private void open(String control) {
        if (preview || limiter == null || (("edit".equals(control) || "pause".equals(control)) && store.locked(limiter))) {
            return;
        }
        String id = limiter.id;
        close();
        service.openHourBack(id, control);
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
                service.leavingPopup();
                service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                close();
                return;
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                // The package may have been disabled since the menu was opened.
            }
        }
        Toast.makeText(service, "This app is unavailable.", Toast.LENGTH_SHORT).show();
    }
}
