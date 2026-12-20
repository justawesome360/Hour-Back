package com.justawesome360.comingsoon;

final class Signal {
    static final int WAITING = 0;
    static final int FIRED = 1;
    static final int CONFIRMING = 2;

    int id;
    String title;
    boolean alarm;
    long dueAt;
    boolean notification;
    boolean popup;
    boolean looping;
    int snoozeMinutes;
    int confirmSeconds;
    int state;
    boolean quiet;
    long confirmAt;

    boolean ringing() {
        return state == FIRED && looping && !quiet;
    }

    void fire() {
        state = FIRED;
        quiet = false;
    }

    void snooze(int minutes, long now) {
        state = WAITING;
        dueAt = now + minutes * Limiter.MINUTE;
        snoozeMinutes = minutes;
        quiet = false;
        confirmAt = 0;
    }

    void startCompletion(long now) {
        if (state == FIRED) {
            state = CONFIRMING;
            quiet = true;
            confirmAt = now + confirmSeconds * 1_000L;
        }
    }

    boolean canComplete(long now) {
        return state == CONFIRMING && now >= confirmAt;
    }

    void cancelCompletion() {
        if (state == CONFIRMING) {
            state = FIRED;
            confirmAt = 0;
        }
    }
}
