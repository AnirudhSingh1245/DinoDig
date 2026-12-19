package com.dinodig.event;

import java.util.Objects;

/**
 * A single classified activity event.
 *
 * <p>Privacy: {@code label} is only a short display name (a folder's own
 * name, an executable name). Full paths, URLs, titles and file contents are
 * never carried by an event.
 *
 * @param depth exploration depth for folder / tab-chain events, otherwise 0
 */
public record ActivityEvent(
        ActivityKind kind,
        Direction direction,
        String label,
        int depth,
        long atMillis) {

    public ActivityEvent {
        Objects.requireNonNull(kind, "kind");
        direction = direction == null ? Direction.NONE : direction;
        label = label == null ? "" : label;
        if (depth < 0) {
            throw new IllegalArgumentException("depth must be >= 0");
        }
    }

    public static ActivityEvent of(ActivityKind kind, String label, long atMillis) {
        return new ActivityEvent(kind, Direction.NONE, label, 0, atMillis);
    }
}
