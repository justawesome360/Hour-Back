package com.justawesome360.comingsoon;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import android.os.SystemClock;

public class TimeWidget extends AppWidgetProvider {
    private static long last;
    public void onUpdate(Context c,AppWidgetManager m,int[] ids){
        update(c,true);
    }
    static void update(Context c,boolean force){
        long now=System.currentTimeMillis();
        if(!force && SystemClock.elapsedRealtime()-last<15000)return;
        last=SystemClock.elapsedRealtime();
        AppWidgetManager mgr=AppWidgetManager.getInstance(c);
        ComponentName widget=new ComponentName(c,TimeWidget.class);
        if(mgr==null||mgr.getAppWidgetIds(widget).length==0)return;
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.time_widget);
        Store store=Store.get(c);
        StringBuilder text=new StringBuilder(Profiles.status(c));
        if(store.unlocked(now))text.append("\nUnlocked · ").append(Ui.duration(store.unlockUntil-now));
        else for(Limiter r:store.limiters.values()){
            if(!r.enabled)continue;
            r.refresh(now);
            if(text.length()>0)text.append('\n');
            text.append(r.title).append(" · ");
            if(r.paused(now))text.append("Paused ").append(Ui.duration(r.pauseUntil-now));
            else if(r.blocked(now))text.append("Block ").append(Ui.duration(r.end()-now));
            else text.append(Ui.duration(r.remaining())).append(" left");
        }
        views.setTextViewText(R.id.status,text.length()==0?"Open Hour Back":text.toString().trim());
        views.setOnClickPendingIntent(R.id.panel,PendingIntent.getActivity(c,44,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE));
        mgr.updateAppWidget(widget,views);
    }
}
