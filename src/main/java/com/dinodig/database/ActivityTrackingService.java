package com.dinodig.database;

import com.dinodig.privacy.PrivacyFilter;
import com.dinodig.reaction.AppSwitchAdapter;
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
    private volatile PrivacyFilter privacyFilter;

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

    /** Applies the same privacy policy to persisted activity as to reactions. */
    public void setPrivacyFilter(PrivacyFilter filter) {
        this.privacyFilter = filter;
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

        PrivacyFilter filter = privacyFilter;
        boolean countTime = filter == null || filter.countingActiveTime();
        boolean collectEvents = filter == null || filter.collectingEvents();

        if (currentSeconds >= lastSavedActiveSeconds) {
            long newSeconds = currentSeconds - lastSavedActiveSeconds;
            if (countTime && newSeconds > 0) {
                database.addActiveSeconds(newSeconds);
            }
            // Always move the baseline. Paused time must never be backfilled
            // when tracking resumes.
            lastSavedActiveSeconds = currentSeconds;
        } else {
            // The in-memory tracker was reset.
            lastSavedActiveSeconds = currentSeconds;
        }

        if (collectEvents && result.applicationChange().isPresent()) {
            var allowed = filter == null
                    ? result.applicationChange()
                    : result.applicationChange().flatMap(change -> AppSwitchAdapter.adapt(change, filter))
                            .map(event -> result.applicationChange().orElseThrow());
            allowed.ifPresent(change -> {
                try {
                    database.recordApplicationChange(change);
                } catch (SQLException exception) {
                    throw new DatabaseWriteException(exception);
                }
            });
        }

        return result;
    }

    private static final class DatabaseWriteException extends RuntimeException {
        DatabaseWriteException(SQLException cause) { super(cause); }
    }

    public long getTotalActiveSeconds() throws SQLException {
        return database.getTotalActiveSeconds();
    }

    public java.util.List<com.dinodig.tracking.ApplicationChangeEvent>
    getRecentApplicationChanges(int limit) throws SQLException {
        return database.getRecentApplicationChanges(limit);
    }
}