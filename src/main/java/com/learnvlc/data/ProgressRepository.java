package com.learnvlc.data;

import com.learnvlc.model.LessonProgress;

import java.sql.SQLException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;

/** Persistence operations for learning progress. */
public final class ProgressRepository {
    private final Database database;
    private final String userId;
    private final SyncOutboxRepository outbox;

    public ProgressRepository(Database database) { this(database, "legacy-user"); }
    public ProgressRepository(Database database, String userId) { this.database = database; this.userId = requireUser(userId); this.outbox = new SyncOutboxRepository(database); }

    public Optional<LessonProgress> find(String lessonId) throws SQLException {
        String sql = "SELECT lesson_id, video_path, position_ms, duration_ms FROM lesson_progress WHERE user_id = ? AND lesson_id = ?";
        try (PreparedStatement statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return Optional.empty();
                return Optional.of(new LessonProgress(result.getString(1), result.getString(2), result.getLong(3), result.getLong(4)));
            }
        }
    }

    public void save(LessonProgress progress) throws SQLException {
        String sql = """
            INSERT INTO lesson_progress (user_id, lesson_id, video_path, position_ms, duration_ms, updated_at)
            VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
            ON CONFLICT(user_id, lesson_id) DO UPDATE SET video_path=excluded.video_path,
                position_ms=excluded.position_ms, duration_ms=excluded.duration_ms,
                updated_at=CURRENT_TIMESTAMP
            """;
        try (PreparedStatement statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId); statement.setString(2, progress.lessonId());
            statement.setString(3, progress.videoPath()); statement.setLong(4, progress.positionMs());
            statement.setLong(5, progress.durationMs());
            statement.executeUpdate();
        }
        outbox.enqueue(userId, "LESSON_PROGRESS", progress.lessonId(), "UPSERT",
                progress.videoPath() + "|" + progress.positionMs() + "|" + progress.durationMs());
    }

    private static String requireUser(String userId) {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        return userId;
    }
}
