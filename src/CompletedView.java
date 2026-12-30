package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.graphics.Paint;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

// Completed occurrences are separate from pending alarms. They have no live
// delivery intents, expiry timer or effect on the next repeat.
final class CompletedView {
    interface Open { void edit(TrashBin.Entry entry); }

    private final MainActivity activity;
    private final Store store;
    private final LinearLayout parent;
    private final Open open;
    private final Runnable refresh;
    private final List<TrashBin.Entry> entries = new ArrayList<>();
    private final DateFormat dates = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);

    private CompletedView(MainActivity a, LinearLayout content, boolean alarms, Open open, Runnable refresh) {
        this.activity = a;
        this.store = Store.get(a);
        this.parent = content;
        this.open = open;
        this.refresh = refresh;
        for (TrashBin.Entry entry : store.completed.entries.values()) {
            if (entry.item.optBoolean("alarm") == alarms) entries.add(entry);
        }
        Collections.reverse(entries);
    }

    static boolean add(MainActivity a, LinearLayout content, boolean alarms, Open open, Runnable refresh) {
        LinearLayout list = Ui.column(a);
        CompletedView view = new CompletedView(a, list, alarms, open, refresh);
        if (view.entries.isEmpty()) return false;
        Ui.add(content, Ui.label(a, "Completed · " + view.entries.size(), 19, Ui.MINT, true), 20);
        Ui.add(content, Ui.label(a, "Uncheck an item to schedule it again. Any upcoming repeats stay in place.",
            14, Ui.MUTED, false), 5);
        Ui.add(content, list, 0);
        view.page(0);
        if (view.entries.size() > 1) {
            Button all = Ui.button(a, "Move all completed " + (alarms ? "alarms" : "reminders") + " to Trash", () ->
                Backdrop.style(new AlertDialog.Builder(a).setTitle("Move " + view.entries.size() + " completed items to Trash?")
                    .setMessage("Scheduled alerts will stay active.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Move to Trash", (d, w) -> view.move(view.entries)).show()));
            all.setEnabled(!view.store.allLocked());
            Ui.add(content, all, 8);
        }
        return true;
    }

    private void page(int start) {
        int end = Math.min(entries.size(), start + 10);
        for (int i = start; i < end; i++) {
            TrashBin.Entry entry = entries.get(i);
            LinearLayout card = Ui.card(activity);
            CheckBox check = Forms.check(card, entry.title, true);
            check.setTextColor(Ui.MUTED);
            check.setPaintFlags(check.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            check.setEnabled(!store.allLocked());
            check.setOnClickListener(v -> {
                check.setChecked(true); // Only remove the old entry after the new time saves.
                open.edit(entry);
            });
            Ui.add(card, Ui.label(activity, "Completed " + dates.format(new Date(entry.removed)),
                13, Ui.MUTED, false), 2);
            Button remove = Ui.button(activity, "Move to Trash", () -> move(Collections.singletonList(entry)));
            remove.setEnabled(!store.allLocked());
            Ui.add(card, remove, 4);
            Ui.add(parent, card, 8);
        }
        if (end < entries.size()) {
            Button more = Ui.button(activity, "Show older completed items", () -> {});
            more.setOnClickListener(v -> { parent.removeView(more); page(end); });
            Ui.add(parent, more, 6);
        }
    }

    private void move(List<TrashBin.Entry> selected) {
        if (store.allLocked()) return;
        TrashBin trash = Trash.read(store);
        long now = System.currentTimeMillis();
        for (TrashBin.Entry entry : selected) {
            if (store.completed.entries.remove(entry.key) != null)
                trash.add(TrashBin.COMPLETED, entry.title, entry.item, now);
        }
        store.completedDirty = true;
        store.saveSignals(Trash.write(store, trash));
        refresh.run();
    }
}
