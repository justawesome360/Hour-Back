package com.justawesome360.comingsoon;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.security.SecureRandom;

public final class EmergencyActivity extends Activity {
    static boolean visible;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        showChallenge();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showChallenge();
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        AlertService.refreshIfRunning();
    }

    @Override
    protected void onPause() {
        visible = false;
        AlertService.refreshIfRunning();
        super.onPause();
    }

    private void showChallenge() {
        Store store = Store.get(this);
        boolean change = getIntent().getBooleanExtra(Emergency.CHANGE, false);
        int length = store.challengeLength;
        if (change && store.allLocked()) {
            finish();
            return;
        }
        SecureRandom random = new SecureRandom();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append((char) ('a' + random.nextInt(26)));
        }
        String solution = text.toString();
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Ui.BACKGROUND);
        Backdrop.apply(scroll);
        LinearLayout form = Ui.column(this);
        int inset = Ui.dp(this, 22);
        form.setPadding(inset, inset, inset, inset);
        scroll.addView(form);
        Ui.add(form, Ui.label(this, change ? "Unlock requirement" : "Emergency unlock", 26, Ui.TEXT, true), 8);
        String explanation = change ? "Type the current challenge to change the number of letters."
            : "Type the letters to suspend all limits and silence current alerts. Active blocks resume with their remaining time.";
        Ui.add(form, Ui.label(this, explanation, 16, Ui.MUTED, false), 12);
        TextView challenge = Ui.label(this, solution.replaceAll("(.{5})(?=.)", "$1 "), 23, Ui.MINT, true);
        challenge.setTypeface(Typeface.MONOSPACE);
        challenge.setTextIsSelectable(false);
        challenge.setGravity(Gravity.CENTER);
        Ui.add(form, challenge, 20);
        EditText entry = Ui.field(this, "", false);
        entry.setHint("Enter " + length + " letters");
        entry.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        Ui.add(form, entry, 8);
        EditText amount = Forms.field(form, change ? "New number of letters (1–100)" : "Relock after",
            change ? String.valueOf(length) : "1", true);
        Spinner unit = change ? null : Forms.spinner(form, "Time unit", new String[]{"Seconds", "Minutes", "Hours"}, 1);
        Ui.add(form, Ui.button(this, change ? "Save requirement" : "Unlock now", () -> {
            if (length != store.challengeLength || (change && store.allLocked())) {
                toast("Settings changed. Please try again.");
                finish();
                return;
            }
            String answer = entry.getText().toString().replace(" ", "");
            if (!solution.equalsIgnoreCase(answer)) {
                entry.setError("Check the letters and try again");
                return;
            }
            int number = Ui.number(amount, 1, change ? 100 : 1_000_000);
            if (number < 1) {
                return;
            }
            if (change) {
                store.challengeLength = number;
                store.saveSettings();
                toast("Emergency unlock now requires " + number + " letters.");
            } else {
                long[] scales = {1_000L, Limiter.MINUTE, 60 * Limiter.MINUTE};
                long duration = number * scales[unit.getSelectedItemPosition()];
                store.unlockFor(duration);
                Alerts.silence(this);
                toast("Unlocked for " + Ui.duration(duration));
            }
            finish();
        }), 16);
        Ui.add(form, Ui.button(this, "Cancel", this::finish), 0);
        setContentView(scroll);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
