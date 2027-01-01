package com.justawesome360.comingsoon;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Insets;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.MeasureSpec;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

// Bound the window itself. Transparent padding inside an overlay can still take touches.
final class OverlayWindows {
    static final int DEFAULT_EDGE_DP = 32;

    private OverlayWindows() {}

    @SuppressWarnings("deprecation")
    static int type(Context context) {
        if (!Settings.canDrawOverlays(context)) return WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;
    }

    static Dialog dialog(Context context, boolean overlay) {
        Dialog next = new Dialog(context, android.R.style.Theme_Material_Dialog_NoActionBar) {
            @Override public boolean onTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                    cancel();
                    return true;
                }
                return super.onTouchEvent(event);
            }
        };
        Window window = next.getWindow();
        if (overlay) {
            window.setType(type(context));
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        return next;
    }

    static int width(Context c) {
        int edge = Ui.dp(c, Ui.preferences(c).getInt("edge_space", DEFAULT_EDGE_DP));
        int screen = c.getResources().getDisplayMetrics().widthPixels;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics metrics = c.getSystemService(WindowManager.class).getCurrentWindowMetrics();
            Insets safe = metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()
                | WindowInsets.Type.systemGestures() | WindowInsets.Type.displayCutout());
            screen = metrics.getBounds().width();
            edge = Math.max(edge, Math.max(safe.left, safe.right));
        }
        int usable = Math.max(1, screen - 2 * Math.min(screen / 4, edge));
        int percent = Ui.preferences(c).getInt("popup_width", 92);
        int requested = Math.min(Ui.dp(c, 640), screen * percent / 100);
        return Math.max(1, Math.min(requested, usable));
    }

    // Scope this to live blockers. The intention prompt needs keyboard input,
    // and a preview belongs to the activity that opened it.
    static final class BlockerFrame extends FrameLayout {
        private final boolean coverLauncher;
        private int maxHeight;

        BlockerFrame(Dialog dialog, View card, boolean coverLauncher, boolean timed) {
            super(card.getContext());
            this.coverLauncher = coverLauncher;
            setClickable(coverLauncher);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(card, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            dialog.setContentView(this);

            Window window = dialog.getWindow();
            window.setGravity(Gravity.CENTER);
            window.setElevation(0);
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_SPLIT_TOUCH);
            if (coverLauncher) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
                // Leave key focus with Android. Ordinary menus still handle
                // Back, and automatic re-lock must pause when focus is lost.
                if (!timed) window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            }
            if (Build.VERSION.SDK_INT >= 30) {
                WindowManager.LayoutParams params = window.getAttributes();
                params.setFitInsetsTypes(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                    | WindowInsets.Type.systemGestures());
                params.setFitInsetsIgnoringVisibility(true);
                window.setAttributes(params);
            }
            fit(window);
        }

        @SuppressWarnings("deprecation")
        void fit(Window window) {
            Context c = getContext();
            WindowManager manager = c.getSystemService(WindowManager.class);
            int w, h, barX, barY, gestureX = 0, gestureY = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                WindowMetrics metrics = manager.getCurrentWindowMetrics();
                w = metrics.getBounds().width();
                h = metrics.getBounds().height();
                WindowInsets insets = metrics.getWindowInsets();
                Insets bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
                Insets gestures = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemGestures());
                barX = Math.max(bars.left, bars.right);
                barY = Math.max(bars.top, bars.bottom);
                gestureX = Math.max(gestures.left, gestures.right);
                gestureY = Math.max(gestures.top, gestures.bottom);
            } else {
                // Older devices can move the three buttons to a side in landscape.
                DisplayMetrics real = new DisplayMetrics(), app = new DisplayMetrics();
                manager.getDefaultDisplay().getRealMetrics(real);
                manager.getDefaultDisplay().getMetrics(app);
                w = real.widthPixels;
                h = real.heightPixels;
                barX = Math.max(0, w - app.widthPixels);
                barY = Math.max(0, h - app.heightPixels);
            }
            int edge = Ui.dp(c, Ui.preferences(c).getInt("edge_space", DEFAULT_EDGE_DP));
            int maxWidth = BlockerBounds.span(w, barX, gestureX, edge, 0);
            maxHeight = BlockerBounds.span(h, barY, gestureY, edge, Ui.dp(c, 56));
            int cardWidth = Math.min(maxWidth, OverlayWindows.width(c));
            getChildAt(0).getLayoutParams().width = cardWidth;
            window.setLayout(coverLauncher ? maxWidth : cardWidth,
                coverLauncher ? maxHeight : WindowManager.LayoutParams.WRAP_CONTENT);
            requestLayout();
        }

        @Override protected void onMeasure(int w, int h) {
            if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED || MeasureSpec.getSize(h) > maxHeight)
                h = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
            super.onMeasure(w, h);
        }
    }

    private static int limitHeight(Context context, int h) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int gap = Ui.dp(context, 48);
        int height = metrics.heightPixels;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics m = context.getSystemService(WindowManager.class).getCurrentWindowMetrics();
            Insets insets = m.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()
                | WindowInsets.Type.systemGestures() | WindowInsets.Type.displayCutout());
            gap = Math.max(gap, Math.max(insets.top, insets.bottom) + Ui.dp(context, 8));
            height = m.getBounds().height();
        }
        int limit = height - 2 * Math.min(height / 4, gap);
        if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED
                || MeasureSpec.getSize(h) > limit) {
            return MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
        }
        return h;
    }

    static ScrollView panel(Context context) {
        return new ScrollView(context) {
            @Override protected void onMeasure(int w, int h) {
                super.onMeasure(w, limitHeight(getContext(), h));
            }
        };
    }

    static LinearLayout withHeader(Context context, LinearLayout header, ScrollView menu) {
        LinearLayout layout = new LinearLayout(context) {
            @Override protected void onMeasure(int w, int h) {
                super.onMeasure(w, limitHeight(getContext(), h));
            }
        };
        layout.setOrientation(LinearLayout.VERTICAL);
        Ui.add(layout, header, 0);
        Ui.add(layout, menu, 4);
        return layout;
    }

    static void fit(Window window, Context context) {
        window.setLayout(width(context), WindowManager.LayoutParams.WRAP_CONTENT);
    }
}
