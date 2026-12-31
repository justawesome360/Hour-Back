package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.KeyguardManager;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import static com.justawesome360.comingsoon.SnoozeTime.*;

final class SnoozeOptions {
    private static final int DELAY = 0, DATE = 2;
    private final Context c;
    private final Signal signal;
    private final Runnable onAction;
    private final SharedPreferences prefs;
    private final LinearLayout presets, editor;
    private final boolean clock24;
    private final Calendar chosen = Calendar.getInstance();
    private int kind, unit, selectedMinute = 600;
    private EditText amount, year, month, day, hour, minute;
    private Button period;

    static void open(Activity activity) {
        Panel dialog = new Panel(activity, "Snooze presets");
        dialog.text("Use the arrows to reorder the choices under More snooze options for all reminders and alarms. Changes save immediately.");
        new SnoozeOptions(dialog.box, null, null);
        dialog.open();
    }

    static LinearLayout attach(LinearLayout parent, Signal signal, Runnable onAction) {
        Context c = parent.getContext();
        LinearLayout box = Ui.column(c);
        Ui.add(parent, box, 6);
        if (signal.maxSnoozes >= 0) {
            Ui.add(box, Ui.label(c, "Snoozes left · " + Math.max(0, signal.maxSnoozes - signal.snoozes),
                13, Ui.MUTED, false), 2);
        }
        Ui.add(box, Ui.button(c, "Snooze · " + signal.snoozeMinutes + " min", () -> {
            if (Alerts.snooze(c, signal, signal.snoozeMinutes)) onAction.run();
            else unavailable(c);
        }), 0);
        LinearLayout more = Ui.column(c);
        Button toggle = Ui.button(c, "More snooze options", () -> {});
        toggle.setOnClickListener(v -> {
            boolean open = more.getVisibility() != View.VISIBLE;
            toggle.setText(open ? "Hide snooze options" : "More snooze options");
            if (open) {
                more.removeAllViews();
                new SnoozeOptions(more, signal, onAction);
            }
            more.setVisibility(open ? View.VISIBLE : View.GONE);
            if (open) Advanced.reveal(more);
        });
        Ui.add(box, toggle, 0);
        more.setVisibility(View.GONE);
        Ui.add(box, more, 0);
        return box;
    }

    private static void unavailable(Context c) {
        Toast.makeText(c, "Unable to snooze. Check Alarms & reminders access in Hour Back.", Toast.LENGTH_LONG).show();
    }

    private SnoozeOptions(LinearLayout parent, Signal signal, Runnable onAction) {
        c = parent.getContext();
        this.signal = signal;
        this.onAction = onAction;
        clock24 = DateFormat.is24HourFormat(c);
        prefs = c.getSharedPreferences("snooze_presets", Context.MODE_PRIVATE);
        chosen.add(Calendar.DATE, 1);
        chosen.set(Calendar.HOUR_OF_DAY, 12);

        presets = Ui.column(c);
        editor = Ui.column(c);
        if (signal != null) {
            Ui.add(parent, Ui.label(c, "Tap a preset to snooze", 14, Ui.MINT, true), 6);
            Ui.add(parent, presets, 4);
        }
        Ui.add(parent, Ui.label(c, signal == null ? "Add a preset" : "Custom snooze", 15, Ui.MINT, true), 8);
        Button[] modes = choices(parent, signal == null ? new String[]{"Delay", "Tomorrow"}
            : new String[]{"Delay", "Tomorrow", "Date"});
        Ui.add(parent, editor, 2);
        for (int i = 0; i < modes.length; i++) {
            int index = i;
            modes[i].setOnClickListener(v -> {
                kind = index;
                select(modes, index);
                showEditor();
                Advanced.reveal(editor);
            });
        }
        showEditor();
        if (signal == null) {
            Ui.add(parent, Ui.label(c, "Saved choices", 15, Ui.MINT, true), 10);
            Ui.add(parent, presets, 4);
        }
        refresh();
    }

    private boolean editable() {
        return !Store.get(c).allLocked() && !c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private LinkedHashMap<String, SnoozeTime> entries() {
        return SnoozeTime.parse(prefs.getString("choices", DEFAULTS));
    }

    private String clockLabel(int n) {
        if (clock24) return String.format(Locale.getDefault(), "%02d:%02d", n / 60, n % 60);
        return String.format(Locale.getDefault(), "%d:%02d %s", n / 60 % 12 == 0 ? 12 : n / 60 % 12,
            n % 60, n < 720 ? "AM" : "PM");
    }

    private String label(SnoozeTime item) {
        int n = item.amount;
        if (item.unit == TOMORROW) return "Tomorrow · " + clockLabel(n);
        if (item.unit == MINUTES) return n + " min";
        return n + (item.unit == HOURS ? n == 1 ? " hour" : " hours" : n == 1 ? " day" : " days");
    }

    private void refresh() {
        presets.removeAllViews();
        LinearLayout pair = null;
        LinkedHashMap<String, SnoozeTime> saved = entries();
        for (SnoozeTime item : saved.values()) {
            String title = label(item);
            if (signal == null) {
                int index = presets.getChildCount();
                LinearLayout row = Ui.row(c);
                expand(row, Ui.label(c, title, 14, Ui.TEXT, false));
                action(row, R.drawable.hb_up, "Move " + title + " up", index > 0, () -> move(item, -1));
                action(row, R.drawable.hb_down, "Move " + title + " down", index + 1 < saved.size(), () -> move(item, 1));
                action(row, R.drawable.hb_trash, "Remove " + title, true, () -> change(item, false));
                Ui.add(presets, row, 4);
            } else {
                Button preset = Ui.button(c, title, () -> snooze(item.due(System.currentTimeMillis())));
                if (item.unit == TOMORROW) {
                    pair = null;
                    Ui.add(presets, preset, 0);
                } else {
                    if (pair == null) {
                        pair = new LinearLayout(c);
                        Ui.add(presets, pair, 0);
                    }
                    expand(pair, preset);
                    if (pair.getChildCount() == 2) pair = null;
                }
            }
        }
        if (presets.getChildCount() == 0) {
            Ui.add(presets, Ui.label(c, "No saved choices yet.", 14, Ui.MUTED, false), 4);
        }
    }

    private void action(LinearLayout row, int icon, String description, boolean enabled, Runnable click) {
        boolean remove = icon == R.drawable.hb_trash;
        ImageButton button = new ImageButton(c);
        button.setBackground(Ui.touch(c, remove ? 0 : Ui.line(), 12));
        button.setPadding(0, 0, 0, 0);
        button.setImageDrawable(Ui.icon(c, icon, remove ? Ui.MUTED : Ui.MINT, remove ? 20 : 24));
        button.setContentDescription(description);
        if (Build.VERSION.SDK_INT >= 26) button.setTooltipText(description);
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.3f);
        button.setOnClickListener(v -> click.run());
        int size = Ui.dp(c, 48);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.setMarginStart(Ui.dp(c, remove ? 8 : 4));
        row.addView(button, params);
    }

    private boolean canChange() {
        if (editable()) return true;
        toast("Unlock your phone or wait for this break to end to change presets.");
        return false;
    }

    private void save(Iterable<String> keys) {
        prefs.edit().putString("choices", TextUtils.join(",", keys)).apply();
        refresh();
    }

    private void move(SnoozeTime item, int step) {
        if (!canChange()) return;
        ArrayList<String> keys = new ArrayList<>(entries().keySet());
        int target = SnoozeTime.move(keys, item.key(), step);
        if (target < 0) return;
        save(keys);
        Advanced.reveal(presets.getChildAt(target));
        presets.announceForAccessibility(label(item) + ", position " + (target + 1) + " of " + keys.size());
    }

    private void change(SnoozeTime item, boolean add) {
        if (item == null || !canChange()) return;
        LinkedHashMap<String, SnoozeTime> saved = entries();
        if (add) {
            if (saved.containsKey(item.key())) {
                toast("This preset is already saved.");
                return;
            }
            saved.put(item.key(), item);
        } else saved.remove(item.key());
        save(saved.keySet());
        toast((add ? "Saved " : "Removed ") + label(item));
    }

    private void showEditor() {
        editor.removeAllViews();
        if (kind == DELAY) {
            amount = Forms.field(editor, "Snooze for", String.valueOf(signal == null ? 15 : signal.snoozeMinutes), true);
            amount.setSelectAllOnFocus(true);
            Button[] units = choices(editor, new String[]{"Min", "Hours", "Days"});
            unit = MINUTES;
            for (int i = 0; i < units.length; i++) {
                int index = i;
                units[i].setOnClickListener(v -> { unit = index; select(units, index); });
            }
        } else if (c instanceof Activity) {
            pickerButtons();
        } else {
            // Service overlays have no activity window token for picker dialogs.
            // Keep every field inside the existing, keyboard-capable panel.
            inlineClock();
        }
        if (signal != null) Ui.add(editor, Ui.button(c, kind == DELAY ? "Snooze for this long" : "Snooze until selected time", this::apply), 6);
        if (kind != DATE && editable()) {
            Ui.add(editor, Ui.button(c, "Save as preset", () -> change(preset(), true)), 2);
        }
    }

    private void pickerButtons() {
        if (kind == DATE) {
            Button date = Ui.button(c, DateFormat.getMediumDateFormat(c).format(chosen.getTime()), () -> {});
            date.setOnClickListener(v -> {
                DatePickerDialog dialog = new DatePickerDialog(c, (picker, y, m, d) -> {
                    chosen.set(y, m, d);
                    date.setText(DateFormat.getMediumDateFormat(c).format(chosen.getTime()));
                }, chosen.get(Calendar.YEAR), chosen.get(Calendar.MONTH), chosen.get(Calendar.DATE));
                dialog.getDatePicker().setMinDate(System.currentTimeMillis());
                dialog.show();
                Backdrop.style(dialog);
            });
            Ui.add(editor, date, 4);
        }
        Button time = Ui.button(c, clockLabel(selectedMinute), () -> {});
        time.setOnClickListener(v -> {
            TimePickerDialog dialog = new TimePickerDialog(c, (picker, h, m) -> {
                selectedMinute = h * 60 + m;
                time.setText(clockLabel(selectedMinute));
            }, selectedMinute / 60, selectedMinute % 60, clock24);
            dialog.show();
            Backdrop.style(dialog);
        });
        Ui.add(editor, time, 2);
    }

    private EditText column(LinearLayout row, String name, int value) {
        LinearLayout box = Ui.column(c);
        expand(row, box);
        EditText input = Forms.field(box, name, String.valueOf(value), true);
        input.setSelectAllOnFocus(true);
        return input;
    }

    private void inlineClock() {
        if (kind == DATE) {
            LinearLayout date = new LinearLayout(c);
            Ui.add(editor, date, 2);
            year = column(date, "Year", chosen.get(Calendar.YEAR));
            month = column(date, "Month", chosen.get(Calendar.MONTH) + 1);
            day = column(date, "Day", chosen.get(Calendar.DATE));
        }
        LinearLayout time = new LinearLayout(c);
        time.setGravity(android.view.Gravity.BOTTOM);
        Ui.add(editor, time, 2);
        hour = column(time, "Hour", 10);
        minute = column(time, "Minute", 0);
        if (!clock24) {
            period = Ui.button(c, "AM", () -> period.setText("AM".contentEquals(period.getText()) ? "PM" : "AM"));
            expand(time, period);
        }
    }

    private int clock() {
        if (c instanceof Activity) return selectedMinute;
        int h = Ui.number(hour, clock24 ? 0 : 1, clock24 ? 23 : 12);
        int m = Ui.number(minute, 0, 59);
        if (h < 0 || m < 0) return -1;
        if (!clock24) h = h % 12 + ("PM".contentEquals(period.getText()) ? 12 : 0);
        return h * 60 + m;
    }

    private SnoozeTime preset() {
        int type = kind == DELAY ? unit : TOMORROW;
        int n = kind == DELAY ? Ui.number(amount, 1, SnoozeTime.max(type)) : clock();
        return n < 0 ? null : new SnoozeTime(type, n);
    }

    private void apply() {
        long now = System.currentTimeMillis();
        if (kind != DATE) {
            SnoozeTime choice = preset();
            if (choice != null) snooze(choice.due(now));
        } else if (c instanceof Activity) {
            snooze(SnoozeTime.at(now, chosen.get(Calendar.YEAR), chosen.get(Calendar.MONTH) + 1,
                chosen.get(Calendar.DATE), clock()));
        } else {
            snooze(SnoozeTime.at(now, Ui.number(year, 1, 9999), Ui.number(month, 1, 12),
                Ui.number(day, 1, 31), clock()));
        }
    }

    private void snooze(long due) {
        if (due <= System.currentTimeMillis()) {
            toast("Choose a valid date and time in the future.");
        } else if (Alerts.snoozeUntil(c, signal, due)) {
            Date when = new Date(due);
            toast("Snoozed until " + DateFormat.getMediumDateFormat(c).format(when) + " · "
                + DateFormat.getTimeFormat(c).format(when));
            onAction.run();
        } else unavailable(c);
    }

    private void toast(String message) { Toast.makeText(c, message, Toast.LENGTH_SHORT).show(); }

    private static void expand(LinearLayout row, View child) {
        row.addView(child, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private Button[] choices(LinearLayout parent, String[] names) {
        LinearLayout row = new LinearLayout(c);
        Ui.add(parent, row, 4);
        Button[] result = new Button[names.length];
        for (int i = 0; i < names.length; i++) {
            result[i] = Ui.button(c, names[i], () -> {});
            int inset = Ui.dp(c, 3);
            result[i].setPadding(inset, inset, inset, inset);
            expand(row, result[i]);
        }
        select(result, 0);
        return result;
    }

    private void select(Button[] buttons, int selected) {
        for (int i = 0; i < buttons.length; i++) {
            Button b = buttons[i];
            b.setSelected(i == selected);
            b.setBackground(Ui.background(c, i == selected ? Ui.MINT : Ui.BACKGROUND, 10));
            b.setTextColor(i == selected ? Ui.BACKGROUND : Ui.TEXT);
        }
    }
}
