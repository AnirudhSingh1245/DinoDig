// DinoDig Companion - Chrome/Edge Manifest V3 and Firefox WebExtension.
// PRIVACY: only structural tab identifiers/events are sent to loopback.
// URLs, titles, page contents, history and cookies are never read or transmitted.

const DEFAULTS = { port: 48731, token: "", enabled: false };

async function getSettings() {
  const stored = await chrome.storage.local.get(DEFAULTS);
  return { ...DEFAULTS, ...stored };
}

async function send(event) {
  const { port, token, enabled } = await getSettings();
  if (!enabled || !token) return;
  try {
    await fetch(`http://127.0.0.1:${port}/event`, {
      method: "POST",
      headers: { "X-DinoDig-Token": token, "Content-Type": "text/plain" },
      body: JSON.stringify(event),
    });
  } catch (e) {
    // DinoDig is not running: silently ignore.
  }
}

function describe(type, tab) {
  return {
    type,
    tabId: tab.id,
    openerTabId: tab.openerTabId ?? null,
    windowId: tab.windowId,
    groupId: tab.groupId ?? -1,
    index: tab.index,
    active: Boolean(tab.active),
  };
}

// Seed existing tabs without causing reactions. This gives the model enough
// context to recognise a new tab opened from an already-existing tab.
async function syncExistingTabs() {
  try {
    const tabs = await chrome.tabs.query({});
    for (const tab of tabs) await send(describe("synced", tab));
  } catch (e) {
    // Browser may still be starting; normal tab events continue to work.
  }
}

chrome.tabs.onCreated.addListener((tab) => send(describe("created", tab)));

chrome.tabs.onActivated.addListener(async ({ tabId }) => {
  try {
    send(describe("activated", await chrome.tabs.get(tabId)));
  } catch (e) { /* tab vanished */ }
});

chrome.tabs.onRemoved.addListener((tabId, info) =>
  send({ type: "removed", tabId, openerTabId: null, windowId: info.windowId, groupId: -1, index: 0 }));

// Group or position changes only. Navigation, titles and URLs are ignored.
chrome.tabs.onUpdated.addListener((tabId, change, tab) => {
  if ("groupId" in change) send(describe("updated", tab));
});
chrome.tabs.onMoved.addListener(async (tabId) => {
  try { send(describe("updated", await chrome.tabs.get(tabId))); } catch (e) { /* gone */ }
});

// Service workers/background pages may start after tabs already exist.
syncExistingTabs();
if (chrome.runtime?.onStartup) chrome.runtime.onStartup.addListener(syncExistingTabs);
if (chrome.runtime?.onInstalled) chrome.runtime.onInstalled.addListener(syncExistingTabs);
if (chrome.storage.onChanged) {
  chrome.storage.onChanged.addListener((changes, area) => {
    if (area === "local" && (changes.token || changes.enabled)) syncExistingTabs();
  });
}
