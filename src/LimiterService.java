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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LimiterService extends AccessibilityService {
    private static final String PREFERRED_CHANGED = "android.intent.action.ACTION_PREFERRED_ACTIVITY_CHANGED";
    static boolean connected;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private final ForegroundUsage usage = new ForegroundUsage();
    private boolean returnToHome;
    private ScreenContext screens;
    private PhoneState phoneState;
    private BlockPopup popup;
    final ScreenLock screenLock = new ScreenLock();
    private Limiter afterLock;
    private long lockRequestedAt;
    private boolean asleep;
    private final Countdown countdown = new Countdown(this);
    private long sentHomeAt;
    private Limiter pendingBlock;
    private boolean registered;
    private boolean reminded;
    private boolean homePending;
    private static final ExecutorService PROFILE_CHECKS = Executors.newSingleThreadExecutor();
    private volatile ProfileCheck profileRetry;
    private Runnable wakeCandidate;
    private int verifiedWindow = -1;
    private final Runnable checkHome = () -> {
        homePending = false;
        String foreground = usage.current();
        if (interactive() && ScreenContext.HOME.equals(foreground)) {
            observeSessions(foreground, false);
            Limiter pending = pendingBlock;
            pendingBlock = null;
            long now = System.currentTimeMillis();
            if (pending != null && store.limiters.get(pending.id) == pending && pending.blocked(now)
                    && !store.bypass(pending, foreground, now) && !popup.visible() && !inHourBack()) {
                popup.show(pending, false);
            }
            enforce(null);
        }
    };
    private final Runnable timer = new Runnable() {
        @Override
        public void run() {
            if (observePhone()) {
                TimeWidget.update(LimiterService.this, false);
                long uptime = SystemClock.uptimeMillis();
                enforce(sample(uptime, uptime));
            } else {
                sleep();
            }
            handler.postDelayed(this, 1_000L);
        }
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(action)) {
                if (!observePhone()) { sleep(); return; }
                if (asleep) enforce(null);
                String reason = intent.getStringExtra("reason");
                if ("recentapps".equals(reason)) {
                    boolean leavingHome = ScreenContext.HOME.equals(usage.current()) && popup.visible();
                    transition(Limiter.RECENTS, SystemClock.uptimeMillis());
                    if (leavingHome) usage.leavingHomePopup(SystemClock.uptimeMillis());
                } else if ("homekey".equals(reason)) {
                    // Ignore only the Home broadcast we requested to exit a blocked app.
                    if (ScreenContext.HOME.equals(usage.current()) && sentHomeAt != 0
                            && SystemClock.elapsedRealtime() - sentHomeAt < 3_000) {
                        sentHomeAt = 0;
                        return;
                    }
                    if (homePending && ScreenContext.HOME.equals(usage.current())) {
                        // A real Home key supersedes any delay for Overview.
                        awaitHome(pendingBlock);
                        return;
                    }
                    if (popup.visible()) {
                        if (keepHomeBlocked()) return;
                        popup.close();
                        if (ScreenContext.HOME.equals(usage.current())) {
                            onPopupDismissed();
                            return;
                        }
                    }
                    transition(ScreenContext.HOME, SystemClock.uptimeMillis());
                }
                return;
            }
            if (PREFERRED_CHANGED.equals(action)) {
                screens = new ScreenContext(context);
                return;
            }
            boolean awake = observePhone();
            if (Intent.ACTION_SCREEN_OFF.equals(action) || !awake) {
                sleep();
            } else {
                // A screen-off broadcast can be delayed or missed completely.
                // Do not carry a billable window across an unexpected unlock.
                long now = SystemClock.uptimeMillis();
                if (!asleep && !usage.settling(now)) forgetForeground(now);
                enforce(null);
            }
        }
    };

    private void sleep() {
        long uptime = SystemClock.uptimeMillis();
        cancelPendingWindow();
        if (!asleep) {
            // Only a non-billable launcher handoff may survive a screen lock.
            returnToHome = ScreenContext.HOME.equals(usage.current());
            asleep = true;
            sentHomeAt = 0;
            suspendWindow(uptime);
            observeSessions(":asleep", false);
        } else usage.suspend(uptime);
    }

    private void suspendWindow(long at) {
        cancelPendingWindow();
        usage.suspend(at);
        Stats.endSession(this);
        countdown.close();
        IntentPrompt.close();
        handler.removeCallbacks(checkHome);
        homePending = false;
        pendingBlock = null;
        if (popup != null) popup.close();
    }

    @Override
    protected void onServiceConnected() {
        countdown.close();
        SettingsExtras.init(this);
        store = Store.get(this);
        store.refresh(System.currentTimeMillis());
        screenLock.observe(store.limiters, System.currentTimeMillis(), null, false, null);
        afterLock = null;
        returnToHome = false;
        sentHomeAt = 0;
        suspendWindow(SystemClock.uptimeMillis());
        phoneState = new PhoneState();
        asleep = !observePhone();
        if (asleep) observeSessions(":asleep", false);
        popup = new BlockPopup(this, store);
        screens = new ScreenContext(this);
        connected = true;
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

    // Check the actual keyguard even on SCREEN_OFF. SCREEN_ON and USER_PRESENT
    // can both arrive for the same unlock, or a delayed lock can occur between them.
    private boolean observePhone() {
        long uptime = SystemClock.uptimeMillis();
        boolean gap = usage.lostContinuity(uptime, SystemClock.elapsedRealtime());
        boolean awake = getSystemService(PowerManager.class).isInteractive();
        boolean locked = getSystemService(KeyguardManager.class).isKeyguardLocked();
        if (phoneState.changed(awake, locked)) Stats.phone(this, locked);
        if (gap && awake && !locked && !asleep) forgetForeground(uptime);
        return awake && !locked;
    }

    private void forgetForeground(long uptime) {
        // Preserve a real Home block, but never a chargeable app or Overview.
        boolean home = ScreenContext.HOME.equals(usage.current());
        returnToHome = false;
        if (!home) suspendWindow(uptime);
        usage.wake(uptime);
        if (home) usage.enter(ScreenContext.HOME, uptime, uptime);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (store == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (!observePhone()) {
            sleep();
            return;
        }
        // Establish the wake boundary before checking the event timestamp.
        if (asleep) enforce(null);
        long eventAt = event.getEventTime();
        if (usage.outdated(eventAt)) return;
        String next = screens.identify(event, usage.current());
        if (next == null || usage.homeEcho(next, eventAt)) return;
        if (store.excludePrivate && event.getPackageName() != null
                && PrivateSpace.container(event.getPackageName().toString(), String.valueOf(event.getClassName()))) {
            next = PrivateSpace.EXCLUDED;
        }
        // A launcher can report a child window immediately after returning
        // from Overview, before checkHome has had time to show the controls.
        // Never turn an unknown window into a new Home or app visit.
        if (ScreenContext.UNKNOWN.equals(next) && launcherPopupActive()
                && screens.launcherInterruption(event, popup.belowSystemUi())) return;
        long uptime = SystemClock.uptimeMillis();
        if (ScreenContext.UNKNOWN.equals(next) || usage.delayed(eventAt, uptime)) {
            returnToHome = false;
            suspendWindow(Math.min(eventAt, uptime));
            return;
        }
        if (!next.startsWith(":") && !getPackageName().equals(next)) {
            String activity = event.getClassName().toString();
            int window = event.getWindowId();
            if (usage.settling(eventAt) && !next.equals(usage.current())) {
                // Unlock animations can briefly expose an old activity before
                // the launcher. Never debit it or spend a launch in that gap.
                String candidate = next;
                returnToHome = false;
                suspendWindow(eventAt);
                wakeCandidate = () -> {
                    wakeCandidate = null;
                    if (!observePhone() || usage.outdated(eventAt)
                            || usage.delayed(eventAt, SystemClock.uptimeMillis())) return;
                    enterApp(candidate, activity, window, eventAt);
                };
                handler.postDelayed(wakeCandidate, 650);
                return;
            }
            enterApp(next, activity, window, eventAt);
            return;
        }
        transition(next, eventAt);
    }

    private void enterApp(String next, String activity, int window, long eventAt) {
        if (store.excludePrivate) {
            boolean samePackage = next.equals(usage.current());
            boolean verified = samePackage && window >= 0 && window == verifiedWindow;
            if (!verified && PrivateSpace.hasAccess(this)) {
                // Never charge a window while its profile is uncertain.
                sample(SystemClock.uptimeMillis(), eventAt);
                returnToHome = false;
                suspendWindow(eventAt);
                ProfileCheck check = new ProfileCheck(next, activity, window, eventAt);
                profileRetry = check;
                // A second window from the same package can be a different copy.
                // Allow Android time to post the old activity's pause.
                if (samePackage) handler.postDelayed(check, 300);
                else check.run();
                return;
            }
        }
        transition(next, eventAt);
    }

    private void cancelPendingWindow() {
        if (wakeCandidate != null) handler.removeCallbacks(wakeCandidate);
        wakeCandidate = null;
        if (profileRetry != null) handler.removeCallbacks(profileRetry);
        profileRetry = null;
    }

    // UsageStats may lag behind accessibility, particularly during startup.
    // Query off the service thread and discard answers after a newer window,
    // lock or interruption. Never revive a stale foreground event.
    private final class ProfileCheck implements Runnable {
        final String pkg, activity;
        final int window;
        final long eventAt;
        int retries;

        ProfileCheck(String pkg, String activity, int window, long eventAt) {
            this.pkg = pkg;
            this.activity = activity;
            this.window = window;
            this.eventAt = eventAt;
        }

        @Override public void run() {
            if (profileRetry != this) return;
            PROFILE_CHECKS.execute(() -> {
                if (profileRetry != this) return;
                boolean local = PrivateSpace.local(LimiterService.this, pkg, activity);
                handler.post(() -> finishCheck(local));
            });
        }

        private void finishCheck(boolean local) {
            if (profileRetry != this) return;
            if (!observePhone() || profileRetry != this || usage.outdated(eventAt)
                    || usage.delayed(eventAt, SystemClock.uptimeMillis())) {
                cancelPendingWindow();
            } else if (local) {
                transition(pkg, eventAt);
                if (pkg.equals(usage.current())) verifiedWindow = window;
            } else if (retries < 2) {
                handler.postAtTime(this, eventAt + (retries++ == 0 ? 650 : 2_200));
            } else {
                transition(PrivateSpace.EXCLUDED, eventAt);
            }
        }
    }

    private boolean observeSession(Limiter rule, String next, long now) {
        // Launchers can report Home on the way to Overview. Wait for the
        // existing Home confirmation before ending a session that includes it.
        if (rule.countRecents && homePending && ScreenContext.HOME.equals(next)) return false;
        return rule.observeScreen(Limiter.RECENTS.equals(next) ? usage.screenFor(rule) : next, now);
    }

    private void observeSessions(String next, boolean opening) {
        long now = System.currentTimeMillis();
        boolean modified = false;
        for (Limiter rule : store.limiters.values()) {
            // A wake can resume the same visit without spending another launch.
            modified |= observeSession(rule, next, now);
            if (opening && !store.bypass(rule, next, now)) modified |= rule.opened(next, now);
        }
        if (modified) store.saveLimiters();
    }

    private void transition(String next, long eventAt) {
        cancelPendingWindow();
        long uptime = SystemClock.uptimeMillis();
        Limiter activated = sample(uptime, eventAt);
        boolean changed = !next.equals(usage.current());
        if (changed) verifiedWindow = -1;
        boolean opening = usage.enter(next, eventAt, uptime);
        if (changed) {
            homePending = ScreenContext.HOME.equals(next);
            Stats.endSession(this);
            IntentPrompt.close();
        }
        observeSessions(next, opening);
        if (opening) {
            if (!next.startsWith(":")) {
                Stats.usage(this,next,0,true);
                Alerts.onApp(this,next,0,true);
            }
            reminded = false;
        }
        if (changed) {
            // A launcher can announce its own activity briefly while switching to Overview.
            handler.removeCallbacks(checkHome);
            // Drop the old window first. Only rules for the new screen may
            // put controls back, including when entering or leaving Overview.
            popup.close();
            if (homePending) {
                handler.postDelayed(checkHome, 400L);
            } else {
                pendingBlock = null;
            }
        }
        // An app's last partial second must not eject a user who just
        // switched to Recents. Only counted time in Overview can do that.
        enforce(changed ? null : activated);
        if (opening && next.equals(usage.current()) && !screens.protectedApp(next) && blocking(System.currentTimeMillis()) == null) {
            long now = System.currentTimeMillis();
            for (Limiter rule : store.limiters.values()) {
                if (rule.intentional && rule.accepts(next,now) && !store.bypass(rule,next,now)) {
                    countdown.close();
                    IntentPrompt.show(this, next, rule, () -> {
                        if (performGlobalAction(GLOBAL_ACTION_HOME)) {
                            transition(ScreenContext.HOME, SystemClock.uptimeMillis());
                        }
                    });
                    break;
                }
            }
        }
    }

    private Limiter blocking(long now) {
        String foreground = usage.current();
        if (foreground == null || store.unlocked(now)) return null;
        boolean home = ScreenContext.HOME.equals(foreground);
        Limiter first = null;
        for (Limiter rule : store.limiters.values()) {
            if (rule.blocked(now) && FocusPolicy.covers(rule, foreground, home)
                    && !store.bypass(rule,foreground,now)) {
                if (rule.autoLock && Build.VERSION.SDK_INT >= 28) return rule;
                if (first == null) first = rule;
            }
        }
        return first;
    }

    // Return the first new block from this sample only, while updating every matching rule.
    private Limiter sample(long uptime, long through) {
        long elapsed = usage.take(uptime, through);
        String foreground = usage.current();
        long now = System.currentTimeMillis();
        store.refresh(now);
        if (asleep || foreground == null || elapsed <= 0 || IntentPrompt.visible() || blocking(now) != null) return null;
        if (!foreground.startsWith(":")) {
            Alerts.onApp(this,foreground,elapsed,false);
            Stats.usage(this, foreground, elapsed, false);
            Rewards.usage(this,foreground,elapsed);
        }
        if (store.unlocked(now)) return null;
        Limiter activated = null;
        boolean changed = false;
        for (Limiter limiter : store.limiters.values()) {
            // A delayed edit can change the group without a window transition.
            changed |= observeSession(limiter, foreground, now);
            if (store.bypass(limiter,foreground,now)) continue;
            long activeSince = Math.max(now - elapsed, Math.max(limiter.pauseUntil, limiter.blockUntil));
            activeSince = Math.max(activeSince, store.unlockUntil);
            boolean counted = limiter.count(usage.screenFor(limiter), now - activeSince, now);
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
        if (!interactive()) { sleep(); return; }
        String foreground = usage.current();
        boolean waking = asleep;
        if (waking) {
            asleep = false;
            usage.wake(SystemClock.uptimeMillis());
            foreground = null;
            store.refresh(now);
            if (returnToHome) {
                foreground = ScreenContext.HOME;
                long uptime = SystemClock.uptimeMillis();
                usage.enter(foreground, uptime, uptime);
            }
            returnToHome = false;
            // A non-Home limiter also gets its popup back after an automatic lock.
            // A foreground change cancels the handoff just like a normal block.
            if (afterLock != null && ScreenContext.HOME.equals(foreground)) {
                awaitHome(afterLock);
            }
            afterLock = null;
        } else if (afterLock != null) {
            // The system action returns before the display is actually asleep.
            // Don't reopen the popup in that gap. Recover if Android never sleeps.
            if (SystemClock.elapsedRealtime() - lockRequestedAt < 2500) return;
            if (ScreenContext.HOME.equals(foreground)) awaitHome(afterLock);
            afterLock = null;
        }
        boolean home = ScreenContext.HOME.equals(foreground);
        Limiter fresh = screenLock.observe(store.limiters, now, waking ? null : foreground,
            home, activated != null && activated.blocked(now) ? usage.recentsFrom() : null);
        popup.update(now);
        if (afterLock != null) return;
        countdown.update(store, usage, now);
        if (store.unlocked(now) || foreground == null) {
            return;
        }
        if (fresh != null && Build.VERSION.SDK_INT >= 28 && !screens.protectedApp(foreground)
                && !inHourBack() && !store.bypass(fresh, foreground, now) && !popup.visible()) {
            // Leave the blocked app before locking so waking cannot expose it.
            if (!home) returnHome(fresh);
            if (automaticLock(fresh) || !home) return;
        }
        if (Limiter.RECENTS.equals(foreground) && activated != null && activated.blocked(now)) {
            // Reaching the usage threshold in Overview still sends Home once.
            // Reopening Overview is governed solely by blockRecents.
            returnHome(activated);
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
        if (home || Limiter.RECENTS.equals(foreground)) {
            if (!homePending && !popup.visible() && !inHourBack()) {
                popup.show(rule, false);
            }
            return;
        }
        returnHome(rule);
    }

    private void returnHome(Limiter rule) {
        countdown.close();
        IntentPrompt.close();
        Stats.endSession(this);
        Stats.event(this, "blocked");
        if (performGlobalAction(GLOBAL_ACTION_HOME)) {
            sentHomeAt = SystemClock.elapsedRealtime();
            long uptime = SystemClock.uptimeMillis();
            usage.enter(ScreenContext.HOME, uptime, uptime);
            observeSessions(ScreenContext.HOME, false);
            returnToHome = false;
            awaitHome(rule);
            return;
        }
        if (!popup.visible()) {
            popup.show(rule, false);
        }
    }

    private void awaitHome(Limiter rule) {
        // Let the launcher take focus before attaching the dialog.
        pendingBlock = rule;
        homePending = true;
        handler.removeCallbacks(checkHome);
        handler.postDelayed(checkHome, 300);
    }

    private boolean inHourBack() {
        return MainActivity.visible || EmergencyActivity.visible || AlertActivity.visible
            || AlertService.popupVisible() || getPackageName().equals(usage.current());
    }

    boolean canRelock(Limiter rule) {
        String foreground = usage.current();
        long now = System.currentTimeMillis();
        return connected && interactive() && !asleep && !inHourBack() && rule.autoLock
            && store.limiters.get(rule.id) == rule && rule.blocked(now)
            && (ScreenContext.HOME.equals(foreground) || FocusPolicy.covers(rule, foreground, false))
            && !screens.protectedApp(foreground) && !store.bypass(rule, foreground, now);
    }

    boolean automaticLock(Limiter rule) {
        if (!canRelock(rule) || !lockScreen()) return false;
        handler.removeCallbacks(checkHome);
        homePending = false;
        pendingBlock = null;
        lockRequestedAt = SystemClock.elapsedRealtime();
        afterLock = rule;
        screenLock.reset(rule);
        popup.close();
        return true;
    }

    boolean keepHomeBlocked() {
        return interactive() && ScreenContext.HOME.equals(usage.current())
            && blocking(System.currentTimeMillis()) != null;
    }

    private boolean launcherScreen() {
        return ScreenContext.HOME.equals(usage.current()) || Limiter.RECENTS.equals(usage.current());
    }

    boolean launcherBlocked() {
        return launcherScreen() && interactive() && blocking(System.currentTimeMillis()) != null;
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
        // Check the current rule again in case it expired while the popup was open.
        if (launcherScreen() && interactive()) {
            enforce(null);
        }
    }

    // A cold start may take several seconds. Once Android accepts the launch,
    // wait for a real window announcement instead of assuming we're still on
    // Home after a timeout. Failed launches leave the current controls intact.
    void leavePopup(Runnable launch) {
        long requestedAt = SystemClock.uptimeMillis();
        launch.run();
        if (launcherScreen()) {
            usage.suspend(requestedAt);
            pendingBlock = null;
            homePending = false;
            handler.removeCallbacks(checkHome);
        }
    }

    void openHourBack(String id, String control) {
        Intent intent = new Intent(this, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (id != null) {
            intent.putExtra("limiter", id).putExtra("control", control);
        }
        leavePopup(() -> startActivity(intent));
    }

    private boolean launcherPopupActive() {
        return launcherScreen() && popup != null
            && (popup.visible() || homePending && keepHomeBlocked());
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (popup != null) popup.resize();
    }

    @Override public void onInterrupt() {
        // Android can interrupt accessibility feedback without changing apps.
        if (launcherPopupActive() && interactive()) {
            popup.pauseTimer();
            return;
        }
        returnToHome = false;
        suspendWindow(SystemClock.uptimeMillis());
    }

    @Override
    public void onDestroy() {
        cancelPendingWindow();
        connected = false;
        Stats.endSession(this);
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
