package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** A draft RGB color. The parent Panels dialog owns the only preference write. */
final class PanelColorPicker {
    interface Choice {
        void preview(TextView sample, int color);
        void apply(int color);
    }

    private static final int[] PALETTE = {
        0xff000000, 0xff19334a, 0xff123d36, 0xff382858, 0xff561e36,
        0xff475968, 0xff316ac8, 0xff148778, 0xff9656ce, 0xffcd415b,
        0xffffffff, 0xffb7dcff, 0xff73e3c2, 0xffffd580, 0xffffb7cc
    };
    private static final String[] NAMES = {
        "Black", "Navy", "Pine", "Plum", "Wine",
        "Slate", "Blue", "Teal", "Violet", "Rose",
        "White", "Sky", "Mint", "Gold", "Blush"
    };
    private final Button[] palette = new Button[PALETTE.length];
    private final SeekBar[] channels = new SeekBar[3];
    private final TextView sample;
    private final EditText hex;
    private final Choice choice;
    private final AlertDialog dialog;

    PanelColorPicker(Context c, String title, int initial, String reset, Choice choice) {
        this.choice = choice;
        LinearLayout body = Ui.column(c);
        Ui.pad(body, 16, 6);
        sample = Ui.label(c, "Hour Back", 20, Ui.TEXT, true);
        sample.setGravity(Gravity.CENTER);
        Ui.pad(sample, 10, 12);
        Ui.add(body, sample, 0);
        LinearLayout form = Ui.column(c);
        ScrollView scroll = new ScrollView(c);
        scroll.addView(form);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout input = Ui.row(c);
        TextView caption = Ui.note(c, "Hex color");
        Ui.share(input, caption, 0);
        hex = Ui.field(c, PanelStyle.hex(initial), false);
        hex.setContentDescription("Hex color");
        hex.setHint("#19334A");
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setSelectAllOnFocus(true);
        Ui.share(input, hex, 6);
        Ui.add(form, input, 10);

        for (int row = 0; row < PALETTE.length; row += 5) {
            LinearLayout tiles = Ui.row(c);
            for (int i = row; i < row + 5; i++) {
                int color = PALETTE[i];
                Button b = Ui.button(c, "", () -> hex.setText(PanelStyle.hex(color)));
                b.setContentDescription(NAMES[i] + " " + PanelStyle.hex(color));
                b.setTextColor(PanelColors.opposite(color));
                b.setBackground(Ui.surface(c, color, Ui.line(), 12));
                Ui.textStyle(b, 19, true);
                Ui.pad(b, 0, 0);
                Ui.share(tiles, b, i == row ? 0 : 6);
                palette[i] = b;
            }
            Ui.add(form, tiles, row == 0 ? 12 : 5);
        }
        String[] names = {"Red", "Green", "Blue"};
        int[] tints = {0xfff47778, 0xff52ce99, 0xff75aeff};
        for (int i = 0; i < 3; i++) {
            channels[i] = Appearance.slider(form, names[i], 0, 255, 0, "", () -> {
                int rgb = Color.rgb(channels[0].getProgress(), channels[1].getProgress(), channels[2].getProgress());
                hex.setText(PanelStyle.hex(rgb));
                hex.setSelection(hex.length());
            });
            ColorStateList tint = ColorStateList.valueOf(tints[i]);
            channels[i].setThumbTintList(tint);
            channels[i].setProgressTintList(tint);
        }

        dialog = new AlertDialog.Builder(c).setTitle(title).setView(body)
            .setNeutralButton(reset, (d, w) -> choice.apply(0))
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply", (d, w) -> choice.apply(value())).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        Backdrop.style(dialog, false);
        hex.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { render(); }
        });
        render();
    }

    private int value() { return PanelStyle.parseColor(hex.getText().toString()); }

    private void render() {
        int rgb = value();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(rgb != 0);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setAlpha(rgb == 0 ? 0.45f : 1f);
        for (int i = 0; i < PALETTE.length; i++) {
            boolean selected = rgb == PALETTE[i];
            if (palette[i].isSelected() != selected) {
                palette[i].setSelected(selected);
                palette[i].setText(selected ? "✓" : "");
            }
        }
        if (rgb == 0) {
            hex.setError("Use six digits, such as #19334A");
            return;
        }
        hex.setError(null);
        GradientDrawable dot = Ui.surface(hex.getContext(), rgb, Ui.MUTED, 7);
        int edge = Ui.dp(hex.getContext(), 22);
        dot.setBounds(0, 0, edge, edge);
        hex.setCompoundDrawablePadding(Ui.dp(hex.getContext(), 8));
        hex.setCompoundDrawablesRelative(dot, null, null, null);
        for (int i = 0; i < 3; i++) channels[i].setProgress((rgb >> (16 - 8 * i)) & 255);
        choice.preview(sample, rgb);
    }
}
