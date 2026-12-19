package com.dinodig.filesystem;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.event.Direction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Correlates Windows Recent Items with visible application windows.
 * Full paths are transient inputs only; emitted events contain a leaf name.
 * A close is inferred only after a matching document window disappears.
 */
public final class FileWindowCorrelator {
    private static final int MISSING_SAMPLES_TO_CLOSE = 2;
    private static final long PENDING_ITEM_TTL_MILLIS = 300_000L;
    private static final long OPEN_SESSION_TTL_MILLIS = 43_200_000L;
    private static final int MAX_TRACKED_FILES = 256;
    private final Map<String, Session> sessions = new HashMap<>();

    public synchronized void observeRecentFile(String fullPath, long modifiedAtMillis) {
        if (fullPath == null || fullPath.isBlank()) return;
        String normalized = fullPath.trim().replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String leafName = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        if (leafName.isBlank()) return;
        String key = normalized.toLowerCase(Locale.ROOT);
        Session existing = sessions.get(key);
        if (existing == null) {
            if (sessions.size() >= MAX_TRACKED_FILES) {
                String oldestPending = sessions.entrySet().stream()
                        .filter(entry -> !entry.getValue().opened)
                        .min(java.util.Comparator.comparingLong(entry -> entry.getValue().modifiedAtMillis))
                        .map(Map.Entry::getKey).orElse(null);
                if (oldestPending != null) sessions.remove(oldestPending);
                else return;
            }
            sessions.put(key, new Session(leafName, modifiedAtMillis));
        } else if (!existing.opened && modifiedAtMillis > existing.modifiedAtMillis) {
            existing.modifiedAtMillis = modifiedAtMillis;
        }
    }

    /**
     * @param windows process id to current main-window title; titles are never stored in events
     */
    public synchronized List<ActivityEvent> observeWindows(Map<Long, String> windows, long nowMillis) {
        List<ActivityEvent> events = new ArrayList<>();
        var iterator = sessions.entrySet().iterator();
        while (iterator.hasNext()) {
            Session session = iterator.next().getValue();
            long age = nowMillis - session.modifiedAtMillis;
            if ((!session.opened && age > PENDING_ITEM_TTL_MILLIS)
                    || (session.opened && nowMillis - session.openedAtMillis > OPEN_SESSION_TTL_MILLIS)) {
                iterator.remove();
                continue;
            }
            String matchingTitle = null;
            long matchingPid = -1;
            for (var window : windows.entrySet()) {
                String title = window.getValue();
                if (title != null && title.toLowerCase(Locale.ROOT)
                        .contains(session.leafName.toLowerCase(Locale.ROOT))) {
                    matchingTitle = title;
                    matchingPid = window.getKey();
                    break;
                }
            }
            if (!session.opened && matchingTitle != null) {
                session.opened = true;
                session.openedAtMillis = nowMillis;
                session.processId = matchingPid;
                session.lastTitle = matchingTitle;
                events.add(new ActivityEvent(ActivityKind.FILE_OPENED, Direction.NONE,
                        session.leafName, 0, nowMillis));
            } else if (session.opened) {
                boolean stillOpen = windows.containsKey(session.processId)
                        && windows.get(session.processId) != null
                        && windows.get(session.processId).toLowerCase(Locale.ROOT)
                        .contains(session.leafName.toLowerCase(Locale.ROOT));
                if (stillOpen) {
                    session.missingSamples = 0;
                    session.lastTitle = windows.get(session.processId);
                } else if (++session.missingSamples >= MISSING_SAMPLES_TO_CLOSE) {
                    events.add(new ActivityEvent(ActivityKind.FILE_CLOSED, Direction.NONE,
                            session.leafName, 0, nowMillis));
                    iterator.remove();
                }
            }
        }
        return List.copyOf(events);
    }

    public synchronized void forgetProcess(long processId) {
        sessions.entrySet().removeIf(entry -> entry.getValue().opened
                && entry.getValue().processId == processId);
    }

    public synchronized int trackedFileCount() { return sessions.size(); }

    public synchronized void reset() { sessions.clear(); }

    private static final class Session {
        private final String leafName;
        private long modifiedAtMillis;
        private boolean opened;
        private long processId = -1;
        private long openedAtMillis;
        private String lastTitle = "";
        private int missingSamples;
        private Session(String leafName, long modifiedAtMillis) {
            this.leafName = leafName;
            this.modifiedAtMillis = modifiedAtMillis;
        }
    }
}
