package com.justawesome360.comingsoon;

import org.json.JSONObject;

/** Run with -ea. Controls, splits, persisted checkpoints and reboot behavior. */
public final class StopwatchStateTest {
    private static final long WALL = 1700000000000L;

    public static void main(String[] args) throws Exception {
        assert StopwatchState.format(0).equals("00:00.00");
        assert StopwatchState.format(59999).equals("00:59.99");
        assert StopwatchState.format(3600010).equals("01:00:00.01");
        assert StopwatchState.format(360000999).equals("100:00:00.99");

        StopwatchState s = new StopwatchState();
        assert s.empty() && !s.mark(100);
        s.toggle(100);
        assert !s.empty() && s.running() && !s.mark(100);
        assert s.mark(2100);
        assert !s.mark(2100) && s.laps() == 1;
        s.toggle(3100);
        assert !s.running() && !s.empty() && !s.mark(5000);
        assert s.elapsed(8000) == 3000;
        s = StopwatchState.read(s.save(WALL, 8000, 7), WALL + 999999, 300, 8);
        assert s.elapsed(7000) == 3000 && !s.running() && s.split(0) == 2000;
        s.toggle(7000);
        assert s.mark(9000) && s.mark(10000);
        assert s.lap(0) == 2000 && s.lap(1) == 3000 && s.lap(2) == 1000;
        assert s.split(2) == 6000 && s.extreme(true) == 1000 && s.extreme(false) == 3000;
        String report = s.report(11000);
        assert report.contains("Total  00:07.00") && report.contains("3\t00:01.00\t00:06.00");
        assert report.contains("Fastest  00:01.00") && report.contains("Average  00:02.00");

        String saved = s.save(WALL, 12000, 8);
        StopwatchState resume = StopwatchState.read(saved, WALL - 500000, 15000, 8);
        assert resume.running() && resume.elapsed(15500) == 11500 && resume.laps() == 3;
        assert StopwatchState.read(saved, WALL + 10000, 30000, 9).elapsed(30000) == 18000;
        assert StopwatchState.read(saved, WALL + 10000, 1200, -1).elapsed(1200) == 18000;
        assert StopwatchState.read(saved, WALL - 10000, 1200, 9).elapsed(1200) == 8000;
        assert StopwatchState.read(null, WALL, 0, 0).empty();
        assert StopwatchState.read("invalid", WALL, 0, 0).empty();
        String invalid = new JSONObject(saved).put("total", 10).toString();
        assert StopwatchState.read(invalid, WALL, 0, 0).empty();

        StopwatchState many = new StopwatchState();
        many.toggle(0);
        for (int i = 1; i <= StopwatchState.MAX_LAPS; i++) assert many.mark(i * 1000L);
        long end = (StopwatchState.MAX_LAPS + 1) * 1000L;
        assert !many.mark(end);
        assert StopwatchState.read(many.save(WALL, end, 1), WALL, end, 1).laps() == StopwatchState.MAX_LAPS;
        System.out.println("Stopwatch timing, laps, sharing, restarts and invalid checkpoints passed");
    }
}
