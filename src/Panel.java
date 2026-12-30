package com.justawesome360.comingsoon;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.drawable.Drawable;
import android.content.pm.PackageManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import java.util.*;
import org.json.*;

final class Panel {
    final Activity a;
    final LinearLayout box;
    final SharedPreferences prefs;
    final String title;
    AlertDialog dialog;
    Panel(Activity a, String title) {
        this.a=a;
        this.title=title;
        prefs=prefs(a);
        box=Ui.column(a);
        int p=Ui.dp(a,18);
        box.setPadding(p,p/2,p,p);
    }
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("hour_back",Context.MODE_PRIVATE);
    }
    void text(String s) { Ui.add(box,Ui.label(a,s,14,Ui.MUTED,false),6); }
    void heading(String s) { Ui.add(box,Ui.label(a,s,17,Ui.MINT,true),14); }
    Button button(String name,Runnable action) {
        Button b=Ui.button(a,name,action);
        Ui.add(box,b,5);
        return b;
    }
    void edit(String name,Runnable action) {
        button(name,()->{ if (editable()) action.run(); }).setEnabled(!Store.get(a).allLocked());
    }
    boolean editable() {
        if (!Store.get(a).allLocked()) return true;
        toast("Changes are locked during this break.");
        return false;
    }
    void toast(String s) { Toast.makeText(a,s,Toast.LENGTH_SHORT).show(); }
    void open() {
        ScrollView scroll=new ScrollView(a);
        scroll.addView(box);
        dialog=new AlertDialog.Builder(a).setTitle(title).setView(scroll).setNegativeButton("Close",null).show();
        Backdrop.style(dialog);
    }
    void close() { if(dialog!=null)dialog.dismiss(); }
    static JSONArray array(String s) {
        try { return new JSONArray(s); } catch(JSONException e){ return new JSONArray(); }
    }
    static LinkedHashSet<String> set(JSONArray a) {
        LinkedHashSet<String> out=new LinkedHashSet<>();
        if(a!=null)for(int i=0;i<a.length();i++)out.add(a.optString(i));
        return out;
    }
    static void select(Activity a,String title,Map<String,String> map,Set<String> selected,Runnable save) {
        Set<String> chosen=new LinkedHashSet<>(selected);
        Map<String,String> entries=new LinkedHashMap<>(map);
        for(String pkg:chosen) if(!entries.containsKey(pkg)) entries.put(pkg,pkg+" (unavailable)");
        LinearLayout layout=Ui.column(a);
        int h=Ui.dp(a,16);
        layout.setPadding(h,0,h,0);
        EditText search=Ui.field(a,"",false);
        boolean apps = title.equals("Choose apps");
        search.setHint(apps ? "Search apps" : "Search");
        Ui.leading(search, R.drawable.hb_search, Ui.MUTED);
        Ui.add(layout,search,4);
        TextView summary = Ui.note(a,"");
        Ui.add(layout, summary, 8);
        Runnable count = () -> summary.setText(chosen.size() + " selected");
        count.run();
        ListView list=new ListView(a);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        int height = Math.min(Ui.dp(a,380), a.getResources().getDisplayMetrics().heightPixels / 2);
        layout.addView(list,new LinearLayout.LayoutParams(-1,height));
        Map<String, Drawable> icons = new HashMap<>();
        ArrayList<String> ids=new ArrayList<>();
        Runnable filter=()->{
            String q=search.getText().toString().toLowerCase(Locale.ROOT);
            ids.clear();
            ArrayList<String> names=new ArrayList<>();
            for(Map.Entry<String,String> entry:entries.entrySet()){
                if((entry.getValue()+" "+entry.getKey()).toLowerCase(Locale.ROOT).contains(q)){
                    ids.add(entry.getKey()); names.add(entry.getValue());
                }
            }
            list.clearChoices();
            list.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_list_item_multiple_choice,names){
                @Override public View getView(int position,View recycled,ViewGroup parent) {
                    CheckedTextView row = (CheckedTextView)super.getView(position,recycled,parent);
                    row.setTextColor(Ui.TEXT);
                    Ui.textStyle(row,15,false);
                    row.setCheckMarkTintList(android.content.res.ColorStateList.valueOf(Ui.MINT));
                    row.setSingleLine(false);
                    row.setMaxLines(3);
                    row.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    if (apps) {
                        String id = ids.get(position);
                        if (!icons.containsKey(id)) {
                            try {
                                Drawable icon = a.getPackageManager().getApplicationIcon(id).mutate();
                                int size = Ui.dp(a,28);
                                icon.setBounds(0,0,size,size);
                                icons.put(id,icon);
                            } catch (PackageManager.NameNotFoundException | SecurityException unavailable) {
                                icons.put(id,Ui.icon(a,R.drawable.hb_apps,Ui.MUTED,28));
                            }
                        }
                        row.setCompoundDrawablePadding(Ui.dp(a,12));
                        row.setCompoundDrawablesRelative(icons.get(id),null,null,null);
                    }
                    return row;
                }
            });
            if(ids.isEmpty()) summary.setText("No matches · " + chosen.size() + " selected");
            else count.run();
            for(int i=0;i<ids.size();i++) if(chosen.contains(ids.get(i))) list.setItemChecked(i,true);
        };
        list.setOnItemClickListener((parent,v,i,id)->{
            if(list.isItemChecked(i)) chosen.add(ids.get(i)); else chosen.remove(ids.get(i));
            count.run();
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){filter.run();}
        });
        filter.run();
        Backdrop.style(new AlertDialog.Builder(a).setTitle(title).setView(layout)
            .setNegativeButton("Cancel",null).setPositiveButton("Apply",(d,w)->{
                selected.clear(); selected.addAll(chosen); save.run();
            }).show());
    }
    void choose(String name, Map<String,String> entries, Set<String> values){
        Button b=button(name,()->{});
        Runnable refresh=()->b.setText(name+" · "+values.size());
        refresh.run();
        b.setOnClickListener(v->select(a,name,entries,values,refresh));
    }
}
