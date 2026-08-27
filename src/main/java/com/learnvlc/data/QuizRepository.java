package com.learnvlc.data;

import com.learnvlc.model.QuizQuestion;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Persistence operations for lesson quizzes and attempts. */
public final class QuizRepository {
    private final Database database;
    private final String userId;
    private final SyncOutboxRepository outbox;

    public QuizRepository(Database database) { this(database, "legacy-user"); }
    public QuizRepository(Database database, String userId) { this.database = database; this.userId = requireUser(userId); this.outbox = new SyncOutboxRepository(database); }

    public long addQuestion(String lessonId, long timeMs, String prompt, List<String> options, int correctOption) throws SQLException {
        if (options == null || options.size() != 3 || correctOption < 0 || correctOption >= options.size()) {
            throw new IllegalArgumentException("Quiz questions require exactly three options");
        }
        try (var statement = database.connection().prepareStatement(
                "INSERT INTO quiz_questions (lesson_id, time_ms, prompt, option_a, option_b, option_c, correct_option) VALUES (?, ?, ?, ?, ?, ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, lessonId); statement.setLong(2, Math.max(0, timeMs)); statement.setString(3, prompt);
            statement.setString(4, options.get(0)); statement.setString(5, options.get(1)); statement.setString(6, options.get(2));
            statement.setInt(7, correctOption); statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) { if (!keys.next()) throw new SQLException("Could not create quiz question"); return keys.getLong(1); }
        }
    }

    public List<QuizQuestion> questions(String lessonId) throws SQLException {
        List<QuizQuestion> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement(
                "SELECT id, lesson_id, time_ms, prompt, option_a, option_b, option_c, correct_option FROM quiz_questions WHERE lesson_id=? ORDER BY id")) {
            statement.setString(1, lessonId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new QuizQuestion(rows.getLong(1), rows.getString(2), rows.getLong(3), rows.getString(4),
                        List.of(rows.getString(5), rows.getString(6), rows.getString(7)), rows.getInt(8)));
            }
        }
        return result;
    }

    public void recordAttempt(long questionId, int selectedOption, boolean correct) throws SQLException {
        recordAttempt(questionId, selectedOption, correct, 3);
    }

    public void recordAttempt(long questionId, int selectedOption, boolean correct, int confidence) throws SQLException {
        int safeConfidence = Math.max(1, Math.min(5, confidence));
        try (var statement = database.connection().prepareStatement(
                "INSERT INTO quiz_attempts (user_id, question_id, selected_option, correct, confidence) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, userId); statement.setLong(2, questionId);
            statement.setInt(3, selectedOption); statement.setBoolean(4, correct);
            statement.setInt(5, safeConfidence);
            statement.executeUpdate();
        }
        ReviewScheduler.record(database.connection(), userId, questionId, correct, safeConfidence);
        outbox.enqueue(userId, "QUIZ_ATTEMPT", String.valueOf(questionId), "UPSERT", selectedOption + "|" + correct + "|" + safeConfidence);
    }

    public boolean isComplete(String lessonId) throws SQLException {
        String sql = """
            SELECT COUNT(q.id) = COUNT(DISTINCT CASE WHEN a.correct=1 THEN q.id END)
            FROM quiz_questions q LEFT JOIN quiz_attempts a ON a.question_id=q.id AND a.user_id=?
            WHERE q.lesson_id=?
            """;
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId); statement.setString(2, lessonId);
            try (var rows = statement.executeQuery()) { return rows.next() && rows.getBoolean(1) && rows.getInt(1) > 0; }
        }
    }

    private static String requireUser(String userId) {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        return userId;
    }
}
