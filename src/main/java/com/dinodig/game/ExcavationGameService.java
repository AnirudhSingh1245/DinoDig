package com.dinodig.game;

import com.dinodig.event.ActivityEvent;
import com.dinodig.event.ActivityKind;
import com.dinodig.privacy.PrivacyFilter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDate;
import java.time.Instant;
import java.util.*;

/**
 * Local-first excavation progression. Only classified event kinds and game
 * points are persisted; event labels, paths, titles and URLs are never stored.
 */
public final class ExcavationGameService {
    public static final int DAILY_POINT_CAP = 24;
    private static final long EVENT_COOLDOWN_MILLIS = 20_000;
    private static final List<Fossil> FOSSILS = List.of(
            new Fossil("trilobite", "Trilobite", "A tiny ancient sea creature.", 5, 1, "A small fossil from the first layer."),
            new Fossil("fern", "Ancient Fern", "A delicate imprint from a prehistoric forest.", 14, 1, "Plant fossils reveal an older landscape."),
            new Fossil("ammonite", "Ammonite", "A spiral-shelled ocean wanderer.", 26, 2, "A spiral shell from the deep layer."),
            new Fossil("tooth", "Predator Tooth", "A sharp reminder of an ancient hunter.", 42, 2, "A tooth from a long-lost predator."),
            new Fossil("claw", "Raptor Claw", "A curved claw preserved in stone.", 62, 3, "A rare trace of a quick-footed dinosaur."),
            new Fossil("egg", "Fossil Egg", "A fragile egg preserved for ages.", 86, 3, "A remarkable glimpse into dinosaur life."),
            new Fossil("skull", "Dinosaur Skull", "A partial skull from a giant herbivore.", 114, 4, "A major museum-quality discovery."),
            new Fossil("skeleton", "Complete Skeleton", "A spectacular near-complete dinosaur skeleton.", 146, 4, "The crown jewel of the excavation.")
    );

    private final Path databasePath;
    private final EnumMap<ActivityKind, Long> lastAwarded = new EnumMap<>(ActivityKind.class);
    private volatile PrivacyFilter privacyFilter;

    public ExcavationGameService(Path databasePath) {
        this.databasePath = databasePath.toAbsolutePath();
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + databasePath);
    }

    public synchronized void initialize() throws SQLException, IOException {
        Files.createDirectories(databasePath.getParent());
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS game_progress (id INTEGER PRIMARY KEY CHECK(id = 1), points INTEGER NOT NULL DEFAULT 0)");
            s.execute("CREATE TABLE IF NOT EXISTS game_daily_points (day TEXT PRIMARY KEY, points INTEGER NOT NULL DEFAULT 0)");
            s.execute("CREATE TABLE IF NOT EXISTS fossil_discoveries (fossil_key TEXT PRIMARY KEY, discovered_at TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS game_activity_events (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, occurred_at TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS dug_tiles (layer INTEGER NOT NULL, tile_index INTEGER NOT NULL, dug_at TEXT NOT NULL, PRIMARY KEY(layer, tile_index))");
            s.execute("CREATE TABLE IF NOT EXISTS completed_dig_layers (layer INTEGER PRIMARY KEY, completed_at TEXT NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS achievements (achievement_key TEXT PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL, unlocked_at TEXT NOT NULL)");
            s.execute("INSERT OR IGNORE INTO game_progress(id, points) VALUES(1, 0)");
        }
        unlockAvailableFossils();
    }

    public void setPrivacyFilter(PrivacyFilter filter) { this.privacyFilter = filter; }

    /** Called only after ActivityPipeline has applied the user's privacy choices. */
    public synchronized void record(ActivityEvent event) throws SQLException {
        PrivacyFilter filter = privacyFilter;
        if (filter != null && !filter.collectingEvents()) return;
        long now = event.atMillis();
        try (Connection c = connect(); PreparedStatement p = c.prepareStatement("INSERT INTO game_activity_events(kind, occurred_at) VALUES(?, ?)")) {
            p.setString(1, event.kind().name());
            p.setString(2, Instant.ofEpochMilli(now).toString());
            p.executeUpdate();
        }
        int points = pointsFor(event.kind());
        if (points == 0) return;
        Long previous = lastAwarded.get(event.kind());
        if (previous != null && now - previous < EVENT_COOLDOWN_MILLIS) return;
        lastAwarded.put(event.kind(), now);
        award(points);
    }

    private int pointsFor(ActivityKind kind) {
        return switch (kind) {
            case FOLDER_OPENED -> 2;
            case FOLDER_ENTERED_CHILD -> 3;
            case FOLDER_DEEP_DIVE -> 5;
            case FOLDER_RETURNED_PARENT -> 1;
            case FILE_OPENED, FILE_CLOSED -> 1;
            case TAB_OPENED, TAB_SWITCHED, TAB_CLOSED -> 1;
            case TAB_LINK_OPENED, TAB_GROUP_NAVIGATED -> 2;
            case APP_SWITCHED -> 0;
        };
    }

    private void award(int requested) throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                String day = LocalDate.now().toString();
                int earned;
                try (PreparedStatement q = c.prepareStatement("SELECT points FROM game_daily_points WHERE day = ?")) {
                    q.setString(1, day);
                    try (ResultSet rs = q.executeQuery()) { earned = rs.next() ? rs.getInt(1) : 0; }
                }
                int accepted = Math.min(requested, Math.max(0, DAILY_POINT_CAP - earned));
                if (accepted > 0) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE game_progress SET points = points + ? WHERE id = 1")) {
                        p.setInt(1, accepted);
                        p.executeUpdate();
                    }
                    try (PreparedStatement p = c.prepareStatement("INSERT INTO game_daily_points(day, points) VALUES(?, ?) ON CONFLICT(day) DO UPDATE SET points = points + excluded.points")) {
                        p.setString(1, day);
                        p.setInt(2, accepted);
                        p.executeUpdate();
                    }
                }
                c.commit();
            } catch (SQLException ex) {
                c.rollback();
                throw ex;
            }
        }
        unlockAvailableFossils();
    }

    private void unlockAvailableFossils() throws SQLException {
        int points = readPoints();
        int completedLayers;
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM completed_dig_layers")) {
            completedLayers = rs.next() ? rs.getInt(1) : 0;
        }
        try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                "INSERT OR IGNORE INTO fossil_discoveries(fossil_key, discovered_at) VALUES(?, ?)")) {
            for (Fossil fossil : FOSSILS) {
                if (points >= fossil.requiredPoints() && completedLayers >= fossil.requiredLayer()) {
                    p.setString(1, fossil.key());
                    p.setString(2, Instant.now().toString());
                    p.addBatch();
                }
            }
            p.executeBatch();
        }
        int found = countDiscoveredFossils();
        if (found > 0) unlockAchievement("first-fossil", "First fossil", "Your first fossil has been added to the museum.");
        if (found >= 4) unlockAchievement("four-fossils", "Growing museum", "You have discovered four different fossils.");
        if (found == FOSSILS.size()) unlockAchievement("complete-collection", "Museum curator", "Every fossil in the collection has been discovered.");
    }

    private int countDiscoveredFossils() throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM fossil_discoveries")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private void unlockAchievement(String key, String title, String description) throws SQLException {
        try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                "INSERT OR IGNORE INTO achievements(achievement_key, title, description, unlocked_at) VALUES(?, ?, ?, ?)")) {
            p.setString(1, key);
            p.setString(2, title);
            p.setString(3, description);
            p.setString(4, Instant.now().toString());
            p.executeUpdate();
        }
    }

    public synchronized void refreshAchievements(long activeSeconds) throws SQLException {
        if (activeSeconds < 0) throw new IllegalArgumentException("Active seconds cannot be negative");
        int dugCount;
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM dug_tiles")) {
            dugCount = rs.next() ? rs.getInt(1) : 0;
        }
        int completed;
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM completed_dig_layers")) {
            completed = rs.next() ? rs.getInt(1) : 0;
        }
        if (dugCount > 0) unlockAchievement("first-dig", "First dig", "You cleared your first patch of prehistoric soil.");
        if (completed >= 1) unlockAchievement("first-layer", "Surface explorer", "You completed the first excavation layer.");
        if (completed >= 2) unlockAchievement("second-layer", "Going deeper", "You completed two excavation layers.");
        if (completed >= 3) unlockAchievement("third-layer", "Deep-time explorer", "You completed three excavation layers.");
        if (completed >= 4) unlockAchievement("fourth-layer", "Master excavator", "You completed every excavation layer.");
        if (activeSeconds >= 600) unlockAchievement("evolution-cracking", "A new beginning", "Your dinosaur's egg began to crack after ten minutes of active use.");
        if (activeSeconds >= 1800) unlockAchievement("evolution-baby", "Hello, little dino", "Your dinosaur hatched after thirty minutes of active use.");
        if (activeSeconds >= 3600) unlockAchievement("evolution-young", "Growing together", "Your dinosaur reached its young stage after one hour of active use.");
        if (activeSeconds >= 10800) unlockAchievement("evolution-adult", "Fully grown", "Your dinosaur reached full size after three hours of active use.");
    }

    public synchronized List<Achievement> achievements() throws SQLException {
        List<Achievement> rows = new ArrayList<>();
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT achievement_key, title, description, unlocked_at FROM achievements ORDER BY unlocked_at DESC")) {
            while (rs.next()) rows.add(new Achievement(rs.getString(1), rs.getString(2),
                    rs.getString(3), Instant.parse(rs.getString(4))));
        }
        return List.copyOf(rows);
    }

    private int readPoints() throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT points FROM game_progress WHERE id = 1")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public synchronized Snapshot snapshot() throws SQLException {
        int points = readPoints();
        Set<String> found = new HashSet<>();
        try (Connection c = connect(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT fossil_key FROM fossil_discoveries")) {
            while (rs.next()) found.add(rs.getString(1));
        }
        List<Fossil> discovered = FOSSILS.stream().filter(f -> found.contains(f.key())).toList();
        Fossil next = FOSSILS.stream().filter(f -> !found.contains(f.key())).findFirst().orElse(null);
        int remaining = next == null ? 0 : Math.max(0, next.requiredPoints() - points);
        int previousThreshold = next == null ? FOSSILS.getLast().requiredPoints()
                : FOSSILS.indexOf(next) == 0 ? 0 : FOSSILS.get(FOSSILS.indexOf(next) - 1).requiredPoints();
        double progress = next == null ? 1.0 : Math.min(1.0,
                (double) (points - previousThreshold) / (next.requiredPoints() - previousThreshold));
        return new Snapshot(points, discovered, next, remaining, progress);
    }

    public synchronized List<ActivityRecord> recentActivity(int limit) throws SQLException {
        if (limit < 1) throw new IllegalArgumentException("Limit must be positive");
        List<ActivityRecord> rows = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                "SELECT kind, occurred_at FROM game_activity_events ORDER BY id DESC LIMIT ?")) {
            p.setInt(1, limit);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) rows.add(new ActivityRecord(rs.getString(1), Instant.parse(rs.getString(2))));
            }
        }
        return List.copyOf(rows);
    }

    public synchronized void deleteProgress() throws SQLException {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.executeUpdate("DELETE FROM game_activity_events");
            s.executeUpdate("DELETE FROM dug_tiles");
            s.executeUpdate("DELETE FROM completed_dig_layers");
            s.executeUpdate("DELETE FROM achievements");
            s.executeUpdate("DELETE FROM game_daily_points");
            s.executeUpdate("DELETE FROM fossil_discoveries");
            s.executeUpdate("UPDATE game_progress SET points = 0 WHERE id = 1");
        }
        lastAwarded.clear();
    }


    private static final int TILES_PER_LAYER = 9;
    private static final int[] LAYER_UNLOCK_POINTS = {0, 24, 60, 114};

    public synchronized DigSiteSnapshot digSiteSnapshot() throws SQLException {
        int points = readPoints();
        int currentLayer = -1;
        for (int layer = 0; layer < LAYER_UNLOCK_POINTS.length; layer++) {
            if (points >= LAYER_UNLOCK_POINTS[layer] && !isLayerComplete(layer)) {
                currentLayer = layer;
                break;
            }
        }
        Set<Integer> dug = new HashSet<>();
        if (currentLayer >= 0) {
            try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                    "SELECT tile_index FROM dug_tiles WHERE layer = ?")) {
                p.setInt(1, currentLayer);
                try (ResultSet rs = p.executeQuery()) {
                    while (rs.next()) dug.add(rs.getInt(1));
                }
            }
        }
        int completed = 0;
        try (Connection c = connect(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM completed_dig_layers")) {
            if (rs.next()) completed = rs.getInt(1);
        }
        int nextLayer = -1;
        for (int layer = 0; layer < LAYER_UNLOCK_POINTS.length; layer++) {
            if (!isLayerComplete(layer)) { nextLayer = layer; break; }
        }
        int pointsNeeded = nextLayer < 0 ? 0 : Math.max(0, LAYER_UNLOCK_POINTS[nextLayer] - points);
        boolean locked = nextLayer >= 0 && pointsNeeded > 0;
        return new DigSiteSnapshot(currentLayer, Set.copyOf(dug), completed,
                LAYER_UNLOCK_POINTS.length, pointsNeeded, locked);
    }

    private boolean isLayerComplete(int layer) throws SQLException {
        try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                "SELECT 1 FROM completed_dig_layers WHERE layer = ?")) {
            p.setInt(1, layer);
            try (ResultSet rs = p.executeQuery()) { return rs.next(); }
        }
    }

    public synchronized DigResult digTile(int tileIndex) throws SQLException {
        if (tileIndex < 0 || tileIndex >= TILES_PER_LAYER) {
            throw new IllegalArgumentException("Tile index must be between 0 and 8");
        }
        DigSiteSnapshot before = digSiteSnapshot();
        if (before.currentLayer() < 0) {
            return new DigResult(false, false, "The next excavation layer is still locked.", before, List.of());
        }
        if (before.dugTiles().contains(tileIndex)) {
            return new DigResult(false, false, "This patch has already been excavated.", before, List.of());
        }
        int layer = before.currentLayer();
        Set<String> beforeDiscovered = new HashSet<>();
        for (Fossil fossil : snapshot().discovered()) beforeDiscovered.add(fossil.key());
        try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                "INSERT OR IGNORE INTO dug_tiles(layer, tile_index, dug_at) VALUES(?, ?, ?)")) {
            p.setInt(1, layer);
            p.setInt(2, tileIndex);
            p.setString(3, Instant.now().toString());
            p.executeUpdate();
        }
        boolean completed = false;
        try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                "SELECT COUNT(*) FROM dug_tiles WHERE layer = ?")) {
            p.setInt(1, layer);
            try (ResultSet rs = p.executeQuery()) {
                completed = rs.next() && rs.getInt(1) >= TILES_PER_LAYER;
            }
        }
        if (completed) {
            try (Connection c = connect(); PreparedStatement p = c.prepareStatement(
                    "INSERT OR IGNORE INTO completed_dig_layers(layer, completed_at) VALUES(?, ?)")) {
                p.setInt(1, layer);
                p.setString(2, Instant.now().toString());
                p.executeUpdate();
            }
        }
        if (layer == 0) unlockAchievement("first-dig", "First dig", "You cleared your first patch of prehistoric soil.");
        if (completed) {
            unlockAchievement("layer-" + (layer + 1), "Layer " + (layer + 1) + " complete",
                    "You finished excavation layer " + (layer + 1) + ".");
            unlockAvailableFossils();
        }
        DigSiteSnapshot after = digSiteSnapshot();
        List<Fossil> newlyDiscovered = snapshot().discovered().stream()
                .filter(fossil -> !beforeDiscovered.contains(fossil.key())).toList();
        String message = !newlyDiscovered.isEmpty()
                ? "Fossil discovered: " + newlyDiscovered.getFirst().name() + "!"
                : completed ? "Layer " + (layer + 1) + " excavated! New discoveries await."
                : "You cleared a patch of earth.";
        return new DigResult(true, completed, message, after, newlyDiscovered);
    }

    public record ActivityRecord(String kind, Instant occurredAt) {}
    public record Achievement(String key, String title, String description, Instant unlockedAt) {}
    public record DigSiteSnapshot(int currentLayer, Set<Integer> dugTiles, int completedLayers,
                                  int totalLayers, int pointsNeeded, boolean locked) {}
    public record DigResult(boolean accepted, boolean layerCompleted, String message, DigSiteSnapshot snapshot, List<Fossil> newlyDiscovered) {}
    public record Fossil(String key, String name, String description, int requiredPoints, int requiredLayer, String detail) {}
    public record Snapshot(int points, List<Fossil> discovered, Fossil nextFossil,
                           int pointsToNext, double progress) {
        public int totalFossils() { return FOSSILS.size(); }
    }
}
