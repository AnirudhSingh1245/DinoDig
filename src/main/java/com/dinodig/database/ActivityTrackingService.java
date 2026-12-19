package com.dinodig.database;

import com.dinodig.tracking.DinoDigTrackingEngine;
import com.dinodig.tracking.TrackingResult;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Supplier;

public final class ActivityTrackingService {

    private final ActivityDatabase database;
    private final Supplier<TrackingResult> trackingSource;

    private long lastSavedActiveSeconds;
    private boolean initialized;

    public ActivityTrackingService(
            ActivityDatabase database,
            DinoDigTrackingEngine trackingEngine) {

        this(database, trackingEngine::sample);
    }

    ActivityTrackingService(
            ActivityDatabase database,
            Supplier<TrackingResult> trackingSource) {

        this.database = Objects.requireNonNull(database);
        this.trackingSource = Objects.requireNonNull(trackingSource);
    }

    public synchronized void initialize()
            throws SQLException, IOException {

        if (initialized) {
            return;
        }

        database.initialize();
        lastSavedActiveSeconds = 0;
        initialized = true;
    }

    public synchronized TrackingResult sampleAndPersist()
            throws SQLException {

        if (!initialized) {
            throw new IllegalStateException(
                    "Initialize the tracking service first");
        }

        TrackingResult result = trackingSource.get();

        long currentSeconds =
                result.snapshot().activeSeconds();

        if (currentSeconds >= lastSavedActiveSeconds) {

            long newSeconds =
                    currentSeconds - lastSavedActiveSeconds;

            if (newSeconds > 0) {
                database.addActiveSeconds(newSeconds);
            }

            lastSavedActiveSeconds = currentSeconds;

        } else {
            // The in-memory tracker was reset.
            lastSavedActiveSeconds = currentSeconds;
        }

        if (result.applicationChange().isPresent()) {
            database.recordApplicationChange(
                    result.applicationChange().get()
            );
        }

        return result;
    }

    public long getTotalActiveSeconds() throws SQLException {
        return database.getTotalActiveSeconds();
    }

    public java.util.List<com.dinodig.tracking.ApplicationChangeEvent>
    getRecentApplicationChanges(int limit) throws SQLException {
        return database.getRecentApplicationChanges(limit);
    }
}