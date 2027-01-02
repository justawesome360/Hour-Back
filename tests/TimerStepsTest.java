package com.justawesome360.comingsoon;

import java.util.Arrays;
import java.util.Collections;
import org.json.JSONArray;
import org.json.JSONObject;

/** Run with -ea. All times use explicit wall and elapsed clocks. */
public final class TimerStepsTest {
    private static final long WALL = 1700000000000L;

    private static TimerState routine() {
        return new TimerState(Arrays.asList(new TimerState.Step("Warm up", 2000),
            new TimerState.Step("Sprint", 4000), new TimerState.Step("Rest", 3000)), 2);
    }

    private static TimerState restored(TimerState t) throws Exception {
        return TimerState.fromJson(new JSONObject(t.toJson().toString()));
    }

    private static void exactAndLate() throws Exception {
        TimerState t = restored(routine());
        assert t.custom() && t.stepCount() == 3 && t.rounds == 2 && t.rest == 0;
        assert t.phase().equals("Warm up") && t.nextPhase().equals("Sprint");
        assert t.totalDuration() == 18000 && t.totalRemaining(10000) == 18000;
        assert !t.skip(WALL, 0, 1);
        t.start(WALL, 0, 1);
        assert t.totalRemaining(2400) == 15600 && t.remaining(2400) == 0;
        assert !t.skip(WALL + 2400, 2400, 1);
        assert t.advance(WALL + 2400, 2400, 1);
        assert t.phase().equals("Sprint") && t.step == 1 && t.remaining(2400) == 3600;
        assert t.deadline == WALL + 6000 && t.totalRemaining(2400) == 15600;
        assert t.advance(WALL + 6000, 6000, 1);
        assert t.phase().equals("Rest") && t.nextPhase().equals("Warm up");
        t = restored(t);
        assert t.advance(WALL + 12000, 12000, 1);
        assert t.round == 2 && t.step == 1 && t.remaining(12000) == 3000;
        assert t.totalRemaining(12000) == 6000 && t.nextPhase().equals("Rest");
        assert t.advance(WALL + 15000, 15000, 1);
        assert t.phase().equals("Rest") && !t.hasNext() && t.nextPhase().isEmpty();
        assert !t.skip(WALL + 15000, 15000, 1);
        assert !t.advance(WALL + 18000, 18000, 1);
        assert t.totalRemaining(18000) == 0;
        t.reset();
        assert t.step == 0 && t.round == 1 && t.totalRemaining(18000) == 18000;
        t.snooze(7000, WALL, 0, 1);
        t = restored(t);
        assert !t.hasNext() && t.totalRemaining(1000) == 6000;
        assert !t.advance(WALL + 7000, 7000, 1);
    }

    private static void controls() throws Exception {
        TimerState t = routine();
        t.start(WALL, 0, 1);
        t.adjust(5000, WALL + 100, 100, 1);
        assert t.totalRemaining(100) == 22900 && t.totalDuration() == 18000;
        t.pause(200);
        t = restored(t);
        assert t.totalRemaining(5000) == 22800;
        assert t.skip(WALL + 5000, 5000, 1) && t.paused && t.deadline == 0;
        assert t.step == 1 && t.span == 4000 && t.totalRemaining(9000) == 16000;
        TimerState copy = t.copy();
        assert copy.skip(WALL + 6000, 6000, 1) && copy.step == 2 && t.step == 1;
        t.start(WALL + 6000, 6000, 1);
        assert t.skip(WALL + 6500, 6500, 1) && t.running && t.deadline == WALL + 9500;
        assert t.skip(WALL + 7000, 7000, 1) && t.round == 2 && t.step == 0 && t.span == 2000;
        assert t.totalRemaining(7000) == 9000;
        t.restore(WALL + 14000, 100, 2, true);
        t = restored(t);
        assert t.advance(WALL + 14100, 200, 2) && t.step == 2 && t.remaining(200) == 1900;

        TimerState classic = new TimerState(2000, 2, 3000);
        classic.start(WALL, 0, 1);
        assert classic.totalDuration() == 7000 && classic.totalRemaining(500) == 6500;
        assert classic.skip(WALL + 500, 500, 1) && classic.resting && classic.totalRemaining(500) == 5000;
        classic.pause(1000);
        assert classic.skip(WALL + 1200, 1200, 1) && classic.paused && !classic.resting;
        assert classic.round == 2 && !classic.hasNext() && classic.totalRemaining(2000) == 2000;
    }

    private static void storage() throws Exception {
        Signal s = new Signal();
        s.id = 13;
        s.timer = routine();
        s.timer.start(WALL, 0, 1);
        assert s.timer.advance(WALL + 8000, 8000, 1);
        JSONObject input = new JSONObject().put("limiters", "[]")
            .put("signals", new JSONArray().put(s.toJson()).toString());
        BackupData backup = new BackupData(input, new JSONObject(), false);
        TimerState fromBackup = Signal.fromJson(new BackupData(backup.app, backup.style, true)
            .alerts.getJSONObject(0)).timer;
        TrashBin bin = new TrashBin("[]");
        TrashBin.Entry deleted = bin.addSignal(s, false, WALL);
        TimerState fromTrash = new TrashBin(bin.encode()).entries.get(deleted.key).restoreAlert().timer;
        for (TimerState t : new TimerState[]{fromBackup, fromTrash}) {
            assert !t.running && !t.paused && t.custom() && t.round == 1 && t.step == 0;
            assert t.totalDuration() == 18000 && t.nextPhase().equals("Sprint");
        }
        assert s.timer.running && s.timer.step == 2;
        assert TimerState.fromJson(s.timer.toJson().put("step", 3)) == null;
        assert TimerState.fromJson(s.timer.toJson().put("stages", new JSONArray())) == null;
        assert TimerState.fromJson(s.timer.toJson().put("rest", 5000)) == null;
        JSONObject malformed = s.timer.toJson();
        malformed.getJSONArray("stages").getJSONObject(1).put("name", "  ");
        assert TimerState.fromJson(malformed) == null;
        TimerState largest = new TimerState(Collections.nCopies(TimerState.MAX_STEPS,
            new TimerState.Step("Long", TimerState.MAX_DURATION)), TimerState.MAX_ROUNDS);
        largest.start(WALL, 0, 1);
        long end = largest.totalDuration();
        largest.restore(WALL + end, 0, 2, true);
        assert !restored(largest).advance(WALL + end, 0, 2);
    }

    public static void main(String[] args) throws Exception {
        exactAndLate();
        controls();
        storage();
        System.out.println("Named timer stages, repeated rounds, skips, snooze, reboot, backups and trash passed");
    }
}
