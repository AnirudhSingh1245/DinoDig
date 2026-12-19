package com.dinodig.reaction;

/** Distinct companion reactions with priority, duration and cooldown. */
public enum Reaction {
    //          priority  duration  cooldown (ms)
    GLANCE_AT_APP        (1,  700, 4000),
    SNIFF_FILE           (3, 1800, 2500),
    FILE_CLOSE_NOD       (2,  900, 2500),
    HEAD_TURN            (2, 1100, 2000),
    INVESTIGATE          (3, 1500, 2000),
    LOOK_BACK            (1,  800, 2500),
    DIG                  (5, 3500, 8000),
    LOOK_UP              (3, 1100, 2000),
    TURN_TO_TAB          (2,  900, 2500),
    TAB_EXPLORE          (3, 1400, 3000),
    TAB_CLOSE            (1,  700, 2500),
    WAKE_UP              (4, 1400,    0);

    private final int priority;
    private final long durationMillis;
    private final long cooldownMillis;

    Reaction(int priority, long durationMillis, long cooldownMillis) {
        this.priority = priority;
        this.durationMillis = durationMillis;
        this.cooldownMillis = cooldownMillis;
    }

    public int priority() { return priority; }
    public long durationMillis() { return durationMillis; }
    public long cooldownMillis() { return cooldownMillis; }
}
