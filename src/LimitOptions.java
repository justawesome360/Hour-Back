package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.os.Build;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import org.json.JSONException;
import org.json.JSONObject;

final class LimitOptions {
    private static final String[] DAYS = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private final Context context;
    private final Limiter original;
    private final LinearLayout options;
    private final Advanced advanced;
    private final CheckBox daily;
    private final EditText budget;
    private final EditText rollover;
    private final Clock reset;
    private final CheckBox schedule;
    private final Clock start;
    private final Clock end;
    private int selectedDays;
    private final CheckBox launch;
    private final EditText launches;
    private final Spinner period;
    private final CheckBox progressive;
    private final EditText increment;
    private final CheckBox mandatory;
    private final EditText away;
    private final CheckBox intentional;
    private final CheckBox warn;
    private final EditText warnings;
    private final CheckBox countdown;
    private final EditText countdownStart;
    private final EditText countdownEnd;
    private final CheckBox autoLock;
    private final EditText relockSeconds;
    private final Spinner relockMode;
    private final CheckBox delayed;
    private final EditText delay;

    LimitOptions(Advanced advanced, Limiter current) {
        original = current;
        Limiter rule = current == null ? new Limiter() : current;
        this.advanced = advanced;
        options = advanced.body;
        context = options.getContext();

        daily = Forms.check(options, "Daily time budget", rule.dailyMinutes > 0);
        LinearLayout dailyFields = group(daily);
        budget = number(dailyFields, "Minutes per day", rule.dailyMinutes, 60);
        rollover = number(dailyFields, "Rollover cap in minutes (0 for none)", rule.rolloverLimit, 0);
        hint(dailyFields, "Unused minutes carry over up to the cap. Reaching the budget blocks these apps until reset.");

        launch = Forms.check(options, "Limit app openings", rule.maxLaunches > 0);
        LinearLayout launchFields = group(launch);
        launches = number(launchFields, "Allowed openings across selected apps", rule.maxLaunches, 5);
        period = Forms.spinner(launchFields, "Reset openings", new String[]{"Daily", "At the start of every hour"}, rule.hourly ? 1 : 0);

        progressive = Forms.check(options, "Progressively longer blocks", rule.penaltyMinutes > 0);
        LinearLayout penaltyFields = group(progressive);
        increment = number(penaltyFields, "Extra minutes for each successive block", rule.penaltyMinutes, 5);
        hint(penaltyFields, "The first break uses the normal length. Each later break gets longer until the daily reset.");
        reset = new Clock(options, "Daily reset", rule.resetMinute);

        schedule = Forms.check(options, "Block on a schedule", rule.weekdays != 0);
        LinearLayout scheduled = group(schedule);
        selectedDays = rule.weekdays == 0 ? 127 : rule.weekdays;
        Button days = Ui.button(context, dayNames(selectedDays), () -> {});
        days.setOnClickListener(view -> selectDays(days));
        Ui.add(scheduled, days, 4);
        start = new Clock(scheduled, "Start", rule.weekdays == 0 ? 9 * 60 : rule.startMinute);
        end = new Clock(scheduled, "End", rule.weekdays == 0 ? 17 * 60 : rule.endMinute);
        hint(scheduled, "Choose the days the block starts. An earlier end time runs into the next day. Equal times block a full day.");

        mandatory = Forms.check(options, "Require a continuous break", rule.breakMinutes > 0);
        LinearLayout breakFields = group(mandatory);
        away = number(breakFields, "Uninterrupted minutes away", rule.breakMinutes, 5);
        hint(breakFields, "Returning to a selected app during this interval restarts the break. The normal block still applies.");

        intentional = Forms.check(options, "Ask why and for how long before opening", rule.intentional);
        warn = Forms.check(options, "Warn before time runs out", rule.warningSeconds.length != 0);
        LinearLayout warningFields = group(warn);
        warnings = Forms.field(warningFields, "Seconds remaining, separated by commas",
            rule.warningSeconds.length == 0 ? "600, 300, 30" : formatWarnings(rule.warningSeconds), false);
        hint(warningFields, "600 seconds is 10 minutes. A warning appears when you cross each threshold.");

        countdown = Forms.check(options, "Show a countdown before blocking", rule.countdownStart > 0);
        LinearLayout countdownFields = group(countdown);
        countdownStart = number(countdownFields, "Start at (seconds left)", rule.countdownStart, 30);
        countdownEnd = number(countdownFields, "End at (seconds left)", rule.countdownEnd, 0);
        hint(countdownFields, "A small timer appears over the selected app. End at 0 to count down to the block, or 5 to hide the timer after it shows 5. Your limit stays the same.");

        boolean canLock = Build.VERSION.SDK_INT >= 28;
        autoLock = Forms.check(options, "Lock screen when this block starts", canLock && rule.autoLock);
        autoLock.setEnabled(canLock);
        if (!canLock) hint(options, "Screen locking requires Android 9 or newer.");
        LinearLayout lockFields = group(autoLock);
        hint(lockFields, "The first lock is immediate. After you unlock, the timer runs only while the blocker popup is open. Opening another app, Hour Back or Emergency unlock stops it.");
        relockSeconds = number(lockFields, "Seconds before locking again (1–3600)",
            rule.relockSeconds, Limiter.DEFAULT_RELOCK_SECONDS);
        relockMode = Forms.spinner(lockFields, "When the popup returns",
            new String[]{"Restart the countdown", "Resume the countdown"}, rule.resumeRelock ? 1 : 0);

        delayed = Forms.check(options, "Delay changes that relax this limiter", rule.delayMinutes > 0);
        LinearLayout changeFields = group(delayed);
        delay = number(changeFields, "Waiting period in minutes", rule.delayMinutes, 15);
        hint(changeFields, "Applies to weaker rules, pauses, disabling, deletion, and shortening this wait. Emergency unlock stays available.");
    }

    private LinearLayout group(CheckBox toggle) {
        LinearLayout fields = Ui.column(context);
        fields.setPadding(Ui.dp(context, 14), 0, 0, Ui.dp(context, 6));
        fields.setVisibility(toggle.isChecked() ? View.VISIBLE : View.GONE);
        toggle.setOnCheckedChangeListener((button, enabled) -> fields.setVisibility(enabled ? View.VISIBLE : View.GONE));
        Ui.add(options, fields, 0);
        return fields;
    }

    private void hint(LinearLayout parent, String text) {
        Ui.add(parent, Ui.label(context, text, 13, Ui.MUTED, false), 2);
    }

    private EditText number(LinearLayout parent, String label, int current, int fallback) {
        return Forms.field(parent, label, String.valueOf(current > 0 ? current : fallback), true);
    }

    private static String dayNames(int days) {
        if (days == 127) return "Every day";
        if (days == 62) return "Monday through Friday";
        if (days == 65) return "Weekends";
        ArrayList<String> selected = new ArrayList<>();
        for (int i = 0; i < DAYS.length; i++) {
            if ((days & (1 << i)) != 0) {
                selected.add(DAYS[i].substring(0, 3));
            }
        }
        return TextUtils.join(", ", selected);
    }

    private void selectDays(Button button) {
        boolean[] choices = new boolean[DAYS.length];
        for (int i = 0; i < choices.length; i++) {
            choices[i] = (selectedDays & (1 << i)) != 0;
        }
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("Block on these days")
            .setMultiChoiceItems(DAYS, choices, (self, i, selected) -> choices[i] = selected)
            .setNegativeButton("Cancel", null).setPositiveButton("Apply", null).show();
        Backdrop.style(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int days = 0;
            for (int i = 0; i < choices.length; i++) {
                if (choices[i]) days |= 1 << i;
            }
            if (days == 0) {
                Toast.makeText(context, "Choose at least one day.", Toast.LENGTH_SHORT).show();
                return;
            }
            selectedDays = days;
            button.setText(dayNames(days));
            dialog.dismiss();
        });
    }

    private static String clock(int minute) {
        return String.format(Locale.getDefault(), "%02d:%02d", minute / 60, minute % 60);
    }

    private final class Clock {
        int minute;

        Clock(LinearLayout parent, String label, int initial) {
            minute = initial;
            Button button = Ui.button(context, label + " · " + clock(minute), () -> {});
            Ui.add(parent, button, 2);
            button.setOnClickListener(view -> {
                TimePickerDialog dialog = new TimePickerDialog(context, (picker, hour, part) -> {
                    minute = hour * 60 + part;
                    button.setText(label + " · " + clock(minute));
                }, minute / 60, minute % 60, DateFormat.is24HourFormat(context));
                dialog.show();
                Backdrop.style(dialog);
            });
        }
    }

    private static int[] parseWarnings(String input) {
        if (input.isEmpty()) return new int[0];
        TreeSet<Integer> values = new TreeSet<>();
        for (String number : input.split(",", -1)) {
            try {
                int seconds = Integer.parseInt(number.trim());
                if (seconds < 1 || seconds > 604800) return new int[0];
                values.add(seconds);
            } catch (NumberFormatException invalid) {
                return new int[0];
            }
        }
        if (values.size() > 20) return new int[0];
        int[] result = new int[values.size()];
        int i = result.length;
        for (Integer value : values) {
            result[--i] = value;
        }
        return result;
    }

    private static String formatWarnings(int[] values) {
        StringBuilder text = new StringBuilder();
        for (int seconds : values) {
            if (text.length() > 0) text.append(", ");
            text.append(seconds);
        }
        return text.toString();
    }

    boolean applyTo(Limiter rule) {
        rule.dailyMinutes = daily.isChecked() ? Ui.number(budget, 1, 1440) : 0;
        rule.rolloverLimit = daily.isChecked() ? Ui.number(rollover, 0, 10_080) : 0;
        rule.resetMinute = reset.minute;
        rule.weekdays = schedule.isChecked() ? selectedDays : 0;
        rule.startMinute = start.minute;
        rule.endMinute = end.minute;
        rule.maxLaunches = launch.isChecked() ? Ui.number(launches, 1, 10_080) : 0;
        rule.hourly = period.getSelectedItemPosition() == 1;
        rule.penaltyMinutes = progressive.isChecked() ? Ui.number(increment, 1, 1440) : 0;
        rule.breakMinutes = mandatory.isChecked() ? Ui.number(away, 1, 10_080) : 0;
        rule.intentional = intentional.isChecked();
        rule.delayMinutes = delayed.isChecked() ? Ui.number(delay, 1, 10_080) : 0;
        rule.warningSeconds = warn.isChecked() ? parseWarnings(warnings.getText().toString().trim()) : new int[0];
        boolean badWarnings = warn.isChecked() && rule.warningSeconds.length == 0;
        if (badWarnings) warnings.setError("Enter up to 20 values between 1 and 604800");
        int from = countdown.isChecked() ? Ui.number(countdownStart, 1, Limiter.MAX_COUNTDOWN) : 0;
        int to = countdown.isChecked() ? Ui.number(countdownEnd, 0, Limiter.MAX_COUNTDOWN - 1) : 0;
        boolean badCountdown = !rule.setCountdown(from, to) && countdown.isChecked();
        if (badCountdown && from > 0 && to >= from) countdownEnd.setError("Enter fewer seconds than the start");
        if (Build.VERSION.SDK_INT >= 28) rule.autoLock = autoLock.isChecked();
        if (rule.autoLock) {
            rule.relockSeconds = Ui.number(relockSeconds, 1, Limiter.MAX_RELOCK_SECONDS);
            rule.resumeRelock = relockMode.getSelectedItemPosition() == 1;
        }
        if (badWarnings || badCountdown || rule.dailyMinutes < 0 || rule.rolloverLimit < 0 || rule.maxLaunches < 0
                || rule.penaltyMinutes < 0 || rule.breakMinutes < 0 || rule.delayMinutes < 0 || rule.relockSeconds < 1) {
            advanced.show();
            EditText invalid = badWarnings ? warnings : badCountdown ? (from < 0 ? countdownStart : countdownEnd)
                : rule.dailyMinutes < 0 ? budget : rule.rolloverLimit < 0 ? rollover
                : rule.maxLaunches < 0 ? launches : rule.penaltyMinutes < 0 ? increment
                : rule.breakMinutes < 0 ? away : rule.delayMinutes < 0 ? delay : relockSeconds;
            invalid.requestFocus();
            Advanced.reveal(invalid);
            Toast.makeText(context, "Check the advanced limit values.", Toast.LENGTH_SHORT).show();
            return false;
        }
        clearPending(rule);
        if (original != null) {
            rule.inheritProgress(original, System.currentTimeMillis());
        } else {
            rule.refresh(System.currentTimeMillis());
        }
        return true;
    }

    static String summary(Limiter rule, long now) {
        return summary(rule, now, null);
    }

    static String summary(Limiter rule, long now, Map<String, String> apps) {
        ArrayList<String> details = new ArrayList<>();
        if (rule.blocked(now)) {
            String source = rule.blockSource(now);
            details.add(rule.blockReason(now, source == null || apps == null ? null : apps.get(source)));
        }
        if (rule.sessionMode == Limiter.RESET_ON_EXIT) {
            details.add("Resets on exit");
        } else if (rule.sessionMode == Limiter.RESET_AFTER) {
            details.add(rule.awaySince > 0 && !rule.blocked(now)
                ? "Resets in " + Ui.duration(rule.awaySince + rule.resetAfterMinutes * Limiter.MINUTE - now)
                : "Resets after " + rule.resetAfterMinutes + " min away");
        } else if (rule.sessionMode == Limiter.REFILL) {
            details.add("Refills while you’re away");
        }
        if (rule.dailyMinutes > 0) {
            details.add("Daily budget · " + Ui.duration(rule.dailyRemaining()) + " left until " + clock(rule.resetMinute));
        }
        if (rule.weekdays != 0) {
            details.add(dayNames(rule.weekdays) + " · " + clock(rule.startMinute) + "–" + clock(rule.endMinute));
        }
        if (rule.maxLaunches > 0) {
            details.add(Math.min(rule.launches, rule.maxLaunches) + " of " + rule.maxLaunches
                + (rule.hourly ? " opens this hour" : " opens today"));
        }
        if (rule.breakUntil > now) {
            details.add("Stay away for " + Ui.duration(rule.breakUntil - now));
        }
        if (rule.autoLock && Build.VERSION.SDK_INT >= 28) {
            details.add("Auto-lock · " + rule.relockSeconds + "s to lock again · "
                + (rule.resumeRelock ? "Resume" : "Restart"));
        }
        if (rule.changeAt > 0) {
            String when = rule.changeAt > now ? " in " + Ui.duration(rule.changeAt - now) : " after the lock ends";
            details.add("Pending " + rule.change + when);
        }
        return TextUtils.join("\n", details);
    }

    static void write(Limiter rule, JSONObject item) throws JSONException {
        JSONObject data = new JSONObject();
        data.put("sessionMode", rule.sessionMode).put("resetAfterMinutes", rule.resetAfterMinutes)
            .put("awaySince", rule.awaySince)
            .put("daily", rule.dailyMinutes).put("reset", rule.resetMinute)
            .put("rollover", rule.rolloverLimit).put("days", rule.weekdays)
            .put("start", rule.startMinute).put("end", rule.endMinute)
            .put("opens", rule.maxLaunches).put("hourly", rule.hourly)
            .put("penalty", rule.penaltyMinutes).put("break", rule.breakMinutes)
            .put("intentional", rule.intentional).put("delay", rule.delayMinutes)
            .put("warnings", formatWarnings(rule.warningSeconds))
            .put("countdownStart", rule.countdownStart).put("countdownEnd", rule.countdownEnd)
            .put("endMode", rule.endMode).put("endPreset", rule.endPreset).put("endSeconds", rule.endSeconds)
            .put("endPlays", rule.endPlays).put("endNotification", rule.endNotification)
            .put("endPopup", rule.endPopup).put("endOnLock", rule.endOnLock)
            .put("endWake", rule.endWake).put("endDismiss", rule.endDismissSeconds)
            .put("autoLock", rule.autoLock).put("relockSeconds", rule.relockSeconds)
            .put("resumeRelock", rule.resumeRelock)
            .put("dayStart", rule.dayStart).put("dayEnd", rule.dayEnd)
            .put("dailyUsed", rule.dailyUsed).put("carried", rule.carried)
            .put("strikes", rule.strikes).put("launchEnd", rule.launchEnd)
            .put("launches", rule.launches).put("breakUntil", rule.breakUntil)
            .put("changeAt", rule.changeAt).put("change", rule.change)
            .put("details", rule.changeDetails);
        item.put("limits", data);
    }

    private static int bounded(JSONObject json, String key, int max) {
        return Math.max(0, Math.min(json.optInt(key), max));
    }

    static void restore(Limiter rule, JSONObject item) {
        JSONObject data = item.optJSONObject("limits");
        if (data == null) return;
        Object session = data.opt("sessionMode"), minutes = data.opt("resetAfterMinutes");
        if (session instanceof Integer && (int) session >= Limiter.ACCUMULATE && (int) session <= Limiter.REFILL) {
            rule.sessionMode = (int) session;
        }
        if (minutes instanceof Integer && (int) minutes >= 1 && (int) minutes <= 10_080) {
            rule.resetAfterMinutes = (int) minutes;
        }
        rule.awaySince = Math.max(0, data.optLong("awaySince"));
        rule.dailyMinutes = bounded(data, "daily", 1440);
        rule.resetMinute = bounded(data, "reset", 1439);
        rule.rolloverLimit = bounded(data, "rollover", 10_080);
        rule.weekdays = bounded(data, "days", 127);
        rule.startMinute = bounded(data, "start", 1439);
        rule.endMinute = bounded(data, "end", 1439);
        rule.maxLaunches = bounded(data, "opens", 10_080);
        rule.hourly = data.optBoolean("hourly");
        rule.penaltyMinutes = bounded(data, "penalty", 1440);
        rule.breakMinutes = bounded(data, "break", 10_080);
        rule.intentional = data.optBoolean("intentional");
        rule.delayMinutes = bounded(data, "delay", 10_080);
        rule.warningSeconds = parseWarnings(data.optString("warnings", ""));
        rule.setCountdown(data.optInt("countdownStart"), data.optInt("countdownEnd"));
        Object mode = data.opt("endMode"), duration = data.opt("endSeconds");
        if (mode instanceof Integer && (int) mode >= Limiter.END_OFF && (int) mode <= Limiter.END_REPEAT
                && duration instanceof Integer && (int) duration >= 1 && (int) duration <= Limiter.MAX_END_SECONDS) {
            rule.endMode = (int) mode;
            Object preset = data.opt("endPreset");
            if (rule.endMode == Limiter.END_OFF && preset instanceof Integer
                    && (int) preset >= Limiter.END_CHIME && (int) preset <= Limiter.END_REPEAT) {
                rule.endPreset = (int) preset;
            }
            rule.endSeconds = (int) duration;
            int configured = rule.alertMode();
            Object plays = data.opt("endPlays"), dismiss = data.opt("endDismiss");
            if (plays instanceof Integer && (int) plays > 0 && (int) plays <= 9999
                    && (configured == Limiter.END_REPEAT || configured == Limiter.END_ALARM && (int) plays == 1)) {
                rule.endPlays = (int) plays;
            }
            if (dismiss instanceof Integer && (int) dismiss >= 0 && (int) dismiss <= 3600) {
                rule.endDismissSeconds = (int) dismiss;
            }
            rule.endNotification = Boolean.TRUE.equals(data.opt("endNotification"));
            rule.endPopup = Boolean.TRUE.equals(data.opt("endPopup"));
            rule.endOnLock = Boolean.TRUE.equals(data.opt("endOnLock"));
            rule.endWake = rule.endOnLock && Boolean.TRUE.equals(data.opt("endWake"));
        }
        // Never opt into automatic screen locking through JSON type coercion.
        Object value = data.opt("relockSeconds");
        long seconds = (value instanceof Integer || value instanceof Long) ? ((Number) value).longValue() : 0;
        if (seconds >= 1 && seconds <= Limiter.MAX_RELOCK_SECONDS && data.opt("resumeRelock") instanceof Boolean) {
            rule.autoLock = Boolean.TRUE.equals(data.opt("autoLock"));
            rule.relockSeconds = (int) seconds;
            rule.resumeRelock = data.optBoolean("resumeRelock");
        }
        rule.dayStart = data.optLong("dayStart");
        rule.dayEnd = data.optLong("dayEnd");
        rule.dailyUsed = Math.max(0, data.optLong("dailyUsed"));
        rule.carried = Math.max(0, Math.min(data.optLong("carried"), rule.rolloverLimit * Limiter.MINUTE));
        rule.strikes = bounded(data, "strikes", 1440);
        rule.launchEnd = data.optLong("launchEnd");
        rule.launches = bounded(data, "launches", 10_081);
        rule.breakUntil = data.optLong("breakUntil");
        rule.changeAt = data.optLong("changeAt");
        rule.change = data.optString("change", "");
        rule.changeDetails = data.optString("details", "");
        rule.refresh(System.currentTimeMillis());
    }

    static boolean defer(Store store, Limiter current, Limiter draft, long now) {
        if (current == null || !draft.weakerThan(current) || current.delayMinutes == 0 || store.unlocked(now)) {
            return false;
        }
        try {
            clearPending(draft);
            return queue(store, current, "edit", Store.exportLimiter(draft).toString(), now);
        } catch (JSONException invalid) {
            throw new IllegalStateException(invalid);
        }
    }

    static boolean deferDisable(Store store, Limiter rule, long now) {
        return queue(store, rule, "disable", "", now);
    }

    static boolean deferDelete(Store store, Limiter rule, long now) {
        return queue(store, rule, "deletion", "", now);
    }

    static boolean deferPause(Store store, Limiter rule, int minutes, long now) {
        return queue(store, rule, "pause", String.valueOf(minutes), now);
    }

    private static boolean queue(Store store, Limiter rule, String action, String details, long now) {
        if (rule.delayMinutes == 0 || store.unlocked(now)) return false;
        if (rule.changeAt == 0 || !action.equals(rule.change) || !details.equals(rule.changeDetails)) {
            String prior = pendingImage(rule);
            String priorSound = pendingSound(rule);
            rule.changeAt = now + rule.delayMinutes * Limiter.MINUTE;
            rule.change = action;
            rule.changeDetails = details;
            Backdrop.delete(store.context, prior);
            store.saveLimiters();
            Trash.releaseSound(store, priorSound);
        }
        String time = DateFormat.getTimeFormat(store.context).format(new Date(rule.changeAt));
        Toast.makeText(store.context, "Pending " + action + " · " + time, Toast.LENGTH_SHORT).show();
        return true;
    }

    private static void clearPending(Limiter rule) {
        rule.changeAt = 0;
        rule.change = "";
        rule.changeDetails = "";
    }

    static String pendingImage(Limiter rule) {
        return pendingValue(rule, "image");
    }

    static String pendingSound(Limiter rule) {
        return pendingValue(rule, "endSound");
    }

    private static String pendingValue(Limiter rule, String key) {
        if ("edit".equals(rule.change)) {
            try {
                return new JSONObject(rule.changeDetails).optString(key, "");
            } catch (JSONException invalid) {
                // A partially restored edit may have no valid image.
            }
        }
        return "";
    }

    static void cancel(Store store, Limiter rule) {
        String prior = pendingImage(rule);
        String priorSound = pendingSound(rule);
        clearPending(rule);
        Backdrop.delete(store.context, prior);
        store.saveLimiters();
        Trash.releaseSound(store, priorSound);
    }

    static boolean applyDue(Store store, long now) {
        boolean changed = false;
        for (Limiter rule : new ArrayList<>(store.limiters.values())) {
            if (rule.changeAt == 0 || rule.changeAt > now || store.locked(rule)) continue;
            try {
                switch (rule.change) {
                    case "disable":
                        rule.setEnabled(false, now, false);
                        break;
                    case "pause":
                        int minutes = Integer.parseInt(rule.changeDetails);
                        if (minutes >= 1 && minutes <= 10_080) rule.pause(minutes, now, false);
                        break;
                    case "deletion":
                        Trash.limiter(store, rule);
                        break;
                    case "edit":
                        JSONObject info = new JSONObject(rule.changeDetails);
                        if (rule.id.equals(info.optString("id")) && info.has("packages")) {
                            Limiter revised = Store.importLimiter(info);
                            revised.inheritProgress(rule, now);
                            clearPending(revised);
                            Trash.artChanged(store.context, rule, revised);
                            store.limiters.put(rule.id, revised);
                            Trash.releaseSound(store, rule.endSound);
                            if (!rule.image.equals(revised.image)) Backdrop.delete(store.context, rule.image);
                        }
                        break;
                }
            } catch (JSONException | NumberFormatException invalid) {
                Toast.makeText(store.context, "Could not apply the saved limiter change.", Toast.LENGTH_SHORT).show();
            }
            clearPending(rule);
            changed = true;
        }
        if (changed) store.saveLimiters();
        return changed;
    }
}
