package com.dinodig.database;

import com.dinodig.tracking.ApplicationChangeEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class ActivityDatabase {

    private final Path databasePath;

    public ActivityDatabase(Path databasePath) {
        this.databasePath = databasePath.toAbsolutePath();
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(
                "jdbc:sqlite:" + databasePath
        );
    }

    public void initialize() throws SQLException, IOException {

        Files.createDirectories(databasePath.getParent());

        try (Connection connection = connect();
             Statement statement = connection.createStatement()) {

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS daily_activity (
                        day TEXT PRIMARY KEY,
                        active_seconds INTEGER NOT NULL DEFAULT 0
                    )
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS application_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        previous_application TEXT NOT NULL,
                        current_application TEXT NOT NULL,
                        occurred_at TEXT NOT NULL
                    )
                    """);
        }
    }

    public void addActiveSeconds(long seconds) throws SQLException {

        if (seconds < 0) {
            throw new IllegalArgumentException(
                    "Active seconds cannot be negative"
            );
        }

        if (seconds == 0) {
            return;
        }

        String sql = """
                INSERT INTO daily_activity(day, active_seconds)
                VALUES(?, ?)
                ON CONFLICT(day) DO UPDATE SET
                    active_seconds =
                        active_seconds + excluded.active_seconds
                """;

        try (Connection connection = connect();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, LocalDate.now().toString());
            statement.setLong(2, seconds);
            statement.executeUpdate();
        }
    }

    public void recordApplicationChange(
            ApplicationChangeEvent event) throws SQLException {

        String sql = """
                INSERT INTO application_events(
                    previous_application,
                    current_application,
                    occurred_at
                )
                VALUES(?, ?, ?)
                """;

        try (Connection connection = connect();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(
                    1, event.previousApplication()
            );

            statement.setString(
                    2, event.currentApplication()
            );

            statement.setString(
                    3, event.occurredAt().toString()
            );

            statement.executeUpdate();
        }
    }

    public long getTotalActiveSeconds() throws SQLException {

        String sql = """
                SELECT COALESCE(SUM(active_seconds), 0)
                FROM daily_activity
                """;

        try (Connection connection = connect();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {

            return result.getLong(1);
        }
    }

    public List<ApplicationChangeEvent> getRecentApplicationChanges(
            int limit) throws SQLException {

        if (limit < 1) {
            throw new IllegalArgumentException(
                    "Limit must be positive"
            );
        }

        String sql = """
                SELECT previous_application,
                       current_application,
                       occurred_at
                FROM application_events
                ORDER BY id DESC
                LIMIT ?
                """;

        List<ApplicationChangeEvent> events =
                new ArrayList<>();

        try (Connection connection = connect();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setInt(1, limit);

            try (ResultSet result = statement.executeQuery()) {

                while (result.next()) {
                    events.add(new ApplicationChangeEvent(
                            result.getString("previous_application"),
                            result.getString("current_application"),
                            Instant.parse(
                                    result.getString("occurred_at")
                            )
                    ));
                }
            }
        }

        return events;
    }

    public void deleteTrackingHistory() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM application_events");
            statement.executeUpdate("DELETE FROM daily_activity");
        }
    }

}