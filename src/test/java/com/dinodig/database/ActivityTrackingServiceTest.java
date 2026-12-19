package com.dinodig.database;

import com.dinodig.tracking.ApplicationChangeEvent;
import com.dinodig.tracking.TrackingResult;
import com.dinodig.tracking.TrackingSnapshot;
import com.dinodig.privacy.PrivacyFilter;
import com.dinodig.privacy.PrivacySettings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Set;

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
    @Test
    void pauseDoesNotBackfillActiveTimeAndExcludedAppsAreNotStored() throws Exception {
        ActivityDatabase database = new ActivityDatabase(
                temporaryDirectory.resolve("privacy.db"));

        ApplicationChangeEvent excluded = new ApplicationChangeEvent(
                "chrome.exe", "private.exe", Instant.parse("2026-12-19T05:30:00Z"));

        List<TrackingResult> samples = List.of(
                new TrackingResult(new TrackingSnapshot(0, true, "chrome.exe", 0), Optional.empty()),
                new TrackingResult(new TrackingSnapshot(10, true, "private.exe", 0), Optional.of(excluded)),
                new TrackingResult(new TrackingSnapshot(20, true, "chrome.exe", 0), Optional.of(excluded))
        );
        AtomicInteger index = new AtomicInteger();
        ActivityTrackingService service = new ActivityTrackingService(
                database, () -> samples.get(index.getAndIncrement()));

        AtomicReference<PrivacySettings> settings = new AtomicReference<>(
                PrivacySettings.defaults().withExcludedApps(Set.of("private.exe")));
        service.setPrivacyFilter(new PrivacyFilter(settings::get));
        service.initialize();

        service.sampleAndPersist();
        settings.set(settings.get().withPaused(true));
        service.sampleAndPersist();
        settings.set(settings.get().withPaused(false));
        service.sampleAndPersist();

        assertEquals(10, service.getTotalActiveSeconds(),
                "Only the ten seconds after resuming should be counted");
        assertTrue(service.getRecentApplicationChanges(10).isEmpty(),
                "Application changes involving an excluded app must not be stored");
    }

    @Test
    void privateModeCountsActiveTimeButDoesNotPersistEvents() throws Exception {
        ActivityDatabase database = new ActivityDatabase(
                temporaryDirectory.resolve("private-mode.db"));
        ApplicationChangeEvent hidden = new ApplicationChangeEvent(
                "chrome.exe", "private.exe", Instant.parse("2026-12-19T05:30:00Z"));
        ApplicationChangeEvent visible = new ApplicationChangeEvent(
                "chrome.exe", "notepad.exe", Instant.parse("2026-12-19T05:31:00Z"));
        List<TrackingResult> samples = List.of(
                new TrackingResult(new TrackingSnapshot(0, true, "chrome.exe", 0), Optional.empty()),
                new TrackingResult(new TrackingSnapshot(10, true, "private.exe", 0), Optional.of(hidden)),
                new TrackingResult(new TrackingSnapshot(15, true, "notepad.exe", 0), Optional.of(visible)));
        AtomicInteger index = new AtomicInteger();
        ActivityTrackingService service = new ActivityTrackingService(
                database, () -> samples.get(index.getAndIncrement()));
        AtomicReference<PrivacySettings> settings = new AtomicReference<>(PrivacySettings.defaults());
        service.setPrivacyFilter(new PrivacyFilter(settings::get));
        service.initialize();

        service.sampleAndPersist();
        settings.set(settings.get().withPrivateMode(true));
        service.sampleAndPersist();
        settings.set(settings.get().withPrivateMode(false));
        service.sampleAndPersist();

        assertEquals(15, service.getTotalActiveSeconds(),
                "Private Mode suppresses history but does not pause active-time evolution");
        var events = service.getRecentApplicationChanges(10);
        assertEquals(1, events.size());
        assertEquals("notepad.exe", events.get(0).currentApplication());
    }

    @Test
    void deletingHistoryResetsThePersistenceBaseline() throws Exception {
        ActivityDatabase database = new ActivityDatabase(
                temporaryDirectory.resolve("delete-baseline.db"));
        List<TrackingResult> samples = List.of(
                new TrackingResult(new TrackingSnapshot(0, true, "chrome.exe", 0), Optional.empty()),
                new TrackingResult(new TrackingSnapshot(5, true, "chrome.exe", 0), Optional.empty()),
                new TrackingResult(new TrackingSnapshot(5, true, "chrome.exe", 0), Optional.empty()),
                new TrackingResult(new TrackingSnapshot(7, true, "chrome.exe", 0), Optional.empty()));
        AtomicInteger index = new AtomicInteger();
        ActivityTrackingService service = new ActivityTrackingService(
                database, () -> samples.get(index.getAndIncrement()));
        service.initialize();
        service.sampleAndPersist();
        service.sampleAndPersist();
        assertEquals(5, service.getTotalActiveSeconds());

        service.deleteHistory();
        service.sampleAndPersist();

        assertEquals(2, service.getTotalActiveSeconds(),
                "Deleted history must not reappear from the pre-deletion in-memory counter");
    }

}