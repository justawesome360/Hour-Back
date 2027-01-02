package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

/** Quick-start buttons store seconds. Changing them never edits a saved or running timer. */
final class TimerQuick {
    static final String KEY = "quick_timer_";
    static final int COUNT = 4;
    private static final int[] DEFAULTS = {60, 300, 600, 1500};

    private TimerQuick() {}

    static int[] values(Context context) {
        SharedPreferences prefs = Panel.prefs(context);
        int[] seconds = DEFAULTS.clone();
        for (int i = 0; i < COUNT; i++) {
            int value = prefs.getInt(KEY + i, seconds[i]);
            if (value > 0 && value <= TimerState.MAX_DURATION / 1000) seconds[i] = value;
        }
        return seconds;
    }

    static String label(int seconds) {
        if (seconds < 60) return seconds + " sec";
        if (seconds % 3600 == 0) return seconds / 3600 + " hr";
        if (seconds % 60 == 0 && seconds < 3600) return seconds / 60 + " min";
        return TimerState.format(seconds * 1000L);
    }

    interface Selection { void choose(int seconds); }

    static void buttons(LinearLayout card, boolean enabled, Selection action) {
        Context a = card.getContext();
        LinearLayout row = Ui.row(a);
        int[] times = values(a);
        int columns = a.getResources().getConfiguration().screenWidthDp < 350
            || a.getResources().getConfiguration().fontScale > 1.1f
            || Ui.preferences(a).getInt("font_size", 100) > 110 ? 2 : 4;
        for (int seconds : times) if (label(seconds).length() > 6) columns = 2;
        for (int seconds : times) {
            if (row.getChildCount() == columns) {
                Ui.add(card, row, 6);
                row = Ui.row(a);
            }
            Button b = Ui.button(a, label(seconds), () -> action.choose(seconds));
            Ui.pad(b, 3, 8);
            b.setEnabled(enabled);
            Ui.share(row, b, row.getChildCount() == 0 ? 0 : 5);
        }
        Ui.add(card, row, 9);
    }

    static void edit(MainActivity a, Runnable changed) {
        LinearLayout form = Ui.column(a);
        Ui.pad(form, 18, 8);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(form);
        Ui.add(form, Ui.note(a, "Choose the four shortcuts shown here and in the timer editor. Saved timers stay the same."), 0);
        TimerEditor.DurationFields[] fields = new TimerEditor.DurationFields[COUNT];
        int[] seconds = values(a);
        for (int i = 0; i < COUNT; i++) {
            String name = "Shortcut " + (i + 1);
            Ui.add(form, Ui.label(a, name, 15, Ui.MINT, true), 14);
            fields[i] = new TimerEditor.DurationFields(form, seconds[i] * 1000L, name + " ");
        }
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Quick start times").setView(scroll)
            .setNeutralButton("Defaults", null).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        Backdrop.style(dialog);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            for (int i = 0; i < COUNT; i++) fields[i].set(DEFAULTS[i] * 1000L);
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (Store.get(a).allLocked()) {
                Toast.makeText(a, "Changes are locked during this break.", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                return;
            }
            SharedPreferences.Editor prefs = Panel.prefs(a).edit();
            for (int i = 0; i < COUNT; i++) {
                long value = fields[i].read(true);
                if (value < 0) return;
                if (value == 0) {
                    fields[i].seconds.setError("Enter at least one second.");
                    fields[i].seconds.requestFocus();
                    Advanced.reveal(fields[i].seconds);
                    return;
                }
                prefs.putInt(KEY + i, (int)(value / 1000));
            }
            prefs.apply();
            dialog.dismiss();
            changed.run();
        });
    }
}
