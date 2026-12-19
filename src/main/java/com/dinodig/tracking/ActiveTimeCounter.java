
package com.dinodig.tracking;

/**
 * Counts active time between consecutive active samples.
 * Long gaps are discarded to avoid counting sleep or shutdown time.
 */
public final class ActiveTimeCounter {

    private static final long DEFAULT_MAX_GAP =
            10_000_000_000L;

    private final long maxSampleGapNanos;

    private long activeNanos;
    private long previousSampleNanos = -1;
    private boolean previousWasActive;

    public ActiveTimeCounter() {
        this(DEFAULT_MAX_GAP);
    }

    public ActiveTimeCounter(long maxSampleGapNanos) {
        if (maxSampleGapNanos <= 0) {
            throw new IllegalArgumentException(
                    "Maximum gap must be positive");
        }
        this.maxSampleGapNanos = maxSampleGapNanos;
    }

    public synchronized void addSample(
            long monotonicNanos, boolean active) {

        if (monotonicNanos < 0) {
            throw new IllegalArgumentException(
                    "Time cannot be negative");
        }

        if (previousSampleNanos >= 0
                && monotonicNanos >= previousSampleNanos
                && previousWasActive && active) {

            long gap = monotonicNanos - previousSampleNanos;

            if (gap <= maxSampleGapNanos) {
                activeNanos = Math.addExact(activeNanos, gap);
            }
        }

        previousSampleNanos = monotonicNanos;
        previousWasActive = active;
    }

    public synchronized long getActiveNanos() {
        return activeNanos;
    }

    public synchronized long getActiveSeconds() {
        return activeNanos / 1_000_000_000L;
    }

    public synchronized void reset() {
        activeNanos = 0;
        previousSampleNanos = -1;
        previousWasActive = false;
    }
}
