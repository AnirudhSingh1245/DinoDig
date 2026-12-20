package com.dinodig.browser;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.event.Direction;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/** Converts structural browser-tab events into short companion reactions. */
public final class BrowserTabModel {

    static final long ACTIVATION_AFTER_CREATE_MILLIS = 500;
    private static final int MAX_CHAIN = 10;
    private static final int MAX_TRACKED_TABS = 512;

    private record Tab(Integer opener, int windowId, int groupId, int index, long createdAt) { }

    private final LongSupplier clock;
    private final Map<Integer, Tab> tabs = new HashMap<>();
    private final Map<Integer, Integer> activeByWindow = new HashMap<>();

    public BrowserTabModel() { this(System::currentTimeMillis); }

    public BrowserTabModel(LongSupplier clock) { this.clock = clock; }

    public synchronized Optional<ActivityEvent> accept(BrowserEvent e) {
        long now = clock.getAsLong();
        switch (e.type()) {
            case SYNCED -> {
                // Initial browser inventory is state only: never animate for tabs
                // that existed before DinoDig connected.
                tabs.putIfAbsent(e.tabId(), new Tab(null, e.windowId(), e.groupId(), e.index(), now));
                if (e.active()) activeByWindow.put(e.windowId(), e.tabId());
                trimTabs();
                return Optional.empty();
            }
            case CREATED -> {
                boolean knownOpener = e.openerTabId() != null && tabs.containsKey(e.openerTabId());
                tabs.put(e.tabId(), new Tab(knownOpener ? e.openerTabId() : null,
                        e.windowId(), e.groupId(), e.index(), now));
                trimTabs();
                if (knownOpener) {
                    return Optional.of(new ActivityEvent(ActivityKind.TAB_LINK_OPENED,
                            Direction.RIGHT, "", openerChainDepth(e.tabId()), now));
                }
                return Optional.of(new ActivityEvent(ActivityKind.TAB_OPENED, Direction.UP, "", 0, now));
            }
            case ACTIVATED -> {
                Integer prevId = activeByWindow.put(e.windowId(), e.tabId());
                Tab tab = tabs.get(e.tabId());
                if (tab == null) {
                    tabs.put(e.tabId(), new Tab(null, e.windowId(), e.groupId(), e.index(), Long.MIN_VALUE / 2));
                    trimTabs();
                } else if (now - tab.createdAt() < ACTIVATION_AFTER_CREATE_MILLIS) {
                    return Optional.empty();
                }
                if (prevId == null || prevId == e.tabId()) return Optional.empty();
                Tab prev = tabs.get(prevId);
                Direction dir = prev == null ? Direction.NONE
                        : e.index() > prev.index() ? Direction.RIGHT : Direction.LEFT;
                boolean sameGroup = prev != null && e.groupId() != -1 && prev.groupId() == e.groupId();
                return Optional.of(new ActivityEvent(
                        sameGroup ? ActivityKind.TAB_GROUP_NAVIGATED : ActivityKind.TAB_SWITCHED,
                        dir, "", 0, now));
            }
            case UPDATED -> {
                Tab old = tabs.get(e.tabId());
                if (old != null) {
                    tabs.put(e.tabId(), new Tab(old.opener(), e.windowId(), e.groupId(), e.index(), old.createdAt()));
                }
                return Optional.empty();
            }
            case REMOVED -> {
                boolean known = tabs.remove(e.tabId()) != null;
                activeByWindow.values().removeIf(id -> id == e.tabId());
                return known ? Optional.of(new ActivityEvent(ActivityKind.TAB_CLOSED, Direction.DOWN, "", 0, now))
                        : Optional.empty();
            }
        }
        return Optional.empty();
    }

    public synchronized int trackedTabCount() { return tabs.size(); }

    private void trimTabs() {
        while (tabs.size() > MAX_TRACKED_TABS) {
            Integer oldest = tabs.entrySet().stream()
                    .min(java.util.Comparator.comparingLong(entry -> entry.getValue().createdAt()))
                    .map(Map.Entry::getKey).orElse(null);
            if (oldest == null) return;
            tabs.remove(oldest);
            activeByWindow.values().removeIf(id -> id.equals(oldest));
        }
    }

    private int openerChainDepth(int tabId) {
        int depth = 0;
        Integer cursor = tabs.get(tabId).opener();
        while (cursor != null && depth < MAX_CHAIN) {
            depth++;
            Tab t = tabs.get(cursor);
            cursor = t == null ? null : t.opener();
        }
        return depth;
    }
}
