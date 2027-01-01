package com.justawesome360.comingsoon;

public final class BlockerBoundsTest {
    public static void main(String[] args) {
        // 360 x 640 with three buttons and a 48 dp navigation bar.
        assert BlockerBounds.span(360, 0, 0, 32, 0) == 296;
        assert BlockerBounds.span(640, 48, 48, 32, 56) == 480;
        // The buttons move to the right or left after rotation.
        assert BlockerBounds.span(640, 48, 0, 32, 0) == 480;
        assert BlockerBounds.span(360, 0, 0, 32, 56) == 248;
        // Insets can include the bar. Do not add it to the gesture twice.
        assert BlockerBounds.span(800, 24, 80, 32, 56) == 640;
        assert BlockerBounds.span(360, 0, 44, 16, 0) == 272;
        // Gesture tools can have wider handles than the Android system.
        assert BlockerBounds.span(1080, 0, 66, 192, 0) == 696;
        assert BlockerBounds.span(2400, 144, 144, 192, 168) == 1728;
        assert BlockerBounds.span(360, 0, 0, 28, 0) == 304;
        // A large cutout on a small screen must win over a requested margin.
        assert BlockerBounds.span(280, 80, 20, 64, 56) == 60;
        assert BlockerBounds.span(0, 0, 0, 32, 56) == 1;
        for (int size = 100; size <= 2800; size += 47) {
            for (int bar = 0; bar <= size / 3; bar += 13) {
                int previous = size;
                for (int edge = 16; edge <= 64; edge++) {
                    int span = BlockerBounds.span(size, bar, 20, edge, 56);
                    assert span > 0 && span <= previous;
                    assert (size - span) / 2 >= Math.max(bar, 20);
                    previous = span;
                }
            }
        }
        System.out.println("Blocker window, button bar, cutout, rotation and gesture margins passed");
    }
}
