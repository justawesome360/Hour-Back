package com.justawesome360.comingsoon;

import android.app.Activity;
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
    static int BACKGROUND = 0xff101815;
    static int CARD = 0xff1e2d26;
    static int MINT = 0xff87e5bc;
    static int TEXT = 0xfff1f9f4;
    static int MUTED = 0xffb5cdc1;
    static int AMBER = 0xffffc687;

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
        BACKGROUND = light ? 0xfff3f7f5 : mode == 2 ? Color.BLACK : 0xff101815;
        CARD = light ? Color.WHITE : mode == 2 ? 0xff111111 : 0xff1e2d26;
        TEXT = light ? 0xff112720 : 0xfff1f9f4;
        MUTED = light ? 0xff415c51 : 0xffb5cdc1;
        AMBER = light ? 0xff88440c : 0xffffc687;
        MINT = accessibleAccent(prefs.getInt("accent", light ? 0xff106646 : 0xff87e5bc));
        typeScale = prefs.getInt("font_size", 100) / 100f;
        int font = prefs.getInt("font", 0);
        typeface = font == FAMILIES.length ? LocalFont.get(context) : Typeface.create(FAMILIES[font], Typeface.NORMAL);
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            activity.setTheme(theme());
            activity.getWindow().setStatusBarColor(BACKGROUND);
            // Android 6 and 7 always draw white navigation icons.
            activity.getWindow().setNavigationBarColor(light && Build.VERSION.SDK_INT < 26 ? 0xff101815 : BACKGROUND);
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

    static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout card(Context context) {
        LinearLayout card = column(context);
        card.setBackground(background(context, Backdrop.hasPhoto(context) ? CARD & 0x90ffffff : CARD, 18));
        int inset = dp(context, 16);
        card.setPadding(inset, inset, inset, inset);
        return card;
    }

    static TextView label(Context context, CharSequence text, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        textStyle(view, size, bold);
        view.setTextColor(color);
        return view;
    }

    static void add(LinearLayout parent, View child, int margin) {
        if (child instanceof CompoundButton) {
            CompoundButton check = (CompoundButton) child;
            textStyle(check, 15, false);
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
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(text);
        textStyle(button, 14, false);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    static EditText field(Context context, String value, boolean numeric) {
        EditText field = new EditText(context);
        field.setSingleLine();
        field.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER
            : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        textStyle(field, 17, false);
        field.setText(value);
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
