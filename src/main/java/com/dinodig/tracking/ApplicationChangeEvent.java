package com.dinodig.tracking;

import java.time.Instant;

public record ApplicationChangeEvent(
        String previousApplication,
        String currentApplication,
        Instant occurredAt
) {
}