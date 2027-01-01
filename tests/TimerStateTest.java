package com.justawesome360.comingsoon;

import org.json.JSONObject;

/** Deterministic wall and elapsed clocks. Run with -ea and Android's org.json. */
public final class TimerStateTest {
    private static final long WALL = 1700000000000L;

    private static void bounds() {
        assert TimerState.format(-1).equals("00:00");
        assert TimerState.format(1).equals("00:01");
        assert TimerState.format(59001).equals("01:00");
        assert TimerState.format(3599000).equals("59:59");
        assert TimerState.format(3599001).equals("01:00:00");
        assert TimerState.format(TimerState.MAX_DURATION).equals("99:59:59");
        assert TimerState.format(360001000).equals("100:00:01");
        TimerState low = new TimerState(-1, -1, -1);
        assert low.duration == 1000 && low.rest == 0 && low.rounds == 1;
        TimerState high = new TimerState(Long.MAX_VALUE, 100, Long.MAX_VALUE);
        assert high.duration == TimerState.MAX_DURATION && high.rest == high.duration && high.rounds == 99;
    }

    private static void controls() throws Exception {
        TimerState t = new TimerState(9000, 2, 2000);
        t.finished = 7;
        t.cue = t.progress = false;
        t.start(WALL, 100, 1);
        t.start(WALL + 50, 150, 1);
        assert t.running && !t.paused && t.deadline == WALL + 9000 && t.elapsedEnd == 9100;
        t.pause(1223);
        assert t.paused && !t.running && t.remaining(100000) == 7877;
        t = TimerState.fromJson(new JSONObject(t.toJson().toString()));
        t.restore(WALL + 100000, 100, 2, true);
        t.adjust(60000, WALL, 1000, 2);
        assert t.remaining(100000) == 67877 && t.span == 69000 && t.paused;
        t.start(WALL, 5000, 2);
        t.adjust(-10000, WALL + 1000, 6000, 2);
        assert t.remaining(6000) == 56877 && t.span == 59000 && t.deadline == WALL + 57877;
        t.adjust(Long.MIN_VALUE, WALL + 1000, 6000, 2);
        assert t.remaining(6000) == 1000;
        t.adjust(-1, WALL + 1900, 6900, 2);
        assert t.remaining(6900) == 100;
        t.pause(7000);
        assert t.running && t.remaining(7000) == 0;
        assert t.advance(WALL + 2000, 7000, 2);
        assert t.resting && t.round == 1 && t.remaining(7000) == 2000;
        t.adjust(Long.MAX_VALUE, WALL + 2000, 7000, 2);
        assert t.remaining(7000) > TimerState.MAX_DURATION && t.deadline > WALL;
        t.reset();
        assert !t.running && !t.paused && !t.resting && t.round == 1 && t.remaining(0) == 9000;
        assert t.finished == 7 && !t.progress && !t.cue;
    }

    private static void intervals() throws Exception {
        TimerState t = new TimerState(5000, 3, 2000);
        t.start(WALL, 0, 1);
        assert t.advance(WALL + 4999, 4999, 1) && t.remaining(4999) == 1;
        assert t.advance(WALL + 5555, 5555, 1) && t.resting && t.remaining(5555) == 1445;
        t = TimerState.fromJson(t.toJson());
        assert t.advance(WALL + 12000, 12000, 1);
        assert t.resting && t.round == 2 && t.deadline == WALL + 14000;
        assert t.advance(WALL + 18000, 18000, 1);
        assert !t.resting && t.round == 3 && t.remaining(18000) == 1000;
        assert !t.advance(WALL + 19000, 19000, 1) && t.running;
        t.reset();
        long tenYears = 3650L * 86400000;
        t.snooze(tenYears, WALL, 0, 1);
        t = TimerState.fromJson(t.toJson());
        assert t.round == 3 && t.remaining(0) == tenYears && t.span == tenYears;
        assert !t.advance(WALL + tenYears, tenYears, 1);
        TimerState fast = new TimerState(1000, 99, 0);
        fast.start(WALL, 0, 1);
        assert fast.advance(WALL + 98500, 98500, 1);
        assert fast.round == 99 && !fast.resting && fast.remaining(98500) == 500;
        assert !fast.advance(WALL + 99000, 99000, 1);
    }

    private static void clocks() throws Exception {
        TimerState t = new TimerState(10000, 5, 3000);
        t.start(WALL, 1000, 4);
        TimerState copy = t.copy();
        copy.restore(WALL + 86400000, 2500, 4, false);
        assert copy.remaining(2500) == 8500 && copy.deadline == WALL + 86408500;
        copy.restore(WALL + 86401000, 5000, 5, false);
        assert copy.remaining(5000) == 7500;
        assert t.remaining(1000) == 10000;
        t.restore(WALL + 28000, 50, 5, false);
        t = TimerState.fromJson(t.toJson());
        assert t.advance(WALL + 28100, 150, 5);
        assert t.round == 3 && !t.resting && t.deadline == WALL + 36000 && t.remaining(150) == 7900;
        t.restore(WALL + 99999999, 0, 6, true);
        assert !t.advance(WALL + 99999999, 0, 6);
        t.reset();
        t.start(WALL, 4000, -1);
        copy = t.copy();
        copy.restore(WALL + 4000, 5000, -1, true);
        assert copy.remaining(5000) == 6000;
        t.restore(WALL + 7000, 500, -1, false);
        assert t.remaining(500) == 3000;
    }

    private static void persistence() throws Exception {
        Signal s = new Signal();
        assert !s.toJson().has("timer") && s.copy().timer == null;
        s.timer = new TimerState(2000, 2, 1000);
        s.timer.start(WALL, 100, 7);
        s.confirmSeconds = 9;
        s.sound = "content://sound";
        s.looping = s.wakeScreen = s.showOnLockScreen = s.popup = true;
        s.test = s.followup = s.early = s.trashOnComplete = true;
        s.dependency = s.repeat = s.challenge = s.retryMinutes = 1;
        Signal saved = Signal.fromJson(new JSONObject(s.toJson().toString()));
        assert saved.timer.running && saved.alarm && saved.dueAt == WALL + 2000;
        assert saved.looping && saved.popup && saved.showOnLockScreen && saved.wakeScreen && saved.notification;
        assert saved.confirmSeconds == 9 && saved.sound.equals(s.sound);
        assert !saved.test && !saved.followup && !saved.early && !saved.trashOnComplete;
        assert !saved.conditional() && saved.repeat == 0 && saved.retryMinutes == 0 && saved.challenge == 0;
        saved.timer.reset();
        saved.fire();
        assert saved.copy().ringing() && s.timer.running;
        JSONObject data = saved.toJson();
        for (Object bad : new Object[]{"123", JSONObject.NULL, new JSONObject(),
                s.timer.toJson().put("rounds", 0), s.timer.toJson().put("duration", 1.5),
                s.timer.toJson().put("span", 0), s.timer.toJson().put("round", 3),
                s.timer.toJson().put("held", 1), s.timer.toJson().put("elapsedEnd", Long.MAX_VALUE)}) {
            Signal safe = Signal.fromJson(data.put("timer", bad));
            assert safe.timer != null && !safe.timer.running && !safe.timer.paused;
            assert safe.state == Signal.WAITING && !safe.ringing() && safe.dueAt == 0;
        }
    }

    private static void recovery() throws Exception {
        Signal original = new Signal();
        original.id = 7;
        original.title = "Tea";
        original.timer = new TimerState(30000, 3, 5000);
        original.timer.finished = 4;
        original.timer.cue = false;
        original.timer.progress = false;
        original.timer.start(WALL, 100, 2);
        original.dueAt = original.timer.deadline;
        original.sound = "content://audio";
        for (boolean paused : new boolean[]{false, true}) {
            if (paused) original.timer.pause(500);
            JSONObject data = new JSONObject().put("limiters", "[]").put("signals",
                new org.json.JSONArray().put(original.toJson()).toString());
            BackupData archive = new BackupData(data, new JSONObject(), false);
            BackupData imported = new BackupData(archive.app, archive.style, true);
            assert imported.alerts.length() == 1;
            Signal restored = Signal.fromJson(imported.alerts.getJSONObject(0));
            assert restored.state == Signal.WAITING && restored.dueAt == 0;
            assert !restored.timer.running && !restored.timer.paused && restored.timer.finished == 4;
            assert restored.timer.rounds == 3 && restored.timer.rest == 5000 && !restored.timer.cue;
            assert !restored.timer.progress && restored.sound.isEmpty();
            TrashBin bin = new TrashBin("[]");
            TrashBin.Entry entry = bin.addSignal(original, false, WALL);
            assert entry.label().equals("Timer");
            Signal recovered = new TrashBin(bin.encode()).entries.get(entry.key).restoreAlert();
            assert !recovered.timer.running && !recovered.timer.paused && recovered.dueAt == 0;
            assert recovered.timer.duration == 30000 && recovered.sound.equals(original.sound);
            assert original.timer.paused == paused && original.timer.running != paused;
        }
    }

    public static void main(String[] args) throws Exception {
        bounds();
        controls();
        intervals();
        clocks();
        persistence();
        recovery();
        System.out.println("Countdown controls, interval catch-up, clock recovery, snoozes and storage passed");
    }
}
