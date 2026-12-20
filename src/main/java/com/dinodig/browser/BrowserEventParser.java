package com.dinodig.browser;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Parses the extension's flat JSON object without any library. */
public final class BrowserEventParser {

    public static final int MAX_BODY_CHARS = 2048;
    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "type", "tabId", "openerTabId", "windowId", "groupId", "index", "active");

    private BrowserEventParser() { }

    public static Optional<BrowserEvent> parse(String json) {
        if (json == null || json.length() > MAX_BODY_CHARS) return Optional.empty();
        Map<String, String> f = flatten(json.trim());
        if (f == null) return Optional.empty();
        try {
            BrowserEvent.Type type = BrowserEvent.Type.valueOf(
                    f.getOrDefault("type", "").toUpperCase(Locale.ROOT));
            if (!f.containsKey("tabId")) return Optional.empty();
            Integer opener = f.containsKey("openerTabId") && !"null".equals(f.get("openerTabId"))
                    ? Integer.valueOf(f.get("openerTabId")) : null;
            boolean active = Boolean.parseBoolean(f.getOrDefault("active", "false"));
            return Optional.of(new BrowserEvent(
                    type,
                    Integer.parseInt(f.get("tabId")),
                    opener,
                    Integer.parseInt(f.getOrDefault("windowId", "0")),
                    Integer.parseInt(f.getOrDefault("groupId", "-1")),
                    Integer.parseInt(f.getOrDefault("index", "0")),
                    active));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Flat objects only: string, number, true/false/null values. */
    private static Map<String, String> flatten(String s) {
        if (s.length() < 2 || s.charAt(0) != '{' || s.charAt(s.length() - 1) != '}') return null;
        Map<String, String> out = new HashMap<>();
        String body = s.substring(1, s.length() - 1).trim();
        if (body.isEmpty()) return out;
        for (String pair : body.split(",")) {
            int colon = pair.indexOf(':');
            if (colon < 0) return null;
            String k = unquote(pair.substring(0, colon).trim());
            String v = unquote(pair.substring(colon + 1).trim());
            if (k == null || v == null || !ALLOWED_FIELDS.contains(k)
                    || v.contains("{") || v.contains("[") || out.containsKey(k)) return null;
            out.put(k, v);
        }
        return out;
    }

    private static String unquote(String t) {
        if (t.startsWith("\"")) {
            return t.length() >= 2 && t.endsWith("\"") ? t.substring(1, t.length() - 1) : null;
        }
        return t;
    }
}
