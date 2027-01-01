package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import static com.justawesome360.comingsoon.TrashBin.*;

final class TrashPanel {
    private final MainActivity activity;
    private final Store store;
    private final Runnable render;
    private final Panel panel;
    private final DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);

    static void open(MainActivity activity, Runnable render) {
        new TrashPanel(activity, render).show();
    }

    private TrashPanel(MainActivity activity, Runnable render) {
        this.activity = activity;
        this.render = render;
        store = Store.get(activity);
        panel = new Panel(activity, "Trash");
    }

    private void show() {
        List<Entry> entries = new ArrayList<>(Trash.sweep(store).entries.values());
        Collections.reverse(entries);
        int days = Trash.days(store);
        panel.text("Items stay here for " + days + (days == 1 ? " day." : " days.")
            + " Removing them permanently leaves your original audio and media files alone.");
        panel.edit("Change how long to keep items", this::retention);
        if (entries.isEmpty()) panel.heading("Trash is empty");
        else {
            panel.edit("Empty Trash", () -> confirm("Empty Trash?",
                "Permanently delete all listed items? This cannot be undone.", "Empty Trash",
                () -> delete(entries)));
            panel.heading(entries.size() + (entries.size() == 1 ? " item" : " items"));
            page(entries, 0);
        }
        panel.open();
    }

    private void page(List<Entry> entries, int start) {
        int end = Math.min(start + 20, entries.size());
        for (int i = start; i < end; i++) {
            Entry e = entries.get(i);
            LinearLayout card = Ui.card(activity);
            Ui.add(card, Ui.label(activity, e.label(), 14, Ui.MINT, true), 0);
            Ui.add(card, Ui.label(activity, e.title, 18, Ui.TEXT, true), 3);
            Ui.add(card, Ui.label(activity, "Moved " + format.format(new Date(e.removed))
                + "\nExpires " + format.format(new Date(e.expires(Trash.days(store)))), 13, Ui.MUTED, false), 4);
            if (LIMITER.equals(e.kind)) {
                Ui.add(card, Ui.label(activity, "Restores disabled for review.", 13, Ui.MUTED, false), 4);
            }
            Ui.add(card, Ui.primary(activity, "Restore", () -> {
                if (panel.editable()) restore(activity, e, false, this::reload);
            }), 6);
            Button erase = Ui.button(activity, "Delete forever", () -> confirm("Delete forever?",
                "Permanently delete “" + e.title + "”? This cannot be undone.", "Delete forever",
                () -> delete(Collections.singletonList(e))));
            erase.setTextColor(Ui.AMBER);
            Ui.add(card, erase, 4);
            Ui.add(panel.box, card, 10);
        }
        if (end < entries.size()) {
            Button more = panel.button("Show more", () -> {});
            more.setOnClickListener(v -> {
                panel.box.removeView(more);
                page(entries, end);
            });
        }
    }

    static void restore(MainActivity activity, Entry e, boolean undo, Runnable onSuccess) {
        Store store = Store.get(activity);
        if (e.alert() && !e.item.has("timer")) {
            Signal s = e.restoreAlert();
            if (COMPLETED.equals(e.kind) || s.repeat == 0 && s.dueAt <= System.currentTimeMillis() && !s.conditional()) {
                LinearLayout box = Ui.column(activity);
                int inset = Ui.dp(activity, 20);
                box.setPadding(inset, 0, inset, inset);
                EditText minutes = Forms.field(box, "Minutes from now", "5", true);
                AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Choose a new alert time")
                    .setMessage("Restore “" + e.title + "” as a one-time " + (s.alarm ? "alarm." : "reminder."))
                    .setView(box).setNegativeButton("Cancel", null).setPositiveButton("Restore", null).show();
                Backdrop.style(dialog);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    int delay = Ui.number(minutes, 1, 525600);
                    if (delay > 0 && Trash.restore(store, e.key, delay, undo)) {
                        dialog.dismiss();
                        onSuccess.run();
                    }
                });
                return;
            }
        }
        if (Trash.restore(store, e.key, 0, undo)) onSuccess.run();
    }

    private void delete(List<Entry> selected) {
        TrashBin bin = Trash.read(store);
        List<Entry> removed = new ArrayList<>();
        for (Entry item : selected) {
            Entry entry = bin.entries.remove(item.key);
            if (entry != null) removed.add(entry);
        }
        Trash.purge(store, bin, removed);
        reload();
    }

    private void retention() {
        Panel settings = new Panel(activity, "Keep deleted items");
        EditText field = Forms.field(settings.box, "Days in Trash (1–3650)", "" + Trash.days(store), true);
        settings.text("Applies to current and future items. The default is 30 days.");
        settings.edit("Save", () -> {
            int days = Ui.number(field, 1, MAX_DAYS);
            if (days < 1) return;
            int count = Trash.read(store).expire(System.currentTimeMillis(), days).size();
            Runnable save = () -> {
                Trash.setDays(store, days);
                settings.close();
                reload();
            };
            if (count == 0) save.run();
            else confirm("Shorten the time in Trash?", count + (count == 1 ? " item" : " items")
                + " will be permanently deleted now.", "Delete and save", save);
        });
        settings.open();
    }

    private void confirm(String title, String message, String action, Runnable run) {
        if (!panel.editable()) return;
        Backdrop.style(new AlertDialog.Builder(activity).setTitle(title).setMessage(message)
            .setNegativeButton("Cancel", null).setPositiveButton(action, (d, w) -> {
                if (panel.editable()) run.run();
            }).show());
    }

    private void reload() {
        panel.close();
        render.run();
        open(activity, render);
    }
}
