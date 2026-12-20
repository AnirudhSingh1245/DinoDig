// Run: node --test browser-extension/test
const test = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");
const vm = require("node:vm");
const path = require("node:path");

function loadExtension(settings) {
  const sent = [];
  const listeners = {};
  const ev = (name) => ({ addListener: (fn) => (listeners[name] = fn) });
  const chrome = {
    runtime: { onStartup: ev("startup"), onInstalled: ev("installed") },
    storage: { local: { get: async (d) => ({ ...d, ...settings }) } },
    tabs: {
      onCreated: ev("created"), onActivated: ev("activated"), onRemoved: ev("removed"),
      onUpdated: ev("updated"), onMoved: ev("moved"),
      get: async (id) => ({ id, windowId: 1, index: 2, groupId: 7, openerTabId: 1,
        url: "https://secret.example/private", title: "Private title" }),
      query: async () => [],
    },
  };
  const ctx = { chrome, fetch: async (url, init) => { sent.push({ url, init }); return { ok: true }; }, console };
  vm.createContext(ctx);
  vm.runInContext(fs.readFileSync(path.join(__dirname, "..", "background.js"), "utf8"), ctx);
  return { listeners, sent };
}
const tick = () => new Promise((r) => setTimeout(r, 20));

test("sends structural events with the token to loopback only", async () => {
  const { listeners, sent } = loadExtension({ token: "tok", port: 48731, enabled: true });
  listeners.created({ id: 5, windowId: 1, index: 0, groupId: -1, openerTabId: 3,
    url: "https://secret.example/x", title: "Secret" });
  await listeners.activated({ tabId: 5 });
  listeners.removed(5, { windowId: 1 });
  await tick();
  assert.strictEqual(sent.length, 3);
  for (const s of sent) {
    assert.match(s.url, /^http:\/\/127\.0\.0\.1:48731\/event$/);
    assert.strictEqual(s.init.headers["X-DinoDig-Token"], "tok");
    assert.doesNotMatch(s.init.body, /secret|Private|https?:|title|url/i);
  }
});

test("sends nothing when disabled or without a token", async () => {
  for (const s of [{ enabled: false, token: "t" }, { token: "" }]) {
    const { listeners, sent } = loadExtension(s);
    listeners.created({ id: 1, windowId: 1, index: 0 });
    await tick();
    assert.strictEqual(sent.length, 0);
  }
});

test("only group changes produce update events", async () => {
  const { listeners, sent } = loadExtension({ token: "t", enabled: true });
  listeners.updated(1, { title: "changed" }, { id: 1, windowId: 1, index: 0 });
  listeners.updated(1, { url: "https://x" }, { id: 1, windowId: 1, index: 0 });
  await tick();
  assert.strictEqual(sent.length, 0);
  listeners.updated(1, { groupId: 4 }, { id: 1, windowId: 1, index: 0, groupId: 4 });
  await tick();
  assert.strictEqual(sent.length, 1);
});
