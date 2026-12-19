package com.dinodig.tracking;

public record TrackingSnapshot(
        long activeSeconds,
        boolean userActive,
        String foregroundApplication,
        long idleSeconds
) {
}