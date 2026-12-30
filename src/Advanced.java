package com.justawesome360.comingsoon;

import android.content.Context;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.ViewTreeObserver;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

// Hide the existing views so folding a section never discards unfinished edits.
final class Advanced {
    interface Listener { void changed(boolean expanded); }

    final LinearLayout body;
    private final Button header;
    private final android.widget.TextView details;
    private final String summary;
    private final Listener listener;

    Advanced(LinearLayout parent, String summary) {
        this(parent, summary, false, null);
    }

    Advanced(LinearLayout parent, String summary, boolean expanded, Listener listener) {
        Context context = parent.getContext();
        this.summary = summary;
        this.listener = listener;
        LinearLayout group = Ui.column(context);
        group.setBackground(Ui.surface(context, Backdrop.cardColor(context, false), Ui.line(), 16));
        Ui.add(parent, group, 12);
        body = Ui.column(context);
        header = Ui.button(context, "", () -> {
            boolean opening = body.getVisibility() != View.VISIBLE;
            toggle(opening);
            if (opening) reveal(body);
        });
        Ui.textStyle(header, 16, true);
        header.setTextColor(Ui.MINT);
        header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        int inset = Ui.dp(context, 12);
        header.setPadding(inset, inset, inset, inset);
        header.setMinHeight(Ui.dp(context, 48));
        header.setBackground(Ui.touch(context, 0, 16));
        Ui.leading(header, R.drawable.hb_tune, Ui.MINT);
        Ui.add(group, header, 0);
        details = Ui.label(context, summary, 13, Ui.MUTED, false);
        details.setPadding(inset, 0, inset, inset);
        details.setOnClickListener(v -> header.performClick());
        details.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Ui.add(group, details, 0);
        body.setPadding(inset, 0, inset, inset);
        Ui.add(group, body, 0);
        toggle(expanded);
    }

    void show() { toggle(true); }

    // Opening a group near the bottom of a phone screen should bring the first
    // controls into view. Wait for layout so the bounds include the new rows.
    static void reveal(View field) {
        field.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                field.getViewTreeObserver().removeOnPreDrawListener(this);
                // Let a focused text field finish positioning its caret first.
                field.post(() -> {
                    if (!field.isShown()) return;
                    Rect bounds = new Rect();
                    field.getDrawingRect(bounds);
                    bounds.top -= Ui.dp(field.getContext(), 24);
                    bounds.bottom = Math.min(bounds.bottom, Ui.dp(field.getContext(), 180));
                    field.requestRectangleOnScreen(bounds, false);
                });
                return true;
            }
        });
        field.invalidate();
    }

    private boolean manual, filtering;

    void filter(boolean show) {
        filtering = show;
        header.setVisibility(show ? View.GONE : View.VISIBLE);
        details.setVisibility(show ? View.GONE : View.VISIBLE);
        display(manual || show);
    }

    private void toggle(boolean expanded) {
        manual = expanded;
        display(expanded || filtering);
        if (listener != null) listener.changed(expanded);
    }

    private void display(boolean expanded) {
        body.setVisibility(expanded ? View.VISIBLE : View.GONE);
        header.setText("Advanced features");
        Ui.arrow(header, expanded);
        header.setContentDescription("Advanced features, " + (expanded ? "expanded" : "collapsed") + ". " + summary);
    }
}
