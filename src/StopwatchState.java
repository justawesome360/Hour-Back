package com.justawesome360.comingsoon;

import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Elapsed time includes sleep. A paused watch and recorded splits never follow the wall clock. */
final class StopwatchState {
    static final int MAX_LAPS = 1000;
    private final ArrayList<Long> splits = new ArrayList<>();
    private long held;
    private long started = -1;

    boolean running() { return started >= 0; }
    boolean empty() { return !running() && held == 0; }
    int laps() { return splits.size(); }
    long split(int index) { return splits.get(index); }
    long lap(int index) { return split(index) - (index == 0 ? 0 : split(index - 1)); }
    long lastSplit() { return laps() == 0 ? 0 : split(laps() - 1); }

    long elapsed(long now) {
        if (!running() || now <= started) return held;
        return held + Math.min(Long.MAX_VALUE - held, now - started);
    }

    void toggle(long now) {
        if (running()) {
            held = elapsed(now);
            started = -1;
        } else {
            started = now;
        }
    }

    boolean mark(long now) {
        long total = elapsed(now);
        if (!running() || laps() >= MAX_LAPS || total <= lastSplit()) return false;
        splits.add(total);
        return true;
    }

    long extreme(boolean fastest) {
        if (laps() == 0) return 0;
        long result = lap(0);
        for (int i = 1; i < laps(); i++) {
            result = fastest ? Math.min(result, lap(i)) : Math.max(result, lap(i));
        }
        return result;
    }

    String save(long wall, long now, int boot) {
        try {
            return new JSONObject().put("total", elapsed(now)).put("running", running())
                .put("wall", wall).put("elapsed", now).put("boot", boot)
                .put("splits", new JSONArray(splits)).toString();
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static StopwatchState read(String raw, long wall, long now, int boot) {
        StopwatchState s = new StopwatchState();
        if (raw == null) return s;
        try {
            JSONObject j = new JSONObject(raw);
            long total = j.getLong("total");
            long mark = j.getLong("elapsed");
            long savedWall = j.getLong("wall");
            int previousBoot = j.getInt("boot");
            JSONArray laps = j.getJSONArray("splits");
            if (total < 0 || mark < 0 || savedWall < 0 || laps.length() > MAX_LAPS) return new StopwatchState();
            for (int i = 0; i < laps.length(); i++) {
                long split = laps.getLong(i);
                if (split <= s.lastSplit() || split > total) return new StopwatchState();
                s.splits.add(split);
            }
            s.held = total;
            if (j.getBoolean("running")) {
                // Only estimate from wall time when the monotonic clock has restarted.
                boolean reboot = now < mark || (boot >= 0 && previousBoot >= 0 && previousBoot != boot);
                long gap = reboot ? Math.max(0, wall - savedWall) : now - mark;
                s.held += Math.min(Long.MAX_VALUE - total, gap);
                s.started = now;
            }
            return s;
        } catch (JSONException invalid) {
            return new StopwatchState();
        }
    }

    /** Avoid allocating a formatter for every display frame. */
    static String format(long ms) {
        long seconds = ms / 1000;
        StringBuilder out = new StringBuilder(12);
        if (seconds >= 3600) pair(out, seconds / 3600).append(':');
        pair(out, seconds / 60 % 60).append(':');
        pair(out, seconds % 60).append('.');
        return pair(out, ms / 10 % 100).toString();
    }

    private static StringBuilder pair(StringBuilder out, long n) {
        if (n < 10) out.append('0');
        return out.append(n);
    }

    String report(long now) {
        StringBuilder out = new StringBuilder("Hour Back stopwatch\nTotal  ").append(format(elapsed(now)));
        if (laps() > 0) {
            out.append("\n\nLap\tTime\tTotal");
            for (int i = 0; i < laps(); i++) {
                out.append('\n').append(i + 1).append('\t').append(format(lap(i))).append('\t').append(format(split(i)));
            }
        }
        if (laps() > 1) {
            out.append("\n\nFastest  ").append(format(extreme(true)))
                .append("\nSlowest  ").append(format(extreme(false)))
                .append("\nAverage  ").append(format(lastSplit() / laps()));
        }
        return out.toString();
    }
}
