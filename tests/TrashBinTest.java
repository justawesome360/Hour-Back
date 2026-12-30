package com.justawesome360.comingsoon;

import java.util.List;
import org.json.JSONObject;

// Run with -ea and an org.json implementation ahead of the Android SDK stubs.
public class TrashBinTest {
    private static final long NOW = 1_850_000_000_000L;
    private static final long DAY = 24 * 60 * Limiter.MINUTE;

    private static void retention() throws Exception {
        TrashBin bin = new TrashBin("[]");
        int days = TrashBin.DEFAULT_DAYS;
        assert bin.nextExpiry(days) == Long.MAX_VALUE;
        // Restored archives need not be in deletion order.
        TrashBin.Entry later = bin.add(TrashBin.TASK, "Dishes", new JSONObject(), NOW + DAY);
        TrashBin.Entry older = bin.add(TrashBin.LIMITER, "Games", new JSONObject().put("image", "cover|a,b"), NOW);
        bin = new TrashBin(bin.encode());
        assert bin.entries.get(older.key).images().equals("cover|a,b");
        assert bin.nextExpiry(days) == NOW + 30 * DAY;
        assert bin.expire(NOW + 30 * DAY - 1, days).isEmpty();
        List<TrashBin.Entry> due = bin.expire(NOW + 30 * DAY, days);
        assert due.size() == 1 && due.get(0).key.equals(older.key);
        assert bin.nextExpiry(days) == NOW + 31 * DAY;
        assert bin.expire(NOW + 30 * DAY, days).isEmpty();
        // Changing retention applies to the original deletion timestamp.
        assert bin.nextExpiry(7) == NOW + 8 * DAY;
        assert bin.expire(NOW + 30 * DAY, 7).get(0).key.equals(later.key);
        assert bin.entries.isEmpty();
        bin.add(TrashBin.PROFILE, "Study", new JSONObject(), NOW);
        assert bin.nextExpiry(TrashBin.MAX_DAYS) == NOW + TrashBin.MAX_DAYS * DAY;
        assert bin.expire(NOW + DAY - 1, 1).isEmpty();
        assert bin.expire(NOW + DAY, 1).size() == 1;
    }

    private static Signal reminder() {
        Signal s = new Signal();
        s.id = 27;
        s.title = "Stretch";
        s.anchor = s.dueAt = NOW;
        s.repeat = AlertSchedule.CUSTOM;
        s.interval = 60;
        s.afterCompletion = true;
        s.popup = s.wakeScreen = true;
        s.checklist = "Stand up\nStretch";
        s.sound = "content://media/internal/audio/media/27";
        s.media = "content://documents/video/9";
        s.mediaType = "video/mp4";
        s.mediaLoop = s.videoAudio = true;
        return s;
    }

    private static void manualDeletion() {
        TrashBin bin = new TrashBin("[]");
        Signal s = reminder();
        assert !s.trashOnComplete && bin.addSignal(s, true, NOW) == null;
        s.test = s.trashOnComplete = true;
        assert bin.addSignal(s, true, NOW) == null && bin.addSignal(s, false, NOW) == null;
        s.test = false;
        s.alarm = true;
        TrashBin.Entry done = bin.addSignal(s, true, NOW);
        assert done.label().equals("Completed alarm") && done.restoreAlert().alarm;
        bin.entries.remove(done.key);
        s.trashOnComplete = false;
        assert bin.entries.isEmpty();
        TrashBin.Entry alarm = bin.addSignal(s, false, NOW);
        assert alarm.label().equals("Alarm") && alarm.restoreAlert().alarm;
        assert !alarm.restoreAlert().trashOnComplete && !alarm.restoreAlert().afterCompletion;
        s.alarm = s.trashOnComplete = false;
        s.checked.add(0);
        TrashBin.Entry removed = bin.addSignal(s, false, NOW);
        Signal copy = new TrashBin(bin.encode()).entries.get(removed.key).restoreAlert();
        assert copy.title.equals(s.title) && copy.id == s.id && copy.dueAt == s.dueAt;
        assert copy.afterCompletion && copy.repeat == AlertSchedule.CUSTOM && copy.interval == 60;
        assert copy.popup && copy.wakeScreen && copy.checked.contains(0);
        assert copy.sound.equals(s.sound) && copy.media.equals(s.media);
        assert copy.mediaType.equals(s.mediaType) && copy.videoAudio && copy.mediaLoop;
    }

    private static void completedOccurrences() {
        TrashBin bin = new TrashBin("[]");
        Signal s = reminder();
        s.trashOnComplete = true;
        s.app = "example.reader";
        s.usageMinutes = 5;
        s.dependency = 12;
        s.fire();
        s.checked.add(0);
        s.checked.add(1);
        s.startCompletion(NOW);
        long confirmed = NOW + 7 * Limiter.MINUTE;
        assert s.canComplete(confirmed);
        TrashBin.Entry first = bin.addSignal(s, true, confirmed);
        assert s.state == Signal.CONFIRMING && s.dueAt == NOW;
        assert AlertSchedule.afterCompletion(s, confirmed);
        long next = confirmed + 60 * Limiter.MINUTE;
        assert s.dueAt == next && s.state == Signal.WAITING && s.trashOnComplete;
        s.title = "Stretch again";
        s.fire();
        s.checked.add(0);
        s.checked.add(1);
        s.startCompletion(next);
        long again = next + Limiter.MINUTE;
        assert s.canComplete(again);
        TrashBin.Entry second = bin.addSignal(s, true, again);
        assert AlertSchedule.afterCompletion(s, again);
        assert !first.key.equals(second.key);
        bin = new TrashBin(bin.encode());
        assert bin.entries.size() == 2;
        Signal restored = bin.entries.remove(first.key).restoreAlert();
        assert restored.state == Signal.WAITING && restored.checked.isEmpty() && !restored.quiet;
        assert restored.title.equals("Stretch") && restored.dueAt == NOW;
        assert restored.repeat == 0 && !restored.afterCompletion && restored.occurrence == 0;
        assert !restored.conditional() && restored.usageMinutes == 0;
        assert s.conditional() && s.dependency == 12;
        assert !AlertSchedule.afterCompletion(restored, next);
        assert bin.entries.get(second.key).restoreAlert().dueAt == next;
        assert s.repeat == AlertSchedule.CUSTOM && s.dueAt == again + 60 * Limiter.MINUTE;
    }

    private static void completedHistory() {
        for (boolean alarm : new boolean[]{true, false}) {
            Signal s = reminder();
            s.alarm = alarm;
            s.fire();
            s.checked.add(0);
            TrashBin history = new TrashBin("[]");
            TrashBin.Entry snapshot = history.recordCompletion(s, NOW);
            assert snapshot.label().equals(alarm ? "Completed alarm" : "Completed reminder");
            assert history.addSignal(s, true, NOW) == null;
            s.title = "Next occurrence";
            s.sound = "";
            TrashBin restored = new TrashBin(history.encode());
            Signal draft = restored.entries.get(snapshot.key).restoreAlert();
            assert draft.title.equals("Stretch") && draft.alarm == alarm && !draft.sound.isEmpty();
            assert draft.state == Signal.WAITING && !draft.quiet && draft.checked.isEmpty();
            assert draft.repeat == 0 && !draft.afterCompletion && draft.snoozes == 0;
            assert !draft.media.isEmpty() && draft.checklist.equals(s.checklist);
            s.trashOnComplete = true;
            assert history.recordCompletion(s, NOW) == null;
            s.trashOnComplete = false;
            s.test = true;
            assert history.recordCompletion(s, NOW) == null && history.entries.size() == 1;
        }
    }

    private static void validateMedia() throws Exception {
        JSONObject item = reminder().toJson();
        for (String invalid : new String[]{"", "file:///private/a.mp4", "https://example.com/a", "invalid"}) {
            Signal s = Signal.fromJson(item.put("sound", invalid).put("media", invalid));
            assert s.sound.isEmpty() && s.media.isEmpty() && s.mediaType.isEmpty() && !s.mediaLoop && !s.videoAudio;
        }
        item = reminder().toJson();
        assert Signal.fromJson(item.put("media_type", "audio/mp3")).media.isEmpty();
        Signal gif = Signal.fromJson(item.put("media_type", "image/gif"));
        assert !gif.media.isEmpty() && gif.mediaLoop && !gif.videoAudio;
        gif.mediaPlayed = true;
        assert !gif.copy().mediaPlayed;
        gif.fire();
        assert !gif.mediaPlayed;
    }

    public static void main(String[] args) throws Exception {
        retention();
        manualDeletion();
        completedOccurrences();
        completedHistory();
        validateMedia();
        System.out.println("Trash retention, alert snapshots, recurrence and media checks passed");
    }
}
