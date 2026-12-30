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
    private boolean byApp;

    StatsView(MainActivity a, Runnable refresh) {
        this.a = a;
        this.refresh = refresh;
    }

    void today() { selectedDay = null; }

    String state() {
        return Stats.selected(a) + "/" + UnlockAdmin.revision + "/" + Stats.prefs(a).getInt("goal", 0) + "/"
            + (selectedDay == null ? System.currentTimeMillis() / 60_000 : 0);
    }

    void controls(LinearLayout parent) {
        Button choose = Ui.primary(a, "Choose what gets logged", () -> choose(false));
        Ui.leading(choose, R.drawable.hb_tune, Ui.BACKGROUND);
        Ui.add(parent, choose, 8);
    }

    private void choose(boolean showAdvanced) {
        LinearLayout form = Ui.column(a);
        int pad = Ui.dp(a, 20);
        form.setPadding(pad, 0, pad, pad);
        int mask = Stats.selected(a);
        boolean locked = Store.get(a).allLocked();
        note(form, "Only checked items are recorded. Turn one off to stop new entries. Your history stays on this phone.");
        if (locked) Ui.add(form, Ui.label(a, "During a locked break you can turn logging off. Wait until the break ends to turn it back on.", 14, Ui.AMBER, false), 8);
        CheckBox[] checks = new CheckBox[OPTIONS.length];
        LinearLayout actions = row();
        Ui.add(form, actions, 12);
        LinearLayout group = null;
        for (int i = 0; i < OPTIONS.length; i++) {
            if (i == 0 || i == 3) {
                group = Ui.card(a);
                Ui.add(form, group, 12);
                Ui.add(group, Ui.heading(a, i == 0 ? "Timeline" : "Reports"), 0);
            }
            CheckBox box = Forms.check(group, LABELS[i], (mask & OPTIONS[i]) != 0);
            box.setMinHeight(Ui.dp(a, 48));
            box.setEnabled(!locked || box.isChecked());
            checks[i] = box;
        }
        note(form, "App, phone and limiter stats need Accessibility access. Home, Recents and Android Settings are excluded from app time.");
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
            gap(actions);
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
        return Ui.row(a);
    }

    private static void expand(LinearLayout row, View child) {
        Ui.share(row, child, 0);
    }

    private void gap(LinearLayout row) {
        row.addView(new android.widget.Space(a), Ui.dp(a, 6), 1);
    }

    private void note(LinearLayout parent, String label) {
        Ui.add(parent, Ui.note(a, label), 6);
    }

    private void heading(LinearLayout parent, String label) {
        Ui.add(parent, Ui.label(a, label, 16, Ui.MINT, true), 10);
    }

    void render(LinearLayout parent) {
        int mask = Stats.selected(a);
        boolean hasStats = Stats.prefs(a).contains("started");
        if (!hasStats && mask == 0) {
            LinearLayout welcome = Ui.card(a);
            Ui.add(parent, welcome, 14);
            TextView privacy = Ui.heading(a, "Stats are off");
            Ui.leading(privacy, R.drawable.hb_shield, Ui.MINT);
            Ui.add(welcome, privacy, 0);
            note(welcome, "Choose what to track above. Your stats stay on this phone and are excluded from backups.");
            heading(welcome, "Timeline");
            note(welcome, "See when you used each app and when you locked or unlocked your phone.");
            heading(welcome, "Reports & daily goal");
            note(welcome, "Compare days, find your most used apps and set a screen time goal.");
        } else {
            if ((mask & ACCESSIBILITY) != 0 && !LimiterService.connected) {
                LinearLayout access = Ui.card(a);
                Ui.add(parent, access, 12);
                Ui.add(access, Ui.label(a, "Accessibility access needed", 16, Ui.AMBER, true), 0);
                note(access, "Turn on Hour Back app limiter to record app and phone activity.");
                Ui.add(access, Ui.button(a, "Open accessibility settings", () ->
                    a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))), 8);
            }
            Calendar date = selectedDay == null ? Calendar.getInstance() : (Calendar) selectedDay.clone();
            String day = key(date);
            dateControls(parent, date);
            JSONObject data = Stats.day(a, day);
            summary(parent, data, mask);
            breakdown(parent, day, data.optJSONObject("appTime"), mask);
            note(parent, "Times are estimates based on Android activity. Phone events include swipe unlocks.");
        }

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
        Calendar now = Calendar.getInstance();
        boolean today = key(date).equals(key(now));
        LinearLayout controls = row();
        Button prev = Ui.button(a, "", () -> {
            date.add(Calendar.DAY_OF_MONTH, -1);
            select(date);
        });
        Button next = Ui.button(a, "", () -> {
            date.add(Calendar.DAY_OF_MONTH, 1);
            select(date);
        });
        next.setEnabled(!today);
        prev.setContentDescription("Previous day");
        next.setContentDescription("Next day");
        prev.setCompoundDrawables(Ui.icon(a, R.drawable.hb_forward, Ui.TEXT, 20), null, null, null);
        prev.setRotation(180);
        next.setCompoundDrawables(Ui.icon(a, R.drawable.hb_forward, today ? Ui.MUTED : Ui.TEXT, 20), null, null, null);
        if (today) next.setAlpha(.45f);
        Ui.pad(prev, 14, 0);
        Ui.pad(next, 14, 0);
        int size = Ui.dp(a, 48);
        String skeleton = today ? "MMMd" : date.get(Calendar.YEAR) == now.get(Calendar.YEAR) ? "EMMMd" : "yMMMd";
        Locale locale = Locale.getDefault();
        String format = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton);
        String label = (today ? "Today · " : "") + new SimpleDateFormat(format, locale).format(date.getTime());
        Button pick = Ui.button(a, label, () -> {
            DatePickerDialog picker = new DatePickerDialog(a, (view, year, month, dayOfMonth) -> {
                date.set(year, month, dayOfMonth);
                select(date);
            }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
            Backdrop.style(picker);
        });
        pick.setContentDescription("Choose a day. " + DateFormat.getDateInstance(DateFormat.FULL).format(date.getTime()));
        Ui.leading(pick, R.drawable.hb_calendar, Ui.MINT);
        controls.addView(prev, size, size);
        gap(controls);
        expand(controls, pick);
        gap(controls);
        controls.addView(next, size, size);
        Ui.add(parent, controls, 12);
        if (!today) Ui.add(parent, Ui.button(a, "Back to today", () -> {
            today();
            refresh.run();
        }), 6);
    }

    private void metric(LinearLayout pairs, String label, String value) {
        LinearLayout line = pairs.getChildCount() == 0 ? null : (LinearLayout) pairs.getChildAt(pairs.getChildCount() - 1);
        if (line == null || line.getChildCount() == 2) {
            line = row();
            line.setGravity(Gravity.TOP);
            Ui.add(pairs, line, 12);
        }
        LinearLayout col = Ui.column(a);
        Ui.add(col, Ui.label(a, value, 20, Ui.TEXT, true), 0);
        Ui.add(col, Ui.label(a, label, 13, Ui.MUTED, false), 2);
        expand(line, col);
    }

    private void summary(LinearLayout parent, JSONObject data, int mask) {
        LinearLayout group = Ui.card(a);
        Ui.add(parent, group, 10);
        int count = Integer.bitCount(mask);
        group.addView(Ui.badge(a, count == 0 ? "Recording off" : count + (count == 1
            ? " category enabled" : " categories enabled"), count == 0 ? Ui.AMBER : Ui.MINT), -2, -2);
        if (data.has("time") || (mask & TIME) != 0) {
            long time = data.optLong("time");
            LinearLayout line = row();
            expand(line, Ui.label(a, "Screen time", 16, Ui.TEXT, true));
            line.addView(Ui.label(a, duration(time), 24, Ui.MINT, true));
            Ui.add(group, line, 6);
            int goal = Stats.prefs(a).getInt("goal", 0);
            if (goal > 0 && selectedDay == null) {
                long target = goal * Limiter.MINUTE;
                Ui.add(group, progress(a, time, target, time > target ? Ui.AMBER : Ui.MINT), 8);
                note(group, duration(Math.abs(target - time)) + (time > target ? " over" : " left of")
                    + " your " + Ui.duration(target) + " goal");
            }
        }
        LinearLayout pairs = Ui.column(a);
        Ui.add(group, pairs, 0);
        JSONObject apps = data.optJSONObject("appTime");
        JSONObject opens = data.optJSONObject("opens");
        if (apps != null || (mask & SESSIONS) != 0) metric(pairs, "Apps used", "" + (apps == null ? 0 : apps.length()));
        if (opens != null || (mask & OPENS) != 0) {
            int total = 0;
            if (opens != null) for (Iterator<String> it = opens.keys(); it.hasNext();) total += opens.optInt(it.next());
            metric(pairs, "App opens", "" + total);
        }
        if (data.has("phoneLocks") || (mask & LOCKS) != 0) metric(pairs, "Locks", "" + data.optInt("phoneLocks"));
        if (data.has("phoneUnlocks") || (mask & UNLOCKS) != 0) metric(pairs, "Unlocks", "" + data.optInt("phoneUnlocks"));
        if (data.has("failedUnlocks") || (mask & FAILED) != 0)
            metric(pairs, "Failed unlocks", "" + data.optInt("failedUnlocks"));
        if (data.has("blocked") || (mask & FOCUS) != 0) metric(pairs, "Blocked attempts", "" + data.optInt("blocked"));
        if (data.has("finished") || (mask & ALERTS) != 0) metric(pairs, "Alerts completed", "" + data.optInt("finished"));
        if (data.has("unlocks") || (mask & EMERGENCY) != 0)
            metric(pairs, "Emergency unlocks", "" + (data.optJSONArray("unlocks") == null ? 0 : data.optJSONArray("unlocks").length()));
        Button reports = Ui.button(a, "Reports & daily goal", () -> Stats.open(a));
        Ui.leading(reports, R.drawable.hb_stats, Ui.MINT);
        Ui.add(group, reports, 12);
    }

    static LinearLayout progress(android.content.Context context, long amount, long total, int color) {
        LinearLayout track = new LinearLayout(context);
        track.setBackground(Ui.background(context, Ui.line(), 4));
        track.setWeightSum(1f);
        View fill = new View(context);
        fill.setBackground(Ui.background(context, color, 4));
        float fraction = total <= 0 ? 0 : Math.max(0, Math.min(1, amount / (float) total));
        track.addView(fill, new LinearLayout.LayoutParams(0, Ui.dp(context, 7), fraction));
        return track;
    }

    private void breakdown(LinearLayout parent, String day, JSONObject times, int mask) {
        LinearLayout card = Ui.card(a);
        Ui.add(parent, card, 12);
        LinearLayout controls = row();
        Ui.add(card, controls, 0);
        Button events = Ui.button(a, "Timeline", () -> {
            if (byApp) { byApp = false; refresh.run(); }
        });
        Button totals = Ui.button(a, "By app", () -> {
            if (!byApp) { byApp = true; refresh.run(); }
        });
        Button active = byApp ? totals : events;
        active.setSelected(true);
        Ui.emphasis(active);
        expand(controls, events);
        gap(controls);
        expand(controls, totals);
        if (!byApp) {
            load(card, day, 0, mask);
        } else if (times != null && times.length() > 0) {
            appTotals(card, times);
        } else {
            note(card, (mask & SESSIONS) == 0 ? "Select App sessions and time per app in the logging menu to see a breakdown."
                : "No app sessions recorded for this day.");
        }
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
            if (offset == 0) note(timeline, "Newest first");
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

    private void appTotals(LinearLayout card, JSONObject times) {
        ArrayList<String> packages = new ArrayList<>();
        long total = 0;
        for (Iterator<String> it = times.keys(); it.hasNext();) {
            String pkg = it.next();
            packages.add(pkg);
            total += times.optLong(pkg);
        }
        Collections.sort(packages, (x,y) -> Long.compare(times.optLong(y), times.optLong(x)));
        note(card, "Share of " + duration(total) + " in recorded apps");
        showApps(card, packages, times, total, 0);
    }

    private void showApps(LinearLayout apps, ArrayList<String> packages, JSONObject times, long total, int from) {
        int end = Math.min(from + 8, packages.size());
        for (int i = from; i < end; i++) {
            String pkg = packages.get(i);
            long ms = times.optLong(pkg);
            activityRow(apps, pkg, Stats.name(a, pkg), "", duration(ms), Ui.TEXT);
            Ui.add(apps, progress(a, ms, total, Ui.MINT), 6);
        }
        if (end < packages.size()) {
            Button more = Ui.button(a, "Show more apps", () -> {});
            more.setOnClickListener(v -> {
                apps.removeView(more);
                showApps(apps, packages, times, total, end);
            });
            Ui.add(apps, more, 10);
        }
    }
}
