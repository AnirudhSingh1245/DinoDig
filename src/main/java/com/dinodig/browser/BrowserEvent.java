package com.dinodig.browser;

/**
 * Minimal tab event sent by the browser extension. It deliberately carries
 * no URL, title or page content, only structural tab identifiers.
 *
 * @param openerTabId tab that opened this one, or null
 * @param groupId     Chrome tab-group id, or -1 when ungrouped
 */
public record BrowserEvent(
        Type type,
        int tabId,
        Integer openerTabId,
        int windowId,
        int groupId,
        int index) {

    public enum Type { CREATED, ACTIVATED, REMOVED, UPDATED }
}
