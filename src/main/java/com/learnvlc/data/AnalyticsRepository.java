package com.learnvlc.data;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Aggregates durable learning activity for the analytics view. */
public final class AnalyticsRepository {
    private final Database database;
    private final String userId;
    private final SyncOutboxRepository outbox;

    public AnalyticsRepository(Database database) { this(database, "legacy-user"); }
    public AnalyticsRepository(Database database, String userId) { this.database = database; this.userId = requireUser(userId); this.outbox = new SyncOutboxRepository(database); }

    public void recordWatch(String lessonId, long deltaMs) throws SQLException {
        if (deltaMs <= 0) return;
        try (var statement = database.connection().prepareStatement("INSERT INTO watch_events (user_id, lesson_id, delta_ms) VALUES (?, ?, ?)")) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            statement.setLong(3, Math.min(deltaMs, 10_000)); statement.executeUpdate();
        }
        outbox.enqueue(userId, "WATCH_EVENT", UUID.randomUUID().toString(), "UPSERT",
                lessonId + "|" + Math.min(deltaMs, 10_000));
    }

    public long watchedMinutes() throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT COALESCE(SUM(delta_ms), 0) / 60000 FROM watch_events WHERE user_id=?")) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getLong(1) : 0; }
        }
    }

    public int completedLessons() throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT COUNT(*) FROM lesson_completion WHERE user_id=?")) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }

    public int quizAccuracyPercent() throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT COALESCE(ROUND(AVG(correct) * 100), 0) FROM quiz_attempts WHERE user_id=?")) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }

    public List<String> reviewRecommendations() throws SQLException {
        List<String> result = new ArrayList<>();
        String dueSql = """
            SELECT l.title, q.prompt, rs.last_correct, rs.last_confidence
            FROM review_schedule rs
            JOIN quiz_questions q ON q.id=rs.question_id
            JOIN lessons l ON l.id=q.lesson_id
            WHERE rs.user_id=? AND rs.due_at <= CURRENT_TIMESTAMP
            ORDER BY rs.due_at LIMIT 5
            """;
        try (var statement = database.connection().prepareStatement(dueSql)) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add("Review: " + rows.getString(1) + " — " + rows.getString(2)
                        + (rows.getInt(3) == 0 ? " (previously missed)" : " (confidence " + rows.getInt(4) + "/5)"));
            }
        }
        String sql = """
            SELECT l.title FROM lessons l
            LEFT JOIN lesson_progress p ON p.lesson_id=l.id AND p.user_id=?
            WHERE p.lesson_id IS NULL OR p.duration_ms=0 OR p.position_ms * 100 < p.duration_ms * 90
            ORDER BY l.title LIMIT 5
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) {
            while (rows.next() && result.size() < 5) result.add("Continue: " + rows.getString(1));
            }
        }
        return result;
    }

    private static String requireUser(String userId) {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        return userId;
    }
}
