package com.learnvlc.data;

import com.learnvlc.model.Bookmark;
import com.learnvlc.model.LessonNote;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Persistence operations for timestamped bookmarks and notes. */
public final class LessonAnnotationRepository {
    private final Database database;
    private final String userId;
    private final SyncOutboxRepository outbox;

    public LessonAnnotationRepository(Database database) { this(database, "legacy-user"); }
    public LessonAnnotationRepository(Database database, String userId) { this.database = database; this.userId = requireUser(userId); this.outbox = new SyncOutboxRepository(database); }

    public long addBookmark(String lessonId, long timeMs, String label) throws SQLException {
        String sql = "INSERT INTO bookmarks (user_id, lesson_id, time_ms, label) VALUES (?, ?, ?, ? )";
        try (var statement = database.connection().prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            statement.setLong(3, Math.max(0, timeMs));
            statement.setString(4, label == null || label.isBlank() ? "Bookmark" : label.trim());
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Could not create bookmark");
                long id = keys.getLong(1);
                outbox.enqueue(userId, "BOOKMARK", String.valueOf(id), "UPSERT", lessonId + "|" + Math.max(0, timeMs) + "|" + (label == null ? "Bookmark" : label.trim()));
                return id;
            }
        }
    }

    public List<Bookmark> bookmarks(String lessonId) throws SQLException {
        List<Bookmark> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement(
                "SELECT id, lesson_id, time_ms, label FROM bookmarks WHERE user_id=? AND lesson_id=? ORDER BY time_ms, id")) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new Bookmark(rows.getLong(1), rows.getString(2), rows.getLong(3), rows.getString(4)));
            }
        }
        return result;
    }

    public void deleteBookmark(long id) throws SQLException {
        try (var statement = database.connection().prepareStatement("DELETE FROM bookmarks WHERE id=? AND user_id=?")) {
            statement.setLong(1, id); statement.setString(2, userId);
            statement.executeUpdate();
        }
        outbox.enqueue(userId, "BOOKMARK", String.valueOf(id), "DELETE", "");
    }

    public long addNote(String lessonId, long timeMs, String text) throws SQLException {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("Note text cannot be blank");
        try (var statement = database.connection().prepareStatement(
                "INSERT INTO lesson_notes (user_id, lesson_id, time_ms, text) VALUES (?, ?, ?, ?)", java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            statement.setLong(3, Math.max(0, timeMs)); statement.setString(4, text.trim());
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Could not create note");
                long id = keys.getLong(1);
                outbox.enqueue(userId, "NOTE", String.valueOf(id), "UPSERT", lessonId + "|" + Math.max(0, timeMs) + "|" + text.trim());
                return id;
            }
        }
    }

    public List<LessonNote> notes(String lessonId) throws SQLException {
        List<LessonNote> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement(
                "SELECT id, lesson_id, time_ms, text FROM lesson_notes WHERE user_id=? AND lesson_id=? ORDER BY time_ms, id")) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new LessonNote(rows.getLong(1), rows.getString(2), rows.getLong(3), rows.getString(4)));
            }
        }
        return result;
    }

    public void deleteNote(long id) throws SQLException {
        try (var statement = database.connection().prepareStatement("DELETE FROM lesson_notes WHERE id=? AND user_id=?")) {
            statement.setLong(1, id); statement.setString(2, userId);
            statement.executeUpdate();
        }
        outbox.enqueue(userId, "NOTE", String.valueOf(id), "DELETE", "");
    }

    public void updateNote(long id, String text) throws SQLException {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("Note text cannot be blank");
        try (var statement = database.connection().prepareStatement("UPDATE lesson_notes SET text=? WHERE id=? AND user_id=?")) {
            statement.setString(1, text.trim()); statement.setLong(2, id); statement.setString(3, userId);
            statement.executeUpdate();
        }
        outbox.enqueue(userId, "NOTE", String.valueOf(id), "UPSERT", text.trim());
    }

    private static String requireUser(String userId) {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        return userId;
    }
}
