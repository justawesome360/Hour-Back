package com.justawesome360.comingsoon;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;
import java.util.LinkedHashMap;
import java.util.Map;

public final class LimiterService extends AccessibilityService {
    static boolean connected;
    private static final long TICK = 1_000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<ComponentName, Boolean> activities = new LinkedHashMap<ComponentName, Boolean>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ComponentName, Boolean> eldest) {
            return size() > 128;
        }
    };
    private Store store;
    private String foreground;
    private String beforeLock;
    private long sampledAt;
    private long lastNotice;
    private boolean registered;
    private final Runnable timer = new Runnable() {
        @Override
        public void run() {
            if (interactive()) {
                sample();
                enforce();
            } else {
                sampledAt = SystemClock.elapsedRealtime();
            }
            handler.postDelayed(this, TICK);
        }
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                sample();
                beforeLock = foreground;
                foreground = null;
            } else if (interactive() && foreground == null) {
                foreground = beforeLock;
            }
            sampledAt = SystemClock.elapsedRealtime();
            if (interactive()) {
                enforce();
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        store = Store.get(this);
        connected = true;
        sampledAt = SystemClock.elapsedRealtime();
        if (!registered) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(screen, filter);
            }
            registered = true;
        }
        handler.removeCallbacks(timer);
        handler.postDelayed(timer, TICK);
    }

    private boolean interactive() {
        return getSystemService(PowerManager.class).isInteractive()
            && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (store == null || event.getPackageName() == null || event.getClassName() == null || !interactive()) {
            return;
        }
        String pkg = event.getPackageName().toString();
        if (!pkg.equals(foreground) && !isActivity(pkg, event.getClassName().toString())) {
            return;
        }
        sample();
        foreground = pkg;
        enforce();
    }

    private boolean isActivity(String pkg, String className) {
        ComponentName component = new ComponentName(pkg, className);
        Boolean known = activities.get(component);
        if (known != null) {
            return known;
        }
        boolean found;
        try {
            getPackageManager().getActivityInfo(component, 0);
            found = true;
        } catch (PackageManager.NameNotFoundException ignored) {
            found = false;
        }
        activities.put(component, found);
        return found;
    }

    private void sample() {
        long realtime = SystemClock.elapsedRealtime();
        long elapsed = realtime - sampledAt;
        sampledAt = realtime;
        if (foreground == null || elapsed <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (blockedRule(now) != null) {
            return;
        }
        boolean changed = false;
        for (Limiter limiter : store.limiters.values()) {
            long activeSince = Math.max(now - elapsed, Math.max(limiter.pauseUntil, limiter.blockUntil));
            changed |= limiter.count(foreground, now - activeSince, now);
        }
        if (changed) {
            store.saveLimiters();
        }
    }

    private Limiter blockedRule(long now) {
        for (Limiter candidate : store.limiters.values()) {
            if (candidate.blocked(now) && candidate.packages.contains(foreground)) {
                return candidate;
            }
        }
        return null;
    }

    private void enforce() {
        long now = System.currentTimeMillis();
        Limiter limiter = blockedRule(now);
        if (limiter == null || Apps.protectedPackages(this).contains(foreground)) {
            return;
        }
        if (performGlobalAction(GLOBAL_ACTION_HOME)) {
            foreground = null;
            beforeLock = null;
        }
        long realtime = SystemClock.elapsedRealtime();
        if (realtime - lastNotice > 2_000 || lastNotice == 0) {
            lastNotice = realtime;
            Toast.makeText(this, limiter.title + " · blocked for "
                + Ui.duration(limiter.blockUntil - now), Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onInterrupt() {}

    @Override
    public void onDestroy() {
        connected = false;
        handler.removeCallbacks(timer);
        if (registered) {
            unregisterReceiver(screen);
        }
        super.onDestroy();
    }
}
