package com.justawesome360.comingsoon;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Build;
import android.widget.CompoundButton;
import android.widget.SeekBar;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static int BACKGROUND = 0xff0d161a;
    static int CARD = 0xff17252b;
    static int MINT = 0xff73e3c2;
    static int TEXT = 0xfff2f8fa;
    static int MUTED = 0xffadc0c8;
    static int AMBER = 0xffffd295;

    static final String[] FONT_NAMES = {"System sans", "Serif", "Monospace", "Condensed", "Casual", "Imported font"};
    private static final String[] FAMILIES = {"sans-serif", "serif", "monospace", "sans-serif-condensed", "casual"};
    private static boolean light;
    private static float typeScale = 1;
    private static Typeface typeface = Typeface.DEFAULT;

    private Ui() {}

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    @SuppressWarnings("deprecation")
    static void init(Context context) {
        SharedPreferences prefs = preferences(context);
        int mode = prefs.getInt("theme", 0);
        light = mode == 1;
        BACKGROUND = light ? 0xffeff5f5 : mode == 2 ? Color.BLACK : 0xff0d161a;
        CARD = light ? Color.WHITE : mode == 2 ? 0xff111111 : 0xff17252b;
        TEXT = light ? 0xff102629 : 0xfff2f8fa;
        MUTED = light ? 0xff45616a : 0xffadc0c8;
        AMBER = light ? 0xff88440c : 0xffffd295;
        MINT = accessibleAccent(prefs.getInt("accent", light ? 0xff006953 : 0xff73e3c2));
        typeScale = prefs.getInt("font_size", 100) / 100f;
        int font = prefs.getInt("font", 0);
        typeface = font == FAMILIES.length ? LocalFont.get(context) : Typeface.create(FAMILIES[font], Typeface.NORMAL);
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            activity.setTheme(theme());
            activity.getWindow().setStatusBarColor(BACKGROUND);
            // Android 6 and 7 always draw white navigation icons.
            activity.getWindow().setNavigationBarColor(light && Build.VERSION.SDK_INT < 26 ? 0xff0d161a : BACKGROUND);
            int icons = light ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0;
            if (light && Build.VERSION.SDK_INT >= 26) {
                icons |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            activity.getWindow().getDecorView().setSystemUiVisibility(icons);
        }
    }

    static int theme() {
        return light ? android.R.style.Theme_Material_Light_NoActionBar : R.style.HourBackTheme;
    }

    private static int accessibleAccent(int color) {
        // Keep the hue while making foreground text and selected tabs readable.
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        for (int i = 0; i < 20; i++) {
            int brightness = (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000;
            if (light ? brightness <= 98 : brightness >= 166) {
                return color;
            }
            if (light) {
                hsv[2] = Math.max(0, hsv[2] - 0.06f);
            } else {
                hsv[2] = Math.min(1, hsv[2] + 0.06f);
                hsv[1] = Math.max(0, hsv[1] - 0.05f);
            }
            color = Color.HSVToColor(hsv);
        }
        return TEXT;
    }

    static void textStyle(TextView view, int size, boolean bold) {
        view.setTypeface(typeface, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setTextSize(size * typeScale);
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable background(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radius));
        return shape;
    }

    static int mix(int a, int b, int percent) {
        int inv = 100 - percent;
        return Color.rgb((Color.red(a)*inv + Color.red(b)*percent)/100,
            (Color.green(a)*inv + Color.green(b)*percent)/100, (Color.blue(a)*inv + Color.blue(b)*percent)/100);
    }

    static int line() { return mix(CARD, MUTED, light ? 25 : 15); }

    static Drawable icon(Context c, int resource, int color, int size) {
        Drawable d = c.getDrawable(resource).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(c, size), dp(c, size));
        return d;
    }

    static void leading(TextView view, int resource, int color) {
        view.setCompoundDrawablePadding(dp(view.getContext(), 8));
        view.setCompoundDrawablesRelative(icon(view.getContext(), resource, color, 19), null, null, null);
    }

    static void arrow(TextView view, boolean open) {
        Drawable left = view.getCompoundDrawablesRelative()[0];
        view.setCompoundDrawablePadding(dp(view.getContext(), 10));
        view.setCompoundDrawablesRelative(left, null, icon(view.getContext(),
            open ? R.drawable.hb_up : R.drawable.hb_down,
            view.getTag(R.id.panel_lettering) == null ? MUTED : view.getCurrentTextColor(), 18), null);
    }

    static GradientDrawable surface(Context c, int fill, int stroke, int radius) {
        GradientDrawable d = background(c, fill, radius);
        if (stroke != 0) d.setStroke(Math.max(1, dp(c, 1)), stroke);
        return d;
    }

    static Drawable touch(Context c, int fill, int radius) {
        return new RippleDrawable(ColorStateList.valueOf((MINT & 0xffffff) | 0x35000000),
            background(c, fill, radius), background(c, Color.WHITE, radius));
    }

    static void pad(View v, int x, int y) {
        int h = dp(v.getContext(), x), w = dp(v.getContext(), y);
        v.setPadding(h,w,h,w);
    }

    static LinearLayout row(Context c) {
        LinearLayout layout = new LinearLayout(c);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static void share(LinearLayout row, View item, int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(dp(row.getContext(), gap));
        row.addView(item, lp);
    }

    static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout card(Context context) {
        return card(context, false);
    }

    static LinearLayout card(Context context, boolean blockerPhoto) {
        LinearLayout card = column(context);
        Backdrop.panel(card, blockerPhoto ? 18 : 20, blockerPhoto, false);
        int inset = dp(context, 16);
        card.setPadding(inset, inset, inset, inset);
        return card;
    }

    static TextView label(Context context, CharSequence text, int size, int color, boolean bold) {
        TextView view = new PanelInk.Label(context);
        view.setText(text);
        textStyle(view, size, bold);
        view.setTextColor(color);
        view.setLineSpacing(0, 1.06f);
        return view;
    }

    static TextView heading(Context c, String title) {
        TextView t = label(c, title, 18, TEXT, true);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    static TextView note(Context c, String text) { return label(c, text, 14, MUTED, false); }

    static TextView badge(Context c, String text, int color) {
        TextView t = label(c, text, 12, color, true);
        t.setBackground(background(c, mix(CARD, color, 12), 15));
        pad(t, 10, 5);
        return t;
    }

    static void add(LinearLayout parent, View child, int margin) {
        if (child instanceof CompoundButton) {
            CompoundButton check = (CompoundButton) child;
            textStyle(check, 15, false);
            check.setMinHeight(dp(parent.getContext(), 48));
            check.setTextColor(colors(TEXT, MUTED));
            check.setPaddingRelative(dp(parent.getContext(), 6), 0, 0, 0);
            check.setButtonTintList(new ColorStateList(
                new int[][] {{android.R.attr.state_checked}, {}}, new int[] {MINT, MUTED}));
        } else if (child instanceof SeekBar) {
            SeekBar seek = (SeekBar) child;
            seek.setThumbTintList(ColorStateList.valueOf(MINT));
            seek.setProgressTintList(ColorStateList.valueOf(MINT));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(parent.getContext(), margin);
        parent.addView(child, params);
    }

    static Button button(Context context, String text, Runnable action) {
        Button button = new PanelInk.Action(context);
        button.setAllCaps(false);
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        button.setLetterSpacing(0);
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinHeight(dp(context, 48));
        button.setMinimumHeight(dp(context, 48));
        button.setGravity(Gravity.CENTER);
        button.setBackground(new InsetDrawable(touch(context, mix(CARD, MUTED, light ? 13 : 12), 12), 0, dp(context, 3), 0, dp(context, 3)));
        button.setTextColor(colors(TEXT, mix(CARD, MUTED, 65)));
        pad(button, 11, 10);
        button.setText(text);
        textStyle(button, 14, false);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private static ColorStateList colors(int active, int inactive) {
        return new ColorStateList(new int[][] {{-android.R.attr.state_enabled}, {}}, new int[]{inactive, active});
    }

    static Button primary(Context c, String text, Runnable action) {
        Button button = button(c, text, action);
        emphasis(button);
        return button;
    }

    static void emphasis(Button button) {
        Context c = button.getContext();
        StateListDrawable fill = new StateListDrawable();
        fill.addState(new int[]{-android.R.attr.state_enabled}, background(c, mix(CARD, MUTED, 15), 14));
        fill.addState(new int[]{}, new RippleDrawable(ColorStateList.valueOf(0x33000000), background(c, MINT, 14), null));
        button.setBackground(fill);
        button.setTextColor(colors(BACKGROUND, MUTED));
        textStyle(button, 15, true);
        pad(button, 14, 10);
    }

    static EditText field(Context context, String value, boolean numeric) {
        EditText field = new EditText(context);
        field.setSingleLine();
        field.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER
            : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        textStyle(field, 17, false);
        field.setTextColor(colors(TEXT, MUTED));
        field.setHintTextColor(MUTED);
        field.setBackgroundTintList(null);
        StateListDrawable bg = new StateListDrawable();
        int fill = mix(BACKGROUND, CARD, 40);
        bg.addState(new int[]{android.R.attr.state_focused}, surface(context, fill, MINT, 12));
        bg.addState(new int[]{}, surface(context, fill, mix(CARD,MUTED,32), 12));
        field.setBackground(bg);
        field.setMinHeight(dp(context, 48));
        pad(field, 12, 10);
        field.setText(value);
        if (numeric) field.setSelectAllOnFocus(true);
        return field;
    }

    static int number(EditText input, int minimum, int maximum) {
        try {
            int number = Integer.parseInt(input.getText().toString());
            if (number >= minimum && number <= maximum) {
                return number;
            }
        } catch (NumberFormatException ignored) {
        }
        input.setError("Enter " + minimum + "–" + maximum);
        if (input.isShown()) {
            input.requestFocus();
            Advanced.reveal(input);
        }
        return -1;
    }

    static String duration(long millis) {
        long seconds = Math.max(0, (millis + 999) / 1_000);
        if (seconds < 60) {
            return seconds + " sec";
        }
        long minutes = (seconds + 59) / 60;
        return minutes < 60 ? minutes + " min" : minutes / 60 + " hr " + minutes % 60 + " min";
    }
}
