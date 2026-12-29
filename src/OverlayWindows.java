package com.justawesome360.comingsoon;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Insets;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View.MeasureSpec;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.LinearLayout;
import android.widget.ScrollView;

// Bound the window itself. Transparent padding inside an overlay can still take touches.
final class OverlayWindows {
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
        int edge = Ui.dp(c, Ui.preferences(c).getInt("edge_space", 28));
        int screen = c.getResources().getDisplayMetrics().widthPixels;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics metrics = c.getSystemService(WindowManager.class).getCurrentWindowMetrics();
            Insets safe = metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()
                | WindowInsets.Type.systemGestures() | WindowInsets.Type.displayCutout());
            screen = metrics.getBounds().width();
            edge = Math.max(edge, Math.max(safe.left, safe.right));
        }
        int percent = Ui.preferences(c).getInt("popup_width", 92);
        int requested = Math.min(Ui.dp(c, 640), screen * percent / 100);
        return Math.max(1, Math.min(requested, screen - 2 * Math.min(screen / 4, edge)));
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
