package com.justawesome360.comingsoon;

import android.content.*;

public class FocusReceiver extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){
        Profiles.sync(c,true);
    }
}
