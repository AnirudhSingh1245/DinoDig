package com.dinodig.browser;

/**
 * Minimal tab event sent by the browser extension.
 * It deliberately carries no URL, title or page content.
 *
 * @param openerTabId tab that opened this one, or null
 * @param groupId browser tab-group id, or -1 when ungrouped
 * @param active true only for a startup snapshot of the active tab
 */
public record BrowserEvent(
        Type type,
        int tabId,
        Integer openerTabId,
        int windowId,
        int groupId,
        int index,
        boolean active) {

    public BrowserEvent(Type type, int tabId, Integer openerTabId,
                        int windowId, int groupId, int index) {
        this(type, tabId, openerTabId, windowId, groupId, index, false);
    }

    public enum Type { CREATED, ACTIVATED, REMOVED, UPDATED, SYNCED }
}
