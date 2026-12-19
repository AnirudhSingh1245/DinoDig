package com.dinodig.tracking;

import java.time.Instant;
import java.util.Optional;

public final class ForegroundAppChangeDetector {

    private String previousApplication;

    public synchronized Optional<ApplicationChangeEvent> observe(
            String currentApplication) {

        if (currentApplication == null
                || currentApplication.isBlank()
                || currentApplication.equalsIgnoreCase("Unknown")) {
            return Optional.empty();
        }

        String current = currentApplication.trim();

        // First valid sample establishes the starting application.
        if (previousApplication == null) {
            previousApplication = current;
            return Optional.empty();
        }

        // Ignore repeated samples of the same application.
        if (previousApplication.equalsIgnoreCase(current)) {
            return Optional.empty();
        }

        ApplicationChangeEvent event =
                new ApplicationChangeEvent(
                        previousApplication,
                        current,
                        Instant.now()
                );

        previousApplication = current;

        return Optional.of(event);
    }

    public synchronized void reset() {
        previousApplication = null;
    }
}