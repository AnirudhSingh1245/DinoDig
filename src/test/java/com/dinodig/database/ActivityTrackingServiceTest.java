package com.dinodig.database;

import com.dinodig.tracking.ApplicationChangeEvent;
import com.dinodig.tracking.TrackingResult;
import com.dinodig.tracking.TrackingSnapshot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ActivityTrackingServiceTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void savesOnlyNewActiveSeconds() throws Exception {

        ActivityDatabase database = new ActivityDatabase(
                temporaryDirectory.resolve("activity.db")
        );

        List<TrackingResult> samples = List.of(
                new TrackingResult(
                        new TrackingSnapshot(0, true, "chrome.exe", 0),
                        Optional.empty()
                ),
                new TrackingResult(
                        new TrackingSnapshot(2, true, "chrome.exe", 0),
                        Optional.empty()
                ),
                new TrackingResult(
                        new TrackingSnapshot(5, true, "chrome.exe", 0),
                        Optional.empty()
                )
        );

        AtomicInteger index = new AtomicInteger();

        ActivityTrackingService service =
                new ActivityTrackingService(
                        database,
                        () -> samples.get(index.getAndIncrement())
                );

        service.initialize();

        service.sampleAndPersist();
        service.sampleAndPersist();
        service.sampleAndPersist();

        assertEquals(5, service.getTotalActiveSeconds());
    }

    @Test
    void savesApplicationChanges() throws Exception {

        ActivityDatabase database = new ActivityDatabase(
                temporaryDirectory.resolve("events.db")
        );

        ApplicationChangeEvent event =
                new ApplicationChangeEvent(
                        "chrome.exe",
                        "notepad.exe",
                        Instant.parse("2026-12-19T05:30:00Z")
                );

        TrackingResult sample = new TrackingResult(
                new TrackingSnapshot(0, true, "notepad.exe", 0),
                Optional.of(event)
        );

        ActivityTrackingService service =
                new ActivityTrackingService(database, () -> sample);

        service.initialize();
        service.sampleAndPersist();

        var savedEvents =
                service.getRecentApplicationChanges(10);

        assertEquals(1, savedEvents.size());
        assertEquals(
                "chrome.exe",
                savedEvents.get(0).previousApplication()
        );
        assertEquals(
                "notepad.exe",
                savedEvents.get(0).currentApplication()
        );
    }

    @Test
    void requiresInitializationBeforeSampling() {

        ActivityDatabase database = new ActivityDatabase(
                temporaryDirectory.resolve("uninitialized.db")
        );

        ActivityTrackingService service =
                new ActivityTrackingService(
                        database,
                        () -> new TrackingResult(
                                new TrackingSnapshot(
                                        0, true, "chrome.exe", 0
                                ),
                                Optional.empty()
                        )
                );

        assertThrows(
                IllegalStateException.class,
                service::sampleAndPersist
        );
    }
}