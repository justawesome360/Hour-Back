package com.justawesome360.comingsoon;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Edits a draft sequence. The saved timer only receives a copy when the parent form is saved. */
final class TimerStepsEditor {
    final LinearLayout body;
    private final LinearLayout rows;
    private final Context context;
    private final List<TimerState.Step> steps = new ArrayList<>();
    private final Button add;
    private Runnable changed;

    TimerStepsEditor(LinearLayout parent, TimerState source) {
        context = parent.getContext();
        body = Ui.column(context);
        Ui.add(parent, body, 0);
        Ui.add(body, Ui.note(context, "Tap a stage to edit or remove it. Add breaks as stages. Each round runs the whole list."), 2);
        rows = Ui.column(context);
        Ui.add(body, rows, 6);
        add = Ui.button(context, "Add stage", () -> edit(steps.size()));
        Ui.add(body, add, 2);
        if (source != null && source.custom()) {
            steps.addAll(source.steps);
            render();
        }
    }

    void onChange(Runnable summary) { changed = summary; }

    void initialize(long duration, boolean example) {
        if (!steps.isEmpty()) return;
        if (example) steps.add(new TimerState.Step("Warm up", 60000));
        steps.add(new TimerState.Step("Work", duration > 0 ? duration : 300000));
        if (example) steps.add(new TimerState.Step("Cool down", 60000));
        render();
    }

    long duration() {
        long duration = 0;
        for (TimerState.Step stage : steps) duration += stage.duration;
        return duration;
    }

    TimerState build(int rounds) { return new TimerState(steps, rounds); }

    private void render() {
        rows.removeAllViews();
        for (int i = 0; i < steps.size(); i++) {
            int index = i;
            TimerState.Step step = steps.get(i);
            LinearLayout row = Ui.row(context);
            Button label = Ui.button(context, (i + 1) + ". " + step.name + "\n" + TimerState.format(step.duration),
                () -> edit(index));
            label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            Ui.share(row, label, 0);
            if (steps.size() > 1) {
                arrow(row, i, -1);
                arrow(row, i, 1);
            }
            Ui.add(rows, row, 0);
        }
        add.setEnabled(steps.size() < TimerState.MAX_STEPS);
        add.setText(add.isEnabled() ? "Add stage" : "Maximum of " + TimerState.MAX_STEPS + " stages");
    }

    private void arrow(LinearLayout row, int index, int direction) {
        int target = index + direction;
        boolean up = direction < 0;
        Button button = Ui.button(context, "", () -> {
            Collections.swap(steps, index, target);
            render();
            Advanced.reveal(rows.getChildAt(target));
        });
        button.setContentDescription("Move " + steps.get(index).name + (up ? " up" : " down"));
        button.setEnabled(target >= 0 && target < steps.size());
        button.setCompoundDrawablesRelative(Ui.icon(context, up ? R.drawable.hb_up : R.drawable.hb_down,
            button.isEnabled() ? Ui.MINT : Ui.MUTED, 20), null, null, null);
        Ui.pad(button, 14, 8);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(context, 48), -2);
        lp.setMarginStart(Ui.dp(context, 4));
        row.addView(button, lp);
    }

    private void edit(int index) {
        boolean adding = index == steps.size();
        TimerState.Step step = adding ? null : steps.get(index);
        LinearLayout form = Ui.column(context);
        Ui.pad(form, 16, 8);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(form);
        EditText name = Forms.field(form, "Stage name", adding ? "" : step.name, false);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(TimerState.Step.NAME_LIMIT)});
        name.setHint("e.g. Stretch, sprint, rest");
        TimerEditor.DurationFields duration = new TimerEditor.DurationFields(form, adding ? 60000 : step.duration, "Stage ");
        AlertDialog.Builder builder = new AlertDialog.Builder(context)
            .setTitle(adding ? "New stage" : "Edit stage " + (index + 1)).setView(scroll)
            .setNegativeButton("Cancel", null).setPositiveButton(adding ? "Add" : "Done", null);
        if (!adding && steps.size() > 1) {
            builder.setNeutralButton("Remove", (d, which) -> {
                steps.remove(index);
                render();
                changed.run();
            });
        }
        AlertDialog dialog = builder.create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        Backdrop.style(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) {
                name.setError("Give this stage a name.");
                name.requestFocus();
                return;
            }
            long length = duration.read(true);
            if (length < 0) return;
            if (length == 0) {
                duration.seconds.setError("Set at least one second.");
                duration.seconds.requestFocus();
                return;
            }
            TimerState.Step replacement = new TimerState.Step(title, length);
            if (adding) steps.add(replacement); else steps.set(index, replacement);
            dialog.dismiss();
            render();
            changed.run();
            Advanced.reveal(rows.getChildAt(index));
        });
    }
}
