package com.dinodig.privacy;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * User privacy choices. Pause stops everything. Private Mode keeps the
 * evolution timer running (a single number) but records and reacts to nothing.
 */
public record PrivacySettings(
        boolean paused,
        boolean privateMode,
        boolean fileTracking,
        boolean folderTracking,
        boolean browserTracking,
        Set<String> excludedApps,
        List<String> excludedFolders) {

    public PrivacySettings {
        Set<String> apps = new TreeSet<>();
        for (String a : excludedApps == null ? Set.<String>of() : excludedApps) {
            if (a != null && !a.isBlank()) apps.add(a.trim().toLowerCase(Locale.ROOT));
        }
        excludedApps = Set.copyOf(apps);
        excludedFolders = excludedFolders == null ? List.of()
                : excludedFolders.stream().filter(f -> f != null && !f.isBlank()).map(String::trim).distinct().toList();
    }

    public static PrivacySettings defaults() {
        // All activity sources start disabled. Users must explicitly opt in per source.
        return new PrivacySettings(false, false, false, false, false, Set.of(), List.of());
    }

    public PrivacySettings withPaused(boolean v) {
        return new PrivacySettings(v, privateMode, fileTracking, folderTracking, browserTracking, excludedApps, excludedFolders);
    }
    public PrivacySettings withPrivateMode(boolean v) {
        return new PrivacySettings(paused, v, fileTracking, folderTracking, browserTracking, excludedApps, excludedFolders);
    }
    public PrivacySettings withFileTracking(boolean v) {
        return new PrivacySettings(paused, privateMode, v, folderTracking, browserTracking, excludedApps, excludedFolders);
    }
    public PrivacySettings withFolderTracking(boolean v) {
        return new PrivacySettings(paused, privateMode, fileTracking, v, browserTracking, excludedApps, excludedFolders);
    }
    public PrivacySettings withBrowserTracking(boolean v) {
        return new PrivacySettings(paused, privateMode, fileTracking, folderTracking, v, excludedApps, excludedFolders);
    }
    public PrivacySettings withExcludedApps(Set<String> v) {
        return new PrivacySettings(paused, privateMode, fileTracking, folderTracking, browserTracking, v, excludedFolders);
    }
    public PrivacySettings withExcludedFolders(List<String> v) {
        return new PrivacySettings(paused, privateMode, fileTracking, folderTracking, browserTracking, excludedApps, v);
    }
}
