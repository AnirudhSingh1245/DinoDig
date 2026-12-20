const $ = (id) => document.getElementById(id);
const DEFAULTS = { port: 48731, token: "", enabled: false };

chrome.storage.local.get(DEFAULTS).then((s) => {
  $("enabled").checked = s.enabled;
  $("token").value = s.token;
  $("port").value = s.port;
});

$("save").addEventListener("click", async () => {
  const port = parseInt($("port").value, 10);
  if (!(port > 0 && port < 65536)) { $("status").textContent = "Invalid port."; return; }
  await chrome.storage.local.set({
    enabled: $("enabled").checked, token: $("token").value.trim(), port });
  try {
    const r = await fetch(`http://127.0.0.1:${port}/ping`,
      { headers: { "X-DinoDig-Token": $("token").value.trim() } });
    $("status").textContent = r.ok ? "Connected to DinoDig." : `DinoDig refused the key (${r.status}).`;
  } catch (e) {
    $("status").textContent = "Saved. DinoDig is not running right now.";
  }
});
