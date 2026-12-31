package com.justawesome360.comingsoon;

public final class BlockReasonTest {
    private static final long M = Limiter.MINUTE;
    private static final long NOW = 1_800_000_000_000L;

    private static Limiter rule() {
        Limiter r = new Limiter();
        r.id = "shared";
        r.packages.add("example.video");
        r.packages.add("example.books");
        r.allowanceMinutes = 1;
        r.blockMinutes = 1;
        return r;
    }

    public static void main(String[] args) throws Exception {
        Limiter r = rule();
        r.count("example.video", 59_000, NOW - 1_000);
        assert r.blockSource(NOW) == null && r.blockReason(NOW, "Video").isEmpty();
        r.count("example.books", 1_000, NOW);
        r.opened("example.video", NOW + 1);
        assert "example.books".equals(r.blockSource(NOW + 1));
        assert r.blockReason(NOW, "Books").equals("Time ran out in Books");
        assert r.blockReason(NOW, "example.books").equals("Time limit reached");
        Limiter edited = rule();
        edited.inheritProgress(r, NOW + 2);
        assert "example.books".equals(edited.blockSource(NOW + 2));
        edited.clearUsage();
        assert edited.blockSource(NOW + 3) == null;

        Limiter restored = Store.importLimiter(Store.exportLimiter(r));
        assert restored.blockSource(NOW) == null;
        assert restored.blockReason(NOW, "Books").equals("Time limit reached");

        r.focusUntil = NOW + 2*M;
        r.refresh(NOW + M);
        assert r.blockSource(NOW + M) == null;
        assert r.blockReason(NOW + M, "Books").equals("Focus session active");
        r.countRecents = true;
        r.breakMinutes = 2;
        r.count(Limiter.RECENTS, M, NOW + 3*M);
        assert r.blockReason(NOW + 3*M, null).equals("Time ran out in Recents");
        assert r.blockReason(NOW + 4*M, null).equals("Required break");

        r = rule();
        r.usedMillis = M; // An edit reduced the allowance below the previous usage.
        r.count("example.books", 500, NOW);
        assert r.blockReason(NOW, "Books").equals("Time limit reached");
        r = rule();
        r.allowanceMinutes = 2;
        r.dailyMinutes = 1;
        r.dayStart = NOW - 60*M;
        r.dayEnd = NOW + 60*M;
        r.count("example.books", M, NOW);
        assert r.blockReason(NOW, "Books").equals("Daily budget reached");
        r = rule();
        r.maxLaunches = 1;
        r.opened("example.books", NOW);
        r.opened("example.video", NOW);
        assert r.blockReason(NOW, null).equals("App opening limit reached");
        r = rule();
        r.weekdays = 127;
        r.refresh(NOW);
        assert r.blockReason(NOW, null).equals("Scheduled block");
        System.out.println("Active block causes and transient attribution passed");
    }
}
