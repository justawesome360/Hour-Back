package com.justawesome360.comingsoon;

import org.json.JSONArray;
import org.json.JSONObject;
import static com.justawesome360.comingsoon.Limiter.*;

public final class BlockAlertTest {
    private static Limiter chimes() {
        Limiter r = new Limiter();
        r.title = "Games";
        r.id = "games";
        r.allowanceMinutes = r.blockMinutes = 10;
        r.packages.add("game");
        r.endMode = END_REPEAT;
        r.endPlays = 9999;
        r.endSound = "content://local/audio/123";
        r.endNotification = r.endOnLock = r.endWake = true;
        r.endDismissSeconds = 0;
        return r;
    }

    private static void manualAlert(int mode, int plays) throws Exception {
        long start = System.currentTimeMillis();
        long end = start + 10 * MINUTE;
        Limiter rule = chimes();
        rule.setEndAlert(mode, false);
        rule.endPlays = plays;
        rule.endSeconds = 12;
        rule.endPopup = true;
        rule.endDismissSeconds = plays > 0 ? 0 : 8;
        rule = Store.copy(rule);
        assert rule.endMode == END_OFF && rule.alertMode() == mode && rule.endPlays == plays;
        assert rule.endSound.equals(chimes().endSound) && rule.endSeconds == 12;
        rule.blockUntil = end;
        assert rule.notice.advance(rule, start) == END_OFF && rule.notice.at == 0;
        assert rule.notice.advance(rule, end) == END_OFF;

        // A live opt-in can be canceled, then re-enabled without changing the preset.
        rule.blockUntil = end + 10 * MINUTE;
        rule.notice.toggle(rule);
        assert rule.notice.advance(rule, end) == END_OFF && rule.notice.at == rule.blockUntil;
        rule.notice.toggle(rule);
        assert rule.notice.advance(rule, end) == END_OFF && rule.notice.at == 0;
        rule.notice.toggle(rule);
        assert rule.notice.advance(rule, end) == END_OFF && rule.notice.mode(rule) == mode;
        JSONObject live = Store.exportLimiter(rule);
        rule.notice.write(live);
        Limiter reloaded = Store.importLimiter(live);
        reloaded.notice.restore(live);
        assert reloaded.endMode == END_OFF && reloaded.notice.mode(reloaded) == mode;
        long dueAt = rule.blockUntil;
        int due = reloaded.notice.advance(reloaded, dueAt);
        assert due == mode && reloaded.notice.mode(reloaded) == END_OFF;
        Limiter alert = new Limiter();
        BlockEnds.merge(alert, reloaded, due);
        assert alert.endMode == mode && alert.endPlays == plays && alert.endSeconds == 12;
        assert alert.endSound.equals(rule.endSound) && alert.endPopup && alert.endNotification;
        assert alert.endOnLock && alert.endWake && alert.endDismissSeconds == rule.endDismissSeconds;
        assert reloaded.notice.advance(reloaded, dueAt + 1) == END_OFF;
        reloaded.blockUntil = dueAt + MINUTE;
        assert reloaded.notice.advance(reloaded, dueAt + 10) == END_OFF && reloaded.notice.at == 0;
        assert reloaded.notice.advance(reloaded, dueAt + MINUTE) == END_OFF;

        // The alert stays saved after a settings backup. Only live intent and file grants stay local.
        JSONObject source = new JSONObject().put("limiters", new JSONArray().put(live).toString()).put("signals", "[]");
        BackupData backup = new BackupData(source, new JSONObject(), true);
        JSONObject clean = backup.rules.getJSONObject(0);
        assert !clean.has("noticeOverride") && !clean.has("noticeAt");
        Limiter saved = Store.importLimiter(clean);
        assert saved.endMode == END_OFF && saved.alertMode() == mode && saved.endPlays == plays;
        assert saved.endNotification && saved.endPopup && saved.endOnLock && saved.endWake;
        assert saved.endSound.isEmpty() && saved.notice.mode(saved) == END_OFF;

        // Changing only the default switch preserves the rest of the configuration.
        reloaded.setEndAlert(reloaded.alertMode(), true);
        reloaded = Store.copy(reloaded);
        assert reloaded.endMode == mode && reloaded.endPlays == plays;
        reloaded.setEndAlert(reloaded.alertMode(), false);
        reloaded = Store.copy(reloaded);
        assert reloaded.endMode == END_OFF && reloaded.alertMode() == mode && reloaded.endPlays == plays;
        assert reloaded.endSound.equals(rule.endSound) && reloaded.endDismissSeconds == rule.endDismissSeconds;
    }

    public static void main(String[] args) throws Exception {
        manualAlert(END_CHIME, 0);
        manualAlert(END_ALARM, 0);
        manualAlert(END_ALARM, 1);
        manualAlert(END_REPEAT, 0);
        manualAlert(END_REPEAT, 7);
        Limiter r = chimes();
        Limiter c = Store.copy(r);
        assert c.endMode == END_REPEAT && c.endPlays == 9999 && c.endSound.equals(r.endSound);
        assert c.endDismissSeconds == 0 && c.endNotification && c.endOnLock && c.endWake && !c.endPopup;
        JSONObject live = Store.exportLimiter(r);
        c.change = "edit";
        c.changeDetails = live.toString();
        assert LimitOptions.pendingSound(c).equals(r.endSound);
        JSONObject settings = new JSONObject().put("limiters", new JSONArray().put(Store.exportLimiter(c)).toString())
            .put("signals", "[]");
        BackupData backup = new BackupData(settings, new JSONObject(), true);
        assert !backup.rules.toString().contains("content");
        Limiter restored = Store.importLimiter(backup.rules.getJSONObject(0));
        assert restored.endSound.isEmpty() && restored.endPlays == 9999;
        assert restored.endOnLock && restored.endWake && restored.endDismissSeconds == 0;

        // Newer fields missing on upgrades. Keep the duration and the sound-only presentation.
        JSONObject fields = live.getJSONObject("limits");
        live.remove("endSound");
        for (String key : new String[]{"endPlays", "endDismiss", "endPopup", "endNotification", "endWake", "endOnLock"})
            fields.remove(key);
        Limiter old = Store.importLimiter(live);
        assert old.endMode == END_REPEAT && old.endSeconds == r.endSeconds && old.endPlays == 0;
        assert old.endSound.isEmpty() && !old.endNotification && !old.endPopup && !old.endWake && !old.endOnLock;
        live.put("endSound", "file:///etc/example");
        fields.put("endPlays", 10000).put("endDismiss", -1).put("endWake", true);
        Limiter invalid = Store.importLimiter(live);
        assert invalid.endPlays == 0 && invalid.endDismissSeconds == 5 && !invalid.endWake && invalid.endSound.isEmpty();

        Limiter song = chimes();
        song.endMode = END_ALARM;
        song.endPlays = 1;
        song.endPopup = true;
        song.endNotification = song.endOnLock = song.endWake = false;
        song.endDismissSeconds = 3600;
        song.endSound = "content://local/music/5";
        song = Store.copy(song);
        assert song.endPlays == 1 && song.endPopup && song.endDismissSeconds == 3600;
        for (boolean alarmFirst : new boolean[]{false, true}) {
            Limiter combined = new Limiter();
            if (alarmFirst) BlockEnds.merge(combined, song, END_ALARM);
            BlockEnds.merge(combined, r, END_REPEAT);
            if (!alarmFirst) BlockEnds.merge(combined, song, END_ALARM);
            assert combined.endMode == END_ALARM && combined.endPlays == 1 && combined.endSound.equals(song.endSound);
            assert combined.endDismissSeconds == 0 && combined.endPopup && combined.endNotification && combined.endWake;
        }
        r.endMode = END_OFF;
        Limiter once = new Limiter();
        BlockEnds.merge(once, r, END_CHIME);
        assert once.endSound.isEmpty() && !once.endNotification && !once.endOnLock && !once.endWake;
        // 2.7 disabled alerts lack a saved mode. They keep their plain one-time chime.
        JSONObject legacy = Store.exportLimiter(r);
        JSONObject options = legacy.getJSONObject("limits");
        for (Object invalidPreset : new Object[]{null, -1, 4, "2", 2.5, 4294967297L}) {
            options.put("endPreset", invalidPreset);
            Limiter previous = Store.importLimiter(legacy);
            assert !previous.hasEndAlert() && previous.notice.mode(previous) == END_OFF;
            previous.notice.toggle(previous);
            assert previous.notice.mode(previous) == END_CHIME;
        }
        System.out.println("Block alert presets, upgrades, one-off opt-ins, file privacy, backups and merged displays passed");
    }
}
