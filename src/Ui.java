package com.justawesome360.comingsoon;

import android.content.Context;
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
    static final int BACKGROUND = Color.rgb(16, 24, 21);
    static final int CARD = Color.rgb(30, 45, 38);
    static final int MINT = Color.rgb(135, 229, 188);
    static final int TEXT = Color.rgb(241, 249, 244);
    static final int MUTED = Color.rgb(181, 205, 193);
    static final int AMBER = Color.rgb(255, 198, 135);

    private Ui() {}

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
        card.setBackground(background(context, Backdrop.hasPhoto(context) ? 0x801e2d26 : CARD, 18));
        int inset = dp(context, 16);
        card.setPadding(inset, inset, inset, inset);
        return card;
    }

    static TextView label(Context context, CharSequence text, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return view;
    }

    static void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(parent.getContext(), margin);
        parent.addView(child, params);
    }

    static Button button(Context context, String text, Runnable action) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(text);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    static EditText field(Context context, String value, boolean numeric) {
        EditText field = new EditText(context);
        field.setSingleLine();
        field.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER
            : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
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
