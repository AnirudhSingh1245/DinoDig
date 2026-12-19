
package com.dinodig.tracking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ActiveTimeCounterTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void countsActiveIntervals() {
        ActiveTimeCounter counter = new ActiveTimeCounter();

        counter.addSample(1 * SECOND, true);
        counter.addSample(3 * SECOND, true);
        counter.addSample(5 * SECOND, false);
        counter.addSample(8 * SECOND, true);
        counter.addSample(10 * SECOND, true);

        assertEquals(4, counter.getActiveSeconds());
    }

    @Test
    void ignoresLongGaps() {
        ActiveTimeCounter counter =
                new ActiveTimeCounter(5 * SECOND);

        counter.addSample(1 * SECOND, true);
        counter.addSample(20 * SECOND, true);

        assertEquals(0, counter.getActiveSeconds());
    }

    @Test
    void firstSampleDoesNotCountTime() {
        ActiveTimeCounter counter = new ActiveTimeCounter();

        counter.addSample(5 * SECOND, true);

        assertEquals(0, counter.getActiveSeconds());
    }

    @Test
    void resetClearsTime() {
        ActiveTimeCounter counter = new ActiveTimeCounter();

        counter.addSample(1 * SECOND, true);
        counter.addSample(3 * SECOND, true);
        counter.reset();

        assertEquals(0, counter.getActiveSeconds());
    }
}
