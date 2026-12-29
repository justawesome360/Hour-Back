package com.justawesome360.comingsoon;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.ContextThemeWrapper;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

// Shown only on a selected app transition. The answer stays in the dialog.
final class IntentPrompt {
    private static Dialog active;

    private IntentPrompt() {}

    static boolean visible() {
        return active != null && active.isShowing();
    }

    static void close() {
        if (active != null) {
            active.dismiss();
            active = null;
        }
    }

    static void show(LimiterService service, String pkg, Limiter rule, Runnable sendHome) {
        if (visible()) {
            return;
        }
        Context theme = new ContextThemeWrapper(service, Ui.theme());
        Dialog dialog = new Dialog(theme, android.R.style.Theme_Material_Dialog_NoActionBar);
        Window window = dialog.getWindow();
        window.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        ScrollView scroll = new ScrollView(theme);
        LinearLayout form = Ui.card(theme);
        scroll.addView(form);
        Backdrop.apply(scroll);
        Ui.add(form, Ui.label(theme, rule.title, 15, Ui.MINT, true), 0);
        Ui.add(form, Ui.label(theme, "Before you open this app", 22, Ui.TEXT, true), 6);
        EditText reason = Forms.field(form, "What are you opening it for?", "", false);
        long minutesLeft = Math.max(1, (rule.remaining() + Limiter.MINUTE - 1) / Limiter.MINUTE);
        EditText minutes = Forms.field(form, "How many minutes do you need?", String.valueOf(Math.min(minutesLeft, 5)), true);
        Ui.add(form, Ui.label(theme, "Your break starts when this session or your remaining time runs out.",
            14, Ui.MUTED, false), 6);
        Ui.add(form, Ui.button(theme, "Continue", () -> {
            if (reason.getText().toString().trim().isEmpty()) {
                reason.setError("Enter a reason to continue");
                reason.requestFocus();
                return;
            }
            int duration = Ui.number(minutes, 1, 10_080);
            if (duration < 1) {
                return;
            }
            long now = System.currentTimeMillis();
            for (Limiter limiter : Store.get(service).limiters.values()) {
                if (limiter.intentional && limiter.accepts(pkg, now)) {
                    limiter.intend(duration);
                }
            }
            close();
        }), 10);
        Ui.add(form, Ui.button(theme, "Go home", dialog::cancel), 2);
        dialog.setOnCancelListener(ignored -> {
            if (active == dialog) {
                close();
                sendHome.run();
            }
        });
        dialog.setContentView(scroll);
        int width = Math.min(Ui.dp(theme, 400), theme.getResources().getDisplayMetrics().widthPixels - Ui.dp(theme, 32));
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        try {
            dialog.show();
            active = dialog;
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException error) {
            Toast.makeText(service, "Could not show the opening prompt.", Toast.LENGTH_SHORT).show();
            sendHome.run();
        }
    }
}
