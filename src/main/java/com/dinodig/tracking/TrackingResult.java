package com.dinodig.tracking;

import java.util.Optional;

public record TrackingResult(
        TrackingSnapshot snapshot,
        Optional<ApplicationChangeEvent> applicationChange
) {
}