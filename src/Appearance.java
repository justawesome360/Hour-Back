package com.justawesome360.comingsoon;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class Appearance {
    private static final List<String> ACTIONS = Arrays.asList(
        "dismiss", "lock", "launcher", "app", "rewards", "emergency");
    private static final String[] LABELS = {"Dismiss", "Lock screen", "Launcher",
        "Open Hour Back", "Earned time", "Emergency unlock"};

    private Appearance() {}

    static List<String> order(Context context) {
        return orderedActions(Ui.preferences(context).getString("order", ""));
    }

    static List<String> orderedActions(String saved) {
        ArrayList<String> ordered = new ArrayList<>();
        // Older layouts and backups may still include retired buttons.
        for (String action : saved.split(",")) {
            if (ACTIONS.contains(action) && !ordered.contains(action)) {
                ordered.add(action);
            }
        }
        // Older custom orders keep every relative position, with Lock screen after Dismiss.
        if (ordered.contains("dismiss") && !ordered.contains("lock")) {
            ordered.add(ordered.indexOf("dismiss") + 1, "lock");
        }
        for (String action : ACTIONS) {
            if (!ordered.contains(action)) {
                ordered.add(action);
            }
        }
        return ordered;
    }

    static void show(MainActivity activity) {
        SharedPreferences prefs = Ui.preferences(activity);
        LinearLayout form = Ui.column(activity);
        Spinner theme = Forms.spinner(form, "Theme", new String[] {"Dark", "Light", "AMOLED black"},
            prefs.getInt("theme", 0));
        String value = prefs.contains("accent")
            ? String.format(Locale.US, "#%06X", prefs.getInt("accent", 0) & 0xffffff) : "";
        EditText accent = Forms.field(form, "Accent color · clear to use the theme default", value, false);
        accent.setHint("#87E5BC");
        LinearLayout palette = new LinearLayout(activity);
        String[] swatches = {"#75DFBF", "#92B9FF", "#C29AFF", "#F78DAB", "#FFA965", "#E0D857"};
        for (String hex : swatches) {
            Button button = Ui.button(activity, "", () -> accent.setText(hex));
            button.setBackground(Ui.background(activity, Color.parseColor(hex), 12));
            button.setContentDescription("Use " + hex);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Ui.dp(activity, 40), 1);
            params.setMargins(3, 3, 3, 3);
            palette.addView(button, params);
        }
        Ui.add(form, palette, 6);
        Ui.add(form, Ui.label(activity, "Accent brightness adjusts to keep text legible.", 13, Ui.MUTED, false), 6);
        String[] choices = LocalFont.available(activity) ? Ui.FONT_NAMES
            : Arrays.copyOf(Ui.FONT_NAMES, Ui.FONT_NAMES.length - 1);
        int selected = prefs.getInt("font", 0);
        Spinner font = Forms.spinner(form, "Font", choices, selected >= choices.length ? 0 : selected);
        SeekBar typeSize = slider(form, "Text size", 80, 140, prefs.getInt("font_size", 100), "%");
        SeekBar width = slider(form, "Popup width", 60, 98, prefs.getInt("popup_width", 92), "%");
        SeekBar edge = slider(form, "Space for edge gestures", 16, 64,
            prefs.getInt("edge_space", OverlayWindows.DEFAULT_EDGE_DP), " dp");
        Ui.add(form, Ui.label(activity, "Increase this if a blocker overlaps a gesture handle. It leaves room on all four edges, including above the navigation bar.",
            13, Ui.MUTED, false), 4);
        SeekBar transparency = slider(form, "Popup transparency", 0, 45, prefs.getInt("transparency", 0), "%");
        SeekBar grid = slider(form, "Launcher columns", 1, 6, prefs.getInt("columns", 4), "");
        SeekBar icons = slider(form, "Launcher icons", 24, 72, prefs.getInt("icon_size", 46), " dp");
        SettingsExtras.form(activity, "Appearance", form, dialog -> {
            String color = accent.getText().toString().trim();
            if (!color.isEmpty() && !color.matches("#?[0-9a-fA-F]{6}")) {
                accent.setError("Enter a color such as #87E5BC");
                return;
            }
            SharedPreferences.Editor editor = prefs.edit()
                .putInt("theme", theme.getSelectedItemPosition())
                .putInt("font", font.getSelectedItemPosition())
                .putInt("font_size", 80 + typeSize.getProgress())
                .putInt("popup_width", 60 + width.getProgress())
                .putInt("edge_space", 16 + edge.getProgress())
                .putInt("transparency", transparency.getProgress())
                .putInt("columns", 1 + grid.getProgress())
                .putInt("icon_size", 24 + icons.getProgress());
            if (color.isEmpty()) {
                editor.remove("accent");
            } else {
                editor.putInt("accent", Color.parseColor(color.startsWith("#") ? color : "#" + color));
            }
            editor.apply();
            dialog.dismiss();
            activity.recreate();
        });
    }

    private static SeekBar slider(LinearLayout form, String name, int min, int max, int current, String suffix) {
        return slider(form, name, min, max, current, suffix, null);
    }

    static SeekBar slider(LinearLayout form, String name, int min, int max, int current,
                          String suffix, Runnable changed) {
        Context context = form.getContext();
        TextView label = Ui.label(context, name + " · " + current + suffix, 15, Ui.TEXT, false);
        Ui.add(form, label, 14);
        SeekBar slider = new SeekBar(context);
        slider.setContentDescription(name);
        slider.setMax(max - min);
        slider.setProgress(current - min);
        slider.setMinimumHeight(Ui.dp(context, 42));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                label.setText(name + " · " + (progress + min) + suffix);
                if (user && changed != null) changed.run();
            }
        });
        Ui.add(form, slider, 0);
        return slider;
    }

    static void arrange(MainActivity activity) {
        List<String> actions = order(activity);
        LinearLayout rows = Ui.column(activity);
        fillRows(rows, actions);
        SettingsExtras.form(activity, "Blocker button order", rows, dialog -> {
            Ui.preferences(activity).edit().putString("order", TextUtils.join(",", actions)).apply();
            dialog.dismiss();
        });
    }

    private static void fillRows(LinearLayout rows, List<String> actions) {
        rows.removeAllViews();
        Context context = rows.getContext();
        for (String action : actions) {
            LinearLayout row = new LinearLayout(context);
            String name = LABELS[ACTIONS.indexOf(action)];
            row.addView(Ui.label(context, name, 15, Ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 1));
            int index = actions.indexOf(action);
            for (int step : new int[] {-1, 1}) {
                int target = index + step;
                Button move = Ui.button(context, step < 0 ? "↑" : "↓", () -> {
                    Collections.swap(actions, index, target);
                    fillRows(rows, actions);
                });
                move.setContentDescription("Move " + name + (step < 0 ? " up" : " down"));
                move.setPadding(0, 0, 0, 0);
                move.setEnabled(target >= 0 && target < actions.size());
                row.addView(move, new LinearLayout.LayoutParams(Ui.dp(context, 48), -2));
            }
            Ui.add(rows, row, 3);
        }
    }
}
