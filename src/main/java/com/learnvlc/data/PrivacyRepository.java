package com.learnvlc.data;

import java.sql.SQLException;

/** Destructive privacy operations restricted to one authenticated user's learning data. */
public final class PrivacyRepository {
    private final Database database;

    public PrivacyRepository(Database database) { this.database = database; }

    public void deleteOwnLearningData(String userId) throws SQLException {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        boolean commit = database.connection().getAutoCommit();
        if (commit) database.connection().setAutoCommit(false);
        try {
            String[] tables = {"quiz_attempts", "review_schedule", "practice_submissions", "practice_feedback", "lesson_completion", "watch_events", "lesson_notes", "bookmarks", "lesson_progress", "sync_outbox", "sync_applied_changes"};
            for (String table : tables) {
                try (var statement = database.connection().prepareStatement("DELETE FROM " + table + " WHERE user_id=?")) {
                    statement.setString(1, userId); statement.executeUpdate();
                }
            }
            if (commit) database.connection().commit();
        } catch (Exception e) {
            if (commit) database.connection().rollback();
            throw e;
        } finally {
            if (commit) database.connection().setAutoCommit(true);
        }
    }
}
