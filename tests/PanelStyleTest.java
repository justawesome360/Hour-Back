package com.justawesome360.comingsoon;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;
import static com.justawesome360.comingsoon.PanelStyle.*;

public final class PanelStyleTest {
    private static void customColors() {
        assert parseColor("  #fFd580 ") == 0xffffd580;
        assert parseColor("00a4fF") == 0xff00a4ff;
        assert hex(0xff00a4ff).equals("#00A4FF");
        for (int color : new int[]{0xff000000, 0xffffffff, 0xff006653, 0xff123abc}) {
            assert parseColor(hex(color)) == color;
        }
        for (String invalid : new String[]{null, "", "#", "#123", "##123456", "++1234", "#00fffg",
                "#ff00ff00", "ff 00 ff", "0x123456"}) {
            assert parseColor(invalid) == 0;
        }
        PanelStyle amber = new PanelStyle(THEME, 50, 30, 0xffffd580);
        assert amber.tint(false, false, 0) == 0x80ffd580;
        assert amber.tint(true, true, 100) == 0x80ffd580;
        assert amber.strength(20) == 44;
        assert new PanelStyle(THEME, 0, 0, 0xff112233).tint(true, false, 0) == 0x00112233;
        assert new PanelStyle(THEME, 100, 0, 0xff000000).tint(false, false, 0) == 0xff000000;
        assert new PanelStyle(THEME, 100, 0, 0x80112233).color == 0;
        assert new PanelStyle(CONTRAST, 100, 0, 0xff112233).color == 0;
        assert new PanelStyle(ORIGINAL, 100, 0, 0xff112233).color == 0;
        assert amber.text == 0 && amber.outline == 0 && amber.width == 0;
        PanelStyle invalid = new PanelStyle(THEME, 30, 70, 0, 0xfeffffff, 0x010203, -2);
        assert invalid.text == 0 && invalid.outline == 0 && invalid.width == 0;
        PanelStyle maximum = new PanelStyle(CONTRAST, 30, 70, 0, 0, 0, 7);
        assert maximum.width == 6;
        PanelStyle reset = new PanelStyle(ORIGINAL, 50, 30, 0xff123456, 0xffffffff, 0xff000000, 4);
        assert reset.color == 0 && reset.text == 0 && reset.outline == 0 && reset.width == 0;
    }

    private static void persistence() {
        // Exercise the preference keys on the host without an Android runtime.
        Map<String, Integer> data = new HashMap<>();
        SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(PanelStyleTest.class.getClassLoader(),
            new Class<?>[]{SharedPreferences.class, SharedPreferences.Editor.class}, (self, method, args) -> {
                switch (method.getName()) {
                    case "edit": return self;
                    case "getInt": return data.getOrDefault(args[0], (Integer) args[1]);
                    case "putInt": data.put((String) args[0], (Integer) args[1]); return self;
                    case "remove": data.remove(args[0]); return self;
                    case "apply": return null;
                    default: throw new AssertionError(method);
                }
            });
        assert PanelStyle.read(prefs).color == 0;
        for (int mode : new int[]{THEME, CONTRAST}) {
            for (int width = 6; width >= 0; width--) {
                new PanelStyle(mode, 85, 25, 0xff438255, 0xffffffff, 0xff000000, width).save(prefs);
                PanelStyle style = PanelStyle.read(prefs);
                assert style.color == (mode == THEME ? 0xff438255 : 0);
                assert style.text == 0xffffffff && style.outline == 0xff000000 && style.width == width;
            }
        }
        for (int mode : new int[]{THEME, CONTRAST, ORIGINAL}) {
            new PanelStyle(THEME, 75, 60, 0xff4a8765, 0xff112233, 0xffffffff, 5).save(prefs);
            PanelStyle saved = PanelStyle.read(prefs);
            assert saved.color == 0xff4a8765 && saved.opacity == 75 && saved.blur == 60;
            new PanelStyle(mode, 100, 0).save(prefs);
            assert !data.containsKey(COLOR) && !data.containsKey(TEXT);
            assert !data.containsKey(OUTLINE) && !data.containsKey(WIDTH);
            assert PanelStyle.read(prefs).mode == mode;
        }
        assert data.isEmpty();
    }

    private static void colors() {
        int text = Ui.TEXT, card = Ui.CARD;
        try {
            Ui.TEXT = 0xfff2f8fa;
            Ui.CARD = 0xff17252b;
            PanelStyle original = new PanelStyle(ORIGINAL, 80, 90);
            assert !original.custom();
            assert original.tint(false, false, 0) == Ui.CARD;
            assert original.tint(true, false, 69) == 0x9017252b;
            assert original.tint(true, true, 69) == 0x8017252b;
            assert original.tint(true, true, 0) >>> 24 == 0;
            PanelStyle theme = new PanelStyle(THEME, 50, 0);
            assert theme.custom();
            assert theme.tint(true, false, 0) == 0x8017252b;
            assert theme.tint(true, true, 100) == 0x8017252b;
            PanelStyle solid = new PanelStyle(CONTRAST, 100, 0);
            PanelStyle glass = new PanelStyle(CONTRAST, 80, 50);
            assert solid.tint(true, false, 0) == 0xff000000;
            assert glass.tint(true, true, 69) == 0xcc000000;
            Ui.TEXT = 0xff102629;
            Ui.CARD = 0xffffffff;
            assert solid.tint(true, false, 0) == 0xffffffff;
            assert glass.tint(true, true, 69) == 0xccffffff;
            assert theme.tint(false, false, 100) == 0x80ffffff;
        } finally {
            Ui.TEXT = text;
            Ui.CARD = card;
        }
    }

    private static void blur() {
        PanelStyle low = new PanelStyle(-1, -1, -1);
        PanelStyle high = new PanelStyle(3, 101, 101);
        assert low.mode == ORIGINAL && low.opacity == 0 && low.blur == 0;
        assert high.mode == CONTRAST && high.opacity == 100 && high.blur == 100;
        assert new PanelStyle(ORIGINAL, 80, 100).strength(15) == 15;
        assert new PanelStyle(THEME, 80, 0).strength(15) == 15;
        assert new PanelStyle(CONTRAST, 100, 100).strength(15) == 15;
        assert new PanelStyle(THEME, 0, 50).strength(20) == 60;
        for (int base = 0; base <= 100; base++) {
            int previous = base;
            for (int extra = 0; extra <= 100; extra++) {
                int strength = new PanelStyle(CONTRAST, 40, extra).strength(base);
                assert strength >= previous && strength <= 100;
                previous = strength;
            }
            assert previous == 100;
        }
    }

    private static void backups() throws JSONException {
        JSONObject app = new JSONObject().put("limiters", "[]").put("signals", "[]");
        JSONObject old = new JSONObject().put("dim", 0).put("blur", 22);
        assert !new BackupData(app, old, true).style.has(MODE);
        JSONObject values = old.put(MODE, CONTRAST).put(OPACITY, 83).put(BLUR, 50);
        JSONObject archive = new JSONObject(new BackupData(app, values, false).json());
        JSONObject restored = new BackupData(archive.getJSONObject("hour_back"),
            archive.getJSONObject("appearance"), true).style;
        assert restored.getInt(MODE) == CONTRAST && restored.getInt(OPACITY) == 83;
        assert restored.getInt(BLUR) == 50 && restored.getInt("blur") == 22 && restored.getInt("dim") == 0;
        assert !restored.has(COLOR) && !restored.has(TEXT) && !restored.has(OUTLINE) && !restored.has(WIDTH);
        values.put(MODE, THEME).put(COLOR, 0xff224488).put(TEXT, 0xffffffff).put(OUTLINE, 0xff010101).put(WIDTH, 6);
        JSONObject custom = new JSONObject(new BackupData(app, values, false).json());
        JSONObject appearance = new BackupData(custom.getJSONObject("hour_back"),
            custom.getJSONObject("appearance"), true).style;
        assert appearance.getInt(COLOR) == 0xff224488;
        assert appearance.getInt(OPACITY) == 83 && appearance.getInt(BLUR) == 50;
        assert appearance.getInt(TEXT) == 0xffffffff && appearance.getInt(OUTLINE) == 0xff010101;
        assert appearance.getInt(WIDTH) == 6;
        JSONObject solid = new BackupData(app, values.put(MODE, CONTRAST).put(WIDTH, 0), true).style;
        assert !solid.has(COLOR) && solid.getInt(TEXT) == 0xffffffff && solid.getInt(OUTLINE) == 0xff010101;
        JSONObject reset = new BackupData(app, values.put(MODE, ORIGINAL), true).style;
        assert !reset.has(COLOR) && !reset.has(TEXT) && !reset.has(OUTLINE) && !reset.has(WIDTH);
        for (String key : new String[]{COLOR, TEXT, OUTLINE}) {
            reject(app, key, 0, 0xfeffffff, "#112233", 0xffffffffL);
        }
        reject(app, MODE, -1, 3, "1");
        reject(app, OPACITY, -1, 101, "1");
        reject(app, BLUR, -1, 101, "1");
        reject(app, WIDTH, -1, 7, "1", 1.5);
    }

    private static void reject(JSONObject app, String key, Object... invalid) throws JSONException {
        for (Object value : invalid) {
            JSONObject input = new JSONObject().put(MODE, THEME).put(key, value);
            try {
                new BackupData(app, input, true);
                throw new AssertionError("Accepted invalid " + key + " = " + value);
            } catch (JSONException expected) {
                // Out-of-range values and strings cannot be installed as preferences.
            }
        }
    }

    public static void main(String[] args) throws Exception {
        for (int r = 0; r <= 255; r += 17) {
            for (int g = 0; g <= 255; g += 17) {
                for (int b = 0; b <= 255; b += 17) {
                    int bg = 0xff000000 | r << 16 | g << 8 | b;
                    assert PanelColors.contrast(bg, PanelColors.opposite(bg)) >= 4.5;
                    for (int ink : new int[]{Ui.TEXT, Ui.MUTED, Ui.MINT, Ui.AMBER, 0xff102629, 0xff006953}) {
                        assert PanelColors.contrast(bg, PanelColors.readable(ink, bg)) >= 4.5;
                    }
                }
            }
        }
        customColors();
        persistence();
        colors();
        blur();
        backups();
        System.out.println("Panel colors, text outlines, independent blur, legacy appearance and backup checks passed");
    }
}
