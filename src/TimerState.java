package com.justawesome360.comingsoon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** A reusable countdown. Only the current stage needs a system alarm. */
final class TimerState {
    static final long MAX_DURATION = 359999000L; // 99:59:59
    static final int MAX_ROUNDS = 99;
    static final int MAX_STEPS = 32;
    // A snooze can target any date supported by the shared snooze picker.
    private static final long MAX_SPAN = 253402300800000L;
    private static final long MAX_SERIES = MAX_STEPS * MAX_ROUNDS * MAX_DURATION;

    static final class Step {
        static final int NAME_LIMIT = 48;
        final String name;
        final long duration;

        Step(String name, long duration) {
            this.name = name.trim();
            if (this.name.isEmpty() || this.name.length() > NAME_LIMIT || duration < 1000 || duration > MAX_DURATION)
                throw new IllegalArgumentException("Invalid timer stage");
            this.duration = duration;
        }
    }

    final long duration, rest;
    final int rounds;
    final List<Step> steps;
    long span, deadline, elapsedEnd;
    int round, step, finished;
    boolean running, paused, resting;
    boolean progress = true, cue = true;
    private long held, elapsedMark;
    private int boot = -1;

    TimerState(long duration, int rounds, long rest) {
        this(duration, rounds, rest, Collections.emptyList());
    }

    TimerState(List<Step> steps, int rounds) {
        this(firstDuration(steps), rounds, 0, Collections.unmodifiableList(new ArrayList<>(steps)));
    }

    private static long firstDuration(List<Step> steps) {
        if (steps.isEmpty() || steps.size() > MAX_STEPS || steps.contains(null))
            throw new IllegalArgumentException("Invalid timer stages");
        return steps.get(0).duration;
    }

    private TimerState(long duration, int rounds, long rest, List<Step> steps) {
        this.duration = Math.max(1000, Math.min(duration, MAX_DURATION));
        this.rounds = Math.max(1, Math.min(rounds, MAX_ROUNDS));
        this.rest = Math.max(0, Math.min(rest, MAX_DURATION));
        this.steps = steps;
        reset();
    }

    void reset() {
        running = paused = resting = false;
        round = 1;
        step = 0;
        span = duration;
        held = deadline = elapsedEnd = elapsedMark = 0;
        boot = -1;
    }

    long remaining(long elapsed) {
        if (!running) return paused ? held : duration;
        return Math.max(0, Math.min(span, elapsedEnd - elapsed));
    }

    boolean custom() { return !steps.isEmpty(); }

    int stepCount() { return custom() ? steps.size() : 1; }

    private String roundName(int n) { return "Round " + n + " of " + rounds; }

    String phase() {
        if (custom()) return steps.get(step).name;
        return rounds == 1 ? "" : resting ? "Rest after round " + round : roundName(round);
    }

    boolean hasNext() { return step + 1 < steps.size() || round < rounds; }

    String nextPhase() {
        if (!hasNext()) return "";
        if (custom()) return steps.get((step + 1) % steps.size()).name;
        return !resting && rest > 0 ? "Rest · " + format(rest) : roundName(round + 1);
    }

    String description() {
        if (custom()) return steps.size() + (steps.size() == 1 ? " stage" : " stages")
            + (rounds > 1 ? " × " + rounds + " rounds" : "") + " · " + format(totalDuration()) + " total";
        return format(duration) + (rounds > 1 ? " × " + rounds + " rounds" : "")
            + (rounds > 1 && rest > 0 ? " · " + format(rest) + " rest" : "");
    }

    private long sequenceDuration() {
        long result = 0;
        for (Step stage : steps) result += stage.duration;
        return result;
    }

    long totalDuration() {
        return custom() ? rounds * sequenceDuration() : rounds * duration + (rounds - 1) * rest;
    }

    long totalRemaining(long elapsed) {
        // Count lateness against subsequent stages even before the alarm callback arrives.
        long left = running ? Math.min(span, elapsedEnd - elapsed) : remaining(elapsed);
        if (custom()) {
            left += (rounds - round) * sequenceDuration();
            for (int i = step + 1; i < steps.size(); ++i) left += steps.get(i).duration;
        } else {
            left += (rounds - round) * (duration + rest) - (resting ? rest : 0);
        }
        return Math.max(0, left);
    }

    private void schedule(long delay, long wall, long elapsed, int boot) {
        running = true;
        paused = false;
        held = 0;
        elapsedMark = elapsed;
        elapsedEnd = elapsed + delay;
        deadline = wall + delay;
        this.boot = boot;
    }

    void start(long wall, long elapsed, int boot) {
        if (!running) schedule(remaining(elapsed), wall, elapsed, boot);
    }

    void pause(long elapsed) {
        long left = remaining(elapsed);
        if (!running || left == 0) return;
        held = left;
        running = false;
        paused = true;
        deadline = elapsedEnd = elapsedMark = 0;
        boot = -1;
    }

    void restore(long wall, long elapsed, int boot, boolean reboot) {
        if (!running) return;
        boolean restarted = reboot || elapsed < elapsedMark || (this.boot >= 0 && boot >= 0 && this.boot != boot);
        // Respect elapsed time through sleep and clock edits. Only a reboot
        // invalidates the monotonic clock. Preserve lateness for advance().
        long delay = restarted ? Math.min(elapsedEnd - elapsedMark, deadline - wall) : elapsedEnd - elapsed;
        schedule(Math.max(-MAX_SERIES, delay), wall, elapsed, boot);
    }

    void adjust(long delta, long wall, long elapsed, int boot) {
        if (!running && !paused) return;
        long left = remaining(elapsed);
        if (left == 0) return;
        // Apply adjustments only to this interval. A reduction cannot discard
        // an expiration or round a sub-second remainder up to a full second.
        long change = Math.min(MAX_SPAN - span, Math.max(Math.min(1000, left) - left, delta));
        span += change;
        if (paused) held += change;
        else schedule(left + change, wall, elapsed, boot);
    }

    private void next() {
        if (custom()) {
            if (++step == steps.size()) {
                step = 0;
                ++round;
            }
            span = steps.get(step).duration;
        } else if (!resting && rest > 0) {
            resting = true;
            span = rest;
        } else {
            ++round;
            resting = false;
            span = duration;
        }
    }

    boolean skip(long wall, long elapsed, int boot) {
        if ((!running && !paused) || !hasNext() || remaining(elapsed) == 0) return false;
        next();
        if (paused) held = span;
        else schedule(span, wall, elapsed, boot);
        return true;
    }

    /** False on final expiry. The caller delivers the alert and resets the timer. */
    boolean advance(long wall, long elapsed, int boot) {
        if (!running) return false;
        // Anchor each boundary to the previous one, so late delivery never
        // lengthens a workout. Both stage and round counts are bounded.
        while (elapsedEnd <= elapsed) {
            if (!hasNext()) return false;
            next();
            elapsedEnd += span;
        }
        schedule(elapsedEnd - elapsed, wall, elapsed, boot);
        return true;
    }

    void snooze(long millis, long wall, long elapsed, int boot) {
        // Snoozing the final alert must never restart the interval sequence.
        round = rounds;
        step = stepCount() - 1;
        resting = false;
        span = Math.max(1, Math.min(MAX_SPAN, millis));
        schedule(span, wall, elapsed, boot);
    }

    static String format(long ms) {
        long seconds = ms > 0 ? (ms - 1) / 1000 + 1 : 0;
        return seconds < 3600
            ? String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
            : String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    JSONObject toJson() throws JSONException {
        JSONObject data = new JSONObject().put("duration", duration).put("rounds", rounds).put("rest", rest)
            .put("progress", progress).put("cue", cue).put("finished", finished);
        if (custom()) {
            JSONArray stages = new JSONArray();
            for (Step stage : steps) stages.put(new JSONObject().put("name", stage.name).put("duration", stage.duration));
            data.put("stages", stages);
            if (running || paused) data.put("step", step);
        }
        if (running || paused) {
            data.put("round", round).put("resting", resting).put("span", span);
            if (paused) data.put("held", held);
            else data.put("deadline", deadline).put("elapsedEnd", elapsedEnd)
                .put("elapsedMark", elapsedMark).put("boot", boot);
        }
        return data;
    }

    private static long number(JSONObject j, String key, long min, long max) throws JSONException {
        Object value = j.get(key);
        if (value instanceof Integer || value instanceof Long) {
            long n = ((Number)value).longValue();
            if (n >= min && n <= max) return n;
        }
        throw new JSONException("Invalid timer " + key);
    }

    static TimerState fromJson(JSONObject j) {
        if (j == null) return null;
        try {
            long duration = number(j, "duration", 1000, MAX_DURATION);
            int rounds = (int)number(j, "rounds", 1, MAX_ROUNDS);
            long rest = number(j, "rest", 0, MAX_DURATION);
            TimerState t;
            if (j.has("stages")) {
                JSONArray stages = j.getJSONArray("stages");
                if (stages.length() == 0 || stages.length() > MAX_STEPS || rest != 0) return null;
                List<Step> steps = new ArrayList<>();
                for (int i = 0; i < stages.length(); ++i) {
                    JSONObject stage = stages.getJSONObject(i);
                    if (!(stage.opt("name") instanceof String)) return null;
                    steps.add(new Step(stage.getString("name"), number(stage, "duration", 1000, MAX_DURATION)));
                }
                t = new TimerState(steps, rounds);
                if (duration != t.duration) return null;
            } else {
                if (j.has("step")) return null;
                t = new TimerState(duration, rounds, rest);
            }
            t.progress = !Boolean.FALSE.equals(j.opt("progress"));
            t.cue = !Boolean.FALSE.equals(j.opt("cue"));
            if (j.has("finished")) t.finished = (int)number(j, "finished", 0, Integer.MAX_VALUE);
            if (!j.has("span")) {
                if (j.has("held") || j.has("deadline") || j.has("elapsedEnd") || j.has("round") || j.has("step")) return null;
                return t;
            }
            if (t.custom()) t.step = (int)number(j, "step", 0, t.steps.size() - 1);
            t.span = number(j, "span", 1, MAX_SPAN);
            t.round = (int)number(j, "round", 1, t.rounds);
            if (!(j.opt("resting") instanceof Boolean)) return null;
            t.resting = j.getBoolean("resting");
            if (t.resting && (t.round == t.rounds || t.rest == 0)) return null;
            if (j.has("held")) {
                if (j.has("deadline") || j.has("elapsedEnd")) return null;
                t.held = number(j, "held", 1, t.span);
                t.paused = true;
            } else {
                t.deadline = number(j, "deadline", 0, 2 * MAX_SPAN);
                t.elapsedMark = number(j, "elapsedMark", 0, MAX_SPAN);
                t.elapsedEnd = number(j, "elapsedEnd", t.elapsedMark - MAX_SERIES, t.elapsedMark + t.span);
                t.boot = (int)number(j, "boot", -1, Integer.MAX_VALUE);
                t.running = true;
            }
            return t;
        } catch (JSONException | IllegalArgumentException invalid) {
            return null;
        }
    }

    TimerState copy() {
        TimerState t = new TimerState(duration, rounds, rest, steps);
        t.span = span;
        t.deadline = deadline;
        t.elapsedEnd = elapsedEnd;
        t.held = held;
        t.elapsedMark = elapsedMark;
        t.boot = boot;
        t.round = round;
        t.step = step;
        t.finished = finished;
        t.running = running;
        t.paused = paused;
        t.resting = resting;
        t.progress = progress;
        t.cue = cue;
        return t;
    }
}
