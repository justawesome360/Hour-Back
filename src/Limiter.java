package com.justawesome360.comingsoon;

import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.Set;

final class Limiter {
    static final long MINUTE = 60_000L;
    static final int MAX_COUNTDOWN = 7 * 24 * 60 * 60;
    static final int DEFAULT_RELOCK_SECONDS = 5;
    static final int MAX_RELOCK_SECONDS = 3600;
    static final int END_OFF = 0, END_CHIME = 1, END_ALARM = 2, END_REPEAT = 3;
    static final int DEFAULT_END_SECONDS = 5, MAX_END_SECONDS = 60;
    String id;
    String title;
    Set<String> packages = new LinkedHashSet<>();
    int allowanceMinutes;
    int blockMinutes;
    static final int ACCUMULATE = 0, RESET_ON_EXIT = 1, RESET_AFTER = 2, REFILL = 3;
    int sessionMode = ACCUMULATE;
    int resetAfterMinutes = 2;
    long awaySince;
    static final int LOCK_THIS = 0;
    static final int LOCK_ALL = 1;
    static final int LOCK_NONE = 2;
    static final int LAUNCHER_OFF = 0;
    static final int LAUNCHER_DEFAULT = 1;
    static final int LAUNCHER_CUSTOM = 2;
    static final int LAUNCHER_ALL = 3;
    static final String RECENTS = ":recents";

    int lockMode = LOCK_THIS;
    boolean countRecents;
    boolean blockRecents;
    boolean blockHome;
    int launcher;
    Set<String> shortcuts = new LinkedHashSet<>();
    String message = "";
    String image = "";
    boolean enabled = true;
    long usedMillis;
    long blockUntil;
    long pauseUntil;
    // endMode is the automatic choice, as in 2.7. When automatic alerts
    // are off, endPreset holds the user's sound choice for a one-off alert.
    int endMode = END_OFF;
    int endPreset = END_OFF;
    int endSeconds = DEFAULT_END_SECONDS;
    String endSound = "";
    int endPlays;
    boolean endNotification, endPopup, endOnLock, endWake;
    int endDismissSeconds = 5;
    final BlockNotice notice = new BlockNotice();

    String folder = "";
    boolean allowRewards;
    long focusUntil;
    int dailyMinutes;
    int resetMinute;
    int rolloverLimit;
    int weekdays;
    int startMinute;
    int endMinute;
    int maxLaunches;
    boolean hourly;
    int penaltyMinutes;
    int breakMinutes;
    int delayMinutes;
    int[] warningSeconds = new int[0];
    int countdownStart;
    int countdownEnd;
    boolean autoLock;
    int relockSeconds = DEFAULT_RELOCK_SECONDS;
    boolean resumeRelock;
    boolean intentional;

    long dayStart;
    long dayEnd;
    long dailyUsed;
    long carried;
    int strikes;
    long launchEnd;
    int launches;
    long breakUntil;
    long changeAt;
    String change = "";
    String changeDetails = "";

    private long scheduledUntil;
    private long nextSchedule;
    private long scheduleMinute = Long.MIN_VALUE;
    private long dailyUntil;
    private long launchUntil;
    private String warning;
    private long intendedMillis;
    // For the current usage block only. Never exported, backed up or logged.
    private transient String exhaustedBy;

    boolean hasEndAlert() { return endMode != END_OFF || endPreset != END_OFF; }

    int alertMode() {
        if (endMode != END_OFF) return endMode;
        return endPreset == END_OFF ? END_CHIME : endPreset;
    }

    void setEndAlert(int mode, boolean automatic) {
        endMode = automatic ? mode : END_OFF;
        endPreset = automatic ? END_OFF : mode;
    }

    boolean paused(long now) {
        return enabled && pauseUntil > now;
    }

    long end() {
        return Math.max(Math.max(blockUntil, focusUntil), Math.max(breakUntil,
            Math.max(scheduledUntil, Math.max(dailyUntil, launchUntil))));
    }

    boolean blocked(long now) {
        return enabled && !paused(now) && end() > now;
    }

    String blockSource(long now) {
        return blockUntil > now && blocked(now) ? exhaustedBy : null;
    }

    String blockReason(long now, String appLabel) {
        if (!blocked(now)) return "";
        if (blockUntil > now) {
            if (RECENTS.equals(exhaustedBy)) return "Time ran out in Recents";
            if (exhaustedBy != null && appLabel != null && !appLabel.isEmpty() && !appLabel.equals(exhaustedBy)) {
                return "Time ran out in " + appLabel;
            }
            return "Time limit reached";
        }
        // Overlapping restrictions can outlast the original usage timer.
        long until = end();
        if (until == dailyUntil) return "Daily budget reached";
        if (until == launchUntil) return "App opening limit reached";
        if (until == focusUntil) return "Focus session active";
        if (until == scheduledUntil) return "Scheduled block";
        return "Required break";
    }

    boolean locked(long now) {
        return lockMode != LOCK_NONE && blocked(now);
    }

    private boolean tracks(String foreground) {
        return RECENTS.equals(foreground) ? countRecents : packages.contains(foreground);
    }

    // Only confirmed changes to the foreground (including screen off) reach
    // here. A keyboard, transient system panel or lost signal is not an exit.
    boolean observeScreen(String next, long now) {
        if (next == null || sessionMode == ACCUMULATE || !enabled) return false;
        boolean changed = refreshAway(now);
        if (tracks(next)) {
            if (awaySince == 0) return changed;
            awaySince = 0;
            return true;
        }
        if (usedMillis <= 0 || awaySince != 0) return changed;
        if (sessionMode == RESET_ON_EXIT) {
            usedMillis = 0;
        } else {
            awaySince = now;
        }
        return true;
    }

    // Persist a wall-clock anchor so sleep and process recreation need no
    // alarm. Only the shared use allowance can recover, never daily usage,
    // launch counters, penalties or a running block.
    private boolean refreshAway(long now) {
        if (awaySince == 0) return false;
        if (!enabled || usedMillis <= 0 || (sessionMode != RESET_AFTER && sessionMode != REFILL)) {
            awaySince = 0;
            return true;
        }
        if (now < awaySince) {
            awaySince = now;
            return true;
        }
        long away = now - awaySince;
        if (away == 0) return false;
        if (sessionMode == RESET_AFTER) {
            if (away < resetAfterMinutes * MINUTE) return false;
            usedMillis = 0;
        } else {
            usedMillis = Math.max(0, usedMillis - away);
        }
        awaySince = usedMillis == 0 ? 0 : now;
        return true;
    }

    boolean accepts(String foreground, long now) {
        return enabled && !paused(now) && !blocked(now) && packages.contains(foreground);
    }

    long dailyRemaining() {
        return Math.max(0, dailyMinutes * MINUTE + carried - dailyUsed);
    }

    long remaining() {
        long available = Math.max(0, allowanceMinutes * MINUTE - usedMillis);
        if (dailyMinutes > 0) {
            available = Math.min(available, dailyRemaining());
        }
        return intendedMillis > 0 ? Math.min(available, intendedMillis) : available;
    }

    // A zero start disables the display. Malformed settings never opt a user in.
    boolean setCountdown(int start, int end) {
        boolean valid = start > 0 && start <= MAX_COUNTDOWN && end >= 0 && end < start;
        countdownStart = valid ? start : 0;
        countdownEnd = valid ? end : 0;
        return valid;
    }

    // Use the same balance as enforcement, including daily and intentional limits.
    // Both endpoints are visible. -1 hides the badge without affecting app usage.
    int countdownSeconds(String foreground, long now) {
        if (countdownStart == 0 || !tracks(foreground) || !enabled || paused(now) || blocked(now)) return -1;
        int seconds = (int) ((remaining() + 500) / 1_000);
        return seconds >= countdownEnd && seconds <= countdownStart ? seconds : -1;
    }

    // Calendar arithmetic keeps a local reset time across changes in daylight saving.
    private static Calendar at(long now, int minute, int dayOffset) {
        Calendar date = Calendar.getInstance();
        date.setTimeInMillis(now);
        date.add(Calendar.DATE, dayOffset);
        date.set(Calendar.HOUR_OF_DAY, minute / 60);
        date.set(Calendar.MINUTE, minute % 60);
        date.set(Calendar.SECOND, 0);
        date.set(Calendar.MILLISECOND, 0);
        return date;
    }

    private long scheduleEnd(long now) {
        Calendar start = at(now, startMinute, 0);
        int day = start.getTimeInMillis() > now ? -1 : 0;
        if (day == -1) {
            start = at(now, startMinute, day);
        }
        int bit = 1 << (start.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY);
        if ((weekdays & bit) == 0) {
            return 0;
        }
        int endDay = day + (endMinute <= startMinute ? 1 : 0);
        long until = at(now, endMinute, endDay).getTimeInMillis();
        return until > now ? until : 0;
    }

    // Wake at the next scheduled start if the entire interval might pass
    // while the screen is off. Ordinary usage timers need no such wakeup.
    private long nextStart(long now) {
        Calendar start = at(now, startMinute, 0);
        for (int i = 0; i <= 7; i++, start.add(Calendar.DATE, 1)) {
            int bit = 1 << (start.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY);
            if ((weekdays & bit) != 0 && start.getTimeInMillis() > now) return start.getTimeInMillis();
        }
        return 0;
    }

    long nextSchedule() { return nextSchedule; }

    boolean scheduleBridges(long previousEnd) {
        return scheduledUntil > 0 && scheduleEnd(previousEnd) == scheduledUntil;
    }

    void invalidateSchedule() { scheduleMinute = Long.MIN_VALUE; }

    private void resetDay(long now) {
        long oldEnd = dayEnd;
        int offset = at(now, resetMinute, 0).getTimeInMillis() > now ? -1 : 0;
        dayStart = at(now, resetMinute, offset).getTimeInMillis();
        dayEnd = at(now, resetMinute, offset + 1).getTimeInMillis();
        if (oldEnd > 0 && oldEnd <= now && dailyMinutes > 0) {
            long unused = dailyRemaining();
            // Account for any whole days with no activity, without looping over missed dates.
            if (oldEnd < dayStart) {
                long skipped = Math.max(1, Math.round((dayStart - oldEnd) / (double) (1440 * MINUTE)));
                unused += Math.min(skipped, rolloverLimit) * dailyMinutes * MINUTE;
            }
            carried = Math.min(rolloverLimit * MINUTE, unused);
        }
        dailyUsed = 0;
        strikes = 0;
    }

    // Refresh before checking blocks, even while no selected app is open.
    boolean refresh(long now) {
        boolean changed = refreshAway(now);
        if (blockUntil <= now) exhaustedBy = null;
        if (weekdays != 0 && scheduleMinute != now / MINUTE) {
            scheduleMinute = now / MINUTE;
            scheduledUntil = scheduleEnd(now);
            nextSchedule = enabled && endMode != END_OFF && scheduledUntil <= pauseUntil ? nextStart(now) : 0;
        } else if (weekdays == 0) {
            scheduledUntil = nextSchedule = 0;
        }
        if ((dailyMinutes > 0 || penaltyMinutes > 0 || (maxLaunches > 0 && !hourly))
                && (dayEnd <= now || dayStart > now)) {
            resetDay(now);
            changed = true;
        }
        dailyUntil = dailyMinutes > 0 && dailyRemaining() == 0 ? dayEnd : 0;
        if (maxLaunches > 0 && (launchEnd <= now || hourly && launchEnd - now > 60 * MINUTE)) {
            if (hourly) {
                Calendar hour = Calendar.getInstance();
                hour.setTimeInMillis(now);
                // Elapsed time avoids resolving the repeated 1 AM to the wrong
                // side of a daylight-saving transition.
                launchEnd = now + (60 - hour.get(Calendar.MINUTE)) * MINUTE
                    - hour.get(Calendar.SECOND) * 1_000L - hour.get(Calendar.MILLISECOND);
            } else {
                launchEnd = dayEnd;
            }
            launches = 0;
            changed = true;
        }
        launchUntil = maxLaunches > 0 && launches > maxLaunches ? launchEnd : 0;
        return changed;
    }

    boolean opened(String foreground, long now) {
        intendedMillis = 0;
        boolean changed = refresh(now);
        if (!enabled || paused(now) || !packages.contains(foreground)) {
            return changed;
        }
        if (breakMinutes > 0 && breakUntil > now) {
            breakUntil = now + breakMinutes * MINUTE;
            return true;
        }
        if (blocked(now) || maxLaunches == 0) {
            return changed;
        }
        launches++;
        if (launches > maxLaunches) {
            launchUntil = launchEnd;
        }
        return true;
    }

    void intend(int minutes) {
        intendedMillis = minutes * MINUTE;
    }

    String takeWarning() {
        String result = warning;
        warning = null;
        return result;
    }

    boolean count(String foreground, long elapsed, long now) {
        if (!enabled || paused(now) || !tracks(foreground) || elapsed <= 0) {
            return false;
        }
        refresh(now);
        if (blocked(now)) {
            return false;
        }
        long before = remaining();
        long spent = Math.min(elapsed, before);
        usedMillis += spent;
        if (dailyMinutes > 0) {
            dailyUsed += Math.min(spent, now - dayStart);
            if (dailyRemaining() == 0) {
                dailyUntil = dayEnd;
            }
        }
        boolean intentExpired = intendedMillis > 0 && spent >= intendedMillis;
        intendedMillis = Math.max(0, intendedMillis - spent);
        if (usedMillis >= allowanceMinutes * MINUTE || intentExpired) {
            // A shorter allowance after an edit can leave zero time to charge.
            exhaustedBy = spent > 0 ? foreground : null;
            usedMillis = 0;
            long duration = blockMinutes + (long) strikes * penaltyMinutes;
            blockUntil = now + duration * MINUTE;
            if (penaltyMinutes > 0) {
                strikes++;
            }
            if (breakMinutes > 0) {
                breakUntil = now + breakMinutes * MINUTE;
            }
        }
        if (!blocked(now)) {
            long after = remaining();
            for (int seconds : warningSeconds) {
                if (before > seconds * 1_000L && after <= seconds * 1_000L) {
                    String duration = seconds % 60 == 0 ? (seconds / 60) + " min" : seconds + " sec";
                    warning = title + " · " + duration + " left";
                }
            }
        }
        return true;
    }

    boolean pause(int minutes, long now, boolean emergency) {
        if (!enabled || (!emergency && locked(now))) {
            return false;
        }
        long nextPause = now + minutes * MINUTE;
        long heldUntil = Math.max(now, pauseUntil);
        if (blockUntil > heldUntil) {
            blockUntil += nextPause - heldUntil;
        }
        if (breakUntil > heldUntil) {
            breakUntil += nextPause - heldUntil;
        }
        pauseUntil = nextPause;
        invalidateSchedule();
        return true;
    }

    boolean setEnabled(boolean value, long now, boolean emergency) {
        if (!emergency && locked(now)) {
            return false;
        }
        enabled = value;
        clearUsage();
        return true;
    }

    void clearUsage() {
        notice.clear();
        invalidateSchedule();
        usedMillis = 0;
        awaySince = 0;
        blockUntil = 0;
        exhaustedBy = null;
        pauseUntil = 0;
        breakUntil = 0;
        intendedMillis = 0;
        warning = null;
    }

    // An edit cannot reset usage just by changing a label, package or display option.
    void inheritProgress(Limiter previous, long now) {
        // A one-off opt-in follows edits to its saved preset within this block.
        if (endMode == previous.endMode && (endMode == END_OFF || endSeconds == previous.endSeconds
                && endPlays == previous.endPlays && endSound.equals(previous.endSound))) {
            notice.copyFrom(previous.notice);
        } else {
            notice.clear();
        }
        usedMillis = previous.usedMillis;
        awaySince = sessionMode == previous.sessionMode ? previous.awaySince : 0;
        blockUntil = previous.blockUntil;
        exhaustedBy = previous.exhaustedBy;
        focusUntil = previous.focusUntil;
        pauseUntil = previous.pauseUntil;
        dailyUsed = previous.dailyUsed;
        carried = Math.min(rolloverLimit * MINUTE, previous.carried);
        dayStart = previous.dayStart;
        dayEnd = previous.dayEnd;
        strikes = previous.strikes;
        launches = previous.launches;
        launchEnd = previous.launchEnd;
        breakUntil = breakMinutes == 0 ? 0 : previous.breakUntil;
        if (previous.resetMinute != resetMinute || previous.hourly != hourly) {
            if (previous.resetMinute != resetMinute) {
                dayStart = dayEnd = 0;
            }
            launchEnd = 0;
        }
        scheduleMinute = Long.MIN_VALUE;
        refresh(now);
    }

    private int scheduleLength() {
        return endMinute - startMinute + (endMinute <= startMinute ? 1440 : 0);
    }

    // Compare actual intervals, including overnight schedules and the week boundary.
    private boolean coversSchedule(Limiter old) {
        if (old.weekdays == 0) return true;
        for (int day = 0; day < 7; day++) {
            if ((old.weekdays & (1 << day)) == 0) continue;
            int cursor = day * 1440 + old.startMinute;
            int end = cursor + old.scheduleLength();
            for (int i = day - 1; i <= day + 1 && cursor < end; i++) {
                if ((weekdays & (1 << ((i + 7) % 7))) == 0) continue;
                int start = i * 1440 + startMinute;
                if (start <= cursor) cursor = Math.max(cursor, start + scheduleLength());
            }
            if (cursor < end) return false;
        }
        return true;
    }

    boolean weakerThan(Limiter old) {
        return allowanceMinutes > old.allowanceMinutes || blockMinutes < old.blockMinutes
            || (sessionMode != old.sessionMode && sessionMode != ACCUMULATE && old.sessionMode != RESET_ON_EXIT)
            || (sessionMode == RESET_AFTER && old.sessionMode == RESET_AFTER && resetAfterMinutes < old.resetAfterMinutes)
            || !packages.containsAll(old.packages) || (!countRecents && old.countRecents)
            || (!blockRecents && old.blockRecents) || (!blockHome && old.blockHome)
            || (allowRewards && !old.allowRewards)
            || (old.autoLock && (!autoLock || relockSeconds > old.relockSeconds
                || (old.resumeRelock && !resumeRelock)))
            || (lockMode != old.lockMode && (lockMode == LOCK_NONE || old.lockMode == LOCK_ALL))
            || (old.dailyMinutes > 0 && (dailyMinutes == 0 || dailyMinutes > old.dailyMinutes))
            || rolloverLimit > old.rolloverLimit || resetMinute != old.resetMinute
            || (old.maxLaunches > 0 && (maxLaunches == 0 || maxLaunches > old.maxLaunches || hourly != old.hourly))
            || !coversSchedule(old)
            || penaltyMinutes < old.penaltyMinutes || breakMinutes < old.breakMinutes
            || delayMinutes < old.delayMinutes || (!intentional && old.intentional);
    }
}
