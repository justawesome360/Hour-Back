package com.justawesome360.comingsoon;

import org.json.JSONException;
import org.json.JSONObject;
import static com.justawesome360.comingsoon.PanelStyle.*;

public final class PanelStyleTest {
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
        for (String key : new String[]{MODE, OPACITY, BLUR}) {
            for (Object value : new Object[]{-1, MODE.equals(key) ? 3 : 101, "1"}) {
                try {
                    new BackupData(app, new JSONObject().put(key, value), true);
                    throw new AssertionError("Accepted invalid " + key + " = " + value);
                } catch (JSONException expected) {
                    // Out-of-range values and strings cannot be installed as preferences.
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        colors();
        blur();
        backups();
        System.out.println("Panel colors, independent blur, legacy appearance and backup checks passed");
    }
}
