package com.dinodig.filesystem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Separator-agnostic, case-insensitive path comparison (Windows rules). */
public final class PathSegments {

    private final List<String> display;
    private final List<String> key;

    private PathSegments(List<String> display) {
        this.display = display;
        this.key = new ArrayList<>(display.size());
        for (String s : display) {
            key.add(s.toLowerCase(Locale.ROOT));
        }
    }

    /** Returns null for blank input. */
    public static PathSegments parse(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String s : path.trim().replace('\\', '/').split("/")) {
            if (!s.isEmpty() && !s.equals(".")) {
                if (s.equals("..")) {
                    if (!parts.isEmpty()) parts.remove(parts.size() - 1);
                } else {
                    parts.add(s);
                }
            }
        }
        return parts.isEmpty() ? null : new PathSegments(parts);
    }

    public int size() { return key.size(); }

    /** The final segment as written: a folder's own name, never its full path. */
    public String leafName() { return display.get(display.size() - 1); }

    /** True if this path equals or lies inside {@code ancestor}. */
    public boolean isWithin(PathSegments ancestor) {
        return key.size() >= ancestor.key.size()
                && key.subList(0, ancestor.key.size()).equals(ancestor.key);
    }

    public boolean sameAs(PathSegments other) { return key.equals(other.key); }

    /** True if this path is strictly inside {@code ancestor}. */
    public boolean isDescendantOf(PathSegments ancestor) {
        return key.size() > ancestor.key.size() && isWithin(ancestor);
    }
}
