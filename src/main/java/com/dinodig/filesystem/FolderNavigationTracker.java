package com.dinodig.filesystem;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.event.Direction;

import java.util.Optional;

/**
 * Classifies a stream of "folder currently shown" observations into
 * opened / child / parent / deep-dive events.
 *
 * <p>A deep dive fires once per exploration chain, when the user has
 * descended {@value #DEEP_DIVE_DEPTH} or more levels, so moving up and down
 * the same tree cannot farm repeated digs.
 */
public final class FolderNavigationTracker {

    public static final int DEEP_DIVE_DEPTH = 3;

    private PathSegments previous;
    private int chainDepth;
    private boolean deepDiveFired;

    public synchronized Optional<ActivityEvent> observe(String folderPath, long nowMillis) {
        PathSegments current = PathSegments.parse(folderPath);
        if (current == null) {
            return Optional.empty();
        }

        if (previous == null) {
            return begin(current, nowMillis);
        }
        if (current.sameAs(previous)) {
            return Optional.empty();
        }

        if (current.isDescendantOf(previous)) {
            chainDepth += current.size() - previous.size();
            previous = current;
            if (chainDepth >= DEEP_DIVE_DEPTH && !deepDiveFired) {
                deepDiveFired = true;
                return Optional.of(event(ActivityKind.FOLDER_DEEP_DIVE, Direction.DOWN, current, nowMillis));
            }
            return Optional.of(event(ActivityKind.FOLDER_ENTERED_CHILD, Direction.DOWN, current, nowMillis));
        }

        if (previous.isDescendantOf(current)) {
            chainDepth = Math.max(0, chainDepth - (previous.size() - current.size()));
            previous = current;
            return Optional.of(event(ActivityKind.FOLDER_RETURNED_PARENT, Direction.UP, current, nowMillis));
        }

        return begin(current, nowMillis);
    }

    public synchronized void reset() {
        previous = null;
        chainDepth = 0;
        deepDiveFired = false;
    }

    private Optional<ActivityEvent> begin(PathSegments current, long now) {
        previous = current;
        chainDepth = 0;
        deepDiveFired = false;
        return Optional.of(event(ActivityKind.FOLDER_OPENED, Direction.NONE, current, now));
    }

    private ActivityEvent event(ActivityKind kind, Direction dir, PathSegments p, long now) {
        return new ActivityEvent(kind, dir, p.leafName(), chainDepth, now);
    }
}
