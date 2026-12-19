package com.dinodig.privacy;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/** Persists {@link PrivacySettings} as a small local properties file. */
public final class PrivacySettingsStore {

    private static final String SEP = "|";
    private final Path file;

    public PrivacySettingsStore(Path file) {
        this.file = file;
    }

    public PrivacySettings load() {
        if (!Files.isRegularFile(file)) return PrivacySettings.defaults();
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException | IllegalArgumentException e) {
            return PrivacySettings.defaults();
        }
        PrivacySettings d = PrivacySettings.defaults();
        return new PrivacySettings(
                bool(p, "paused", d.paused()),
                bool(p, "privateMode", d.privateMode()),
                bool(p, "fileTracking", d.fileTracking()),
                bool(p, "folderTracking", d.folderTracking()),
                bool(p, "browserTracking", d.browserTracking()),
                Set.copyOf(split(p.getProperty("excludedApps"))),
                split(p.getProperty("excludedFolders")));
    }

    public void save(PrivacySettings s) throws IOException {
        Properties p = new Properties();
        p.setProperty("paused", String.valueOf(s.paused()));
        p.setProperty("privateMode", String.valueOf(s.privateMode()));
        p.setProperty("fileTracking", String.valueOf(s.fileTracking()));
        p.setProperty("folderTracking", String.valueOf(s.folderTracking()));
        p.setProperty("browserTracking", String.valueOf(s.browserTracking()));
        p.setProperty("excludedApps", String.join(SEP, s.excludedApps()));
        p.setProperty("excludedFolders", String.join(SEP, s.excludedFolders()));
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            p.store(w, "DinoDig privacy settings");
        }
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        String v = p.getProperty(key);
        return v == null ? fallback : Boolean.parseBoolean(v);
    }

    private static List<String> split(String v) {
        if (v == null || v.isBlank()) return List.of();
        return Arrays.stream(v.split("\\|")).filter(s -> !s.isBlank()).collect(Collectors.toList());
    }
}
