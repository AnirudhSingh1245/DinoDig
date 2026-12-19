package com.dinodig.tracking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ForegroundAppChangeDetectorTest {

    @Test
    void detectsApplicationSwitch() {
        ForegroundAppChangeDetector detector =
                new ForegroundAppChangeDetector();

        assertTrue(detector.observe("WindowsTerminal.exe").isEmpty());

        var event = detector.observe("chrome.exe");

        assertTrue(event.isPresent());
        assertEquals(
                "WindowsTerminal.exe",
                event.get().previousApplication()
        );
        assertEquals(
                "chrome.exe",
                event.get().currentApplication()
        );
        assertNotNull(event.get().occurredAt());
    }

    @Test
    void ignoresRepeatedApplicationSamples() {
        ForegroundAppChangeDetector detector =
                new ForegroundAppChangeDetector();

        detector.observe("chrome.exe");

        assertTrue(detector.observe("chrome.exe").isEmpty());
        assertTrue(detector.observe("CHROME.EXE").isEmpty());
    }

    @Test
    void ignoresUnknownApplications() {
        ForegroundAppChangeDetector detector =
                new ForegroundAppChangeDetector();

        detector.observe("chrome.exe");

        assertTrue(detector.observe("Unknown").isEmpty());
        assertTrue(detector.observe("").isEmpty());

        var event = detector.observe("notepad.exe");

        assertTrue(event.isPresent());
        assertEquals("chrome.exe", event.get().previousApplication());
    }

    @Test
    void resetStartsDetectionAgain() {
        ForegroundAppChangeDetector detector =
                new ForegroundAppChangeDetector();

        detector.observe("chrome.exe");
        detector.reset();

        assertTrue(detector.observe("notepad.exe").isEmpty());
    }
}