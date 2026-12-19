package com.dinodig.filesystem;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FolderNavigationTrackerTest {

    private FolderNavigationTracker t;

    @BeforeEach
    void setUp() { t = new FolderNavigationTracker(); }

    private ActivityEvent obs(String p) { return t.observe(p, 0).orElse(null); }

    @Test
    void firstFolderIsOpened() {
        assertEquals(ActivityKind.FOLDER_OPENED, obs("C:\\Users\\a\\Documents").kind());
    }

    @Test
    void sameFolderAgainIsIgnored() {
        obs("C:\\Users\\a");
        assertNull(obs("c:\\users\\A\\"));
    }

    @Test
    void enteringChildFolderIsDetectedAndLabelIsLeafOnly() {
        obs("C:\\Users\\a");
        ActivityEvent e = obs("C:\\Users\\a\\Projects");
        assertEquals(ActivityKind.FOLDER_ENTERED_CHILD, e.kind());
        assertEquals("Projects", e.label());
        assertEquals(1, e.depth());
        assertFalse(e.label().contains("\\"));
    }

    @Test
    void deepNavigationTriggersDeepDiveOnceAtDepthThree() {
        obs("D:\\Work");
        assertEquals(ActivityKind.FOLDER_ENTERED_CHILD, obs("D:\\Work\\a").kind());
        assertEquals(ActivityKind.FOLDER_ENTERED_CHILD, obs("D:\\Work\\a\\b").kind());
        ActivityEvent dive = obs("D:\\Work\\a\\b\\c");
        assertEquals(ActivityKind.FOLDER_DEEP_DIVE, dive.kind());
        assertEquals(3, dive.depth());
        assertEquals(ActivityKind.FOLDER_ENTERED_CHILD, obs("D:\\Work\\a\\b\\c\\d").kind());
    }

    @Test
    void jumpingSeveralLevelsAtOnceCountsAllLevels() {
        obs("D:\\Work");
        assertEquals(ActivityKind.FOLDER_DEEP_DIVE, obs("D:\\Work\\a\\b\\c").kind());
    }

    @Test
    void returningToParentIsDetectedAndReducesDepth() {
        obs("D:\\Work");
        obs("D:\\Work\\a");
        obs("D:\\Work\\a\\b");
        ActivityEvent up = obs("D:\\Work\\a");
        assertEquals(ActivityKind.FOLDER_RETURNED_PARENT, up.kind());
        assertEquals(1, up.depth());
    }

    @Test
    void goingUpAndDownTheSameTreeCannotFarmRepeatedDeepDives() {
        obs("D:\\W");
        obs("D:\\W\\a\\b\\c");               // dive fires
        obs("D:\\W\\a");                     // back up
        assertNotEquals(ActivityKind.FOLDER_DEEP_DIVE, obs("D:\\W\\a\\b\\c").kind());
    }

    @Test
    void unrelatedFolderStartsAFreshChain() {
        obs("D:\\W\\a\\b\\c");
        ActivityEvent e = obs("E:\\Photos");
        assertEquals(ActivityKind.FOLDER_OPENED, e.kind());
        assertEquals(0, e.depth());
    }

    @Test
    void siblingFolderIsTreatedAsOpenedNotChild() {
        obs("C:\\Users\\a\\Docs");
        assertEquals(ActivityKind.FOLDER_OPENED, obs("C:\\Users\\a\\Pictures").kind());
    }

    @Test
    void similarlyNamedPrefixIsNotMistakenForAChild() {
        obs("C:\\Work");
        assertEquals(ActivityKind.FOLDER_OPENED, obs("C:\\Workshop\\x").kind());
    }

    @Test
    void blankInputIsIgnored() {
        assertNull(obs(""));
        assertNull(obs(null));
    }
}
