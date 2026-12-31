package com.justawesome360.comingsoon;

/** Relative luminance and contrast for the automatic panel text and outline. */
final class PanelColors {
    private PanelColors() {}

    private static double linear(int channel) {
        double c = (channel & 255) / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16) + 0.7152 * linear(rgb >> 8) + 0.0722 * linear(rgb);
    }

    static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    static int opposite(int rgb) {
        return luminance(rgb) > 0.17912878 ? 0xff000000 : 0xffffffff;
    }

    private static int blend(int a, int b, int percent) {
        int result = 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (a >> shift) & 255, y = (b >> shift) & 255;
            result |= ((x * (100 - percent) + y * percent + 50) / 100) << shift;
        }
        return result;
    }

    static int background(PanelStyle style, boolean photo, int dim, int base) {
        // The picture can vary beneath a single line. Estimate its midpoint for
        // translucent panels. Opaque panels always use the exact chosen RGB.
        int under = photo ? blend(0xff808080, Ui.BACKGROUND, dim) : base;
        return blend(under, style.tint(photo, false, dim), style.opacity);
    }

    static int readable(int ink, int background) {
        double target = ink == Ui.TEXT ? 7 : 4.5;
        if (contrast(ink, background) >= target) return ink;
        int end = opposite(background);
        if (contrast(end, background) <= target) return end;
        // Keep the accent's hue by changing only as much as needed.
        int lo = 0, hi = 100;
        while (lo + 1 < hi) {
            int mid = (lo + hi) / 2;
            if (contrast(blend(ink, end, mid), background) >= target) hi = mid;
            else lo = mid;
        }
        return blend(ink, end, hi);
    }
}
