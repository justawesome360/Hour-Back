package com.justawesome360.comingsoon;

import android.app.*;
import android.content.*;
import android.widget.*;
import org.json.*;
import java.util.*;

final class Profiles {
    private static JSONArray list(Context c) {
        return Panel.array(Panel.prefs(c).getString("profiles","[]"));
    }
    private static JSONObject find(Context c,String id){
        if(id.isEmpty())return null;
        JSONArray items=list(c);
        for(int i=0;i<items.length();i++){
            JSONObject x=items.optJSONObject(i);
            if(x!=null && id.equals(x.optString("id")))return x;
        }
        return null;
    }
    static boolean includes(Context c, Signal s){
        if(s.timer!=null)return true;
        String id=String.valueOf(s.id);
        JSONArray items=list(c);
        boolean managed=false;
        for(int i=0;i<items.length();i++){
            JSONObject x=items.optJSONObject(i);
            if(x==null||!Panel.set(x.optJSONArray("signals")).contains(id))continue;
            managed=true;
            if(x.optString("id").equals(Panel.prefs(c).getString("profileId","")) && phase(c,x)>0)return true;
        }
        return !managed;
    }
    // A positive boundary means focus, negative means a break, zero means finished.
    private static long phase(Context c,JSONObject x){
        if(x==null)return 0;
        long start=Panel.prefs(c).getLong("profileStart",0);
        long elapsed=System.currentTimeMillis()-start;
        long focus=Math.max(1,x.optInt("minutes"))*60000L;
        long rest=Math.max(0,x.optInt("break"))*60000L;
        long index=elapsed/(focus+rest);
        if(elapsed<0||index>=x.optInt("cycles",1))return 0;
        long end=start+index*(focus+rest)+focus;
        if(elapsed%(focus+rest)<focus)return end;
        return index+1>=x.optInt("cycles",1)?0:-(end+rest);
    }
    static void sync(Context c,boolean force){
        SharedPreferences p=Panel.prefs(c);
        String id=p.getString("profileId","");
        if(!force && (id.isEmpty()||p.getLong("phaseEnd",0)>System.currentTimeMillis()))return;
        JSONObject x=find(c,id);
        long phase=phase(c,x);
        Store store=Store.get(c);
        Set<String> ids=phase>0?Panel.set(x.optJSONArray("limits")):Collections.emptySet();
        for(Limiter rule:store.limiters.values())rule.focusUntil=ids.contains(rule.id)?phase:0;
        store.saveLimiters();
        p.edit().putLong("phaseEnd",Math.abs(phase)).putString("profileId",phase==0?"":id)
            .putString("phaseLabel",phase==0?"":x.optString("title")+(phase<0?" · Break":" · Focus")).apply();
        AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent pi=PendingIntent.getBroadcast(c,77,new Intent(c,FocusReceiver.class),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(pi);
        if(phase!=0){
            try{am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.abs(phase),pi);}
            catch(SecurityException denied){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.abs(phase),pi);}
        }
        Alerts.restore(c);
        TimeWidget.update(c,true);
        if(!force)Toast.makeText(c,phase==0?"Focus complete":phase>0?"Focus time":"Time for a break",Toast.LENGTH_SHORT).show();
    }
    static String status(Context c){
        SharedPreferences p=Panel.prefs(c);
        long left=p.getLong("phaseEnd",0)-System.currentTimeMillis();
        return left<=0 || p.getString("profileId","").isEmpty()?"":p.getString("phaseLabel","Focus")+" · "+Ui.duration(left);
    }
    static boolean start(Context c,String id){
        Store s=Store.get(c);
        if(s.allLocked())return false;
        for(Limiter r:s.limiters.values())if(r.focusUntil>System.currentTimeMillis()&&s.locked(r))return false;
        if(!id.isEmpty()&&find(c,id)==null)return false;
        Panel.prefs(c).edit().putString("profileId",id).putLong("profileStart",System.currentTimeMillis()).apply();
        sync(c,true);
        return true;
    }
    static boolean quick(Context c){
        SharedPreferences p=Panel.prefs(c);
        String id=p.getString("tileProfile","");
        return !id.isEmpty()&&start(c,status(c).isEmpty()?id:"");
    }
    static void open(Activity a){
        Panel v=new Panel(a,"Focus & Pomodoro");
        sync(a,false);
        String current=status(a);
        if(!current.isEmpty()){
            v.heading(current);
            v.button("End session",()->{
                if(!start(a,"")){v.toast("This session is locked. Use emergency unlock if needed.");return;}
                v.close();open(a);
            });
        }
        v.text("Start a profile to block selected apps for a set time. Add breaks and rounds for Pomodoro. Pause or edit locks still apply.");
        v.edit("New profile",()->edit(v,-1));
        JSONArray items=list(a);
        for(int i=0;i<items.length();i++){
            int index=i;
            JSONObject x=items.optJSONObject(i);
            if(x==null)continue;
            String id=x.optString("id");
            v.heading(x.optString("title"));
            v.text(x.optInt("cycles")+" × "+x.optInt("minutes")+" min · "+x.optInt("break")+" min between rounds");
            v.button("Start",()->{
                if(!start(a,id)){v.toast("The current session is locked.");return;}
                v.close();open(a);
            });
            v.edit("Edit profile",()->{
                if(!status(a).isEmpty()){v.toast("End the session to edit profiles.");return;}
                edit(v,index);
            });
            if(id.equals(v.prefs.getString("tileProfile","")))v.text("Selected for the Quick Settings tile");
            else v.edit("Use for Quick Settings",()->{v.prefs.edit().putString("tileProfile",id).apply();v.close();open(a);});
        }
        v.text("Add Hour Back focus to Android Quick Settings to start your chosen profile. Add the Hour Back widget from Home to see remaining time.");
        if(!Alerts.exactAllowed(a))v.text("Allow Alarms & reminders for more precise session changes while the screen is off.");
        v.open();
    }
    private static void edit(Panel parent,int index){
        Activity a=parent.a;
        JSONArray items=list(a);
        JSONObject x=index<0?new JSONObject():items.optJSONObject(index);
        Panel v=new Panel(a,index<0?"New focus profile":"Edit profile");
        EditText title=Forms.field(v.box,"Name",x.optString("title","Focus"),false);
        EditText minutes=Forms.field(v.box,"Focus minutes",x.optString("minutes","25"),true);
        EditText rest=Forms.field(v.box,"Break minutes",x.optString("break","5"),true);
        EditText cycles=Forms.field(v.box,"Rounds",x.optString("cycles","4"),true);
        Map<String,String> limits=new LinkedHashMap<>(),signals=new LinkedHashMap<>();
        for(Limiter r:Store.get(a).limiters.values())limits.put(r.id,r.title+(r.enabled?"":" (disabled)"));
        for(Signal s:Store.get(a).signals.values())if(s.timer==null)signals.put(""+s.id,(s.alarm?"Alarm · ":"Reminder · ")+s.title);
        Set<String> ls=Panel.set(x.optJSONArray("limits")),ss=Panel.set(x.optJSONArray("signals"));
        v.choose("Block enabled limiters",limits,ls);
        v.choose("Alarms and reminders",signals,ss);
        v.text("Selected alerts will only run during a linked profile’s focus periods. Overdue alerts can fire when focus starts. Leave essential alarms unselected.");
        Runnable save=()->{
            v.prefs.edit().putString("profiles",items.toString()).apply();
            Alerts.restore(a);
            v.close();parent.close();open(a);
        };
        v.edit("Save profile",()->{
            int m=Ui.number(minutes,1,1440),b=Ui.number(rest,0,240),n=Ui.number(cycles,1,48);
            if(m<1||b<0||n<1||!status(a).isEmpty())return;
            try{
                String id=x.optString("id",UUID.randomUUID().toString());
                x.put("id",id).put("title",title.getText().toString()).put("minutes",m).put("break",b)
                    .put("cycles",n).put("limits",new JSONArray(ls)).put("signals",new JSONArray(ss));
                items.put(index<0?items.length():index,x);
                if(items.length()==1)v.prefs.edit().putString("tileProfile",id).apply();
                save.run();
            } catch(JSONException e){v.toast("Could not save profile.");}
        });
        if(index>=0)v.edit("Move profile to Trash",()->{
            if(!status(a).isEmpty())return;
            Trash.add(a, TrashBin.PROFILE, x.optString("title","Focus"), x);
            items.remove(index);save.run();
        });
        v.open();
    }
}
