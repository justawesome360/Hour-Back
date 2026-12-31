package com.justawesome360.comingsoon;

import android.content.SharedPreferences;
import java.util.Locale;

/** Photo treatment behind panel content, independent of the rest of the wallpaper. */
final class PanelStyle {
    static final int ORIGINAL = 0, THEME = 1, CONTRAST = 2;
    static final String MODE = "panel_mode", OPACITY = "panel_opacity", BLUR = "panel_blur";
    static final String COLOR = "panel_color", TEXT = "panel_text", OUTLINE = "panel_outline";
    static final String WIDTH = "panel_outline_width";
    static final int MAX_WIDTH = 6; // Half-dp steps, from off to 3 dp.
    final int mode, opacity, blur, color, text, outline, width;

    PanelStyle(int mode, int opacity, int blur) {
        this(mode, opacity, blur, 0);
    }

    PanelStyle(int mode, int opacity, int blur, int color) {
        this(mode, opacity, blur, color, 0, 0, 0);
    }

    PanelStyle(int mode, int opacity, int blur, int color, int text, int outline, int width) {
        this.mode = Math.max(ORIGINAL, Math.min(CONTRAST, mode));
        this.opacity = percent(opacity);
        this.blur = percent(blur);
        this.color = this.mode == THEME ? opaque(color) : 0;
        this.text = custom() ? opaque(text) : 0;
        this.outline = custom() ? opaque(outline) : 0;
        this.width = custom() ? Math.max(0, Math.min(MAX_WIDTH, width)) : 0;
    }

    // Zero keeps automatic colors. Only the panel opacity slider sets alpha.
    private static int opaque(int color) {
        return (color >>> 24) == 255 ? color : 0;
    }

    static int parseColor(String input) {
        if (input == null) return 0;
        String hex = input.trim();
        if (hex.startsWith("#")) hex = hex.substring(1);
        if (!hex.matches("[0-9a-fA-F]{6}")) return 0;
        return 0xff000000 | Integer.parseInt(hex, 16);
    }

    static String hex(int color) {
        return String.format(Locale.US, "#%06X", color & 0xffffff);
    }

    private static int percent(int value) {
        return Math.max(0, Math.min(100, value));
    }

    static PanelStyle read(SharedPreferences prefs) {
        return new PanelStyle(prefs.getInt(MODE, ORIGINAL), prefs.getInt(OPACITY, 80),
            prefs.getInt(BLUR, 0), prefs.getInt(COLOR, 0), prefs.getInt(TEXT, 0),
            prefs.getInt(OUTLINE, 0), prefs.getInt(WIDTH, 0));
    }

    void save(SharedPreferences prefs) {
        SharedPreferences.Editor edit = prefs.edit();
        if (custom()) edit.putInt(MODE, mode).putInt(OPACITY, opacity).putInt(BLUR, blur);
        else edit.remove(MODE).remove(OPACITY).remove(BLUR);
        override(edit, COLOR, color);
        override(edit, TEXT, text);
        override(edit, OUTLINE, outline);
        override(edit, WIDTH, width);
        edit.apply();
    }

    private static void override(SharedPreferences.Editor edit, String key, int value) {
        if (value == 0) edit.remove(key);
        else edit.putInt(key, value);
    }

    boolean custom() { return mode != ORIGINAL; }

    int tint(boolean hasPhoto, boolean customBackground, int dim) {
        if (!custom()) return hasPhoto ? Backdrop.cardTint(customBackground, dim) : Ui.CARD;
        int rgb = (color != 0 ? color : Ui.CARD) & 0xffffff;
        if (mode == CONTRAST) {
            // The solid preset tracks the theme independently of any text overrides.
            int themeText = Ui.TEXT;
            int brightness = ((themeText >> 16) & 255) * 299 + ((themeText >> 8) & 255) * 587 + (themeText & 255) * 114;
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
