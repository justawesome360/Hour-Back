package com.justawesome360.comingsoon;

import org.json.JSONArray;
import org.json.JSONObject;

// Run with -ea and Android's org.json implementation ahead of the SDK stubs.
public class AutoLockStorageTest {
    private static void checkDefaults(Limiter rule) {
        assert !rule.autoLock && rule.relockSeconds == 5 && !rule.resumeRelock;
    }

    public static void main(String[] args) throws Exception {
        checkDefaults(new Limiter());
        JSONObject legacy = new JSONObject().put("id", "test").put("limits", new JSONObject());
        Limiter rule = Store.importLimiter(legacy);
        checkDefaults(rule);
        rule.packages.add("reader");
        rule.autoLock = true;
        for (int seconds : new int[]{1, 5, 3600}) {
            rule.relockSeconds = seconds;
            Limiter copy = Store.copy(rule);
            assert copy.autoLock && !copy.resumeRelock && copy.relockSeconds == seconds;
        }

        rule.resumeRelock = true;
        rule.relockSeconds = 9;
        Limiter draft = Store.copy(rule);
        assert !draft.weakerThan(rule);
        draft.autoLock = false;
        assert draft.weakerThan(rule) && !rule.weakerThan(draft);
        draft.autoLock = true;
        draft.resumeRelock = false;
        assert draft.weakerThan(rule) && !rule.weakerThan(draft);
        draft.resumeRelock = true;
        draft.relockSeconds = 10;
        assert draft.weakerThan(rule) && !rule.weakerThan(draft);

        rule.usedMillis = 5000;
        rule.change = "edit";
        rule.changeDetails = Store.exportLimiter(draft).toString();
        Limiter edited = Store.importLimiter(new JSONObject(Store.copy(rule).changeDetails));
        edited.inheritProgress(rule, System.currentTimeMillis());
        assert edited.autoLock && edited.resumeRelock && edited.relockSeconds == 10 && edited.usedMillis == 5000;

        JSONObject prefs = new JSONObject().put("limiters", new JSONArray().put(Store.exportLimiter(rule)).toString())
            .put("signals", "[]");
        BackupData backup = new BackupData(prefs, new JSONObject(), true);
        Limiter restored = Store.importLimiter(backup.rules.getJSONObject(0));
        assert restored.autoLock && restored.resumeRelock && restored.relockSeconds == 9;
        assert restored.change.isEmpty() && restored.usedMillis == 0;

        JSONObject item = Store.exportLimiter(rule);
        JSONObject limits = item.getJSONObject("limits");
        for (Object bad : new Object[]{null, "1", 1.5, -1, 0, 3601, 4294967297L}) {
            limits.put("relockSeconds", bad);
            checkDefaults(Store.importLimiter(item));
        }
        limits.put("relockSeconds", 5).put("resumeRelock", "true");
        checkDefaults(Store.importLimiter(item));
        limits.put("resumeRelock", false).put("autoLock", "true");
        checkDefaults(Store.importLimiter(item));
        System.out.println("Auto-lock settings, delayed edits and backups passed");
    }
}
