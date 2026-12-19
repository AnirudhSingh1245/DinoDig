package com.dinodig.tracking;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DinoDigTrackingEngineTest {

    @Test
    void combinesActivityAndApplicationChanges() {

        List<TrackingSnapshot> samples = List.of(
                new TrackingSnapshot(0, true, "chrome.exe", 0),
                new TrackingSnapshot(1, true, "chrome.exe", 0),
                new TrackingSnapshot(2, true, "notepad.exe", 0)
        );

        AtomicInteger index = new AtomicInteger();

        DinoDigTrackingEngine engine =
                new DinoDigTrackingEngine(
                        () -> samples.get(index.getAndIncrement())
                );

        TrackingResult first = engine.sample();
        TrackingResult second = engine.sample();
        TrackingResult third = engine.sample();

        assertTrue(first.applicationChange().isEmpty());
        assertTrue(second.applicationChange().isEmpty());

        assertTrue(third.applicationChange().isPresent());
        assertEquals(
                "notepad.exe",
                third.applicationChange().get().currentApplication()
        );
    }

    @Test
    void doesNotRecordApplicationChangesWhileIdle() {

        List<TrackingSnapshot> samples = List.of(
                new TrackingSnapshot(0, true, "chrome.exe", 0),
                new TrackingSnapshot(0, false, "notepad.exe", 300),
                new TrackingSnapshot(1, true, "notepad.exe", 0)
        );

        AtomicInteger index = new AtomicInteger();

        DinoDigTrackingEngine engine =
                new DinoDigTrackingEngine(
                        () -> samples.get(index.getAndIncrement())
                );

        engine.sample();

        TrackingResult idleResult = engine.sample();
        TrackingResult resumedResult = engine.sample();

        assertTrue(idleResult.applicationChange().isEmpty());
        assertTrue(resumedResult.applicationChange().isPresent());
    }
}