package com.learnvlc.data;

import com.learnvlc.model.SyncChange;

import java.sql.SQLException;

/** SQLite change applier for the local side of bidirectional synchronization. */
public final class LocalSyncChangeApplier implements SyncChangeApplier {
    private final Database database;
    private final String userId;

    public LocalSyncChangeApplier(Database database, String userId) {
        this.database = database;
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        this.userId = userId;
    }

    @Override public void apply(SyncChange change) throws Exception {
        if (!userId.equals(change.userId())) throw new SecurityException("Sync change belongs to another user");
        boolean commit = database.connection().getAutoCommit();
        if (commit) database.connection().setAutoCommit(false);
        try {
            try (var marker = database.connection().prepareStatement(
                    "INSERT OR IGNORE INTO sync_applied_changes (user_id, change_id) VALUES (?, ?)")) {
                marker.setString(1, userId); marker.setString(2, change.id());
                if (marker.executeUpdate() == 0) {
                    if (commit) database.connection().commit();
                    return;
                }
            }
            switch (change.entityType()) {
                case "LESSON_PROGRESS" -> applyProgress(change);
                case "BOOKMARK" -> applyBookmark(change);
                case "NOTE" -> applyNote(change);
                case "QUIZ_ATTEMPT" -> applyQuizAttempt(change);
                case "PRACTICE_SUBMISSION" -> applyPracticeSubmission(change);
                case "LESSON_COMPLETION" -> applyCompletion(change);
                case "WATCH_EVENT" -> applyWatchEvent(change);
                default -> throw new IllegalArgumentException("Unsupported sync entity: " + change.entityType());
            }
            if (commit) database.connection().commit();
        } catch (Exception e) {
            if (commit) database.connection().rollback();
            throw e;
        } finally {
            if (commit) database.connection().setAutoCommit(true);
        }
    }

    private void applyProgress(SyncChange change) throws SQLException {
        String[] values = split(change.payload(), 3);
        try (var statement = database.connection().prepareStatement("""
                INSERT INTO lesson_progress (user_id, lesson_id, video_path, position_ms, duration_ms)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT(user_id, lesson_id) DO UPDATE SET video_path=excluded.video_path,
                position_ms=MAX(lesson_progress.position_ms, excluded.position_ms), duration_ms=excluded.duration_ms,
                updated_at=CURRENT_TIMESTAMP
                """)) {
            statement.setString(1, userId); statement.setString(2, change.entityId()); statement.setString(3, values[0]);
            statement.setLong(4, Long.parseLong(values[1])); statement.setLong(5, Long.parseLong(values[2])); statement.executeUpdate();
        }
    }

    private void applyBookmark(SyncChange change) throws SQLException {
        if ("DELETE".equals(change.operation())) {
            try (var statement = database.connection().prepareStatement("DELETE FROM bookmarks WHERE id=? AND user_id=?")) {
                statement.setLong(1, Long.parseLong(change.entityId())); statement.setString(2, userId); statement.executeUpdate();
            }
            return;
        }
        String[] values = split(change.payload(), 3);
        try (var statement = database.connection().prepareStatement("INSERT OR REPLACE INTO bookmarks (id, user_id, lesson_id, time_ms, label) VALUES (?, ?, ?, ?, ?)")) {
            statement.setLong(1, Long.parseLong(change.entityId())); statement.setString(2, userId); statement.setString(3, values[0]);
            statement.setLong(4, Long.parseLong(values[1])); statement.setString(5, values[2]); statement.executeUpdate();
        }
    }

    private void applyNote(SyncChange change) throws SQLException {
        if ("DELETE".equals(change.operation())) {
            try (var statement = database.connection().prepareStatement("DELETE FROM lesson_notes WHERE id=? AND user_id=?")) {
                statement.setLong(1, Long.parseLong(change.entityId())); statement.setString(2, userId); statement.executeUpdate();
            }
            return;
        }
        String[] values = change.payload().split("\\|", 3);
        if (values.length == 3) {
            try (var statement = database.connection().prepareStatement("INSERT OR REPLACE INTO lesson_notes (id, user_id, lesson_id, time_ms, text) VALUES (?, ?, ?, ?, ?)")) {
                statement.setLong(1, Long.parseLong(change.entityId())); statement.setString(2, userId); statement.setString(3, values[0]);
                statement.setLong(4, Long.parseLong(values[1])); statement.setString(5, values[2]); statement.executeUpdate();
            }
        } else {
            try (var statement = database.connection().prepareStatement("UPDATE lesson_notes SET text=? WHERE id=? AND user_id=?")) {
                statement.setString(1, change.payload()); statement.setLong(2, Long.parseLong(change.entityId())); statement.setString(3, userId); statement.executeUpdate();
            }
        }
    }

    private void applyQuizAttempt(SyncChange change) throws SQLException {
        String[] values = change.payload() == null ? new String[0] : change.payload().split("\\|", 3);
        if (values.length < 2) throw new IllegalArgumentException("Invalid quiz attempt payload");
        int confidence = values.length >= 3 ? Math.max(1, Math.min(5, Integer.parseInt(values[2]))) : 3;
        try (var statement = database.connection().prepareStatement("INSERT INTO quiz_attempts (user_id, question_id, selected_option, correct, confidence) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, userId); statement.setLong(2, Long.parseLong(change.entityId()));
            statement.setInt(3, Integer.parseInt(values[0])); statement.setBoolean(4, Boolean.parseBoolean(values[1])); statement.setInt(5, confidence); statement.executeUpdate();
        }
        ReviewScheduler.record(database.connection(), userId, Long.parseLong(change.entityId()), Boolean.parseBoolean(values[1]), confidence);
    }

    private void applyCompletion(SyncChange change) throws SQLException {
        try (var statement = database.connection().prepareStatement("INSERT OR IGNORE INTO lesson_completion (user_id, lesson_id) VALUES (?, ?)")) {
            statement.setString(1, userId); statement.setString(2, change.entityId()); statement.executeUpdate();
        }
    }

    private void applyPracticeSubmission(SyncChange change) throws SQLException {
        String response = new String(java.util.Base64.getUrlDecoder().decode(change.payload()), java.nio.charset.StandardCharsets.UTF_8);
        try (var statement = database.connection().prepareStatement("INSERT INTO practice_submissions(user_id, lesson_id, response) VALUES (?, ?, ?) ON CONFLICT(user_id, lesson_id) DO UPDATE SET response=excluded.response, updated_at=CURRENT_TIMESTAMP")) {
            statement.setString(1, userId); statement.setString(2, change.entityId()); statement.setString(3, response); statement.executeUpdate();
        }
    }

    private void applyWatchEvent(SyncChange change) throws SQLException {
        String[] values = split(change.payload(), 2);
        try (var statement = database.connection().prepareStatement("INSERT OR IGNORE INTO watch_events (id, user_id, lesson_id, delta_ms) VALUES (?, ?, ?, ?)")) {
            statement.setLong(1, stableId(change.entityId())); statement.setString(2, userId); statement.setString(3, values[0]);
            statement.setLong(4, Long.parseLong(values[1])); statement.executeUpdate();
        }
    }

    private static String[] split(String value, int count) {
        String[] values = value == null ? new String[0] : value.split("\\|", count);
        if (values.length != count) throw new IllegalArgumentException("Invalid sync payload");
        return values;
    }

    private static long stableId(String value) { return Math.abs((long) value.hashCode()) + 1_000_000_000L; }
}
