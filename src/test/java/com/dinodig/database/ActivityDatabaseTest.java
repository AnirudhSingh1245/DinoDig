package com.dinodig.database;

import com.dinodig.tracking.ApplicationChangeEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ActivityDatabaseTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void savesAndReadsActiveTime() throws Exception {

        Path dbPath = temporaryDirectory.resolve("test.db");

        ActivityDatabase database =
                new ActivityDatabase(dbPath);

        database.initialize();

        database.addActiveSeconds(60);
        database.addActiveSeconds(40);

        assertEquals(100, database.getTotalActiveSeconds());
    }

    @Test
    void savesApplicationChanges() throws Exception {

        Path dbPath = temporaryDirectory.resolve("events.db");

        ActivityDatabase database =
                new ActivityDatabase(dbPath);

        database.initialize();

        ApplicationChangeEvent event =
                new ApplicationChangeEvent(
                        "chrome.exe",
                        "notepad.exe",
                        Instant.parse("2026-12-19T05:00:00Z")
                );

        database.recordApplicationChange(event);

        List<ApplicationChangeEvent> events =
                database.getRecentApplicationChanges(10);

        assertEquals(1, events.size());
        assertEquals("chrome.exe",
                events.get(0).previousApplication());
        assertEquals("notepad.exe",
                events.get(0).currentApplication());
        assertEquals(event.occurredAt(),
                events.get(0).occurredAt());
    }

    @Test
    void rejectsNegativeActiveTime() throws Exception {

        ActivityDatabase database =
                new ActivityDatabase(
                        temporaryDirectory.resolve("negative.db")
                );

        database.initialize();

        assertThrows(
                IllegalArgumentException.class,
                () -> database.addActiveSeconds(-10)
        );
    }

    @Test
    void dataSurvivesDatabaseReopening() throws Exception {

        Path dbPath = temporaryDirectory.resolve("persistent.db");

        ActivityDatabase first =
                new ActivityDatabase(dbPath);

        first.initialize();
        first.addActiveSeconds(125);

        ActivityDatabase reopened =
                new ActivityDatabase(dbPath);

        reopened.initialize();

        assertEquals(125, reopened.getTotalActiveSeconds());
    }
}