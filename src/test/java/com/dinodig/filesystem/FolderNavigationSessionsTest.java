package com.dinodig.filesystem;

import com.dinodig.event.ActivityKind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FolderNavigationSessionsTest {
    @Test
    void explorerWindowsKeepIndependentNavigationHistory() {
        FolderNavigationSessions sessions = new FolderNavigationSessions();

        assertEquals(ActivityKind.FOLDER_OPENED,
                sessions.observe(10, "C:\\Users\\A", 1_000).orElseThrow().kind());
        assertEquals(ActivityKind.FOLDER_OPENED,
                sessions.observe(20, "D:\\Work", 1_001).orElseThrow().kind());

        assertEquals(ActivityKind.FOLDER_ENTERED_CHILD,
                sessions.observe(10, "C:\\Users\\A\\Projects", 1_002).orElseThrow().kind());
        assertEquals(ActivityKind.FOLDER_ENTERED_CHILD,
                sessions.observe(20, "D:\\Work\\Reports", 1_003).orElseThrow().kind());
        assertEquals(2, sessions.trackedWindowCount());
    }

    @Test
    void staleExplorerWindowSessionExpiresAndStartsFresh() {
        FolderNavigationSessions sessions = new FolderNavigationSessions();
        sessions.observe(10, "C:\\Users\\A", 1_000);
        sessions.observe(20, "D:\\Work", 1_001);

        assertEquals(ActivityKind.FOLDER_OPENED,
                sessions.observe(10, "C:\\Users\\A\\Projects", 123_001).orElseThrow().kind());
        assertEquals(1, sessions.trackedWindowCount());
    }

    @Test
    void excludedWindowCanBeForgottenWithoutResettingOtherWindows() {
        FolderNavigationSessions sessions = new FolderNavigationSessions();
        sessions.observe(10, "C:\\Users\\A", 1_000);
        sessions.observe(20, "D:\\Work", 1_001);

        sessions.forgetWindow(10);

        assertEquals(ActivityKind.FOLDER_OPENED,
                sessions.observe(10, "C:\\Users\\A\\Projects", 1_002).orElseThrow().kind());
        assertEquals(ActivityKind.FOLDER_ENTERED_CHILD,
                sessions.observe(20, "D:\\Work\\Reports", 1_003).orElseThrow().kind());
    }

    @Test
    void windowCountRemainsBounded() {
        FolderNavigationSessions sessions = new FolderNavigationSessions();
        for (long id = 0; id < 40; id++) {
            sessions.observe(id, "C:\\Folder" + id, 1_000 + id);
        }
        assertEquals(32, sessions.trackedWindowCount());
    }
}
