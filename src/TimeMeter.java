package com.justawesome360.comingsoon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The adjacent text carries the exact value for TalkBack. */
final class TimeMeter extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int tint;
    private float fraction;

    TimeMeter(Context c, int tint) {
        super(c);
        this.tint = tint;
        setMinimumHeight(Ui.dp(c, 7));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // A short list gets a second, bounded pass from ScrollView.fillViewport.
        // View's default AT_MOST height would push the buttons below the viewport.
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthSpec),
            resolveSize(getSuggestedMinimumHeight(), heightSpec));
    }

    void remaining(long millis, long total) {
        float value = Math.min(1f, Math.max(0f, millis / (float)total));
        if (fraction != value) {
            fraction = value;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas c) {
        int h = getHeight(), w = getWidth();
        brush.setColor(Ui.mix(Ui.CARD, Ui.MUTED, 20));
        c.drawRoundRect(0,0,w,h,h,h,brush);
        brush.setColor(tint);
        c.drawRoundRect(0,0,w*fraction,h,h,h,brush);
    }
}
