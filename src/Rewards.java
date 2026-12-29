package com.justawesome360.comingsoon;

import android.app.*;
import android.content.*;
import android.widget.*;
import java.util.*;
import java.text.DateFormat;
import org.json.*;

final class Rewards {
    static boolean enabled(Context c) {
        return Panel.prefs(c).getBoolean("rewards",false);
    }
    static boolean permits(Context c,Limiter rule,String pkg,long now) {
        SharedPreferences p=Panel.prefs(c);
        return pkg!=null && enabled(c) && (rule.lockMode==Limiter.LOCK_NONE || rule.allowRewards)
            && p.getLong("rewardUntil",0)>now && pkg.equals(p.getString("rewardPkg",""));
    }
    static void settings(Activity a,LinearLayout content,Runnable refresh) {
        Panel panel=new Panel(a,"Time bank");
        LinearLayout card=Ui.card(a);
        Ui.add(content,card,12);
        CheckBox on=Forms.check(card,"Enable time bank and task rewards",enabled(a));
        on.setEnabled(!Store.get(a).allLocked());
        on.setOnClickListener(v->{
            if(panel.editable()) panel.prefs.edit().putBoolean("rewards",on.isChecked()).remove("rewardUntil").apply();
            refresh.run();
        });
        if(enabled(a)) {
            Ui.add(card,Ui.button(a,"Open time bank",()->open(a)),2);
            Ui.add(card,Ui.button(a,"Reward settings",()->configure(a)),2);
        }
    }
    private static void roll(SharedPreferences p){
        Calendar cal=Calendar.getInstance();
        int date=cal.get(Calendar.YEAR)*1000+cal.get(Calendar.DAY_OF_YEAR);
        if(p.getInt("rewardDay",0)==date)return;
        SharedPreferences.Editor e=p.edit().putInt("rewardDay",date).putInt("rewardEarned",0);
        if(!p.getBoolean("carry",true))e.putInt("bank",0);
        e.apply();
    }
    private static void log(SharedPreferences p,SharedPreferences.Editor e,String msg){
        String line=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date())+"  "+msg;
        String history=line+"\n"+p.getString("rewardLog","");
        e.putString("rewardLog",history.substring(0,Math.min(history.length(),4000))).apply();
    }
    private static int earn(SharedPreferences p,int minutes,String title){
        roll(p);
        int bank=p.getInt("bank",0), today=p.getInt("rewardEarned",0);
        int n=Math.min(minutes,Math.min(p.getInt("bankCap",180)-bank,p.getInt("earnCap",90)-today));
        if(n<=0)return 0;
        log(p,p.edit().putInt("bank",bank+n).putInt("rewardEarned",today+n),"+"+n+" min · "+title);
        return n;
    }
    static void usage(Context c,String pkg,long dt){
        SharedPreferences p=Panel.prefs(c);
        if(!enabled(c) || !p.getStringSet("productiveApps",Collections.emptySet()).contains(pkg))return;
        long total=p.getLong("productiveMillis",0)+dt;
        long interval=p.getInt("productiveInterval",30)*60000L;
        if(total>=interval){
            int n=earn(p,p.getInt("productiveReward",10),"Productive app use");
            if(n>0)Toast.makeText(c,"Time bank +"+n+" min",Toast.LENGTH_SHORT).show();
            total%=interval;
        }
        p.edit().putLong("productiveMillis",total).apply();
    }
    static void open(Activity a){
        if(!enabled(a))return;
        Panel v=new Panel(a,"Time bank");
        SharedPreferences p=v.prefs;
        roll(p);
        v.heading(p.getInt("bank",0)+" minutes available");
        v.text("Earned today · "+p.getInt("rewardEarned",0)+" / "+p.getInt("earnCap",90)+" min");
        if(p.getLong("rewardUntil",0)>System.currentTimeMillis()){
            v.text("Pass active · "+Ui.duration(p.getLong("rewardUntil",0)-System.currentTimeMillis()));
        } else v.button("Spend earned time",()->spend(v));
        v.heading("Tasks");
        v.text("Honor system. Claim a reward each time you finish a task. Daily and bank caps apply.");
        JSONArray tasks=Panel.array(p.getString("rewardTasks","[]"));
        for(int i=0;i<tasks.length();i++){
            JSONObject task=tasks.optJSONObject(i);
            if(task==null)continue;
            int index=i;
            String title=task.optString("title");
            int amount=task.optInt("minutes");
            Button b=v.button(title+"  ·  +"+amount+" min",()->{
                Runnable claim=()->{
                    if(!enabled(a))return;
                    int n=earn(p,amount,title);
                    v.toast(n==0?"Daily or bank limit reached":"Added "+n+" min");
                    v.close();open(a);
                };
                if(p.getBoolean("rewardConfirm",true))new AlertDialog.Builder(a).setTitle("Completed “"+title+"”?")
                    .setNegativeButton("Cancel",null).setPositiveButton("Claim",(d,w)->claim.run()).show();
                else claim.run();
            });
            b.setOnLongClickListener(x->{if(v.editable())task(v,tasks,index);return true;});
        }
        v.edit("Add a task",()->task(v,tasks,-1));
        if(tasks.length()>0)v.text("Hold a task to edit or delete it.");
        v.edit("Reward settings",()->{v.close();configure(a);});
        v.heading("Recent transactions");
        v.text(p.getString("rewardLog","Nothing earned or spent yet."));
        v.open();
    }
    private static void task(Panel parent,JSONArray tasks,int index){
        Panel v=new Panel(parent.a,"Task reward");
        JSONObject old=tasks.optJSONObject(index);
        EditText title=Forms.field(v.box,"Task",old==null?"":old.optString("title"),false);
        EditText mins=Forms.field(v.box,"Minutes",old==null?"15":old.optString("minutes"),true);
        Runnable save=()->{
            v.prefs.edit().putString("rewardTasks",tasks.toString()).apply();
            v.close();parent.close();open(v.a);
        };
        v.edit("Save",()->{
            int n=Ui.number(mins,1,1440);
            String t=title.getText().toString().trim();
            if(t.isEmpty()){title.setError("Enter a task");return;}
            if(n<1)return;
            try{tasks.put(index<0?tasks.length():index,new JSONObject().put("title",t).put("minutes",n));}
            catch(JSONException e){return;}
            save.run();
        });
        if(old!=null)v.edit("Move task to Trash",()->{
            Trash.add(parent.a, TrashBin.TASK, old.optString("title"), old);
            tasks.remove(index);
            save.run();
        });
        v.open();
    }
    private static void spend(Panel parent){
        Panel v=new Panel(parent.a,"Spend earned time");
        SharedPreferences p=v.prefs;
        ArrayList<String> ids=new ArrayList<>(),names=new ArrayList<>();
        for(Map.Entry<String,String> e:Apps.selectable(v.a).entrySet()){
            if(p.getStringSet("rewardApps",Collections.emptySet()).contains(e.getKey())){
                ids.add(e.getKey());names.add(e.getValue());
            }
        }
        if(ids.isEmpty()){parent.toast("Choose apps in Reward settings first.");return;}
        Spinner pick=Forms.spinner(v.box,"App",names.toArray(new String[0]),0);
        EditText amount=Forms.field(v.box,"Minutes to spend","5",true);
        v.text("Starts immediately and runs continuously. Other apps keep their limits.");
        v.button("Spend and launch",()->{
            roll(p);
            if(!enabled(v.a)||p.getLong("rewardUntil",0)>System.currentTimeMillis())return;
            int n=Ui.number(amount,1,1440);
            if(n<1)return;
            int balance=p.getInt("bank",0);
            if(n>balance){amount.setError("Available balance is "+balance);return;}
            int pos=pick.getSelectedItemPosition();
            String pkg=ids.get(pos);
            for(Limiter r:Store.get(v.a).limiters.values()){
                if(r.enabled && r.lockMode!=Limiter.LOCK_NONE && !r.allowRewards && r.packages.contains(pkg)){
                    v.toast("Earned time is off for "+r.title);return;
                }
            }
            Intent launch=v.a.getPackageManager().getLaunchIntentForPackage(pkg);
            if(launch==null){v.toast("App unavailable");return;}
            try { v.a.startActivity(launch); } catch(RuntimeException e){v.toast("App unavailable");return;}
            log(p,p.edit().putInt("bank",balance-n).putString("rewardPkg",pkg)
                .putLong("rewardUntil",System.currentTimeMillis()+60000L*n), "−"+n+" min · "+names.get(pos));
            v.close();parent.close();
        });
        v.open();
    }
    private static void configure(Activity a){
        Panel v=new Panel(a,"Reward settings");
        if(!v.editable())return;
        SharedPreferences p=v.prefs;
        Set<String> apps=new LinkedHashSet<>(p.getStringSet("rewardApps",Collections.emptySet()));
        Set<String> work=new LinkedHashSet<>(p.getStringSet("productiveApps",Collections.emptySet()));
        Map<String,String> list=Apps.selectable(a);
        v.choose("Spend on",list,apps);
        v.text("Strict limiters require their own permission for earned time.");
        EditText daily=Forms.field(v.box,"Daily earning cap (min)",""+p.getInt("earnCap",90),true);
        EditText cap=Forms.field(v.box,"Maximum balance (min)",""+p.getInt("bankCap",180),true);
        CheckBox carry=Forms.check(v.box,"Carry unused minutes past midnight",p.getBoolean("carry",true));
        CheckBox confirm=Forms.check(v.box,"Confirm task completion",p.getBoolean("rewardConfirm",true));
        v.heading("Automatic rewards");
        v.choose("Productive apps",list,work);
        EditText interval=Forms.field(v.box,"For every X minutes of use",""+p.getInt("productiveInterval",30),true);
        EditText points=Forms.field(v.box,"Earn this many minutes",""+p.getInt("productiveReward",10),true);
        v.edit("Save",()->{
            int d=Ui.number(daily,1,1440), b=Ui.number(cap,1,10080), i=Ui.number(interval,1,1440), n=Ui.number(points,1,1440);
            if(Math.min(Math.min(d,b),Math.min(i,n))<1)return;
            if(!Collections.disjoint(work,apps)){v.toast("Choose separate apps for earning and spending.");return;}
            if(b<p.getInt("bank",0)){cap.setError("Spend the extra balance first");return;}
            p.edit().putInt("earnCap",d).putInt("bankCap",b).putBoolean("carry",carry.isChecked())
                .putBoolean("rewardConfirm",confirm.isChecked()).putStringSet("rewardApps",apps)
                .putStringSet("productiveApps",work).putInt("productiveInterval",i).putInt("productiveReward",n).apply();
            v.close();open(a);
        });
        v.open();
    }
}
