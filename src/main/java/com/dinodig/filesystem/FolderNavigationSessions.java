package com.dinodig.filesystem;

import com.dinodig.event.ActivityEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps independent navigation histories for each Explorer window.
 * Window identifiers and full paths are transient and are never persisted.
 */
public final class FolderNavigationSessions {
    private static final long SESSION_TTL_MILLIS = 120_000L;
    private static final int MAX_WINDOWS = 32;

    private final Map<Long, Session> sessions = new HashMap<>();

    public synchronized Optional<ActivityEvent> observe(long windowId, String folderPath, long nowMillis) {
        if (folderPath == null || folderPath.isBlank()) return Optional.empty();
        prune(nowMillis);
        Session session = sessions.get(windowId);
        if (session == null) {
            if (sessions.size() >= MAX_WINDOWS) {
                Long oldest = sessions.entrySet().stream()
                        .min(java.util.Comparator.comparingLong(entry -> entry.getValue().lastSeenMillis))
                        .map(Map.Entry::getKey).orElse(null);
                if (oldest != null) sessions.remove(oldest);
            }
            session = new Session(new FolderNavigationTracker(), nowMillis);
            sessions.put(windowId, session);
        }
        session.lastSeenMillis = nowMillis;
        return session.tracker.observe(folderPath, nowMillis);
    }

    public synchronized void forgetWindow(long windowId) {
        sessions.remove(windowId);
    }

    public synchronized void reset() {
        sessions.clear();
    }

    public synchronized int trackedWindowCount() {
        return sessions.size();
    }

    private void prune(long nowMillis) {
        sessions.entrySet().removeIf(entry ->
                nowMillis - entry.getValue().lastSeenMillis > SESSION_TTL_MILLIS);
    }

    private static final class Session {
        private final FolderNavigationTracker tracker;
        private long lastSeenMillis;

        private Session(FolderNavigationTracker tracker, long lastSeenMillis) {
            this.tracker = tracker;
            this.lastSeenMillis = lastSeenMillis;
        }
    }
}
