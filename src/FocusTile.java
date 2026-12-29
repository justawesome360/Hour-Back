package com.justawesome360.comingsoon;

import android.service.quicksettings.*;
import android.widget.Toast;

public class FocusTile extends TileService {
    public void onStartListening(){
        Tile tile=getQsTile();
        if(tile==null)return;
        boolean active=!Profiles.status(this).isEmpty();
        tile.setState(active?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
        tile.setLabel(active?"End focus":"Hour Back focus");
        tile.updateTile();
    }
    public void onClick(){
        if(isLocked()){unlockAndRun(this::toggle);return;}
        toggle();
    }
    private void toggle(){
        if(!Profiles.quick(this)) Toast.makeText(this,"Check profile selection and active locks in Hour Back.",Toast.LENGTH_LONG).show();
        onStartListening();
    }
}
