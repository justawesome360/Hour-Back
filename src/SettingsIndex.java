package com.justawesome360.comingsoon;

import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

/** Filters existing groups in place. Searching cannot discard edits or alter the saved group order. */
final class SettingsIndex {
    private final MainActivity activity;
    private final LinearLayout parent;
    private final Set<String> opened;
    private final ArrayList<Entry> entries = new ArrayList<>();
    private final EditText query;
    private final TextView none;
    private Advanced advanced;
    private boolean inAdvanced;

    private static final class Entry {
        final String words;
        final View view;
        final boolean advanced;
        Entry(String terms, View item, boolean advanced) {
            words = terms.toLowerCase(Locale.ROOT);
            view = item;
            this.advanced = advanced;
        }
    }

    SettingsIndex(MainActivity a, LinearLayout parent, Set<String> opened) {
        this.activity = a;
        this.parent = parent;
        this.opened = opened;
        query = Ui.field(a, "", false);
        query.setHint("Find a setting");
        query.setContentDescription("Find a setting");
        query.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        Ui.leading(query, R.drawable.hb_search, Ui.MUTED);
        Ui.add(parent, query, 12);
        none = Ui.note(a, "No matching settings. Try “sound”, “theme” or “backup”.");
        none.setVisibility(View.GONE);
        Ui.add(parent, none, 10);
    }

    void advanced() {
        advanced = activity.advanced(parent, "Time bank, popup launcher, emergency unlock, fonts and backups");
        inAdvanced = true;
    }

    void endAdvanced() { inAdvanced = false; }

    void finish() {
        query.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                activity.settingsQuery = s.toString();
                filter(activity.settingsQuery.trim().toLowerCase(Locale.ROOT));
            }
        });
        if (!activity.settingsQuery.isEmpty()) {
            query.setText(activity.settingsQuery);
            query.setSelection(query.length());
        }
    }

    private void filter(String phrase) {
        boolean found = false, showAdvanced = false;
        for (Entry e : entries) {
            boolean matches = true;
            for (String word : phrase.split("\\s+")) if (!e.words.contains(word)) matches = false;
            e.view.setVisibility(matches ? View.VISIBLE : View.GONE);
            found |= matches;
            showAdvanced |= matches && e.advanced;
        }
        none.setVisibility(found ? View.GONE : View.VISIBLE);
        ((View)advanced.body.getParent()).setVisibility(showAdvanced ? View.VISIBLE : View.GONE);
        advanced.filter(showAdvanced && !phrase.isEmpty());
    }

    void link(int icon, String label, String description, String terms, Runnable action) {
        entry(icon, label, description, terms, action);
    }

    LinearLayout group(int icon, String label, String description, String terms) {
        return entry(icon, label, description, terms, null);
    }

    LinearLayout panel(String terms) {
        LinearLayout group = Ui.column(activity);
        Backdrop.panel(group, 16, false, true);
        Ui.add(inAdvanced ? advanced.body : parent, group, 9);
        entries.add(new Entry(terms, group, inAdvanced));
        return group;
    }

    private LinearLayout entry(int icon, String name, String detail, String terms, Runnable action) {
        LinearLayout group = panel(name + " " + detail + " " + terms);
        LinearLayout header = Ui.row(activity);
        // Keep the way back to the contrast controls readable, even with a
        // white photo and both the wallpaper tint and panel opacity at zero.
        int fill = 0;
        if (icon == R.drawable.hb_panels) {
            SharedPreferences prefs = Ui.preferences(activity);
            PanelStyle style = PanelStyle.read(prefs);
            boolean photo = prefs.contains("photo");
            int dim = prefs.getInt("dim", Backdrop.DEFAULT_DIM);
            boolean hardToRead = style.text != 0 && PanelColors.contrast(style.text,
                PanelColors.background(style, photo, dim, Ui.BACKGROUND)) < 4.5;
            if (hardToRead || (photo && dim < 60 && (!style.custom() || style.opacity < 70))) {
                fill = Ui.CARD;
                header.setTag(R.id.panel_ink, Boolean.FALSE);
            }
        }
        header.setBackground(Ui.touch(activity, fill, 16));
        Ui.pad(header, 13, 13);
        header.setFocusable(true);
        header.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        TextView glyph = new TextView(activity);
        glyph.setBackground(Ui.background(activity, Ui.mix(Ui.CARD, Ui.MINT, 12), 12));
        glyph.setCompoundDrawables(Ui.icon(activity,icon,Ui.MINT,20),null,null,null);
        Ui.pad(glyph,9,9);
        header.addView(glyph, new LinearLayout.LayoutParams(Ui.dp(activity,38),Ui.dp(activity,38)));
        LinearLayout words = Ui.column(activity);
        Ui.add(words, Ui.label(activity,name,16,Ui.TEXT,true),0);
        Ui.add(words, Ui.label(activity,detail,13,Ui.MUTED,false),2);
        Ui.share(header,words,12);
        TextView arrow = Ui.label(activity,"",13,Ui.MUTED,false);
        arrow.setGravity(Gravity.CENTER);
        header.addView(arrow);
        Ui.add(group,header,0);
        if (action != null) {
            header.setContentDescription(name + ". " + detail);
            arrow.setCompoundDrawablesRelative(null,null,Ui.icon(activity,R.drawable.hb_forward,Ui.MUTED,18),null);
            header.setOnClickListener(v -> action.run());
            return null;
        }
        LinearLayout body = Ui.column(activity);
        int gap = Ui.dp(activity,10);
        body.setPadding(gap,0,gap,gap);
        Ui.add(group,body,0);
        Runnable apply = () -> {
            boolean open = opened.contains(name);
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            header.setContentDescription(name + ", " + (open ? "expanded" : "collapsed") + ". " + detail);
            Ui.arrow(arrow,open);
        };
        header.setOnClickListener(v -> {
            activity.getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(query.getWindowToken(), 0);
            if (!opened.remove(name)) opened.add(name);
            apply.run();
            if (opened.contains(name)) Advanced.reveal(body);
        });
        apply.run();
        return body;
    }
}
