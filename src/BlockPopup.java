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
        return dialog != null && dialog.isShowing();
    }

    void close() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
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
        time.setText("Time limit active · " + Ui.duration(limiter.end() - now) + " left");
        boolean editable = !store.locked(limiter);
        edit.setEnabled(editable);
        pause.setEnabled(editable);
        disable.setEnabled(editable);
    }

    void show(Limiter rule, boolean settings) {
        close();
        limiter = rule;
        themed = new ContextThemeWrapper(host, Ui.theme());
        Dialog next = new Dialog(themed, android.R.style.Theme_Material_Dialog_NoActionBar);
        Window window = next.getWindow();
        if (!preview) {
            window.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        ScrollView scroll = new ScrollView(themed);
        LinearLayout card = Ui.card(themed);
        Backdrop.applyPopup(scroll, rule.image);
        if (!Backdrop.background(rule.image).isEmpty()) {
            card.setBackground(Ui.background(themed, Ui.CARD & 0x80ffffff, 18));
        }
        int transparency = Ui.preferences(host).getInt("transparency", 0);
        window.setDimAmount(0.36f * (100 - transparency) / 100f);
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
                close();
                if (!preview) {
                    service.onPopupDismissed();
                }
            }
        });
        int screen = themed.getResources().getDisplayMetrics().widthPixels;
        int percent = Ui.preferences(host).getInt("popup_width", 92);
        int width = Math.min(Ui.dp(themed, 640), screen * percent / 100);
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        try {
            next.show();
            dialog = next;
            if (preview) {
                next.setOnDismissListener(ignored -> close());
            } else {
                update(System.currentTimeMillis());
            }
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException unavailable) {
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
