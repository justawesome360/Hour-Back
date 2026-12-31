package com.justawesome360.comingsoon;

import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.TextView;

// One small, touch-through badge shared by all active countdowns. The service
// supplies the actual usage balance on every sample and foreground change.
final class Countdown {
    private final LimiterService service;
    private TextView badge;
    private int displayed = -1;
    private final Runnable showZero = () -> {
        if (badge != null && displayed == 1) display(0);
    };

    Countdown(LimiterService service) {
        this.service = service;
    }

    void update(Store store, ForegroundUsage usage, long now) {
        String foreground = usage.current();
        boolean recents = Limiter.RECENTS.equals(foreground);
        if (foreground == null || (foreground.startsWith(":") && !recents) || store.unlocked(now)
                || IntentPrompt.visible()) {
            close();
            return;
        }
        // For overlapping rules, show the earliest visible deadline. Never
        // display time available if another limiter has already blocked the app.
        Limiter next = null;
        int seconds = -1;
        for (Limiter rule : store.limiters.values()) {
            if (recents ? !Limiter.RECENTS.equals(usage.screenFor(rule)) : !rule.packages.contains(foreground)) continue;
            if (store.bypass(rule, foreground, now)) continue;
            if (!recents && rule.blocked(now)) {
                close();
                return;
            }
            int left = rule.countdownSeconds(foreground, now);
            if (left >= 0 && (next == null || rule.remaining() < next.remaining())) {
                next = rule;
                seconds = left;
            }
        }
        if (next == null) {
            close();
            return;
        }
        if (badge == null && !attach()) return;
        badge.removeCallbacks(showZero);
        display(seconds);
        // At 1 Hz the next service sample can be the block itself. Show the
        // rounded zero during the final half-second without delaying the block.
        if (seconds == 1 && next.countdownEnd == 0) {
            badge.postDelayed(showZero, next.remaining() - 499);
        }
    }

    private void display(int seconds) {
        if (displayed != seconds) {
            displayed = seconds;
            badge.setText(seconds + "s left");
        }
    }

    private boolean attach() {
        TextView label = Ui.label(service, "", 15, Ui.TEXT, true);
        label.setSingleLine();
        label.setGravity(Gravity.CENTER);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int x = Ui.dp(service, 14), y = Ui.dp(service, 6);
        label.setPadding(x, y, x, y);
        GradientDrawable background = Ui.background(service, Ui.CARD, 24);
        background.setStroke(Ui.dp(service, 1), Ui.MINT);
        label.setBackground(background);
        LayoutParams layout = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            OverlayWindows.type(service), LayoutParams.FLAG_NOT_FOCUSABLE
            | LayoutParams.FLAG_NOT_TOUCHABLE | LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 31 && layout.type == LayoutParams.TYPE_APPLICATION_OVERLAY) {
            // Untrusted window touches are blocked above Android's opacity threshold.
            layout.alpha = service.getSystemService(android.hardware.input.InputManager.class)
                .getMaximumObscuringOpacityForTouch();
        }
        layout.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        layout.y = Ui.dp(service, 10);
        if (Build.VERSION.SDK_INT >= 28) {
            layout.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            layout.setFitInsetsTypes(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            layout.setFitInsetsIgnoringVisibility(true);
        }
        try {
            service.getSystemService(WindowManager.class).addView(label, layout);
            badge = label;
            return true;
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException | SecurityException error) {
            // Losing the overlay token must not stop the limiter.
            return false;
        }
    }

    void close() {
        if (badge == null) return;
        badge.removeCallbacks(showZero);
        try {
            service.getSystemService(WindowManager.class).removeViewImmediate(badge);
        } catch (IllegalArgumentException detached) {
            // Android may have removed the window when the service disconnected.
        }
        badge = null;
        displayed = -1;
    }
}
