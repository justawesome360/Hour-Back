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
import java.util.UUID;
import static com.justawesome360.comingsoon.StatsData.*;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// All entry points run on the app's main thread. Statistics are opt-in, stored separately
// from settings and backups. Keep one day in memory to avoid a disk write every second.
final class Stats {
    private static final String ENABLED = "enabled";
    private static final String FLAGS = "categories", SERIES = "historySeries";
    private static long changedAt;
    private static String currentKey;
    private static JSONObject current;
    private static long unflushed;

    private Stats() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("activity_stats", Context.MODE_PRIVATE);
    }

    static int selected(Context c) {
        SharedPreferences p = prefs(c);
        return StatsData.selected(p.getBoolean(ENABLED, false), p.getInt(FLAGS, LEGACY));
    }

    static void configure(Context c, int selection) {
        SharedPreferences p = prefs(c);
        int mask = selection & ALL;
        if (mask == selected(c)) return;
        endSession(c);
        changedAt = System.currentTimeMillis();
        SharedPreferences.Editor edit = p.edit().putBoolean(ENABLED, mask != 0).putInt(FLAGS, mask);
        if (mask != 0 && !p.contains("started")) edit.putLong("started", changedAt);
        if ((mask & ALERTS) == 0) {
            for (String key : p.getAll().keySet()) if (key.startsWith("alert")) edit.remove(key);
        }
        edit.apply();
    }

    private static String series(SharedPreferences p) {
        String id = p.getString(SERIES, "");
        if (id.isEmpty()) {
            id = UUID.randomUUID().toString();
            p.edit().putString(SERIES, id).apply();
        }
        return id;
    }

    static String history(Context c) { return prefs(c).getString(SERIES, ""); }

    static void purge(Context c, JSONObject snapshot) {
        String id = snapshot.optString(SERIES);
        if (!id.isEmpty() && !id.equals(history(c))) StatsHistory.purge(c, id);
    }

    static JSONObject day(Context c, String key) {
        return key.equals(currentKey) ? current : read(prefs(c), key);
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
        return dataFor(prefs, key(Calendar.getInstance()));
    }

    private static JSONObject dataFor(SharedPreferences prefs, String key) {
        if (!key.equals(currentKey)) {
            flush(prefs);
            currentKey = key;
            current = read(prefs, key);
        }
        return current;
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

    static void endSession(Context c) {
        StatsHistory.end(c);
        if (unflushed != 0) flush(prefs(c));
    }

    static void phone(Context c, boolean locked) {
        if (locked) endSession(c);
        int mask = selected(c);
        if ((mask & (locked ? LOCKS : UNLOCKS)) == 0) return;
        SharedPreferences p = prefs(c);
        Calendar now = Calendar.getInstance();
        try {
            if (StatsData.phone(dataFor(p, key(now)), mask, locked)) {
                StatsHistory.phone(c, series(p), currentKey, now.getTimeInMillis(),
                    locked ? StatsHistory.LOCK : StatsHistory.UNLOCK);
                flush(p);
            }
        } catch (JSONException ignored) {}
    }

    static boolean failedUnlock(Context c, boolean sameUser) {
        int mask = selected(c);
        if ((mask & FAILED) == 0) return false;
        SharedPreferences p = prefs(c);
        Calendar now = Calendar.getInstance();
        try {
            if (!StatsData.failedUnlock(dataFor(p, key(now)), mask, UnlockAdmin.active(c), sameUser)) return false;
            StatsHistory.phone(c, series(p), currentKey, now.getTimeInMillis(), StatsHistory.FAILURE);
            flush(p);
            return true;
        } catch (JSONException ignored) { return false; }
    }

    static void usage(Context c, String pkg, long elapsedMillis, boolean entering) {
        int mask = selected(c);
        if (pkg == null || pkg.startsWith(":")) return;
        if (entering && (mask & OPENS) == 0) return;
        if (!entering && (mask & (TIME | SESSIONS | FOCUS)) == 0) return;
        SharedPreferences p = prefs(c);
        Calendar date = Calendar.getInstance();
        long now = date.getTimeInMillis();
        long from = now - Math.max(0, elapsedMillis);
        if (changedAt > 0) {
            // Avoid recording the part of a sample before the user opted in.
            if (changedAt <= now) from = Math.max(changedAt, from);
            changedAt = 0;
        }
        boolean away = (mask & FOCUS) != 0 && !entering && voluntary(c, pkg);
        try {
            long midnight = midnight(date);
            if (from < midnight) {
                date.setTimeInMillis(midnight - 1);
                sample(c, p, key(date), mask, pkg, from, midnight, false, away);
                date.setTimeInMillis(now);
                from = midnight;
            }
            sample(c, p, key(date), mask, pkg, from, now, entering, away);
            if (entering || unflushed >= 15_000) flush(p);
        } catch (JSONException ignored) {
            // A damaged statistics record must never interfere with enforcement.
        }
    }

    private static void sample(Context c, SharedPreferences p, String key, int mask, String pkg,
                               long start, long end, boolean entering, boolean away) throws JSONException {
        long elapsed = end - start;
        StatsData.usage(dataFor(p, key), mask, pkg, elapsed, entering, away);
        if (elapsed > 0 && (mask & SESSIONS) != 0) {
            StatsHistory.app(c, series(p), key, pkg, start, end, entering);
        }
        unflushed += elapsed;
    }

    static void event(Context c, String type) {
        SharedPreferences prefs = prefs(c);
        if (!eventEnabled(selected(c), type)) return;
        try {
            JSONObject day = today(prefs);
            if ("emergency".equals(type)) {
                JSONArray list = day.optJSONArray("unlocks");
                if (list == null) day.put("unlocks", list = new JSONArray());
                list.put(System.currentTimeMillis());
            } else if ("blocked".equals(type)) {
                add(day, "blocked", 1);
            } else {
                return;
            }
            flush(prefs);
        } catch (JSONException ignored) {
        }
    }

    // Tie completion to the day of the first delivery. Snoozes and retries are the
    // same occurrence, even when they cross midnight. No alert titles are retained.
    static void event(Context c, String type, Signal s) {
        SharedPreferences prefs = prefs(c);
        if (s.test || !eventEnabled(selected(c), type)) return;
        String marker = "alert" + s.id;
        String occurrence = s.anchor + "/" + s.occurrence + "/";
        String last = prefs.getString(marker, "");
        boolean first = !last.startsWith(occurrence);
        boolean snoozed = "snooze".equals(type);
        boolean done = "completed".equals(type);
        if (!first && !done && !snoozed) return;
        try {
            JSONObject day = today(prefs);
            // Count only snoozes observed while the user had alert stats enabled.
            String counter = marker + "Snoozes";
            int count = first ? 0 : prefs.getInt(counter, 0);
            if (snoozed) {
                if (first && !s.alarm) add(day, "reminders", 1);
                add(day, "minutes", s.snoozeMinutes);
                add(day, "snoozes", 1);
                prefs.edit().putInt(counter, count + 1).putString(marker, first ? occurrence + currentKey : last).apply();
                flush(prefs);
                return;
            }
            String recorded = first ? currentKey : last.substring(occurrence.length());
            if (!recorded.equals(currentKey)) day = read(prefs, recorded);
            if (first && !s.alarm) add(day, "reminders", 1);
            if (done) {
                if (!s.alarm) add(day, "completed", 1);
                add(day, "finished", 1);
                add(day, "finishedSnoozes", count);
                prefs.edit().remove(marker).remove(counter).apply();
            } else {
                prefs.edit().putString(marker, occurrence + recorded).remove(counter).apply();
            }
            if (recorded.equals(currentKey)) flush(prefs);
            else prefs.edit().putString(recorded, day.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    private static final class Totals {
        long time, away;
        int locks, phoneUnlocks, failedUnlocks;
        int blocked, reminders, completed, finished, finishedSnoozes, snoozes, minutes;
        final ArrayList<Long> unlocks = new ArrayList<>();
        final Map<String,Integer> opens = new HashMap<>();

        void include(JSONObject day) {
            time += day.optLong("time");
            locks += day.optInt("phoneLocks");
            phoneUnlocks += day.optInt("phoneUnlocks");
            failedUnlocks += day.optInt("failedUnlocks");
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

    static String name(Context c, String pkg) {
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
        p.heading("Phone activity");
        p.text(totals.locks + " locks · " + totals.phoneUnlocks + " unlocks");
        if (totals.failedUnlocks > 0 || (selected(p.a) & FAILED) != 0)
            p.text("Failed unlock attempts · " + totals.failedUnlocks);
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
        p.heading("Hour Back emergency unlocks · " + totals.unlocks.size());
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
        if (saved.contains("started") || saved.getBoolean(ENABLED, false)) return false;
        endSession(c);
        current = null;
        currentKey = null;
        unflushed = 0;
        SharedPreferences.Editor editor = saved.edit().putBoolean(ENABLED, false);
        for (Iterator<String> keys = snapshot.keys(); keys.hasNext();) {
            String key = keys.next();
            if ("started".equals(key)) editor.putLong(key, snapshot.optLong(key));
            else if ("goal".equals(key)) editor.putInt(key, snapshot.optInt(key));
            else if (!key.startsWith("alert") && snapshot.opt(key) instanceof String) {
                editor.putString(key, snapshot.optString(key));
            }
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
        Panel p = new Panel(a, "Reports & daily goal");
        p.text("Totals cover only the categories and times you chose to record.");
        report(p, prefs, span);
        p.open();
    }

    static void moveToTrash(Activity a, Runnable refresh) {
        SharedPreferences prefs = prefs(a);
        if (!prefs.contains("started") || Store.get(a).allLocked()) return;
        Backdrop.style(new AlertDialog.Builder(a)
            .setTitle("Move statistics to Trash?")
            .setMessage("Recording will stop and any device administrator access will be removed. Your timeline, totals and goal will stay in Trash until restored or permanently deleted. Separate emergency history stays in Tools.")
            .setNegativeButton("Cancel", null).setPositiveButton("Move to Trash", (d,w) -> {
                if (Store.get(a).allLocked() || !prefs.contains("started")) return;
                endSession(a);
                flush(prefs);
                Trash.add(a, TrashBin.STATS, "Activity and goal", new JSONObject(prefs.getAll()));
                current = null;
                currentKey = null;
                unflushed = 0;
                prefs.edit().clear().apply();
                UnlockAdmin.remove(a);
                refresh.run();
            }).show());
    }
}
