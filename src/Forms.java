package com.justawesome360.comingsoon;

import android.widget.ArrayAdapter;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

final class Forms {
    private Forms() {}

    static EditText field(LinearLayout parent, String label, String value, boolean numeric) {
        Ui.add(parent, Ui.label(parent.getContext(), label, 14, Ui.MUTED, false), 10);
        EditText input = Ui.field(parent.getContext(), value, numeric);
        input.setContentDescription(label);
        Ui.add(parent, input, 4);
        return input;
    }

    static CheckBox check(LinearLayout parent, String label, boolean value) {
        CheckBox check = new PanelInk.Check(parent.getContext());
        check.setText(label);
        check.setChecked(value);
        Ui.add(parent, check, 4);
        return check;
    }

    static Spinner spinner(LinearLayout parent, String label, String[] options, int position) {
        Context c = parent.getContext();
        Ui.add(parent, Ui.label(c, label, 14, Ui.MUTED, false), 10);
        Spinner spinner = new Spinner(c, Spinner.MODE_DROPDOWN);
        spinner.setContentDescription(label);
        spinner.setBackgroundTintList(null);
        spinner.setBackground(Ui.surface(c, Ui.mix(Ui.BACKGROUND, Ui.CARD, 40), Ui.mix(Ui.CARD, Ui.MUTED, 32), 12));
        spinner.setPadding(0, 0, 0, 0);
        spinner.setPopupBackgroundDrawable(new ColorDrawable(Ui.CARD));
        spinner.setDropDownWidth(ViewGroup.LayoutParams.MATCH_PARENT);
        spinner.setAdapter(new ArrayAdapter<String>(c, android.R.layout.simple_spinner_item, options) {
            private View item(int i, boolean list) {
                boolean selected = list && spinner.getSelectedItemPosition() == i;
                TextView text = Ui.label(c, getItem(i), 15, selected ? Ui.MINT : Ui.TEXT, selected);
                text.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                text.setLineSpacing(0, 1);
                text.setMinHeight(Ui.dp(c, 48));
                Ui.pad(text, 12, 10);
                text.setCompoundDrawablePadding(Ui.dp(c, 8));
                if (!list || selected) text.setCompoundDrawablesRelative(null, null,
                    Ui.icon(c, list ? R.drawable.hb_tick : R.drawable.hb_down, list ? Ui.MINT : Ui.MUTED, 18), null);
                return text;
            }
            @Override public View getView(int i, View convert, ViewGroup parent) { return item(i, false); }
            @Override public View getDropDownView(int i, View convert, ViewGroup parent) { return item(i, true); }
        });
        spinner.setSelection(position);
        spinner.setMinimumHeight(Ui.dp(c, 48));
        Ui.add(parent, spinner, 4);
        return spinner;
    }
}
