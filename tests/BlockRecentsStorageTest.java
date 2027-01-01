package com.justawesome360.comingsoon;

import org.json.JSONArray;
import org.json.JSONObject;

// Run with -ea and Android's org.json implementation ahead of the SDK stubs.
public class BlockRecentsStorageTest {
    private static void check(Limiter rule, int flags) {
        assert rule.blockRecents == ((flags & 1) != 0);
        assert rule.blockHome == ((flags & 2) != 0);
        assert rule.countRecents == ((flags & 4) != 0);
    }

    public static void main(String[] args) throws Exception {
        long now = System.currentTimeMillis();
        check(new Limiter(), 0);
        JSONObject old = new JSONObject().put("id", "books").put("recents", true).put("home", true);
        check(Store.importLimiter(old), 6);
        check(Store.importLimiter(old.put("blockRecents", "true")), 6);

        for (int flags = 0; flags < 8; flags++) {
            Limiter rule = Store.importLimiter(new JSONObject().put("id", "books").put("title", "Reading"));
            rule.packages.add("reader");
            rule.blockRecents = (flags & 1) != 0;
            rule.blockHome = (flags & 2) != 0;
            rule.countRecents = (flags & 4) != 0;
            rule.delayMinutes = 10;
            check(Store.copy(rule), flags);
            check(Store.duplicate(rule), flags);
            JSONObject item = Store.exportLimiter(rule);
            check(Store.importLimiter(new JSONObject(item.toString())), flags);

            TrashBin trash = new TrashBin("[]");
            TrashBin.Entry entry = trash.add(TrashBin.LIMITER, rule.title, item, now);
            check(Store.importLimiter(new TrashBin(trash.encode()).entries.get(entry.key).item), flags);
            JSONObject prefs = new JSONObject().put("limiters", new JSONArray().put(item).toString());
            BackupData backup = new BackupData(prefs, new JSONObject(), false);
            BackupData restored = new BackupData(backup.app, backup.style, true);
            check(Store.importLimiter(restored.rules.getJSONObject(0)), flags);

            // Only relaxing an existing restriction should trigger delayed edits.
            Limiter draft = Store.copy(rule);
            draft.blockRecents = !rule.blockRecents;
            assert draft.weakerThan(rule) == rule.blockRecents;
            assert rule.weakerThan(draft) == draft.blockRecents;
            if (rule.blockRecents) {
                rule.change = "edit";
                rule.changeAt = now + rule.delayMinutes * Limiter.MINUTE;
                rule.changeDetails = Store.exportLimiter(draft).toString();
                Limiter queued = Store.copy(rule);
                check(queued, flags);
                Limiter edited = Store.importLimiter(new JSONObject(queued.changeDetails));
                edited.inheritProgress(queued, now);
                check(edited, flags ^ 1);
            }
            assert rule.count(Limiter.RECENTS, 1000, now) == rule.countRecents;
        }
        System.out.println("Recents access, Home and usage settings are independent across edits and restores");
    }
}
