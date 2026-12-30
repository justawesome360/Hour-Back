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

    public static void main(String[] args) throws Exception {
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
        System.out.println("Block alert upgrades, file privacy, backups, playback and merged displays passed");
    }
}
