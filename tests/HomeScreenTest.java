package com.justawesome360.comingsoon;

import static android.view.accessibility.AccessibilityEvent.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class HomeScreenTest {
    private static final String HOME = ScreenContext.HOME, RECENTS = Limiter.RECENTS;
    private static final Set<String> homeLabels = new HashSet<>(Arrays.asList("home screen", "accueil"));
    private static final Set<String> recentsLabels = Collections.singleton("overview");

    private static String pane(String from, int change, CharSequence... labels) {
        return ScreenContext.paneScreen(true, false, from, change, Arrays.asList(labels), homeLabels, recentsLabels);
    }

    public static void main(String[] args) {
        assert RECENTS.equals(pane(HOME, CONTENT_CHANGE_TYPE_PANE_APPEARED, "Overview"));
        assert HOME.equals(pane(RECENTS, CONTENT_CHANGE_TYPE_PANE_TITLE, "  Home screen "));
        assert HOME.equals(pane(RECENTS, CONTENT_CHANGE_TYPE_PANE_APPEARED, "Accueil"));
        assert RECENTS.equals(pane(HOME, CONTENT_CHANGE_TYPE_PANE_TITLE, "Home screen", "Overview"));
        assert pane(RECENTS, CONTENT_CHANGE_TYPE_PANE_DISAPPEARED, "Home screen") == null;
        assert pane(RECENTS, CONTENT_CHANGE_TYPE_PANE_APPEARED, "Home screen settings") == null;
        assert pane("example.video", CONTENT_CHANGE_TYPE_PANE_TITLE, "Overview") == null;
        for (boolean system : new boolean[]{false, true}) {
            assert ScreenContext.paneScreen(false, system, RECENTS, CONTENT_CHANGE_TYPE_PANE_APPEARED,
                Collections.singletonList("Home screen"), homeLabels, recentsLabels) == null;
        }
        // Reopening Overview from Home must never inherit a monitored app.
        ForegroundUsage usage = new ForegroundUsage();
        usage.enter("example.video", 100, 100);
        usage.enter(RECENTS, 150, 150);
        usage.enter(pane(usage.current(), CONTENT_CHANGE_TYPE_PANE_APPEARED, "Home screen"), 200, 200);
        usage.enter(pane(usage.current(), CONTENT_CHANGE_TYPE_PANE_TITLE, "Overview"), 250, 250);
        assert RECENTS.equals(usage.current()) && usage.recentsFrom() == null;
        // Recents key, then a launcher focus echo while the dialog detaches.
        usage.leavingHomePopup(260);
        assert usage.homeEcho(HOME, 460);
        assert !usage.homeEcho(RECENTS, 460) && !usage.homeEcho("example.notes", 460);
        assert !usage.homeEcho(HOME, 1100);
        usage.enter(RECENTS, 480, 480); // System UI confirms Overview.
        assert !usage.homeEcho(HOME, 490);
        usage.leavingHomePopup(500);
        usage.enter(HOME, 510, 510); // Explicit Home key wins immediately.
        assert !usage.homeEcho(HOME, 520);
        usage.enter(RECENTS, 530, 530);
        usage.leavingHomePopup(540);
        usage.suspend(550);
        assert !usage.homeEcho(HOME, 560);
        usage.enter(RECENTS, 570, 570); // Normal activity switch, no popup.
        assert !usage.homeEcho(HOME, 580);
        System.out.println("Home and Overview pane transitions and Recents attribution passed");
    }
}
