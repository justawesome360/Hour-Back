package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;
import org.json.JSONObject;
import static com.justawesome360.comingsoon.StatsData.*;

final class StatsView {
    private static final int PAGE = 12;
    private static final int[] OPTIONS = {SESSIONS, LOCKS, UNLOCKS, TIME, OPENS, FOCUS, ALERTS, EMERGENCY};
    private static final String[] LABELS = {
        "App sessions and time per app", "Phone lock times", "Phone unlock times",
        "Total screen time", "Opening counts by app", "Blocked attempts and time away",
        "Reminder, alarm and snooze totals", "Hour Back emergency unlock times"
    };

    private final MainActivity a;
    private final Runnable refresh;
    private Calendar selectedDay;

    StatsView(MainActivity a, Runnable refresh) {
        this.a = a;
        this.refresh = refresh;
    }

    void today() { selectedDay = null; }

    String state() {
        return Stats.selected(a) + "/" + UnlockAdmin.revision + "/"
            + (selectedDay == null ? System.currentTimeMillis() / 60_000 : 0);
    }

    void controls(LinearLayout parent) {
        Button choose = Ui.button(a, "Choose what gets logged", () -> choose(false));
        choose.setBackground(Ui.background(a, Ui.MINT, 12));
        choose.setTextColor(Ui.BACKGROUND);
        Ui.textStyle(choose, 15, true);
        Ui.add(parent, choose, 12);
    }

    private void choose(boolean showAdvanced) {
        LinearLayout form = Ui.column(a);
        int pad = Ui.dp(a, 20);
        form.setPadding(pad, 0, pad, pad);
        int mask = Stats.selected(a);
        boolean locked = Store.get(a).allLocked();
        Ui.add(form, Ui.label(a, "Only checked categories are recorded. Unchecking one stops new entries and keeps your history on this phone.", 14, Ui.MUTED, false), 8);
        if (locked) Ui.add(form, Ui.label(a, "During a locked break you can turn logging off. Wait until the break ends to turn it back on.", 14, Ui.AMBER, false), 8);
        CheckBox[] checks = new CheckBox[OPTIONS.length];
        LinearLayout actions = row();
        Ui.add(form, actions, 6);
        for (int i = 0; i < OPTIONS.length; i++) {
            if (i == 0) heading(form, "Timeline");
            if (i == 3) heading(form, "Reports");
            CheckBox box = Forms.check(form, LABELS[i], (mask & OPTIONS[i]) != 0);
            box.setMinHeight(Ui.dp(a, 44));
            box.setEnabled(!locked || box.isChecked());
            checks[i] = box;
        }
        note(form, "App, lock, unlock and limiter stats use Accessibility. App time excludes Home, Recents and Android Settings.");
        Advanced extra = new Advanced(form, "Failed unlock attempts and separate emergency history");
        if (showAdvanced || (mask & FAILED) != 0) extra.show();
        CheckBox failed = Forms.check(extra.body, "Failed unlock attempts", (mask & FAILED) != 0);
        boolean supported = UnlockAdmin.supported(a);
        boolean identifiable = UnlockAdmin.canIdentifyUser(a);
        failed.setEnabled(failed.isChecked() || (!locked && supported && identifiable));
        if (!supported) note(extra.body, "Device administrator access is unavailable on this device.");
        else if (!identifiable) note(extra.body, "Android 6 and 7 cannot distinguish failures across profiles. Logging is unavailable with multiple profiles.");
        else note(extra.body, "Save to request device administrator access. Hour Back only records the time and count of failures Android reports. PINs, patterns and passwords stay private. Fingerprint and face failures may be missing.");
        note(extra.body, "Uncheck and save to stop logging and remove access. You can also deactivate Hour Back in Android Settings under Device admin apps before uninstalling.");
        heading(extra.body, "Separate Tools history");
        CheckBox reasons = Forms.check(extra.body, "Save emergency unlocks and reasons in Tools",
            Panel.prefs(a).getBoolean("keepEmergencyHistory", true));
        reasons.setEnabled(!locked || reasons.isChecked());
        note(extra.body, "This log has its own switch and is separate from Stats.");
        if (!locked) {
            expand(actions, Ui.button(a, "Select standard", () -> {
                for (CheckBox check : checks) check.setChecked(true);
            }));
        }
        expand(actions, Ui.button(a, "Uncheck all", () -> {
            for (CheckBox check : checks) check.setChecked(false);
            reasons.setChecked(false);
            failed.setChecked(false);
        }));
        ScrollView scroll = new ScrollView(a);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Choose what gets logged")
            .setView(scroll).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d,w) -> {
                int chosen = 0;
                for (int i = 0; i < OPTIONS.length; i++) if (checks[i].isChecked()) chosen |= OPTIONS[i];
                boolean restricted = Store.get(a).allLocked();
                int previous = Stats.selected(a);
                if (restricted) chosen &= previous;
                boolean enable = failed.isChecked() && (!restricted || (previous & FAILED) != 0);
                boolean ask = enable && !UnlockAdmin.active(a);
                if (enable && !ask) chosen |= FAILED;
                Stats.configure(a, chosen);
                if (!enable && (previous & FAILED) != 0) UnlockAdmin.remove(a);
                if (!restricted || !reasons.isChecked()) {
                    Panel.prefs(a).edit().putBoolean("keepEmergencyHistory", reasons.isChecked()).apply();
                }
                refresh.run();
                if (ask) UnlockAdmin.request(a);
            }).show();
        Backdrop.style(dialog);
        if (showAdvanced) Advanced.reveal(extra.body);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private static void expand(LinearLayout row, View child) {
        row.addView(child, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void note(LinearLayout parent, String label) {
        Ui.add(parent, Ui.label(a, label, 14, Ui.MUTED, false), 6);
    }

    private void heading(LinearLayout parent, String label) {
        Ui.add(parent, Ui.label(a, label, 16, Ui.MINT, true), 10);
    }

    void render(LinearLayout parent) {
        int mask = Stats.selected(a);
        boolean hasStats = Stats.prefs(a).contains("started");
        Advanced extra = a.advanced(parent, hasStats
            ? "Failed unlock attempts and history management" : "Optional failed unlock attempts");
        boolean enabled = (mask & FAILED) != 0;
        note(extra.body, "Failed unlock logging is " + (enabled ? "on." : "off.") +
            " This option uses Android device administrator access.");
        Ui.add(extra.body, Ui.button(a, "Manage failed unlock attempts", () -> choose(true)), 4);
        if (UnlockAdmin.active(a)) {
            Ui.add(extra.body, Ui.button(a, "Stop logging failures and remove admin access", () -> {
                UnlockAdmin.remove(a);
                refresh.run();
            }), 4);
        }
        if (!hasStats && mask == 0) {
            LinearLayout welcome = Ui.card(a);
            Ui.add(parent, welcome, 14);
            Ui.add(welcome, Ui.label(a, "Stats are off", 21, Ui.TEXT, true), 0);
            note(welcome, "Use the button above to start a private record of your day. Choose only the details you want to keep.");
            heading(welcome, "Your timeline");
            note(welcome, "See when you used each app, how long you stayed and when your phone locked or unlocked.");
            heading(welcome, "Your patterns");
            note(welcome, "Compare days, set a daily goal and see which apps take the most time.");
            note(welcome, "Stats stay on this phone and are excluded from backups.");
            return;
        }
        LinearLayout status = row();
        int count = Integer.bitCount(mask);
        expand(status, Ui.label(a, count == 0 ? "Recording off"
            : count + (count == 1 ? " category on" : " categories on"), 14, count == 0 ? Ui.AMBER : Ui.MUTED, false));
        Button reports = Ui.button(a, "Reports & daily goal", () -> Stats.open(a));
        status.addView(reports);
        Ui.add(parent, status, 4);
        if ((mask & ACCESSIBILITY) != 0 && !LimiterService.connected) {
            note(parent, "To record app and phone activity, enable Hour Back app limiter in Accessibility.");
            Ui.add(parent, Ui.button(a, "Open accessibility settings", () ->
                a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))), 4);
        }
        Calendar date = selectedDay == null ? Calendar.getInstance() : (Calendar) selectedDay.clone();
        String day = key(date);
        dateControls(parent, date);
        JSONObject data = Stats.day(a, day);
        summary(parent, data, mask);
        LinearLayout timeline = Ui.card(a);
        Ui.add(parent, timeline, 10);
        LinearLayout title = row();
        expand(title, Ui.label(a, "Timeline", 19, Ui.TEXT, true));
        title.addView(Ui.label(a, "Newest first", 13, Ui.MUTED, false));
        Ui.add(timeline, title, 0);
        load(timeline, day, 0, mask);
        JSONObject times = data.optJSONObject("appTime");
        if (times != null && times.length() > 0) appTotals(parent, times);
        note(parent, "Times are estimates based on activity Android reports. Phone events reflect the lock screen, including swipe unlocks.");
        if (hasStats) {
            note(extra.body, "Stats stay on this device. First enabled " + DateFormat.getDateInstance().format(
                new Date(Stats.prefs(a).getLong("started", 0))) + ".");
            Button trash = Ui.button(a, "Move statistics to Trash", () -> Stats.moveToTrash(a, () -> {
                today();
                refresh.run();
            }));
            trash.setEnabled(!Store.get(a).allLocked());
            Ui.add(extra.body, trash, 8);
        }
    }

    private void select(Calendar day) {
        selectedDay = key(day).compareTo(key(Calendar.getInstance())) >= 0 ? null : day;
        refresh.run();
    }

    private void dateControls(LinearLayout parent, Calendar date) {
        boolean today = key(date).equals(key(Calendar.getInstance()));
        LinearLayout controls = row();
        Button prev = Ui.button(a, "‹", () -> {
            date.add(Calendar.DAY_OF_MONTH, -1);
            select(date);
        });
        Button next = Ui.button(a, "›", () -> {
            date.add(Calendar.DAY_OF_MONTH, 1);
            select(date);
        });
        next.setEnabled(!today);
        prev.setContentDescription("Previous day");
        next.setContentDescription("Next day");
        for (Button b : new Button[]{prev, next}) {
            b.setPadding(0,0,0,0);
            Ui.textStyle(b, 25, false);
        }
        int size = Ui.dp(a, 48);
        String label = today ? "Today" : new SimpleDateFormat("EEE", Locale.getDefault()).format(date.getTime());
        label += " · " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(date.getTime());
        Button pick = Ui.button(a, label, () -> {
            DatePickerDialog picker = new DatePickerDialog(a, (view, year, month, dayOfMonth) -> {
                date.set(year, month, dayOfMonth);
                select(date);
            }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });
        controls.addView(prev, size, size);
        expand(controls, pick);
        controls.addView(next, size, size);
        Ui.add(parent, controls, 2);
    }

    private void metric(LinearLayout row, String label, String value) {
        LinearLayout col = Ui.column(a);
        Ui.add(col, Ui.label(a, value, 18, Ui.TEXT, true), 0);
        Ui.add(col, Ui.label(a, label, 13, Ui.MUTED, false), 3);
        expand(row, col);
    }

    private void summary(LinearLayout parent, JSONObject data, int mask) {
        LinearLayout group = Ui.card(a);
        LinearLayout values = row();
        if (data.has("time") || (mask & TIME) != 0) metric(values, "Screen time", duration(data.optLong("time")));
        if (data.has("phoneLocks") || (mask & LOCKS) != 0) metric(values, "Locks", "" + data.optInt("phoneLocks"));
        if (data.has("phoneUnlocks") || (mask & UNLOCKS) != 0) metric(values, "Unlocks", "" + data.optInt("phoneUnlocks"));
        if (values.getChildCount() == 0 && data.optJSONObject("opens") != null) {
            JSONObject opens = data.optJSONObject("opens");
            int total = 0;
            for (Iterator<String> it = opens.keys(); it.hasNext();) total += opens.optInt(it.next());
            metric(values, "App openings", "" + total);
        }
        if (values.getChildCount() == 0 && data.optJSONObject("appTime") != null) {
            metric(values, "Apps used", "" + data.optJSONObject("appTime").length());
        }
        if (values.getChildCount() > 0) Ui.add(group, values, 0);
        if (data.has("failedUnlocks") || (mask & FAILED) != 0)
            note(group, "Failed unlock attempts · " + data.optInt("failedUnlocks"));
        if (group.getChildCount() == 0) return;
        Ui.add(parent, group, 6);
    }

    private static String duration(long millis) {
        long seconds = (millis + 999) / 1000;
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) return seconds / 60 + "m " + seconds % 60 + "s";
        return seconds / 3600 + "h " + seconds / 60 % 60 + "m";
    }

    private void load(LinearLayout timeline, String day, int offset, int mask) {
        TextView message = Ui.label(a, "Loading…", 14, Ui.MUTED, false);
        Ui.add(timeline, message, 6);
        StatsHistory.page(a, Stats.history(a), day, offset, PAGE + 1, entries -> {
            if (a.isDestroyed() || !timeline.isAttachedToWindow()) return;
            if (entries == null) {
                message.setText("Could not load the timeline. Tap Stats to try again.");
                return;
            }
            if (entries.isEmpty() && offset == 0) {
                message.setText((mask & HISTORY) == 0
                    ? "Timeline logging is off. Choose app sessions or phone lock and unlock times above to start."
                    : "No activity recorded for this day.");
                return;
            }
            timeline.removeView(message);
            DateFormat clock = new SimpleDateFormat(android.text.format.DateFormat.is24HourFormat(a)
                ? "HH:mm:ss" : "h:mm:ss a", Locale.getDefault());
            for (int i = 0; i < Math.min(PAGE, entries.size()); i++) {
                StatsHistory.Entry e = entries.get(i);
                String time = clock.format(new Date(e.start));
                if (e.pkg == null) {
                    String event = e.kind == StatsHistory.FAILURE ? "Failed unlock attempt"
                        : e.kind == StatsHistory.LOCK ? "Phone locked" : "Phone unlocked";
                    activityRow(timeline, null, event, time, "",
                        e.kind == StatsHistory.UNLOCK ? Ui.MINT : Ui.AMBER);
                } else {
                    activityRow(timeline, e.pkg, Stats.name(a, e.pkg), time + " – " + clock.format(new Date(e.end)),
                        duration(e.end - e.start), Ui.TEXT);
                }
            }
            if (entries.size() > PAGE) {
                Button more = Ui.button(a, "Show earlier activity", () -> {});
                more.setOnClickListener(v -> {
                    timeline.removeView(more);
                    load(timeline, day, offset + PAGE, mask);
                });
                Ui.add(timeline, more, 10);
            }
        });
    }

    private void activityRow(LinearLayout parent, String pkg, String title, String when, String value, int color) {
        LinearLayout row = row();
        ImageView icon = new ImageView(a);
        if (pkg != null) {
            try { icon.setImageDrawable(a.getPackageManager().getApplicationIcon(pkg)); }
            catch (PackageManager.NameNotFoundException | SecurityException missing) {
                icon.setImageResource(android.R.drawable.sym_def_app_icon);
            }
        } else {
            icon.setImageResource(color == Ui.AMBER ? R.drawable.stat_locked : R.drawable.stat_unlocked);
            icon.setColorFilter(color);
        }
        int size = Ui.dp(a, 32);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(size, size);
        space.setMarginEnd(Ui.dp(a, 11));
        row.addView(icon, space);
        LinearLayout text = Ui.column(a);
        LinearLayout top = row();
        TextView name = Ui.label(a, title, 15, color, true);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        expand(top, name);
        if (!value.isEmpty()) top.addView(Ui.label(a, "  " + value, 13, Ui.MINT, true));
        Ui.add(text, top, 0);
        if (!when.isEmpty()) Ui.add(text, Ui.label(a, when, 13, Ui.MUTED, false), 2);
        expand(row, text);
        Ui.add(parent, row, 14);
    }

    private void appTotals(LinearLayout parent, JSONObject times) {
        ArrayList<String> packages = new ArrayList<>();
        for (Iterator<String> it = times.keys(); it.hasNext();) packages.add(it.next());
        Collections.sort(packages, (x,y) -> Long.compare(times.optLong(y), times.optLong(x)));
        LinearLayout apps = Ui.card(a);
        Ui.add(parent, apps, 10);
        Ui.add(apps, Ui.label(a, "Time by app", 19, Ui.TEXT, true), 0);
        showApps(apps, packages, times, 0);
    }

    private void showApps(LinearLayout apps, ArrayList<String> packages, JSONObject times, int from) {
        long max = Math.max(1, times.optLong(packages.get(0)));
        int end = Math.min(from + 8, packages.size());
        for (int i = from; i < end; i++) {
            String pkg = packages.get(i);
            long ms = times.optLong(pkg);
            activityRow(apps, pkg, Stats.name(a, pkg), "", duration(ms), Ui.TEXT);
            LinearLayout track = row();
            track.setBackground(Ui.background(a, Ui.BACKGROUND, 4));
            track.setWeightSum(1f);
            View fill = new View(a);
            fill.setBackground(Ui.background(a, Ui.MINT, 4));
            track.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(a, 5), ms / (float) max));
            Ui.add(apps, track, 6);
        }
        if (end < packages.size()) {
            Button more = Ui.button(a, "Show more apps", () -> {});
            more.setOnClickListener(v -> {
                apps.removeView(more);
                showApps(apps, packages, times, end);
            });
            Ui.add(apps, more, 10);
        }
    }
}
