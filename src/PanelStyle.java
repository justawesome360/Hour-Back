package com.justawesome360.comingsoon;

import android.content.SharedPreferences;

/** Photo treatment behind panel content, independent of the rest of the wallpaper. */
final class PanelStyle {
    static final int ORIGINAL = 0, THEME = 1, CONTRAST = 2;
    static final String MODE = "panel_mode", OPACITY = "panel_opacity", BLUR = "panel_blur";
    final int mode, opacity, blur;

    PanelStyle(int mode, int opacity, int blur) {
        this.mode = Math.max(ORIGINAL, Math.min(CONTRAST, mode));
        this.opacity = percent(opacity);
        this.blur = percent(blur);
    }

    private static int percent(int value) {
        return Math.max(0, Math.min(100, value));
    }

    static PanelStyle read(SharedPreferences prefs) {
        return new PanelStyle(prefs.getInt(MODE, ORIGINAL), prefs.getInt(OPACITY, 80), prefs.getInt(BLUR, 0));
    }

    void save(SharedPreferences prefs) {
        SharedPreferences.Editor edit = prefs.edit();
        if (custom()) edit.putInt(MODE, mode).putInt(OPACITY, opacity).putInt(BLUR, blur);
        else edit.remove(MODE).remove(OPACITY).remove(BLUR);
        edit.apply();
    }

    boolean custom() { return mode != ORIGINAL; }

    int tint(boolean hasPhoto, boolean customBackground, int dim) {
        if (!custom()) return hasPhoto ? Backdrop.cardTint(customBackground, dim) : Ui.CARD;
        int rgb = Ui.CARD & 0xffffff;
        if (mode == CONTRAST) {
            // Pick the backing from the current text color so a theme change stays readable.
            int text = Ui.TEXT;
            int brightness = ((text >> 16) & 255) * 299 + ((text >> 8) & 255) * 587 + (text & 255) * 114;
            rgb = brightness >= 128000 ? 0 : 0xffffff;
        }
        return ((opacity * 255 + 50) / 100 << 24) | rgb;
    }

    int strength(int baseBlur) {
        int base = percent(baseBlur);
        if (!custom() || opacity == 100 || blur == 0) return base;
        // Extra blur covers the remaining range, so panels never sharpen a blurred photo.
        return base + ((100 - base) * blur + 50) / 100;
    }
}
