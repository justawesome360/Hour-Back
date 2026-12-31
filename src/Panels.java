package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** Edit a draft against the user's photo while keeping all controls on a solid surface. */
final class Panels {
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final String photo;
    private final boolean blocker;
    private final Backdrop.Adjustments adjustments;
    private final LinearLayout frame, sample;
    private final TextView hint;
    private final Button solid, frosted;
    private final SeekBar opacity, blur;
    private final CheckBox contrast;
    private boolean original;

    static void show(MainActivity activity, Runnable changed) {
        new Panels(activity, changed);
    }

    private Panels(MainActivity activity, Runnable changed) {
        this.activity = activity;
        prefs = Ui.preferences(activity);
        adjustments = new Backdrop.Adjustments(prefs);
        String background = prefs.getString("photo", "");
        blocker = background.isEmpty();
        photo = blocker ? Backdrop.Picker.firstBlockerBackground(activity) : background;
        boolean light = prefs.getInt("theme", 0) == 1;

        LinearLayout content = Ui.column(activity);
        content.setBackgroundColor(Ui.CARD);
        LinearLayout form = Ui.column(activity);
        int gap = Ui.dp(activity, 16);
        form.setPadding(gap, 0, gap, gap);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(form);
        frame = Ui.column(activity);
        frame.setGravity(Gravity.CENTER_VERTICAL);
        frame.setBackgroundColor(Ui.BACKGROUND);
        Ui.pad(frame, 22, 16);
        sample = Ui.column(activity);
        Ui.pad(sample, 14, 11);
        TextView title = Ui.label(activity, "App limiter", 17, Ui.TEXT, true);
        Ui.leading(title, R.drawable.hb_limits, Ui.MINT);
        Ui.add(sample, title, 0);
        Ui.add(sample, Ui.note(activity, "1 min of use · 1 min break"), 3);
        Ui.add(sample, Ui.label(activity, "58 sec left", 18, Ui.MINT, true), 6);
        Ui.add(frame, sample, 0);
        boolean compact = activity.getResources().getConfiguration().screenHeightDp < 480
            || activity.getResources().getConfiguration().fontScale > 1.3f;
        Ui.add(compact ? form : content, frame, 8);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));

        LinearLayout presets = Ui.row(activity);
        solid = Ui.button(activity, light ? "Solid white" : "Solid black",
            () -> select(new PanelStyle(PanelStyle.CONTRAST, 100, 0)));
        frosted = Ui.button(activity, "Frosted", () -> select(new PanelStyle(PanelStyle.THEME, 70, 65)));
        Ui.share(presets, solid, 0);
        Ui.share(presets, frosted, 8);
        Ui.add(form, presets, 10);
        contrast = Forms.check(form, light ? "Use white backing" : "Use black backing", false);
        opacity = Appearance.slider(form, "Panel opacity", 0, 100, 0, "%", this::customize);
        blur = Appearance.slider(form, "Panel blur", 0, 100, 0, "%", this::customize);
        hint = Ui.note(activity, "");
        Ui.add(form, hint, 8);
        Ui.add(form, Ui.note(activity, "Applies to cards and popups. Your wallpaper outside the panels stays the same."), 6);
        select(PanelStyle.read(prefs));
        contrast.setOnClickListener(v -> {
            // With an undimmed photo the original panels can be completely
            // transparent. Give the first explicit backing choice a visible tint.
            if (original && contrast.isChecked() && opacity.getProgress() == 0) opacity.setProgress(80);
            customize();
        });

        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Panels").setView(content)
            .setNeutralButton("Reset", null).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, which) -> {
                if (Store.get(activity).allLocked()) {
                    Toast.makeText(activity, "Changes are locked during this block.", Toast.LENGTH_SHORT).show();
                    return;
                }
                draft().save(prefs);
                changed.run();
            }).show();
        Backdrop.style(dialog, false);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
            select(new PanelStyle(PanelStyle.ORIGINAL, 80, 0)));
        dialog.setOnDismissListener(d -> Backdrop.stopPreview(frame));
    }

    private void select(PanelStyle style) {
        original = !style.custom();
        contrast.setChecked(style.mode == PanelStyle.CONTRAST);
        int alpha = style.tint(!photo.isEmpty(), blocker, adjustments.dim) >>> 24;
        opacity.setProgress(Math.round(alpha * 100 / 255f));
        blur.setProgress(style.blur);
        update();
    }

    private void customize() {
        original = false;
        update();
    }

    private PanelStyle draft() {
        int mode = original ? PanelStyle.ORIGINAL : contrast.isChecked() ? PanelStyle.CONTRAST : PanelStyle.THEME;
        return new PanelStyle(mode, opacity.getProgress(), blur.getProgress());
    }

    private void highlight(Button button, boolean selected) {
        if (button.isSelected() == selected) return;
        button.setSelected(selected);
        button.setBackground(Ui.touch(activity, selected ? Ui.mix(Ui.CARD, Ui.MINT, 18) : Ui.line(), 12));
        button.setTextColor(selected ? Ui.MINT : Ui.TEXT);
    }

    private void update() {
        PanelStyle style = draft();
        highlight(solid, style.mode == PanelStyle.CONTRAST && style.opacity == 100);
        highlight(frosted, style.mode == PanelStyle.THEME && style.opacity == 70 && style.blur == 65);
        int baseBlur = prefs.getInt("blur", 0);
        Backdrop.preview(frame, sample, photo, blocker, style, adjustments, baseBlur, prefs.getBoolean("bokeh", false));
        String text;
        if (photo.isEmpty()) text = "Choose a photo in Background to see the blur.";
        else if (original) text = "Using the original look. Panel opacity follows background dimming.";
        else if (style.opacity == 100) text = "Lower the opacity to see the photo behind the text.";
        else if (baseBlur == 100) text = "Your background is already at maximum blur.";
        else if (style.opacity < 60) text = "Raise the opacity if text blends into the photo.";
        else text = "Panel blur softens the photo behind the text.";
        hint.setText(text);
    }
}
