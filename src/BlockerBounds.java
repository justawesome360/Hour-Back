package com.justawesome360.comingsoon;

/** Sizes the actual input window, in pixels. An invisible view still receives touches. */
final class BlockerBounds {
    private BlockerBounds() {}

    // Android may center an overlay on the display or inside the system bars.
    // Reserve the larger inset on both sides so either placement is safe.
    // Gesture insets already include any bars on that edge.
    static int span(int size, int bar, int gesture, int edge, int minimumGap) {
        int reserved = Math.max(bar, gesture);
        int spare = Math.max(0, size - 2 * reserved);
        int gap = Math.max(reserved, Math.max(minimumGap, bar + edge));
        // Keep the menu usable on a short landscape screen. Only the extra
        // space for custom gestures may shrink, never the system reservation.
        gap = Math.min(gap, reserved + spare / 4);
        return Math.max(1, size - 2 * gap);
    }
}
