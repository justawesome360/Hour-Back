package com.justawesome360.comingsoon;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

public final class LimiterService extends AccessibilityService {
    private static final String PREFERRED_CHANGED = "android.intent.action.ACTION_PREFERRED_ACTIVITY_CHANGED";
    static boolean connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private String foreground;
    private String beforeLock;
    private ScreenContext screens;
    private BlockPopup popup;
    private final Countdown countdown = new Countdown(this);
    private long sampledAt;
    private long sentHomeAt;
    private long openingRecentsUntil;
    private Limiter pendingBlock;
    private boolean registered;
    private boolean reminded;
    private boolean homePending;
    private final Runnable checkHome = () -> {
        homePending = false;
        if (interactive() && ScreenContext.HOME.equals(foreground)) {
            Limiter pending = pendingBlock;
            pendingBlock = null;
            long now = System.currentTimeMillis();
            if (pending != null && pending.blocked(now) && !store.unlocked(now) && !popup.visible()) {
                popup.show(pending, false);
            }
            enforce(null);
        }
    };
    private final Runnable timer = new Runnable() {
        @Override
        public void run() {
            if (interactive()) {
                TimeWidget.update(LimiterService.this, false);
                enforce(sample());
            } else {
                countdown.close();
                popup.close();
                sampledAt = SystemClock.elapsedRealtime();
            }
            handler.postDelayed(this, 1_000L);
        }
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(action)) {
                String reason = intent.getStringExtra("reason");
                if ("recentapps".equals(reason)) {
                    // Finishing the translucent host too early reveals Home briefly
                    // and can steal focus back from Overview on slower launchers.
                    if (popup.visible()) openingRecentsUntil = SystemClock.elapsedRealtime() + 3_000;
                    transition(Limiter.RECENTS);
                } else if ("homekey".equals(reason)) {
                    openingRecentsUntil = 0;
                    // Ignore only the Home broadcast we requested to exit a blocked app.
                    if (sentHomeAt != 0 && SystemClock.elapsedRealtime() - sentHomeAt < 3_000) {
                        sentHomeAt = 0;
                        return;
                    }
                    if (popup.visible()) {
                        popup.close();
                        if (ScreenContext.HOME.equals(foreground)) {
                            onPopupDismissed();
                            return;
                        }
                    }
                    transition(ScreenContext.HOME);
                }
                return;
            }
            if (PREFERRED_CHANGED.equals(action)) {
                screens = new ScreenContext(context);
                return;
            }
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                sample();
                countdown.close();
                IntentPrompt.close();
                pendingBlock = null;
                beforeLock = foreground;
                foreground = null;
                popup.close();
            } else if (interactive() && foreground == null) {
                foreground = beforeLock;
            }
            sampledAt = SystemClock.elapsedRealtime();
            if (interactive()) {
                enforce(null);
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        countdown.close();
        SettingsExtras.init(this);
        store = Store.get(this);
        store.refresh(System.currentTimeMillis());
        if (popup != null) {
            popup.close();
        }
        popup = new BlockPopup(this, store);
        screens = new ScreenContext(this);
        connected = true;
        sampledAt = SystemClock.elapsedRealtime();
        if (!registered) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
            filter.addAction(PREFERRED_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(screen, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(screen, filter);
            }
            registered = true;
        }
        handler.removeCallbacks(timer);
        handler.postDelayed(timer, 1_000L);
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
        String next = screens.identify(event);
        if (next != null) {
            transition(next);
        }
    }

    private void transition(String next) {
        Limiter activated = sample();
        boolean changed = !next.equals(foreground);
        foreground = next;
        if (changed) {
            IntentPrompt.close();
            long now = System.currentTimeMillis();
            boolean modified = false;
            for (Limiter rule : store.limiters.values()) {
                if (!store.bypass(rule,next,now)) modified |= rule.opened(next,now);
            }
            if (modified) store.saveLimiters();
            if (!next.startsWith(":")) {
                Stats.usage(this,next,0,true);
                Alerts.onApp(this,next,0,true);
            }
            reminded = false;
            // A launcher can announce its own activity briefly while switching to Overview.
            handler.removeCallbacks(checkHome);
            homePending = ScreenContext.HOME.equals(next);
            if (homePending) {
                handler.postDelayed(checkHome, Math.max(400L, openingRecentsUntil - SystemClock.elapsedRealtime()));
            } else {
                pendingBlock = null;
                boolean recents = Limiter.RECENTS.equals(next);
                if (!recents) openingRecentsUntil = 0;
                // The system hides the activity underneath Recents. onStop cleans it up.
                if (!recents || !popup.hosted()) popup.close();
            }
        }
        enforce(activated);
        if (changed && next.equals(foreground) && !screens.protectedApp(next) && blocking(System.currentTimeMillis()) == null) {
            long now = System.currentTimeMillis();
            for (Limiter rule : store.limiters.values()) {
                if (rule.intentional && rule.accepts(next,now) && !store.bypass(rule,next,now)) {
                    countdown.close();
                    IntentPrompt.show(this,next,rule,()->performGlobalAction(GLOBAL_ACTION_HOME));
                    break;
                }
            }
        }
    }

    private Limiter blocking(long now) {
        if (foreground == null || Limiter.RECENTS.equals(foreground) || store.unlocked(now)) return null;
        boolean home = ScreenContext.HOME.equals(foreground);
        for (Limiter rule : store.limiters.values()) {
            if (rule.blocked(now) && (home ? rule.blockHome : rule.packages.contains(foreground))
                    && !store.bypass(rule,foreground,now)) return rule;
        }
        return null;
    }

    // Return the first new block from this sample only, while updating every matching rule.
    private Limiter sample() {
        long realtime = SystemClock.elapsedRealtime();
        long elapsed = realtime - sampledAt;
        sampledAt = realtime;
        long now = System.currentTimeMillis();
        store.refresh(now);
        if (foreground == null || elapsed <= 0 || IntentPrompt.visible() || blocking(now) != null) return null;
        if (!foreground.startsWith(":")) {
            Alerts.onApp(this,foreground,elapsed,false);
            Stats.usage(this,foreground,elapsed,false);
            Rewards.usage(this,foreground,elapsed);
        }
        if (store.unlocked(now)) return null;
        Limiter activated = null;
        boolean changed = false;
        for (Limiter limiter : store.limiters.values()) {
            if (store.bypass(limiter,foreground,now)) continue;
            long activeSince = Math.max(now - elapsed, Math.max(limiter.pauseUntil, limiter.blockUntil));
            activeSince = Math.max(activeSince, store.unlockUntil);
            boolean counted = limiter.count(foreground, now - activeSince, now);
            changed |= counted;
            String warning = limiter.takeWarning();
            if (warning != null) android.widget.Toast.makeText(this, warning, android.widget.Toast.LENGTH_LONG).show();
            if (counted && activated == null && limiter.blocked(now)) {
                activated = limiter;
            }
        }
        if (changed) {
            store.saveLimiters();
        }
        return activated;
    }

    private void enforce(Limiter activated) {
        long now = System.currentTimeMillis();
        popup.update(now);
        countdown.update(store, foreground, now);
        if (store.unlocked(now) || foreground == null) {
            return;
        }
        if (Limiter.RECENTS.equals(foreground)) {
            // Leave Overview only at the threshold. Reopening it during the break is allowed.
            if (activated != null && activated.blocked(now)) {
                returnHome(activated);
            }
            return;
        }
        if (ScreenContext.SETTINGS.equals(foreground)) {
            if (store.warnInSettings && !reminded) {
                for (Limiter rule : store.limiters.values()) {
                    if (rule.blocked(now)) {
                        reminded = true;
                        popup.show(rule, true);
                        break;
                    }
                }
            }
            return;
        }
        Limiter rule = blocking(now);
        if (rule == null || screens.protectedApp(foreground)) {
            return;
        }
        if (ScreenContext.HOME.equals(foreground)) {
            if (!homePending && !popup.visible() && !EmergencyActivity.visible
                    && !AlertActivity.visible && !MainActivity.visible) {
                popup.show(rule, false);
            }
            return;
        }
        returnHome(rule);
    }

    private void returnHome(Limiter rule) {
        countdown.close();
        IntentPrompt.close();
        Stats.event(this,"blocked",foreground);
        if (performGlobalAction(GLOBAL_ACTION_HOME)) {
            sentHomeAt = SystemClock.elapsedRealtime();
            foreground = ScreenContext.HOME;
            beforeLock = null;
            // Let the launcher take focus before attaching the dialog, so the
            // navigation itself cannot close it or steal focus from its buttons.
            pendingBlock = rule;
            homePending = true;
            handler.removeCallbacks(checkHome);
            handler.postDelayed(checkHome, 300);
            return;
        }
        if (!popup.visible()) {
            popup.show(rule, false);
        }
    }

    boolean keepHomeBlocked() {
        return interactive() && ScreenContext.HOME.equals(foreground)
            && blocking(System.currentTimeMillis()) != null;
    }

    boolean lockScreen() {
        if (Build.VERSION.SDK_INT < 28) return false;
        try {
            return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        } catch (SecurityException denied) {
            return false;
        }
    }

    void onPopupDismissed() {
        // Recheck the current Home rule in case it expired while the popup was open.
        if (ScreenContext.HOME.equals(foreground) && interactive()) {
            enforce(null);
        }
    }

    // A timer tick can run before Android announces a newly launched activity.
    // Don't put a second Home dialog over it while the switch is in flight.
    void leavingPopup() {
        if (ScreenContext.HOME.equals(foreground)) {
            pendingBlock = null;
            homePending = true;
            handler.removeCallbacks(checkHome);
            handler.postDelayed(checkHome, 2_000);
        }
    }

    void openHourBack(String id, String control) {
        leavingPopup();
        Intent intent = new Intent(this, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (id != null) {
            intent.putExtra("limiter", id).putExtra("control", control);
        }
        startActivity(intent);
    }

    @Override public void onInterrupt() { countdown.close(); }

    @Override
    public void onDestroy() {
        connected = false;
        countdown.close();
        IntentPrompt.close();
        handler.removeCallbacksAndMessages(null);
        if (popup != null) {
            popup.close();
        }
        if (registered) {
            unregisterReceiver(screen);
        }
        super.onDestroy();
    }
}
