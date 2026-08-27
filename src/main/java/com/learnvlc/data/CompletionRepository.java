package com.learnvlc.data;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

/** Persists lesson completion markers once a learner satisfies completion rules. */
public final class CompletionRepository {
    private final Database database;
    private final String userId;
    private final SyncOutboxRepository outbox;

    public CompletionRepository(Database database) { this(database, "legacy-user"); }
    public CompletionRepository(Database database, String userId) { this.database = database; this.userId = requireUser(userId); this.outbox = new SyncOutboxRepository(database); }

    public void markComplete(String lessonId) throws SQLException {
        try (var statement = database.connection().prepareStatement("INSERT OR IGNORE INTO lesson_completion (user_id, lesson_id) VALUES (?, ?)")) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            statement.executeUpdate();
        }
        outbox.enqueue(userId, "LESSON_COMPLETION", lessonId, "UPSERT", "completed");
    }

    public Set<String> completedLessonIds() throws SQLException {
        Set<String> result = new HashSet<>();
        try (var statement = database.connection().prepareStatement("SELECT lesson_id FROM lesson_completion WHERE user_id=?")) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(rows.getString(1));
            }
        }
        return result;
    }

    private static String requireUser(String userId) {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        return userId;
    }
}
