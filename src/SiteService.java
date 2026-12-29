package com.justawesome360.comingsoon;

import android.accessibilityservice.AccessibilityService;
import android.app.Activity;
import android.content.*;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;
import java.net.IDN;
import android.net.Uri;

public class SiteService extends AccessibilityService {
    private static boolean connected;
    private long last;
    public void onInterrupt(){}
    protected void onServiceConnected(){connected=true;}
    public void onDestroy(){connected=false;super.onDestroy();}
    static void settings(Activity a){
        Panel v=new Panel(a,"Website blocking");
        v.text("Optional browser filter. It checks the address bar on this device. It needs a separate Android accessibility permission that allows screen access. No addresses are logged.");
        v.text("Supports standard address bars in Chrome, Firefox, Brave, Edge and Samsung Internet. Hidden bars, embedded pages and browser updates can prevent detection.");
        Set<String> domains=v.prefs.getStringSet("domains",Collections.emptySet());
        EditText sites=Forms.field(v.box,"Domains, one per line",android.text.TextUtils.join("\n",domains),false);
        sites.setSingleLine(false);
        sites.setMinLines(3);
        sites.setMaxLines(8);
        Spinner mode=Forms.spinner(v.box,"When to block",new String[]{"Off","Always","During any active block"},
                v.prefs.getInt("siteMode",0));
        v.edit("Save",()->{
            Set<String> selected=new LinkedHashSet<>();
            for(String value:sites.getText().toString().split("[,\n]")){
                if(value.trim().isEmpty())continue;
                String h=host(value);
                if(h.isEmpty()){sites.setError("Enter domains such as example.org");return;}
                selected.add(h);
            }
            if(selected.isEmpty()&&mode.getSelectedItemPosition()!=0){sites.setError("Add a domain first");return;}
            Set<String> removed = new LinkedHashSet<>(domains);
            removed.removeAll(selected);
            if (!removed.isEmpty()) Trash.add(a, TrashBin.SITES, "Removed domains · " + removed.size(),
                Trash.data("domains", new org.json.JSONArray(removed)));
            v.prefs.edit().putInt("siteMode",mode.getSelectedItemPosition()).putStringSet("domains",selected).apply();
            v.close();
            if(!connected && mode.getSelectedItemPosition()!=0)v.toast("Enable Hour Back website filter in Accessibility.");
        });
        v.button(connected?"Website filter enabled · Accessibility":"Open accessibility settings",
            ()->a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        v.open();
    }
    private static String host(String input){
        try{
            String url=input.trim();
            if(url.contains(" "))return "";
            String h=Uri.parse(url.contains("://")?url:"https://"+url).getHost();
            if(h==null||!h.contains("."))return "";
            return IDN.toASCII(h,IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT).replaceFirst("^www\\.","").replaceFirst("\\.$","");
        }catch(IllegalArgumentException e){return "";}
    }
    @SuppressWarnings("deprecation")
    public void onAccessibilityEvent(AccessibilityEvent event){
        if(event.getPackageName()==null||SystemClock.elapsedRealtime()-last<1000)return;
        Store store=Store.get(this);
        int mode=store.preferences.getInt("siteMode",0);
        long now=System.currentTimeMillis();
        if(mode==0||store.unlocked(now))return;
        String pkg=event.getPackageName().toString();
        if(store.passActive(now)&&pkg.equals(store.preferences.getString("passPkg","")))return;
        if(mode==2){
            boolean active=false;
            for(Limiter r:store.limiters.values()) if(r.blocked(now)&&!store.bypass(r,pkg,now))active=true;
            if(!active)return;
        }
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null)return;
        try{
            if(!pkg.equals(String.valueOf(root.getPackageName())))return;
            for(String id:new String[]{"url_bar","mozac_browser_toolbar_url_view","location_bar_edit_text","url"}){
                List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(pkg+":id/"+id);
                boolean match=false;
                for(AccessibilityNodeInfo node:nodes){
                    if(!node.isFocused()&&node.isVisibleToUser()&&node.getText()!=null){
                        String h=host(node.getText().toString());
                        for(String banned:store.preferences.getStringSet("domains",Collections.emptySet()))
                            if(h.equals(banned)||h.endsWith("."+banned))match=true;
                    }
                    node.recycle();
                }
                if(match){
                    last=SystemClock.elapsedRealtime();
                    performGlobalAction(GLOBAL_ACTION_BACK);
                    Toast.makeText(this,"Hour Back · Website blocked",Toast.LENGTH_SHORT).show();
                    return;
                }
            }
        }finally{root.recycle();}
    }
}
