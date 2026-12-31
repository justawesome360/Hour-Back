package com.justawesome360.comingsoon;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Layout;
import android.util.SparseIntArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TimePicker;

/** Scope panel lettering to the surface it sits on, including dynamically added rows. */
final class PanelInk implements View.OnLayoutChangeListener {
    private final PanelStyle style;
    private final int background;
    private final SparseIntArray colors = new SparseIntArray();

    private PanelInk(PanelStyle style, int background) {
        this.style = style;
        this.background = background;
    }

    static void bind(View root, PanelStyle style, boolean photo, int dim, int base) {
        Object tag = root.getTag(R.id.panel_ink);
        PanelInk old = tag instanceof PanelInk ? (PanelInk)tag : null;
        boolean custom = style.color != 0 || style.text != 0 || style.width != 0;
        if (old == null && !custom) return;
        if (old != null) root.removeOnLayoutChangeListener(old);
        PanelInk next = custom ? new PanelInk(style, PanelColors.background(style, photo, dim, base)) : null;
        root.setTag(R.id.panel_ink, next);
        if (next != null) root.addOnLayoutChangeListener(next);
        // The preview and toolbar can already be on screen when a color changes.
        apply(root, root, next);
    }

    @Override public void onLayoutChange(View root, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
        apply(root, root, this);
    }

    static void updateColor(TextView text, int color) {
        Lettering letters = (Lettering)text.getTag(R.id.panel_lettering);
        text.setTextColor(color);
        if (letters != null) apply(text, text, letters.ink);
    }

    private static void apply(View root, View v, PanelInk ink) {
        if (v != root && v.getTag(R.id.panel_ink) != null) return;
        if (v instanceof EditText || v instanceof Spinner) return;
        if (v instanceof ListView || v instanceof DatePicker || v instanceof TimePicker) {
            // Android draws these controls with its own themed rows and selection states.
            if (v.getBackground() == null) v.setBackgroundColor(Ui.CARD);
            return;
        }
        if (v instanceof TextView) {
            TextView text = (TextView)v;
            // Filled buttons, badges and icons have their own independent contrast.
            boolean systemButton = v instanceof Button && !(v instanceof Action);
            if (v != root && !systemButton && v.getBackground() != null
                    && !(v.getBackground() instanceof RippleDrawable)) return;
            Lettering saved = (Lettering)v.getTag(R.id.panel_lettering);
            if (saved != null && saved.ink == ink && saved.applied == text.getTextColors()) return;
            ColorStateList original = saved != null && saved.applied == text.getTextColors()
                ? saved.original : text.getTextColors();
            if (ink == null) {
                if (saved == null) return;
                text.setTextColor(original);
                text.setTag(R.id.panel_lettering, null);
                icons(text, original.getDefaultColor());
            } else {
                boolean own = v instanceof Label || v instanceof Action || v instanceof Check;
                int color = own && ink.style.text != 0 ? ink.style.text : ink.auto(original.getDefaultColor());
                if (original.isStateful()) {
                    int disabled = Ui.mix(ink.background, color, 65);
                    text.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                        new int[]{disabled, color}));
                } else text.setTextColor(color);
                text.setTag(R.id.panel_lettering, new Lettering(ink, original, text.getTextColors()));
                icons(text, color);
                if (text instanceof CompoundButton) {
                    ((CompoundButton)text).setButtonTintList(new ColorStateList(
                        new int[][]{{android.R.attr.state_checked}, {}},
                        new int[]{ink.auto(Ui.MINT), ink.auto(Ui.MUTED)}));
                }
            }
            text.invalidate();
        } else if (v instanceof ViewGroup) {
            if (v != root && v.getBackground() != null && !(v.getBackground() instanceof RippleDrawable)) return;
            ViewGroup group = (ViewGroup)v;
            for (int i = 0; i < group.getChildCount(); i++) apply(root, group.getChildAt(i), ink);
        }
    }

    private int auto(int original) {
        int color = colors.get(original);
        if (color == 0) {
            color = PanelColors.readable(original, background);
            colors.put(original, color);
        }
        return color;
    }

    private static void icons(TextView text, int color) {
        Drawable[] d = text.getCompoundDrawablesRelative();
        // Top drawables can be full-color launcher icons.
        if (d[0] != null) d[0].setTint(color);
        if (d[2] != null) d[2].setTint(color);
    }

    private static final class Lettering {
        final PanelInk ink;
        final ColorStateList original, applied;
        final int outline;

        Lettering(PanelInk ink, ColorStateList original, ColorStateList applied) {
            this.ink = ink;
            this.original = original;
            this.applied = applied;
            outline = ink.style.outline != 0 ? ink.style.outline : PanelColors.opposite(applied.getDefaultColor());
        }
    }

    // Draw the existing shaped, wrapped glyphs once underneath the normal fill.
    // Do not change the TextView's color or request a layout from inside onDraw.
    private static void outline(TextView text, Canvas canvas) {
        Lettering letters = (Lettering)text.getTag(R.id.panel_lettering);
        if (letters == null || letters.ink.style.width == 0 || text.length() == 0) return;
        Layout layout = text.getLayout();
        if (layout == null || layout.getLineCount() == 0) return;
        Paint p = layout.getPaint();
        int color = p.getColor();
        Paint.Style style = p.getStyle();
        Paint.Join join = p.getStrokeJoin();
        float width = p.getStrokeWidth();
        int save = canvas.save();
        try {
            canvas.translate(text.getCompoundPaddingLeft(), text.getBaseline() - layout.getLineBaseline(0));
            p.setColor(letters.outline);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);
            // Half of the centered stroke will be covered by the glyph fill.
            p.setStrokeWidth(letters.ink.style.width * text.getResources().getDisplayMetrics().density);
            layout.draw(canvas);
        } finally {
            p.setColor(color);
            p.setStyle(style);
            p.setStrokeJoin(join);
            p.setStrokeWidth(width);
            canvas.restoreToCount(save);
        }
    }

    static final class Label extends TextView {
        Label(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) { outline(this, canvas); super.onDraw(canvas); }
    }

    static final class Action extends Button {
        Action(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) { outline(this, canvas); super.onDraw(canvas); }
    }

    static final class Check extends CheckBox {
        Check(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) { outline(this, canvas); super.onDraw(canvas); }
    }
}
