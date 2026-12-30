package com.justawesome360.comingsoon;

import java.util.Arrays;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;
import static com.justawesome360.comingsoon.Limiter.*;

public final class BlockNoticeTest {
    private static Limiter block(long now, int mode) {
        Limiter rule = new Limiter();
        rule.id = "test";
        rule.title = "Reader";
        rule.packages.add("reader");
        rule.allowanceMinutes = rule.blockMinutes = 1;
        rule.endMode = mode;
        assert rule.count("reader", MINUTE, now);
        assert rule.blocked(now);
        assert tick(rule, now) == END_OFF;
        return rule;
    }

    private static int tick(Limiter rule, long time) {
        rule.refresh(time);
        return rule.notice.advance(rule, time);
    }

    public static void main(String[] args) throws Exception {
        long t = System.currentTimeMillis();
        Limiter r = block(t, END_OFF);
        assert r.locked(t) && r.notice.at == 0;
        r.notice.toggle(r);
        assert tick(r, t) == END_OFF && r.notice.at == t + MINUTE;
        assert r.endMode == END_OFF && r.notice.mode(r) == END_CHIME && r.locked(t);
        r.notice.toggle(r);
        assert tick(r, t + 1) == END_OFF && r.notice.at == 0;
        r.notice.toggle(r);
        assert tick(r, t + 2) == END_OFF;
        assert tick(r, t + MINUTE - 1) == END_OFF;
        assert tick(r, t + MINUTE) == END_CHIME;
        assert tick(r, t + MINUTE) == END_OFF && r.notice.at == 0;
        assert r.count("reader", MINUTE, t + 2 * MINUTE);
        assert tick(r, t + 2 * MINUTE) == END_OFF && r.notice.at == 0;
        assert tick(r, t + 3 * MINUTE) == END_OFF;
        // Editing a manual alert during an active one-off updates this alert
        // without switching on any later block.
        r = block(t, END_OFF);
        r.notice.toggle(r);
        assert tick(r, t + 1) == END_OFF;
        Limiter edited = Store.copy(r);
        edited.setEndAlert(END_ALARM, false);
        edited.endSound = "content://example/bell";
        edited.endSeconds = 12;
        edited.inheritProgress(r, t + 2);
        assert edited.notice.mode(edited) == END_ALARM;
        assert tick(edited, t + MINUTE) == END_ALARM;
        assert edited.notice.mode(edited) == END_OFF;
        for (int mode : new int[]{END_CHIME, END_ALARM, END_REPEAT}) {
            r = block(t, mode);
            assert r.notice.at == t + MINUTE;
            r.notice.toggle(r);
            assert r.notice.mode(r) == END_OFF;
            assert tick(r, t + 5) == END_OFF;
            assert tick(r, t + MINUTE) == END_OFF;
            assert r.notice.mode(r) == mode;
            assert r.count("reader", MINUTE, t + 2 * MINUTE);
            assert tick(r, t + 2 * MINUTE) == END_OFF;
            assert tick(r, t + 3 * MINUTE + 15) == mode;
            assert tick(r, t + 3 * MINUTE + 50) == END_OFF;

            r = block(t, mode);
            r.lockMode = LOCK_NONE;
            assert r.pause(1, t + 1000, false);
            assert tick(r, t + 1000) == END_OFF && r.notice.at == t + 2 * MINUTE;
            assert tick(r, t + MINUTE) == END_OFF;
            assert tick(r, t + 2 * MINUTE) == mode;

            r = block(t, mode);
            FocusPolicy.adjustBlocks(Arrays.asList(r), t, 0, t + MINUTE);
            assert tick(r, t) == END_OFF && r.notice.at == t + 2 * MINUTE;
            assert tick(r, t + MINUTE) == END_OFF;
            assert tick(r, t + 2 * MINUTE) == mode;

            r = block(t, mode);
            r.breakMinutes = 2;
            r.breakUntil = t + 2 * MINUTE;
            assert r.opened("reader", t + 5000);
            assert tick(r, t + MINUTE) == END_OFF && r.notice.at == t + 2 * MINUTE + 5000;
            assert tick(r, r.notice.at) == mode;
            r = block(t, mode);
            r.focusUntil = t + 4 * MINUTE;
            assert tick(r, t + MINUTE) == END_OFF && r.notice.at == r.focusUntil;
            r.focusUntil = 0; // Manually ending focus early never sounds a false completion.
            assert tick(r, t + 2 * MINUTE) == END_OFF && r.notice.at == 0;
            r = block(t, mode);
            assert r.setEnabled(false, t, true);
            assert tick(r, t + MINUTE) == END_OFF;
            r = block(t, mode);
            assert tick(r, t + 90 * MINUTE) == END_OFF && r.notice.at == 0;
        }

        // An upcoming schedule must be discoverable with no usage or foreground app.
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 11);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        long eleven = start.getTimeInMillis();
        r = new Limiter();
        r.endMode = END_REPEAT;
        r.weekdays = 127;
        r.startMinute = 660;
        r.endMinute = 665;
        assert tick(r, eleven - 60000) == END_OFF && r.notice.next(r) == eleven;
        assert tick(r, eleven) == END_OFF && r.notice.at == eleven + 5 * MINUTE;
        assert tick(r, eleven + 5 * MINUTE) == END_REPEAT;
        assert r.notice.next(r) > eleven + 5 * MINUTE;

        // Missing the end on a powered-off device must not mute tomorrow.
        long tomorrow = r.notice.next(r);
        assert tick(r, tomorrow) == END_OFF;
        r.notice.toggle(r);
        assert r.notice.mode(r) == END_OFF;
        JSONObject liveMute = Store.exportLimiter(r);
        r.notice.write(liveMute);
        r = Store.importLimiter(liveMute);
        r.notice.restore(liveMute);
        Calendar next = (Calendar) start.clone();
        next.add(Calendar.DATE, 2);
        long later = next.getTimeInMillis();
        assert tick(r, later + MINUTE) == END_OFF;
        assert r.notice.mode(r) == END_REPEAT;
        assert tick(r, later + 5 * MINUTE) == END_REPEAT;
        // An overlapping schedule already active when a timer ends is still
        // the same continuous block, even when the receiver is slightly late.
        r = block(eleven - 30000, END_OFF);
        r.notice.toggle(r);
        assert tick(r, eleven - 20000) == END_OFF;
        r.weekdays = 127;
        r.startMinute = 660;
        r.endMinute = 665;
        assert tick(r, eleven + 31000) == END_OFF;
        assert r.notice.mode(r) == END_CHIME && r.notice.at == eleven + 5 * MINUTE;
        assert tick(r, r.notice.at) == END_CHIME;

        // Live state survives process replacement, but cannot leak into a copy or backup.
        r = block(t, END_ALARM);
        r.endSeconds = 15;
        r.notice.toggle(r);
        JSONObject live = Store.exportLimiter(r);
        r.notice.write(live);
        Limiter reloaded = Store.importLimiter(live);
        reloaded.notice.restore(live);
        assert reloaded.notice.mode(reloaded) == END_OFF;
        assert tick(reloaded, t + MINUTE) == END_OFF;
        assert reloaded.notice.mode(reloaded) == END_ALARM;
        Limiter copy = Store.copy(r);
        assert copy.endSeconds == 15 && copy.endMode == END_ALARM && copy.notice.at == 0;
        copy.inheritProgress(r, t);
        assert copy.notice.mode(copy) == END_OFF;
        copy.endMode = END_REPEAT;
        copy.inheritProgress(r, t);
        assert copy.notice.mode(copy) == END_REPEAT;
        JSONObject source = new JSONObject().put("limiters", new JSONArray().put(live).toString()).put("signals", "[]");
        BackupData backup = new BackupData(source, new JSONObject(), true);
        JSONObject clean = backup.rules.getJSONObject(0);
        assert !clean.has("noticeOverride") && !clean.has("noticeAt");
        Limiter restored = Store.importLimiter(clean);
        assert restored.endMode == END_ALARM && restored.endSeconds == 15;
        assert restored.notice.at == 0 && !restored.blocked(t);
        assert Store.importLimiter(new JSONObject()).endMode == END_OFF;
        JSONObject options = live.getJSONObject("limits");
        for (Object bad : new Object[]{null, -1, 0, 61, "5", 4.5, 4294967301L}) {
            options.put("endSeconds", bad);
            assert Store.importLimiter(live).endMode == END_OFF;
        }
        options.put("endSeconds", 10);
        for (Object bad : new Object[]{null, -1, 4, "1", 1.2, 4294967297L}) {
            options.put("endMode", bad);
            assert Store.importLimiter(live).endMode == END_OFF;
        }
        System.out.println("Block completion, one-off choices, extensions, schedules, persistence and backups passed");
    }
}
