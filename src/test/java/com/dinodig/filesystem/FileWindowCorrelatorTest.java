package com.dinodig.filesystem;

import com.dinodig.event.ActivityKind;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FileWindowCorrelatorTest {
    @Test
    void emitsOpenOnlyWhenRecentFileMatchesAVisibleWindowAndNeverExposesPath() {
        FileWindowCorrelator tracker = new FileWindowCorrelator();
        tracker.observeRecentFile("C:\\Users\\A\\Documents\\notes.txt", 10);
        assertTrue(tracker.observeWindows(Map.of(42L, "Notepad"), 20).isEmpty());
        var opened = tracker.observeWindows(Map.of(42L, "notes.txt - Notepad"), 30);
        assertEquals(1, opened.size());
        assertEquals(ActivityKind.FILE_OPENED, opened.get(0).kind());
        assertEquals("notes.txt", opened.get(0).label());
        assertFalse(opened.get(0).label().contains("\\"));
    }

    @Test
    void emitsCloseOnlyAfterMatchedWindowDisappearsForTwoSamples() {
        FileWindowCorrelator tracker = new FileWindowCorrelator();
        tracker.observeRecentFile("C:\\Work\\report.docx", 10);
        assertEquals(ActivityKind.FILE_OPENED,
                tracker.observeWindows(Map.of(7L, "report.docx - Word"), 20).get(0).kind());
        assertTrue(tracker.observeWindows(Map.of(7L, "report.docx - Word"), 30).isEmpty());
        assertTrue(tracker.observeWindows(Map.of(7L, "Word"), 40).isEmpty());
        var closed = tracker.observeWindows(Map.of(7L, "Word"), 50);
        assertEquals(1, closed.size());
        assertEquals(ActivityKind.FILE_CLOSED, closed.get(0).kind());
        assertEquals("report.docx", closed.get(0).label());
    }

    @Test
    void switchingToAnotherApplicationDoesNotCloseDocumentWhileItsWindowStillExists() {
        FileWindowCorrelator tracker = new FileWindowCorrelator();
        tracker.observeRecentFile("C:\\Work\\draft.txt", 10);
        tracker.observeWindows(Map.of(7L, "draft.txt - Editor"), 20);
        assertTrue(tracker.observeWindows(Map.of(7L, "draft.txt - Editor", 8L, "Browser"), 30).isEmpty());
    }

    @Test
    void ignoresInvalidAndBlankPaths() {
        FileWindowCorrelator tracker = new FileWindowCorrelator();
        tracker.observeRecentFile("", 0);
        tracker.observeRecentFile(null, 0);
        assertEquals(0, tracker.trackedFileCount());
    }
    @Test
    void expiresRecentItemsThatWereNeverMatchedToAWindow() {
        FileWindowCorrelator tracker = new FileWindowCorrelator();
        tracker.observeRecentFile("C:\\Work\\stale.txt", 1_000);
        assertEquals(1, tracker.trackedFileCount());
        tracker.observeWindows(Map.of(), 1_000 + 300_001);
        assertEquals(0, tracker.trackedFileCount());
    }

    @Test
    void expiresLongRunningOpenSessionsToKeepTrackingBounded() {
        FileWindowCorrelator tracker = new FileWindowCorrelator();
        tracker.observeRecentFile("C:\\Work\\long-session.txt", 1_000);
        tracker.observeWindows(Map.of(5L, "long-session.txt - Editor"), 2_000);
        tracker.observeWindows(Map.of(5L, "long-session.txt - Editor"), 2_000 + 43_200_001);
        assertEquals(0, tracker.trackedFileCount());
    }

    @Test
    void forgetsSessionsOwnedByAnExcludedProcess() {
        FileWindowCorrelator tracker = new FileWindowCorrelator();
        tracker.observeRecentFile("C:\\Work\\private.txt", 1_000);
        tracker.observeWindows(Map.of(99L, "private.txt - Editor"), 2_000);
        tracker.forgetProcess(99L);
        assertEquals(0, tracker.trackedFileCount());
    }

}
