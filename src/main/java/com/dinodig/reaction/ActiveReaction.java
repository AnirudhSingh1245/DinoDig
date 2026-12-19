package com.dinodig.reaction;

import com.dinodig.event.Direction;

/** A reaction currently being played by the companion. */
public record ActiveReaction(
        Reaction reaction,
        Direction direction,
        long startedAtMillis,
        long endsAtMillis) {

    /** Animation progress from 0.0 (just started) to 1.0 (finished). */
    public double progress(long nowMillis) {
        long total = endsAtMillis - startedAtMillis;
        if (total <= 0) {
            return 1.0;
        }
        double p = (double) (nowMillis - startedAtMillis) / total;
        return Math.max(0.0, Math.min(1.0, p));
    }

    public boolean isFinished(long nowMillis) {
        return nowMillis >= endsAtMillis;
    }
}
