package com.justawesome360.comingsoon;

import org.json.JSONArray;
import org.json.JSONObject;

// Run with -ea and Android's org.json implementation ahead of the SDK stubs.
public class SessionTimingTest {
    private static final long M = Limiter.MINUTE;
    private static final long T = 1_800_000_000_000L;

    private static Limiter rule(int mode) {
        Limiter r = new Limiter();
        r.id = "reading";
        r.title = "Reading";
        r.packages.add("books");
        r.packages.add("browser");
        r.allowanceMinutes = 1;
        r.blockMinutes = 5;
        r.sessionMode = mode;
        return r;
    }

    private static void sharedSessions() {
        Limiter total = rule(Limiter.ACCUMULATE);
        Limiter visit = rule(Limiter.RESET_ON_EXIT);
        for (Limiter r : new Limiter[]{total, visit}) {
            r.count("books", 20_000, T - 10_000);
            assert !r.observeScreen("browser", T - 10_000);
            r.count("browser", 10_000, T);
            assert !r.observeScreen(null, T); // A lost signal is not a confirmed exit.
            assert r.remaining() == 30_000;
        }

        // The same transition can be an exit for one rule and part of another.
        Limiter booksOnly = rule(Limiter.RESET_ON_EXIT);
        booksOnly.packages.remove("browser");
        booksOnly.count("books", 30_000, T);
        assert booksOnly.observeScreen("browser", T) && booksOnly.remaining() == M;
        assert !visit.observeScreen("browser", T) && visit.remaining() == 30_000;

        assert !total.observeScreen(":home", T);
        total.observeScreen("books", T + 5*M);
        assert total.remaining() == 30_000 && total.awaySince == 0;
        assert total.count("books", 30_000, T + 5*M + 30_000);
        assert total.blocked(T + 5*M + 30_000);

        visit.countRecents = true;
        assert !visit.observeScreen(Limiter.RECENTS, T);
        visit.count(Limiter.RECENTS, 5_000, T + 5_000);
        assert visit.remaining() == 25_000;
        visit.countRecents = false;
        assert visit.observeScreen(Limiter.RECENTS, T + 5_000);
        assert visit.remaining() == M && !visit.observeScreen(":home", T + 6_000);
        visit.observeScreen("books", T + M);
        visit.count("books", 10_000, T + M + 10_000);
        assert visit.observeScreen(":asleep", T + M + 10_000) && visit.remaining() == M;
    }

    private static void resetAfter() {
        Limiter r = rule(Limiter.RESET_AFTER);
        r.count("books", 30_000, T);
        assert r.observeScreen("mail", T);
        assert !r.observeScreen(":home", T + M) && r.awaySince == T;
        assert !r.refresh(T + 2*M - 1);
        assert r.observeScreen("browser", T + 2*M - 1);
        assert r.awaySince == 0 && r.remaining() == 30_000;
        assert !r.refresh(T + 3*M) && r.remaining() == 30_000;

        // A short return restarts the required continuous absence.
        r.observeScreen(":asleep", T + 3*M);
        assert !r.refresh(T + 5*M - 1);
        assert r.observeScreen("books", T + 5*M);
        assert r.remaining() == M && r.awaySince == 0;
        r.count("books", 1_000, T + 5*M + 1_000);
        r.observeScreen(":home", T + 6*M);
        assert r.refresh(T + 8*M) && !r.refresh(T + 8*M);
        assert r.remaining() == M && r.awaySince == 0;
    }

    private static void refill() {
        Limiter r = rule(Limiter.REFILL);
        r.count("books", 30_000, T);
        r.observeScreen("mail", T);
        assert r.refresh(T + 1_250) && !r.refresh(T + 1_250);
        assert r.remaining() == 31_250;
        r.observeScreen(":home", T + 7_000);
        r.observeScreen("browser", T + 10_000);
        assert r.remaining() == 40_000 && r.awaySince == 0;
        r.count("browser", 5_000, T + 15_000);
        assert !r.refresh(T + 16_000) && r.remaining() == 35_000;
        r.observeScreen(":asleep", T + 16_000);
        r.refresh(T + 10*M);
        assert r.remaining() == M && r.usedMillis == 0 && r.awaySince == 0;
        assert !r.observeScreen(":home", T + 11*M); // No credit beyond a full timer.

        r.count("books", 10_000, T + 12*M);
        r.observeScreen(":home", T + 12*M);
        r.refresh(T); // Moving the clock back must neither charge nor grant time.
        assert r.usedMillis == 10_000;
        r.observeScreen("books", T + 1_000);
        assert r.usedMillis == 9_000 && r.awaySince == 0;
    }

    private static void independentLimits() {
        for (int mode : new int[]{Limiter.RESET_ON_EXIT, Limiter.RESET_AFTER, Limiter.REFILL}) {
            Limiter r = rule(mode);
            r.dailyMinutes = 1;
            r.maxLaunches = 2;
            r.dayStart = T - 60*M;
            r.dayEnd = r.launchEnd = T + 60*M;
            r.opened("books", T - M);
            r.count("books", 30_000, T);
            r.observeScreen(":home", T);
            r.observeScreen("browser", T + 3*M);
            assert r.usedMillis == 0 && r.launches == 1 && r.dailyUsed == 30_000;
            assert r.remaining() == 30_000;
            r.opened("browser", T + 3*M);
            r.count("browser", 30_000, T + 4*M);
            r.observeScreen(":home", T + 4*M);
            r.refresh(T + 7*M);
            assert r.locked(T + 7*M) && r.end() == r.dayEnd && r.launches == 2;

            // Leaving once a session has already expired cannot cancel its block.
            r = rule(mode);
            r.penaltyMinutes = 2;
            r.dayStart = T - 60*M;
            r.dayEnd = T + 60*M;
            r.count("books", M, T);
            r.observeScreen(":home", T);
            r.refresh(T + 3*M);
            assert r.locked(T + 3*M) && r.blockUntil == T + 5*M && r.strikes == 1;
            assert !r.blocked(T + 5*M);
        }
    }

    private static void delayedEdits() throws Exception {
        Limiter total = rule(Limiter.ACCUMULATE);
        Limiter visit = rule(Limiter.RESET_ON_EXIT);
        Limiter delayed = rule(Limiter.RESET_AFTER);
        Limiter refill = rule(Limiter.REFILL);
        for (Limiter r : new Limiter[]{visit, delayed, refill}) {
            assert r.weakerThan(total) && !total.weakerThan(r);
            assert !r.weakerThan(visit);
        }
        assert visit.weakerThan(delayed) && visit.weakerThan(refill);
        Limiter shorter = rule(Limiter.RESET_AFTER);
        shorter.resetAfterMinutes = 1;
        assert shorter.weakerThan(delayed) && !delayed.weakerThan(shorter);
        delayed.change = "edit";
        delayed.changeDetails = Store.exportLimiter(shorter).toString();
        delayed.count("books", 30_000, T);
        delayed.observeScreen(":home", T);
        Limiter edited = Store.importLimiter(new JSONObject(delayed.changeDetails));
        edited.inheritProgress(delayed, T + M - 1);
        assert edited.awaySince == T && edited.usedMillis == 30_000;
        assert edited.refresh(T + M) && edited.remaining() == M;
        refill.inheritProgress(delayed, T + M);
        assert refill.usedMillis == 30_000 && refill.awaySince == 0;
    }

    private static void storage() throws Exception {
        JSONObject legacy = new JSONObject().put("id", "test").put("limits", new JSONObject());
        Limiter defaults = Store.importLimiter(legacy);
        assert defaults.sessionMode == Limiter.ACCUMULATE && defaults.resetAfterMinutes == 2;
        legacy.getJSONObject("limits").put("sessionMode", 4).put("resetAfterMinutes", 0);
        Limiter invalid = Store.importLimiter(legacy);
        assert invalid.sessionMode == Limiter.ACCUMULATE && invalid.resetAfterMinutes == 2;
        for (int mode : new int[]{Limiter.ACCUMULATE, Limiter.RESET_ON_EXIT, Limiter.RESET_AFTER, Limiter.REFILL}) {
            Limiter source = rule(mode);
            source.resetAfterMinutes = 10_080;
            Limiter copy = Store.copy(source);
            assert copy.sessionMode == mode && copy.resetAfterMinutes == 10_080;
        }
        for (Object bad : new Object[]{"2", 1.5, -1, 10_081, 4294967297L}) {
            legacy.getJSONObject("limits").put("sessionMode", bad).put("resetAfterMinutes", bad);
            Limiter r = Store.importLimiter(legacy);
            assert r.sessionMode == Limiter.ACCUMULATE && r.resetAfterMinutes == 2;
        }

        // Store.importLimiter refreshes against the real clock. Give it a wide margin.
        long left = System.currentTimeMillis() - M;
        Limiter r = rule(Limiter.RESET_AFTER);
        r.resetAfterMinutes = 60;
        r.count("books", 30_000, left);
        r.observeScreen("mail", left);
        Limiter copy = Store.copy(r);
        assert copy.awaySince == left && copy.usedMillis == 30_000;
        assert copy.refresh(left + 60*M) && copy.remaining() == M;
        Limiter duplicate = Store.duplicate(r);
        assert duplicate.sessionMode == r.sessionMode && duplicate.resetAfterMinutes == 60;
        assert duplicate.awaySince == 0 && duplicate.usedMillis == 0;
        JSONObject prefs = new JSONObject().put("limiters", new JSONArray().put(Store.exportLimiter(r)).toString())
            .put("signals", "[]").put("exclude_private", true);
        BackupData backup = new BackupData(prefs, new JSONObject(), true);
        assert backup.app.getBoolean("exclude_private");
        JSONObject item = backup.rules.getJSONObject(0);
        assert !item.has("used") && !item.getJSONObject("limits").has("awaySince");
        Limiter restored = Store.importLimiter(item);
        assert restored.sessionMode == r.sessionMode && restored.resetAfterMinutes == 60;
        assert restored.awaySince == 0 && restored.usedMillis == 0;

        // A refill can finish while the process is stopped.
        r.sessionMode = Limiter.REFILL;
        Limiter resumed = Store.copy(r);
        assert resumed.remaining() == M && resumed.awaySince == 0;
    }

    public static void main(String[] args) throws Exception {
        sharedSessions();
        resetAfter();
        refill();
        independentLimits();
        delayedEdits();
        storage();
        System.out.println("Shared session timing, independent limits, edits and storage passed");
    }
}
