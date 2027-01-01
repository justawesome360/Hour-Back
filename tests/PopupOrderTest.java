package com.justawesome360.comingsoon;

import java.util.Arrays;
import java.util.List;

public final class PopupOrderTest {
    public static void main(String[] args) {
        List<String> defaults = Arrays.asList("dismiss", "lock", "launcher", "app", "rewards", "emergency");
        assert Appearance.orderedActions("").equals(defaults);
        assert Appearance.orderedActions("edit,disable,pause").equals(defaults);

        // Preserve the relative positions of every remaining button across upgrades.
        String saved = "edit,emergency,pause,app,disable,launcher,lock,rewards,dismiss";
        List<String> surviving = Arrays.asList("emergency", "app", "launcher", "lock", "rewards", "dismiss");
        assert Appearance.orderedActions(saved).equals(surviving);
        assert Appearance.orderedActions(String.join(",", surviving)).equals(surviving);

        // A backup from before Lock screen was added still gets it after Dismiss.
        assert Appearance.orderedActions("pause,launcher,edit,dismiss,unknown,disable,launcher")
            .equals(Arrays.asList("launcher", "dismiss", "lock", "app", "rewards", "emergency"));
    }
}
