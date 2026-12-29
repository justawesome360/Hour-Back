package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// All entry points run on the app's main thread. Statistics are opt-in, stored separately
// from settings and backups. Keep one day in memory to avoid a disk write every second.
final class Stats {
    private static final String ENABLED = "enabled";
    private static String currentKey;
    private static JSONObject current;
    private static long unflushed;

    private Stats() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("activity_stats", Context.MODE_PRIVATE);
    }

    private static String key(Calendar date) {
        return String.format(Locale.US, "day%04d%02d%02d", date.get(Calendar.YEAR),
            date.get(Calendar.MONTH) + 1, date.get(Calendar.DATE));
    }

    private static JSONObject read(SharedPreferences prefs, String key) {
        try {
            return new JSONObject(prefs.getString(key, "{}"));
        } catch (JSONException malformed) {
            return new JSONObject();
        }
    }

    private static void flush(SharedPreferences prefs) {
        if (current != null) prefs.edit().putString(currentKey, current.toString()).apply();
        unflushed = 0;
    }

    private static JSONObject today(SharedPreferences prefs) {
        String key = key(Calendar.getInstance());
        if (!key.equals(currentKey)) {
            flush(prefs);
            currentKey = key;
            current = read(prefs, key);
        }
        return current;
    }

    private static void add(JSONObject data, String key, long value) throws JSONException {
        data.put(key, data.optLong(key) + value);
    }

    private static boolean voluntary(Context c, String pkg) {
        long now = System.currentTimeMillis();
        boolean hasChoice = false;
        for (Limiter rule : Store.get(c).limiters.values()) {
            if (!rule.enabled || rule.packages.isEmpty()) continue;
            if (rule.blocked(now) || rule.packages.contains(pkg)) return false;
            hasChoice = true;
        }
        return hasChoice;
    }

    static void usage(Context c, String pkg, long elapsedMillis, boolean entering) {
        SharedPreferences prefs = prefs(c);
        if (!prefs.getBoolean(ENABLED, false) || pkg == null || pkg.startsWith(":")) return;
        try {
            JSONObject day = today(prefs);
            if (entering) {
                JSONObject opens = day.optJSONObject("opens");
                if (opens == null) day.put("opens", opens = new JSONObject());
                add(opens, pkg, 1);
            }
            if (elapsedMillis > 0) {
                add(day, "time", elapsedMillis);
                if (voluntary(c, pkg)) add(day, "away", elapsedMillis);
                unflushed += elapsedMillis;
            }
            if (entering || unflushed >= 15_000) flush(prefs);
        } catch (JSONException ignored) {
            // A damaged statistics record must never interfere with enforcement.
        }
    }

    static void event(Context c, String type, String detail) {
        SharedPreferences prefs = prefs(c);
        if (!prefs.getBoolean(ENABLED, false)) return;
        try {
            JSONObject day = today(prefs);
            if ("emergency".equals(type)) {
                JSONArray list = day.optJSONArray("unlocks");
                if (list == null) day.put("unlocks", list = new JSONArray());
                list.put(System.currentTimeMillis());
            } else if ("blocked".equals(type)) {
                add(day, "blocked", 1);
            } else if ("snooze".equals(type)) {
                add(day, "minutes", Integer.parseInt(detail));
                add(day, "snoozes", 1);
            } else {
                return;
            }
            flush(prefs);
        } catch (JSONException | NumberFormatException ignored) {
        }
    }

    // Tie completion to the day of the first delivery. Snoozes and retries are the
    // same occurrence, even when they cross midnight. No alert titles are retained.
    static void event(Context c, String type, Signal s) {
        SharedPreferences prefs = prefs(c);
        if (!prefs.getBoolean(ENABLED, false) || s.test) return;
        String marker = "alert" + s.id;
        String occurrence = s.anchor + "/" + s.occurrence + "/";
        String last = prefs.getString(marker, "");
        boolean first = !last.startsWith(occurrence);
        boolean done = "completed".equals(type);
        if (!first && !done) return;
        try {
            JSONObject day = today(prefs);
            String recorded = first ? currentKey : last.substring(occurrence.length());
            if (!recorded.equals(currentKey)) day = read(prefs, recorded);
            if (first && !s.alarm) add(day, "reminders", 1);
            if (done) {
                if (!s.alarm) add(day, "completed", 1);
                add(day, "finished", 1);
                add(day, "finishedSnoozes", s.snoozes);
                prefs.edit().remove(marker).apply();
            } else {
                prefs.edit().putString(marker, occurrence + recorded).apply();
            }
            if (recorded.equals(currentKey)) flush(prefs);
            else prefs.edit().putString(recorded, day.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    private static final class Totals {
        long time, away;
        int blocked, reminders, completed, finished, finishedSnoozes, snoozes, minutes;
        final ArrayList<Long> unlocks = new ArrayList<>();
        final Map<String,Integer> opens = new HashMap<>();

        void include(JSONObject day) {
            time += day.optLong("time");
            away += day.optLong("away");
            blocked += day.optInt("blocked");
            reminders += day.optInt("reminders");
            completed += day.optInt("completed");
            finished += day.optInt("finished");
            finishedSnoozes += day.optInt("finishedSnoozes");
            snoozes += day.optInt("snoozes");
            minutes += day.optInt("minutes");
            JSONArray list = day.optJSONArray("unlocks");
            if (list != null) {
                for (int i=0; i<list.length(); i++) unlocks.add(list.optLong(i));
            }
            JSONObject apps = day.optJSONObject("opens");
            if (apps != null) {
                Iterator<String> names = apps.keys();
                while (names.hasNext()) {
                    String pkg = names.next();
                    int count = opens.containsKey(pkg) ? opens.get(pkg) : 0;
                    opens.put(pkg, count + apps.optInt(pkg));
                }
            }
        }
    }

    private static String name(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException | SecurityException missing) {
            return pkg;
        }
    }

    private static void graph(Panel p, SharedPreferences prefs) {
        Calendar date = Calendar.getInstance();
        date.add(Calendar.DATE, -6);
        long[] time = new long[7];
        String[] labels = new String[7];
        long peak = Limiter.MINUTE;
        DateFormat weekday = new SimpleDateFormat("EEE", Locale.getDefault());
        for (int i=0; i<7; i++) {
            labels[i] = weekday.format(date.getTime());
            time[i] = read(prefs, key(date)).optLong("time");
            peak = Math.max(peak, time[i]);
            date.add(Calendar.DATE, 1);
        }
        p.heading("Last 7 days");
        for (int i=0; i<7; i++) {
            LinearLayout row = new LinearLayout(p.a);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.addView(Ui.label(p.a, labels[i], 13, Ui.MUTED, false), Ui.dp(p.a, 48), -2);
            LinearLayout bar = new LinearLayout(p.a);
            bar.setWeightSum(1f);
            bar.setBackground(Ui.background(p.a, Ui.CARD, 5));
            View fill = new View(p.a);
            fill.setBackground(Ui.background(p.a, i==6 ? Ui.AMBER : Ui.MINT, 5));
            bar.addView(fill, new LinearLayout.LayoutParams(0,-1,(float)time[i]/peak));
            row.addView(bar, new LinearLayout.LayoutParams(0,Ui.dp(p.a,10),1));
            row.addView(Ui.label(p.a, "  " + Ui.duration(time[i]), 13, Ui.TEXT, true), Ui.dp(p.a,96), -2);
            Ui.add(p.box,row,5);
        }
    }

    private static void report(Panel p, SharedPreferences prefs, int span) {
        String[] labels = {"Today","This week","This month","This year"};
        Calendar start = Calendar.getInstance();
        if (span == 1) start.add(Calendar.DATE, -(start.get(Calendar.DAY_OF_WEEK) + 7 - start.getFirstDayOfWeek()) % 7);
        if (span == 2) start.set(Calendar.DATE, 1);
        if (span == 3) start.set(Calendar.DAY_OF_YEAR, 1);
        String from = key(start);
        String to = key(Calendar.getInstance());
        start.add(new int[]{Calendar.DATE, Calendar.WEEK_OF_YEAR, Calendar.MONTH, Calendar.YEAR}[span], -1);
        String previous = key(start);
        Totals totals = new Totals();
        long comparison = 0;
        for (String date : prefs.getAll().keySet()) {
            if (!date.startsWith("day") || date.compareTo(previous)<0 || date.compareTo(to)>0) continue;
            JSONObject day = read(prefs,date);
            if (date.compareTo(from)<0) comparison += day.optLong("time");
            else totals.include(day);
        }
        p.heading(labels[span] + " · " + Ui.duration(totals.time));
        p.text(new String[]{"Yesterday", "Last week", "Last month", "Last year"}[span]
            + " (full period) · " + Ui.duration(comparison));
        int goal = prefs.getInt("goal", 0);
        if (goal > 0 && span == 0) {
            long left = goal * Limiter.MINUTE - totals.time;
            p.text(Ui.duration(Math.abs(left)) + (left >= 0 ? " left in your goal" : " over your goal"));
        }
        p.button("Change period", () -> Backdrop.style(new AlertDialog.Builder(p.a)
            .setTitle("Compare screen time").setItems(labels, (d,i) -> { p.close(); open(p.a, i); }).show()));
        graph(p, prefs);

        p.heading("Most opened · " + labels[span]);
        ArrayList<String> apps = new ArrayList<>(totals.opens.keySet());
        Collections.sort(apps, (a,b) -> Integer.compare(totals.opens.get(b), totals.opens.get(a)));
        for (int i=0; i<Math.min(apps.size(), 8); i++) {
            String pkg = apps.get(i);
            p.text(name(p.a,pkg) + " · " + totals.opens.get(pkg));
        }
        if (apps.isEmpty()) p.text("No app openings recorded.");
        p.heading("Focus");
        p.text(totals.blocked + " blocked attempts");
        p.text(Ui.duration(totals.away) + " voluntarily away from limited apps");
        p.text("Time in other apps while a limiter is enabled and no block is active.");
        p.heading("Reminders and alarms");
        if (totals.reminders > 0) {
            p.text(totals.completed + " of " + totals.reminders + " reminders completed · "
                + Math.round(100f * totals.completed / totals.reminders) + "%");
        } else p.text("No reminders recorded.");
        if (totals.finished > 0) p.text(String.format(Locale.getDefault(),
            "%.1f snoozes per completed reminder or alarm", (double)totals.finishedSnoozes / totals.finished));
        p.text(totals.snoozes + " snoozes · " + totals.minutes + " minutes");
        p.heading("Emergency unlocks · " + totals.unlocks.size());
        Collections.sort(totals.unlocks, Collections.reverseOrder());
        DateFormat dates = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
        for (int i=0; i<Math.min(20, totals.unlocks.size()); i++) {
            p.text(dates.format(new Date(totals.unlocks.get(i))));
        }
        p.heading("Daily screen-time goal");
        EditText minutes = Forms.field(p.box, "Minutes per day (0 for no goal)", String.valueOf(goal), true);
        p.edit("Save goal", () -> {
            int value = Ui.number(minutes, 0, 1440);
            if (value < 0) return;
            prefs.edit().putInt("goal", value).apply();
            p.close();
            open(p.a);
        });
    }

    static boolean restore(Context c, JSONObject snapshot) {
        SharedPreferences saved = prefs(c);
        if (saved.contains("started")) return false;
        current = null;
        currentKey = null;
        unflushed = 0;
        SharedPreferences.Editor editor = saved.edit().putBoolean(ENABLED, false);
        for (Iterator<String> keys = snapshot.keys(); keys.hasNext();) {
            String key = keys.next();
            if ("started".equals(key)) editor.putLong(key, snapshot.optLong(key));
            else if ("goal".equals(key)) editor.putInt(key, snapshot.optInt(key));
            else if (snapshot.opt(key) instanceof String) editor.putString(key, snapshot.optString(key));
        }
        editor.apply();
        return true;
    }

    static void open(Activity a) {
        open(a, 0);
    }

    private static void open(Activity a, int span) {
        SharedPreferences prefs = prefs(a);
        flush(prefs);
        boolean enabled = prefs.getBoolean(ENABLED, false);
        Panel p = new Panel(a, "Statistics & goals");
        p.text("Statistics are " + (enabled ? "on." : "off.") + " This device stores app opening counts, "
            + "time in foreground apps, alert totals, blocks and unlock times. App activity requires accessibility. "
            + "Home, Recents and Android Settings are excluded.");
        p.edit(enabled ? "Stop recording" : "Start recording", () -> {
            prefs.edit().putBoolean(ENABLED, !enabled).apply();
            p.close();
            open(a, span);
        });
        if (enabled || prefs.contains("started")) report(p, prefs, span);
        if (enabled && !prefs.contains("started")) prefs.edit().putLong("started", System.currentTimeMillis()).apply();
        if (prefs.contains("started")) {
            p.text("First enabled " + DateFormat.getDateInstance().format(new Date(prefs.getLong("started",0))));
            p.edit("Move statistics to Trash", () -> Backdrop.style(new AlertDialog.Builder(a)
                .setTitle("Move statistics to Trash and stop recording?")
                .setMessage("Your goal moves with your statistics. You can delete them permanently in Trash.")
                .setNegativeButton("Cancel",null).setPositiveButton("Move to Trash",(d,w) -> {
                    if (!p.editable()) return;
                    flush(prefs);
                    Trash.add(a, TrashBin.STATS, "Activity and goal", new JSONObject(prefs.getAll()));
                    current = null;
                    currentKey = null;
                    unflushed = 0;
                    prefs.edit().clear().apply();
                    p.close();
                    open(a);
                }).show()));
        }
        p.open();
    }
}
