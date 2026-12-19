package com.dinodig.privacy;

import com.dinodig.filesystem.PathSegments;

import java.util.Locale;
import java.util.function.Supplier;

/** Single place that answers "may DinoDig look at / record this?". */
public final class PrivacyFilter {

    private final Supplier<PrivacySettings> settings;

    public PrivacyFilter(Supplier<PrivacySettings> settings) {
        this.settings = settings;
    }

    /** False while paused or in Private Mode: no events, history or reactions. */
    public boolean collectingEvents() {
        PrivacySettings s = settings.get();
        return !s.paused() && !s.privateMode();
    }

    /** Active time still counts in Private Mode, but never while paused. */
    public boolean countingActiveTime() {
        return !settings.get().paused();
    }

    public boolean allowsApp(String executableName) {
        if (executableName == null) return true;
        return !settings.get().excludedApps().contains(executableName.trim().toLowerCase(Locale.ROOT));
    }

    public boolean allowsFolder(String folderPath) {
        PrivacySettings s = settings.get();
        if (!s.folderTracking()) return false;
        PathSegments path = PathSegments.parse(folderPath);
        if (path == null) return false;
        for (String excluded : s.excludedFolders()) {
            PathSegments ex = PathSegments.parse(excluded);
            if (ex != null && path.isWithin(ex)) return false;
        }
        return true;
    }

    public boolean allowsFiles() { return settings.get().fileTracking(); }

    public boolean allowsFolderTracking() { return settings.get().folderTracking(); }

    public boolean allowsBrowser() { return settings.get().browserTracking(); }
}
