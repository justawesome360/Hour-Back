package com.justawesome360.comingsoon;

import android.app.Activity;
import android.os.Bundle;

// A normal, transient activity keeps the blocker below System UI and floating tools.
// It has no separate screen in Recents and never appears over the lock screen.
public final class BlockActivity extends Activity {
    private BlockPopup owner;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        owner = BlockPopup.attach(this);
        if (owner == null) finish();
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (owner != null) owner.resize(this);
    }

    @Override protected void onStop() {
        if (owner != null) owner.detached(this);
        owner = null;
        super.onStop();
        if (!isFinishing()) finish();
    }
}
