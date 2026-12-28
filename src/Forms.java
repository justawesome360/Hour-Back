package com.justawesome360.comingsoon;

import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

final class Forms {
    private Forms() {}

    static EditText field(LinearLayout parent, String label, String value, boolean numeric) {
        Ui.add(parent, Ui.label(parent.getContext(), label, 14, Ui.MUTED, false), 7);
        EditText input = Ui.field(parent.getContext(), value, numeric);
        input.setContentDescription(label);
        Ui.add(parent, input, 0);
        return input;
    }

    static CheckBox check(LinearLayout parent, String label, boolean value) {
        CheckBox check = new CheckBox(parent.getContext());
        check.setText(label);
        check.setChecked(value);
        Ui.add(parent, check, 4);
        return check;
    }

    static Spinner spinner(LinearLayout parent, String label, String[] options, int position) {
        Ui.add(parent, Ui.label(parent.getContext(), label, 14, Ui.MUTED, false), 8);
        Spinner spinner = new Spinner(parent.getContext());
        spinner.setContentDescription(label);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(parent.getContext(), android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(position);
        spinner.setMinimumHeight(Ui.dp(parent.getContext(), 48));
        Ui.add(parent, spinner, 0);
        return spinner;
    }

}
