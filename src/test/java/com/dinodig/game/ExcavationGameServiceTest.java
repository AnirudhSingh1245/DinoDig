package com.dinodig.game;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.event.Direction;
import com.dinodig.privacy.PrivacyFilter;
import com.dinodig.privacy.PrivacySettings;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ExcavationGameServiceTest {
    @TempDir Path directory;

    @Test
    void startsEmptyAndPersistsAcrossServiceRestart() throws Exception {
        Path db = directory.resolve("game.db");
        ExcavationGameService first = new ExcavationGameService(db);
        first.initialize();
        assertEquals(0, first.snapshot().points());
        first.record(new ActivityEvent(ActivityKind.FOLDER_DEEP_DIVE, Direction.NONE, "Projects", 3, 100_000));
        assertEquals(5, first.snapshot().points());

        ExcavationGameService reopened = new ExcavationGameService(db);
        reopened.initialize();
        assertEquals(5, reopened.snapshot().points());
        assertEquals(1, reopened.recentActivity(10).size());
    }

    @Test
    void awardsOnlyClassifiedKindsAndAppliesCooldownAndDailyCap() throws Exception {
        ExcavationGameService game = new ExcavationGameService(directory.resolve("cap.db"));
        game.initialize();
        game.record(event(ActivityKind.APP_SWITCHED, 100_000));
        assertEquals(0, game.snapshot().points());

        for (int i = 0; i < 8; i++) {
            game.record(event(ActivityKind.FOLDER_DEEP_DIVE, 200_000L + i * 21_000L));
        }
        assertEquals(ExcavationGameService.DAILY_POINT_CAP, game.snapshot().points());
    }

    @Test
    void fossilDiscoveryIsUniqueAndUnlocksAtPointThreshold() throws Exception {
        ExcavationGameService game = new ExcavationGameService(directory.resolve("fossils.db"));
        game.initialize();
        for (int i = 0; i < 3; i++) {
            game.record(event(ActivityKind.FOLDER_DEEP_DIVE, 100_000L + i * 21_000L));
        }
        var beforeDig = game.snapshot();
        assertEquals(15, beforeDig.points());
        assertTrue(beforeDig.discovered().isEmpty(),
                "Point thresholds alone must not reveal fossils before excavation.");
        assertEquals("trilobite", beforeDig.nextFossil().key());

        ExcavationGameService.DigResult lastDig = null;
        for (int i = 0; i < 9; i++) lastDig = game.digTile(i);
        assertNotNull(lastDig);
        assertTrue(lastDig.layerCompleted());
        assertEquals(2, lastDig.newlyDiscovered().size());
        var snapshot = game.snapshot();
        assertEquals(2, snapshot.discovered().size());
        assertEquals("ammonite", snapshot.nextFossil().key());
    }

    @Test
    void timelineStoresCategoryAndTimestampButNotEventLabel() throws Exception {
        ExcavationGameService game = new ExcavationGameService(directory.resolve("timeline.db"));
        game.initialize();
        game.record(new ActivityEvent(ActivityKind.FILE_OPENED, Direction.NONE, "private-notes.txt", 0, 123_000));
        var row = game.recentActivity(5).getFirst();
        assertEquals("FILE_OPENED", row.kind());
        assertEquals(123_000, row.occurredAt().toEpochMilli());
        assertFalse(row.toString().contains("private-notes.txt"));
    }


    @Test
    void privateModePreventsTimelineAndProgressPersistence() throws Exception {
        var settings = new AtomicReference<>(PrivacySettings.defaults().withPrivateMode(true));
        var game = new ExcavationGameService(directory.resolve("private.db"));
        game.initialize();
        game.setPrivacyFilter(new PrivacyFilter(settings::get));
        game.record(event(ActivityKind.FOLDER_DEEP_DIVE, 300_000));
        assertEquals(0, game.snapshot().points());
        assertTrue(game.recentActivity(10).isEmpty());

        settings.set(settings.get().withPrivateMode(false));
        game.record(event(ActivityKind.FOLDER_DEEP_DIVE, 321_000));
        assertEquals(5, game.snapshot().points());
        assertEquals(1, game.recentActivity(10).size());
    }


    @Test
    void digSitePersistsTilesRejectsDuplicateDigsAndCompletesLayers() throws Exception {
        var game = new ExcavationGameService(directory.resolve("dig-site.db"));
        game.initialize();
        var first = game.digTile(0);
        assertTrue(first.accepted());
        assertFalse(first.layerCompleted());
        assertEquals(1, first.snapshot().dugTiles().size());
        assertFalse(game.digTile(0).accepted());

        for (int i = 1; i < 9; i++) {
            var result = game.digTile(i);
            assertTrue(result.accepted());
        }
        assertEquals(1, game.digSiteSnapshot().completedLayers());
        var reopened = new ExcavationGameService(directory.resolve("dig-site.db"));
        reopened.initialize();
        assertEquals(1, reopened.digSiteSnapshot().completedLayers());
        assertTrue(reopened.digSiteSnapshot().locked());
    }

    @Test
    void deeperLayerUnlocksOnlyAfterExplorationPoints() throws Exception {
        var game = new ExcavationGameService(directory.resolve("unlock.db"));
        game.initialize();
        for (int i = 0; i < 9; i++) game.digTile(i);
        assertTrue(game.digSiteSnapshot().locked());
        assertEquals(24, game.digSiteSnapshot().pointsNeeded());
        for (int i = 0; i < 6; i++) {
            game.record(event(ActivityKind.FOLDER_DEEP_DIVE, 500_000L + i * 21_000L));
        }
        assertEquals(24, game.snapshot().points());
        assertEquals(1, game.digSiteSnapshot().currentLayer());
        assertFalse(game.digSiteSnapshot().locked());
    }

    
    @Test
    void fossilRevealAndAchievementsPersistAfterExcavation() throws Exception {
        Path db = directory.resolve("rewards.db");
        var game = new ExcavationGameService(db);
        game.initialize();
        game.record(event(ActivityKind.FOLDER_DEEP_DIVE, 100_000));
        for (int i = 0; i < 9; i++) {
            var result = game.digTile(i);
            if (i == 8) {
                assertTrue(result.layerCompleted());
                assertEquals(1, result.newlyDiscovered().size());
                assertEquals("trilobite", result.newlyDiscovered().getFirst().key());
            }
        }
        game.refreshAchievements(1800);
        var keys = game.achievements().stream().map(ExcavationGameService.Achievement::key).toList();
        assertTrue(keys.contains("first-dig"));
        assertTrue(keys.contains("first-layer"));
        assertTrue(keys.contains("first-fossil"));
        assertTrue(keys.contains("evolution-baby"));

        var reopened = new ExcavationGameService(db);
        reopened.initialize();
        assertTrue(reopened.achievements().stream()
                .anyMatch(item -> item.key().equals("evolution-baby")));
        assertEquals(1, reopened.snapshot().discovered().size());
    }

    @Test
    void evolutionAchievementsUseActiveTimeMilestonesNotDigClicks() throws Exception {
        var game = new ExcavationGameService(directory.resolve("evolution-rewards.db"));
        game.initialize();
        game.refreshAchievements(599);
        assertTrue(game.achievements().isEmpty());
        game.refreshAchievements(600);
        assertTrue(game.achievements().stream()
                .anyMatch(item -> item.key().equals("evolution-cracking")));
        assertFalse(game.achievements().stream()
                .anyMatch(item -> item.key().equals("evolution-baby")));
        game.refreshAchievements(10800);
        assertTrue(game.achievements().stream()
                .anyMatch(item -> item.key().equals("evolution-adult")));
    }

    private ActivityEvent event(ActivityKind kind, long at) {
        return new ActivityEvent(kind, Direction.NONE, "folder", 2, at);
    }
}
