package com.dinodig.privacy;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.reaction.ActivityPipeline;
import com.dinodig.reaction.AppSwitchAdapter;
import com.dinodig.reaction.ReactionEngine;
import com.dinodig.tracking.ApplicationChangeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class PrivacyTest {

    private final AtomicReference<PrivacySettings> settings =
            new AtomicReference<>(PrivacySettings.defaults().withFileTracking(true).withFolderTracking(true).withBrowserTracking(true));
    private final PrivacyFilter filter = new PrivacyFilter(settings::get);

    @BeforeEach
    void resetTrackingBaseline() {
        // Tests that exercise filtering start from an explicit opt-in state;
        // production defaults remain privacy-first (all sources disabled).
        settings.set(PrivacySettings.defaults()
                .withFileTracking(true)
                .withFolderTracking(true)
                .withBrowserTracking(true));
    }

    private ActivityEvent ev(ActivityKind k) { return ActivityEvent.of(k, "x", 1_000); }

    @Test
    void pauseStopsEventsAndActiveTime() {
        settings.set(settings.get().withPaused(true));
        assertFalse(filter.collectingEvents());
        assertFalse(filter.countingActiveTime());
    }

    @Test
    void privateModeStopsEventsButStillCountsActiveTime() {
        settings.set(settings.get().withPrivateMode(true));
        assertFalse(filter.collectingEvents());
        assertTrue(filter.countingActiveTime());
    }

    @Test
    void excludedAppsAreCaseInsensitive() {
        settings.set(settings.get().withExcludedApps(Set.of("KeePass.exe")));
        assertFalse(filter.allowsApp("keepass.EXE"));
        assertTrue(filter.allowsApp("chrome.exe"));
    }

    @Test
    void excludedFolderBlocksItselfAndChildrenOnly() {
        settings.set(settings.get().withExcludedFolders(List.of("D:\\Private")));
        assertFalse(filter.allowsFolder("d:\\private"));
        assertFalse(filter.allowsFolder("D:\\Private\\Taxes\\2026"));
        assertTrue(filter.allowsFolder("D:\\PrivateStuff"));
        assertTrue(filter.allowsFolder("D:\\Projects"));
    }

    @Test
    void folderTrackingToggleBlocksAllFolders() {
        settings.set(settings.get().withFolderTracking(false));
        assertFalse(filter.allowsFolder("D:\\Projects"));
    }

    @Test
    void allActivitySourcesAreOffByDefault() {
        var defaults = new PrivacyFilter(PrivacySettings::defaults);
        assertFalse(defaults.allowsFiles());
        assertFalse(defaults.allowsFolderTracking());
        assertFalse(defaults.allowsBrowser());
    }

    @Test
    void appSwitchInvolvingExcludedAppIsDroppedInBothDirections() {
        settings.set(settings.get().withExcludedApps(Set.of("secret.exe")));
        var toSecret = new ApplicationChangeEvent("a.exe", "secret.exe", Instant.now());
        var fromSecret = new ApplicationChangeEvent("secret.exe", "a.exe", Instant.now());
        var normal = new ApplicationChangeEvent("a.exe", "b.exe", Instant.now());
        assertTrue(AppSwitchAdapter.adapt(toSecret, filter).isEmpty());
        assertTrue(AppSwitchAdapter.adapt(fromSecret, filter).isEmpty());
        assertEquals("b.exe", AppSwitchAdapter.adapt(normal, filter).get().label());
    }

    @Test
    void pipelineDropsEverythingWhilePausedOrPrivateAndInformsNoListener() {
        var engine = new ReactionEngine(() -> 5_000L);
        var pipeline = new ActivityPipeline(filter, engine);
        List<ActivityEvent> seen = new ArrayList<>();
        pipeline.addListener(seen::add);

        settings.set(settings.get().withPrivateMode(true));
        assertTrue(pipeline.submit(ev(ActivityKind.FILE_OPENED)).isEmpty());
        settings.set(settings.get().withPrivateMode(false).withPaused(true));
        assertTrue(pipeline.submit(ev(ActivityKind.FOLDER_OPENED)).isEmpty());
        assertTrue(seen.isEmpty());

        settings.set(settings.get().withPaused(false));
        assertTrue(pipeline.submit(ev(ActivityKind.FOLDER_OPENED)).isPresent());
        assertEquals(1, seen.size());
    }

    @Test
    void pipelineHonoursPerSourceToggles() {
        var pipeline = new ActivityPipeline(filter, new ReactionEngine(() -> 9_000L));
        settings.set(settings.get().withFileTracking(false).withBrowserTracking(false));
        assertTrue(pipeline.submit(ev(ActivityKind.FILE_OPENED)).isEmpty());
        assertTrue(pipeline.submit(ev(ActivityKind.TAB_OPENED)).isEmpty());
        assertTrue(pipeline.submit(ev(ActivityKind.APP_SWITCHED)).isPresent());
    }

    @Test
    void settingsPersistAcrossRestart(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("sub/privacy.properties");
        var store = new PrivacySettingsStore(file);
        var saved = PrivacySettings.defaults().withPrivateMode(true).withBrowserTracking(true)
                .withExcludedApps(Set.of("a.exe", "B.exe"))
                .withExcludedFolders(List.of("D:\\Private", "C:\\Secret Stuff"));
        store.save(saved);
        assertEquals(saved, new PrivacySettingsStore(file).load());
    }

    @Test
    void missingOrCorruptFileFallsBackToSafeDefaults(@TempDir Path dir) throws IOException {
        assertEquals(PrivacySettings.defaults(), new PrivacySettingsStore(dir.resolve("none")).load());
        Path bad = dir.resolve("bad");
        Files.write(bad, new byte[]{(byte) 0x5C, 0x75, 0x00, 0x7A}); // malformed unicode escape sequence
        assertEquals(PrivacySettings.defaults(), new PrivacySettingsStore(bad).load());
    }
    @Test
    void pipelineHonoursFolderAndBrowserSourceTogglesIndependently() {
        var folderPipeline = new ActivityPipeline(filter, new ReactionEngine(() -> 20_000L));
        settings.set(settings.get().withFolderTracking(false).withBrowserTracking(true));
        assertTrue(folderPipeline.submit(ev(ActivityKind.FOLDER_OPENED)).isEmpty());

        var browserPipeline = new ActivityPipeline(filter, new ReactionEngine(() -> 30_000L));
        settings.set(settings.get().withFolderTracking(true).withBrowserTracking(false));
        assertTrue(browserPipeline.submit(ev(ActivityKind.TAB_GROUP_NAVIGATED)).isEmpty());
    }

}
