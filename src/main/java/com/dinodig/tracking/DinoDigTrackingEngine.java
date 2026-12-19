package com.dinodig.tracking;

import java.util.Optional;
import java.util.function.Supplier;

public final class DinoDigTrackingEngine {

    private final Supplier<TrackingSnapshot> snapshotProvider;

    private final ForegroundAppChangeDetector appChangeDetector =
            new ForegroundAppChangeDetector();

    public DinoDigTrackingEngine() {
        this(new WindowsActivityTracker()::sample);
    }

    DinoDigTrackingEngine(
            Supplier<TrackingSnapshot> snapshotProvider) {

        this.snapshotProvider = snapshotProvider;
    }

    public synchronized TrackingResult sample() {

        TrackingSnapshot snapshot = snapshotProvider.get();

        Optional<ApplicationChangeEvent> change =
                Optional.empty();

        if (snapshot.userActive()) {
            change = appChangeDetector.observe(
                    snapshot.foregroundApplication()
            );
        }

        return new TrackingResult(snapshot, change);
    }

    public synchronized void reset() {
        appChangeDetector.reset();
    }
}