package com.learnvlc.data;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Base64;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import com.learnvlc.model.PracticeSubmission;

/** Stores author-defined lesson practice prompts and user submissions. */
public final class PracticeRepository {
    private final Database database;
    private final String userId;
    private final SyncOutboxRepository outbox;

    public PracticeRepository(Database database, String userId) { this.database = database; this.userId = userId; this.outbox = new SyncOutboxRepository(database); }
    public Optional<String> prompt(String lessonId) throws SQLException { try (var statement = database.connection().prepareStatement("SELECT prompt FROM lesson_practice WHERE lesson_id=?")) { statement.setString(1, lessonId); try (var rows = statement.executeQuery()) { return rows.next() ? Optional.of(rows.getString(1)) : Optional.empty(); } } }
    public void setPrompt(String lessonId, String prompt) throws SQLException { if (prompt == null || prompt.isBlank()) throw new IllegalArgumentException("Practice prompt is required"); try (var statement = database.connection().prepareStatement("INSERT INTO lesson_practice(lesson_id, prompt) VALUES (?, ?) ON CONFLICT(lesson_id) DO UPDATE SET prompt=excluded.prompt, updated_at=CURRENT_TIMESTAMP")) { statement.setString(1, lessonId); statement.setString(2, prompt.trim()); statement.executeUpdate(); } }
    public Optional<String> submission(String lessonId) throws SQLException { try (var statement = database.connection().prepareStatement("SELECT response FROM practice_submissions WHERE user_id=? AND lesson_id=?")) { statement.setString(1, userId); statement.setString(2, lessonId); try (var rows = statement.executeQuery()) { return rows.next() ? Optional.of(rows.getString(1)) : Optional.empty(); } } }
    public void submit(String lessonId, String response) throws SQLException { if (response == null || response.isBlank()) throw new IllegalArgumentException("Practice response is required"); String value = response.trim(); try (var statement = database.connection().prepareStatement("INSERT INTO practice_submissions(user_id, lesson_id, response) VALUES (?, ?, ?) ON CONFLICT(user_id, lesson_id) DO UPDATE SET response=excluded.response, updated_at=CURRENT_TIMESTAMP")) { statement.setString(1, userId); statement.setString(2, lessonId); statement.setString(3, value); statement.executeUpdate(); } outbox.enqueue(userId, "PRACTICE_SUBMISSION", lessonId, "UPSERT", Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8))); }

    public List<PracticeSubmission> submissions(String lessonId) throws SQLException {
        List<PracticeSubmission> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement("SELECT s.user_id, s.lesson_id, s.response, f.feedback, f.score FROM practice_submissions s LEFT JOIN practice_feedback f ON f.user_id=s.user_id AND f.lesson_id=s.lesson_id WHERE s.lesson_id=? ORDER BY s.updated_at DESC")) {
            statement.setString(1, lessonId); try (var rows = statement.executeQuery()) { while (rows.next()) result.add(new PracticeSubmission(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4), rows.getObject(5, Integer.class))); }
        }
        return result;
    }

    public void saveFeedback(String lessonId, String studentId, String feedback, Integer score) throws SQLException {
        if (feedback == null || feedback.isBlank()) throw new IllegalArgumentException("Feedback is required");
        if (score != null && (score < 0 || score > 100)) throw new IllegalArgumentException("Score must be between 0 and 100");
        try (var statement = database.connection().prepareStatement("INSERT INTO practice_feedback(user_id, lesson_id, teacher_id, feedback, score) VALUES (?, ?, ?, ?, ?) ON CONFLICT(user_id, lesson_id) DO UPDATE SET teacher_id=excluded.teacher_id, feedback=excluded.feedback, score=excluded.score, updated_at=CURRENT_TIMESTAMP")) { statement.setString(1, studentId); statement.setString(2, lessonId); statement.setString(3, userId); statement.setString(4, feedback.trim()); if (score == null) statement.setNull(5, java.sql.Types.INTEGER); else statement.setInt(5, score); statement.executeUpdate(); }
    }

    public Optional<PracticeSubmission> ownWork(String lessonId) throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT s.user_id, s.lesson_id, s.response, f.feedback, f.score FROM practice_submissions s LEFT JOIN practice_feedback f ON f.user_id=s.user_id AND f.lesson_id=s.lesson_id WHERE s.user_id=? AND s.lesson_id=?")) { statement.setString(1, userId); statement.setString(2, lessonId); try (var rows = statement.executeQuery()) { return rows.next() ? Optional.of(new PracticeSubmission(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4), rows.getObject(5, Integer.class))) : Optional.empty(); } }
    }
}
