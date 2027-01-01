package com.justawesome360.comingsoon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared navigation, section headers and empty states. */
final class HomeUi {
    static final String[] TABS = {"Limiters", "Reminders", "Alarms", "Timers", "Stats", "Settings"};
    private static final int[] ICONS = {R.drawable.hb_limits, R.drawable.hb_bell, R.drawable.hb_alarm,
        R.drawable.hb_timer, R.drawable.hb_stats, R.drawable.hb_settings};
    private static final String[] CREATE = {"Add limiter", "Add reminder", "Add alarm", "Add timer"};

    private HomeUi() {}

    static Button toolbar(LinearLayout bar, Runnable unlock, Runnable tools) {
        Context c = bar.getContext();
        Ui.pad(bar, 14, 4);
        TextView brand = Ui.label(c, "Hour Back", 19, Ui.TEXT, true);
        Ui.leading(brand, R.drawable.hb_limits, Ui.MINT);
        brand.setSingleLine();
        brand.setEllipsize(TextUtils.TruncateAt.END);
        Ui.share(bar, brand, 0);
        Button emergency = Ui.button(c, "Unlock", unlock);
        emergency.setContentDescription("Emergency unlock");
        if (Build.VERSION.SDK_INT >= 26) emergency.setTooltipText("Emergency unlock");
        emergency.setTextColor(Ui.AMBER);
        Ui.leading(emergency, R.drawable.hb_unlock, Ui.AMBER);
        bar.addView(emergency);
        Button menu = Ui.button(c, "Tools", tools);
        Ui.leading(menu, R.drawable.hb_tools, Ui.MUTED);
        menu.setBackground(Ui.touch(c, 0, 12));
        bar.addView(menu);
        // Compact the accessory buttons before sacrificing the page title.
        float width = c.getResources().getConfiguration().screenWidthDp;
        float scale = c.getResources().getConfiguration().fontScale * Ui.preferences(c).getInt("font_size",100) / 100f;
        if (width < 350 || scale > 1.08f) {
            menu.setText("");
            menu.setContentDescription("Tools");
            menu.setMinWidth(Ui.dp(c,48));
            menu.setCompoundDrawablePadding(0);
            if (Build.VERSION.SDK_INT >= 26) menu.setTooltipText("Tools");
            if (width < 245 * scale + 48) {
                brand.setText("");
                brand.setContentDescription("Hour Back");
            }
        }
        return emergency;
    }

    static LinearLayout nav(Context c) {
        LinearLayout nav = Ui.row(c);
        nav.setBackgroundColor(Ui.CARD);
        Ui.pad(nav, 2, 4);
        return nav;
    }

    static void tab(Button b, int index, boolean active) {
        Context c = b.getContext();
        int tint = active ? Ui.MINT : Ui.MUTED;
        b.setSelected(active);
        b.setBackground(Ui.touch(c, 0, 18));
        b.setTextColor(tint);
        Ui.textStyle(b, c.getResources().getConfiguration().screenWidthDp < 390 ? 11 : 12, active);
        b.setSingleLine();
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setContentDescription(TABS[index]);
        b.setText(TABS[index]);
        b.setCompoundDrawablePadding(Ui.dp(c, 3));
        Ui.pad(b, 0, 4);
        int w = Ui.dp(c, 44), h = Ui.dp(c, 30), side = Ui.dp(c, 21);
        LayerDrawable icon = new LayerDrawable(new Drawable[]{
            Ui.background(c, active ? Ui.mix(Ui.CARD, Ui.MINT, 16) : 0, 16),
            Ui.icon(c, ICONS[index], tint, 21)});
        int x = (w-side)/2, y = (h-side)/2;
        icon.setLayerInset(1,x,y,x,y);
        icon.setBounds(0,0,w,h);
        b.setCompoundDrawables(null,icon,null,null);
        b.setMinHeight(Ui.dp(c,60));
    }

    static void title(LinearLayout content, int tab, Runnable create, boolean enabled) {
        Context c = content.getContext();
        LinearLayout row = Ui.row(c);
        if (PanelStyle.read(Ui.preferences(c)).custom()) {
            Backdrop.panel(row, 16, false, false);
            Ui.pad(row, 12, 5);
        }
        TextView text = Ui.label(c, TABS[tab], 28, Ui.TEXT, true);
        if (Build.VERSION.SDK_INT >= 28) text.setAccessibilityHeading(true);
        Ui.share(row, text, 0);
        if (create != null) {
            Button add = add(c, tab, enabled, create);
            if (c.getResources().getConfiguration().screenWidthDp < 360 ||
                    c.getResources().getConfiguration().fontScale > 1.1f ||
                    Ui.preferences(c).getInt("font_size",100) > 110) {
                add.setContentDescription(CREATE[tab]);
                add.setText("Add");
            }
            row.addView(add);
        }
        Ui.add(content, row, 4);
    }

    private static Button add(Context c, int tab, boolean enabled, Runnable create) {
        Button add = Ui.primary(c, CREATE[tab], create);
        add.setEnabled(enabled);
        Ui.leading(add, R.drawable.hb_plus, enabled ? Ui.BACKGROUND : Ui.MUTED);
        return add;
    }

    static void empty(LinearLayout content, int tab, boolean enabled, Runnable create) {
        Context c = content.getContext();
        String[] titles = {"Set your first limit", "Plan a reminder", "Set your first alarm"};
        String[] tips = {
            "Choose which apps share a time limit, then set how long your break lasts.",
            "Pick a date and time or a delay from now. Add a repeat if you need one.",
            "Choose a time and a sound. You can set a snooze or repeat on specific days."
        };
        LinearLayout card = Ui.card(c);
        card.setPadding(0,0,0,0);
        card.setClipToOutline(true);
        card.addView(new Landscape(c, tab), new LinearLayout.LayoutParams(-1,Ui.dp(c,102)));
        LinearLayout body = Ui.column(c);
        Ui.pad(body, 18, 15);
        Ui.add(body, Ui.label(c, titles[tab], 21, Ui.TEXT, true), 0);
        Ui.add(body, Ui.note(c, tips[tab]), 4);
        Ui.add(body, add(c, tab, enabled, create), 14);
        Ui.add(card, body, 0);
        Ui.add(content, card, 12);
    }

    // A small, scalable illustration for each tab. All colors follow the selected accent.
    private static final class Landscape extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final Drawable mark;
        private final int ink = Ui.mix(Ui.CARD, Ui.MINT, 8);
        private final int accent = Ui.MINT;
        private final int gold = Ui.AMBER;
        private final int type;

        Landscape(Context c, int type) {
            super(c);
            this.type = type;
            mark = Ui.icon(c, ICONS[type], Ui.BACKGROUND, 43);
            mark.setBounds(-22,-22,22,22);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            brush.setShader(new LinearGradient(0,0,0,h, ink, Ui.mix(ink, accent, 38), Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas canvas) {
            float scale = getHeight() / 102f;
            float half = getWidth() / (2 * scale);
            canvas.drawRect(0,0,getWidth(),getHeight(),brush);
            canvas.save();
            canvas.translate(getWidth()/2f,0);
            canvas.scale(scale,scale);
            Shader sky = brush.getShader();
            brush.setShader(null);
            brush.setColor(Ui.mix(ink, accent, 50));
            shape.rewind();
            shape.moveTo(-half, 53);
            shape.cubicTo(-83,23,-63,88,7,72);
            shape.cubicTo(74,56,99,29,half,44);
            shape.lineTo(half,103);
            shape.lineTo(-half,103);
            canvas.drawPath(shape,brush);
            brush.setColor(Ui.mix(ink, accent, 26));
            shape.rewind();
            shape.moveTo(-half, 69);
            shape.cubicTo(-95,94,-56,43,13,61);
            shape.cubicTo(76,81,118,69,half,62);
            shape.lineTo(half,103);
            shape.lineTo(-half,103);
            canvas.drawPath(shape,brush);
            brush.setColor(ink);
            shape.rewind();
            shape.moveTo(-half, 86);
            shape.cubicTo(-63,68,38,124,half,74);
            shape.lineTo(half,103);
            shape.lineTo(-half,103);
            canvas.drawPath(shape,brush);
            brush.setColor(accent);
            canvas.drawCircle(-65,32,1.6f,brush);
            canvas.drawCircle(-119,18,1.2f,brush);
            canvas.drawCircle(96,33,1.2f,brush);
            canvas.drawCircle(44,19,1.4f,brush);
            brush.setColor(gold);
            sparkle(canvas, -91, 30, 6);
            sparkle(canvas, 72, 24, 5);
            sparkle(canvas, 53, 45, 3);
            canvas.translate(0,51);
            brush.setColor(Ui.mix(ink, accent, 24));
            canvas.drawCircle(0,0,41,brush);
            brush.setColor(ink);
            canvas.drawCircle(0,0,36,brush);
            brush.setColor(type == 2 ? gold : accent);
            canvas.drawCircle(0,0,33,brush);
            mark.draw(canvas);
            canvas.restore();
            brush.setShader(sky);
        }

        private void sparkle(Canvas canvas, float x, float y, float r) {
            shape.rewind();
            shape.moveTo(x,y-r*1.4f);
            shape.lineTo(x+r*.3f,y-r*.32f);
            shape.lineTo(x+r,y);
            shape.lineTo(x+r*.3f,y+r*.32f);
            shape.lineTo(x,y+r*1.4f);
            shape.lineTo(x-r*.3f,y+r*.32f);
            shape.lineTo(x-r,y);
            shape.lineTo(x-r*.3f,y-r*.32f);
            shape.close();
            canvas.drawPath(shape,brush);
        }
    }
}
