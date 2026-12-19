package com.dinodig.tracking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WindowsActivityTrackerTest {

    @Test
    void readsWindowsActivityInformation() {

        WindowsActivityTracker tracker =
                new WindowsActivityTracker();

        for (int i = 0; i < 5; i++) {

            TrackingSnapshot snapshot = tracker.sample();

            System.out.println(
                    "Sample " + (i + 1)
                    + " | Active: " + snapshot.userActive()
                    + " | Idle seconds: " + snapshot.idleSeconds()
                    + " | Active seconds: " + snapshot.activeSeconds()
                    + " | Application: " + snapshot.foregroundApplication()
            );

            assertNotNull(snapshot);
            assertNotNull(snapshot.foregroundApplication());

            try {
                Thread.sleep(1000);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                fail("Test was interrupted");
            }
        }
    }
}