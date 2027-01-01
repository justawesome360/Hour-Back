package com.justawesome360.comingsoon;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.NoCopySpan;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.style.CharacterStyle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.security.SecureRandom;
import android.content.SharedPreferences;
import android.content.Context;
import java.util.*;
import java.text.DateFormat;

public final class EmergencyActivity extends Activity {
    static boolean visible;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        SettingsExtras.init(this);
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

    private static final String[] TYPES = {"Random letters","Random words","Math","Custom passage"};
    private static final String[] WORDS = ("apple dawn lake stone soft fern cedar rain grass night bright sky walk green " +
        "small door shade focus mind calm cloud light pearl shell dream climb quiet sand ocean summer winter").split(" ");

    static String description(Context c) {
        SharedPreferences prefs=Panel.prefs(c);
        int type=prefs.getInt("challengeType",0);
        return type==0?Store.get(c).challengeLength+" letters":TYPES[type];
    }

    private static final class Typo extends CharacterStyle implements NoCopySpan {
        private final int color;

        Typo(int color) { this.color = color; }

        @Override public void updateDrawState(TextPaint paint) {
            paint.setColor(color);
            paint.setUnderlineText(true);
        }
    }

    private static void highlight(Editable input, String solution, boolean math, boolean rejected) {
        // Only change our own spans. Leave text, selection and IME composition alone.
        for (Typo typo : input.getSpans(0, input.length(), Typo.class)) input.removeSpan(typo);
        int red = PanelColors.readable(0xffff6868, Ui.mix(Ui.BACKGROUND, Ui.CARD, 40));
        ChallengeTypos.find(solution, input, math, rejected, (start, end) ->
            input.setSpan(new Typo(red), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE));
    }

    private void showChallenge() {
        Store store = Store.get(this);
        boolean change = getIntent().getBooleanExtra(Emergency.CHANGE, false);
        int length = store.challengeLength;
        if (change && store.allLocked()) {
            finish();
            return;
        }
        SharedPreferences prefs=store.preferences;
        int type=prefs.getInt("challengeType",0);
        int delay=prefs.getInt("challengeDelay",0);
        int level=prefs.getInt("difficulty",0);
        String passage=prefs.getString("passage","I choose how to spend my time.");
        SecureRandom random = new SecureRandom();
        StringBuilder text=new StringBuilder();
        String expected;
        if (type==2) {
            int bound=level==0?10:level==1?50:100;
            int x=random.nextInt(bound)+1, y=random.nextInt(bound)+1;
            text.append(x).append(level==0?" + ":" × ").append(y);
            expected=String.valueOf(level==0?x+y:x*y);
        } else {
            if(type==3) text.append(passage);
            else if(type==1) {
                for(int i=0;i<(length+4)/5;i++){
                    if(i>0) text.append(' ');
                    text.append(WORDS[random.nextInt(WORDS.length)]);
                }
            } else {
                for(int i=0;i<length;i++) text.append((char)('a'+random.nextInt(26)));
            }
            expected=text.toString();
        }
        String solution=expected.replace(" ","");
        String challengeText=type==0?expected.replaceAll("(.{5})(?=.)","$1 "):text.toString();
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Ui.BACKGROUND);
        Backdrop.apply(scroll);
        LinearLayout form = Ui.column(this);
        if (PanelStyle.read(Ui.preferences(this)).custom()) Backdrop.panel(form, 0, false, false);
        int inset = Ui.dp(this, 22);
        form.setPadding(inset, inset, inset, inset);
        scroll.addView(form);
        Ui.add(form, Ui.label(this, change ? "Unlock requirement" : "Emergency unlock", 26, Ui.TEXT, true), 8);
        String explanation = change ? "Complete the current challenge to change your unlock settings."
            : "Complete the challenge to temporarily unlock one app, one limiter or everything. A full unlock also silences current alerts.";
        Ui.add(form, Ui.label(this, explanation, 16, Ui.MUTED, false), 12);
        TextView challenge = Ui.label(this, challengeText, 23, Ui.MINT, true);
        challenge.setTypeface(Typeface.MONOSPACE);
        challenge.setTextIsSelectable(false);
        challenge.setGravity(Gravity.CENTER);
        challenge.setBackground(Ui.surface(this, Ui.CARD, Ui.line(), 16));
        Ui.pad(challenge, 14, 16);
        Ui.add(form, challenge, 20);
        EditText entry = Ui.field(this, "", false);
        entry.setHint(type==2?"Answer":"Type the text above");
        entry.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        entry.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable input) {
                if (entry.getError() != null) entry.setError(null);
                highlight(input, solution, type == 2, false);
            }
        });
        Ui.add(form, entry, 8);
        ArrayList<String> names=new ArrayList<>(),ids=new ArrayList<>();
        names.add("Everything");ids.add("");
        if(!change){
            Set<String> pkgs=new LinkedHashSet<>();
            for(Limiter r:store.limiters.values()){
                names.add("Limiter · "+r.title);ids.add(":"+r.id);
                pkgs.addAll(r.packages);
            }
            for(Map.Entry<String,String> app:Apps.selectable(this).entrySet()){
                if(pkgs.contains(app.getKey())){names.add("App · "+app.getValue());ids.add(app.getKey());}
            }
        }
        Spinner scope=change?null:Forms.spinner(form,"Unlock",names.toArray(new String[0]),0);
        Spinner kind=change?Forms.spinner(form,"New challenge",TYPES,type):null;
        EditText amount = Forms.field(form, change ? "Letter count (1–100) · one word per 5 letters" : "Relock after",
            change ? String.valueOf(length) : "1", true);
        Spinner unit = change ? null : Forms.spinner(form, "Time unit", new String[]{"Seconds", "Minutes", "Hours"}, 1);
        Spinner difficulty=change?Forms.spinner(form,"Math difficulty",new String[]{"Addition","Multiplication","Larger products"},level):null;
        EditText phrase=change?Forms.field(form,"Custom passage",passage,false):null;
        EditText wait=change?Forms.field(form,"Wait before unlocking (0–300 seconds)",String.valueOf(delay),true):null;
        EditText reason=change || !prefs.getBoolean("keepEmergencyHistory",true) ? null
            : Forms.field(form,"Reason (optional, saved locally)","",false);
        String label=change?"Save requirement":"Unlock now";
        android.widget.Button submit=Ui.primary(this,label,()->{
            if (length != store.challengeLength || type!=prefs.getInt("challengeType",0) || (change && store.allLocked())) {
                toast("Settings changed. Please try again.");
                finish();
                return;
            }
            String answer = entry.getText().toString().replace(" ", "");
            if (!solution.equalsIgnoreCase(answer)) {
                if (type == 2) highlight(entry.getText(), solution, true, true);
                entry.setError("Check your answer and try again");
                return;
            }
            int number = Ui.number(amount, 1, change ? 100 : 1_000_000);
            if (number < 1) {
                return;
            }
            if (change) {
                int seconds=Ui.number(wait,0,300);
                String msg=phrase.getText().toString().trim();
                if(seconds<0)return;
                if(msg.isEmpty()||msg.length()>300){phrase.setError("Use 1–300 characters");return;}
                prefs.edit().putInt("challengeType",kind.getSelectedItemPosition()).putInt("challengeDelay",seconds)
                    .putInt("difficulty",difficulty.getSelectedItemPosition()).putString("passage",msg).apply();
                store.challengeLength = number;
                store.saveSettings();
                toast("Emergency unlock settings saved.");
            } else {
                long[] scales = {1_000L, Limiter.MINUTE, 60 * Limiter.MINUTE};
                long duration = number * scales[unit.getSelectedItemPosition()];
                int position=scope.getSelectedItemPosition();
                String id=ids.get(position);
                if(id.isEmpty()){
                    prefs.edit().remove("passUntil").apply();
                    store.unlockFor(duration);
                    Alerts.silence(this);
                } else {
                    prefs.edit().putString("passPkg",id.startsWith(":")?"":id)
                        .putString("passRule",id.startsWith(":")?id.substring(1):"")
                        .putLong("passUntil",System.currentTimeMillis()+duration).apply();
                }
                if (reason != null && prefs.getBoolean("keepEmergencyHistory", true)) {
                    String detail=names.get(position)+" · "+Ui.duration(duration)+" "+reason.getText().toString().trim();
                    String log=DateFormat.getDateTimeInstance().format(new Date())+"\n"+detail+"\n\n"+prefs.getString("emergencyLog","");
                    prefs.edit().putString("emergencyLog",log.substring(0,Math.min(6000,log.length()))).apply();
                }
                Stats.event(this, "emergency");
                toast("Unlocked for " + Ui.duration(duration));
            }
            finish();
        });
        Ui.add(form,submit,16);
        if(delay>0) {
            long ready=android.os.SystemClock.elapsedRealtime()+delay*1000L;
            new Runnable(){
                public void run(){
                    if(isFinishing()||isDestroyed())return;
                    long left=ready-android.os.SystemClock.elapsedRealtime();
                    submit.setEnabled(left<=0);
                    submit.setText(left<=0?label:"Wait · "+Ui.duration(left));
                    if(left>0)submit.postDelayed(this,500);
                }
            }.run();
        }
        Ui.add(form, Ui.button(this, "Cancel", this::finish), 6);
        setContentView(scroll);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
