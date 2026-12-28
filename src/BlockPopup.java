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
    private final Context themed;
    private volatile Dialog dialog;
    private Limiter limiter;
    private TextView time;
    private Button edit;
    private Button pause;
    private Button disable;

    BlockPopup(LimiterService service, Store store) {
        this.service = service;
        this.store = store;
        themed = new ContextThemeWrapper(service, R.style.HourBackTheme);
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
        if (store.unlocked(now) || !limiter.blocked(now)) {
            close();
            return;
        }
        time.setText("Time limit active · " + Ui.duration(limiter.blockUntil - now) + " left");
        boolean editable = !store.locked(limiter);
        edit.setEnabled(editable);
        pause.setEnabled(editable);
        disable.setEnabled(editable);
    }

    void show(Limiter rule, boolean settings) {
        close();
        limiter = rule;
        Dialog next = new Dialog(themed, android.R.style.Theme_Material_Dialog_NoActionBar);
        Window window = next.getWindow();
        window.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        ScrollView scroll = new ScrollView(themed);
        LinearLayout card = Ui.card(themed);
        Backdrop.apply(scroll);
        scroll.addView(card);
        time = Ui.label(themed, "", 15, Ui.MINT, true);
        Ui.add(card, time, 0);
        Ui.add(card, Ui.label(themed, rule.title, 22, Ui.TEXT, true), 4);
        String message = settings ? store.warning : rule.message;
        if (!message.isEmpty()) {
            Ui.add(card, Ui.label(themed, message, 16, Ui.TEXT, false), 8);
        }

        Button dismiss = Ui.button(themed, settings ? "Continue to Settings" : "Dismiss", next::cancel);
        Ui.add(card, dismiss, 8);
        if (!settings && rule.launcher != Limiter.LAUNCHER_OFF) {
            addLauncher(rule, card);
        }
        if (!settings && !rule.image.isEmpty()) {
            Ui.add(card, Backdrop.image(themed, rule.image), 8);
        }

        LinearLayout row = new LinearLayout(themed);
        edit = Ui.button(themed, "Edit", () -> open("edit"));
        disable = Ui.button(themed, "Disable", () -> {
            if (store.toggle(rule)) {
                close();
            }
        });
        row.addView(edit, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(disable, new LinearLayout.LayoutParams(0, -2, 1));
        Ui.add(card, row, 6);
        pause = Ui.button(themed, "Temporary pause", () -> open("pause"));
        Ui.add(card, pause, 0);
        Ui.add(card, Ui.button(themed, "Open Hour Back", () -> open("view")), 0);
        Button unlock = Ui.button(themed, "Emergency unlock", () -> {
            close();
            service.leavingPopup();
            Emergency.request(service);
        });
        unlock.setTextColor(Ui.AMBER);
        Ui.add(card, unlock, 0);

        next.setContentView(scroll);
        next.setCanceledOnTouchOutside(true);
        next.setOnCancelListener(ignored -> {
            if (next == dialog) {
                close();
                service.onPopupDismissed();
            }
        });
        int width = Math.min(Ui.dp(themed, 420), themed.getResources().getDisplayMetrics().widthPixels - Ui.dp(themed, 32));
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        try {
            next.show();
            dialog = next;
            update(System.currentTimeMillis());
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException unavailable) {
            close();
            Toast.makeText(service, "Time limit active · " + rule.title, Toast.LENGTH_SHORT).show();
        }
    }

    private void open(String control) {
        if (!"view".equals(control) && store.locked(limiter)) {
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
                int columns = Math.max(2, Math.min(4, available / Ui.dp(themed, 86)));
                populate(rule, choices, columns);
            }
            choices.setVisibility(choices.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        Ui.add(card, toggle, 0);
        Ui.add(card, choices, 0);
    }

    private void populate(Limiter rule, LinearLayout choices, int columns) {
        Set<String> selected = rule.launcher == Limiter.LAUNCHER_CUSTOM ? rule.shortcuts : store.defaultApps;
        LinearLayout row = null;
        for (Map.Entry<String, String> app : Apps.launchable(service).entrySet()) {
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
            row.addView(shortcut(pkg, app.getValue()), new LinearLayout.LayoutParams(0, -2, 1));
        }
        if (row == null) {
            Ui.add(choices, Ui.label(themed, "No shortcuts available", 14, Ui.MUTED, false), 6);
        }
    }

    private Button shortcut(String pkg, String label) {
        Button tile = new Button(themed, null, android.R.attr.borderlessButtonStyle);
        tile.setAllCaps(false);
        tile.setText(label);
        tile.setTextColor(Ui.TEXT);
        tile.setTextSize(13);
        tile.setLines(2);
        tile.setEllipsize(TextUtils.TruncateAt.END);
        tile.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        int gap = Ui.dp(themed, 5);
        tile.setPadding(gap, gap * 2, gap, gap);
        tile.setCompoundDrawablePadding(gap);
        tile.setOnClickListener(v -> launch(pkg));

        int size = Ui.dp(themed, 46);
        Drawable space = new ColorDrawable(Color.TRANSPARENT);
        space.setBounds(0, 0, size, size);
        tile.setCompoundDrawables(null, space, null, null);
        // Load icons off the UI thread and keep only tile-sized copies.
        PackageManager pm = service.getPackageManager();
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
                Drawable scaled = new BitmapDrawable(tile.getResources(), bitmap);
                scaled.setBounds(0, 0, size, size);
                tile.setCompoundDrawables(null, scaled, null, null);
            });
        });
        return tile;
    }

    private void launch(String pkg) {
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
