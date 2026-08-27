package com.learnvlc.data;

import java.sql.Connection;
import java.sql.SQLException;

/** Updates a lightweight spaced-review schedule after each question attempt. */
public final class ReviewScheduler {
    private ReviewScheduler() { }

    public static void record(Connection connection, String userId, long questionId, boolean correct, int confidence) throws SQLException {
        int safeConfidence = Math.max(1, Math.min(5, confidence));
        int previous = 0;
        try (var query = connection.prepareStatement("SELECT interval_days FROM review_schedule WHERE user_id=? AND question_id=?")) {
            query.setString(1, userId); query.setLong(2, questionId);
            try (var rows = query.executeQuery()) { if (rows.next()) previous = rows.getInt(1); }
        }
        int next;
        if (!correct) next = 1;
        else if (previous <= 0) next = safeConfidence >= 4 ? 3 : 1;
        else next = Math.min(30, Math.max(previous + 1, (int) Math.round(previous * (safeConfidence >= 4 ? 2.0 : 1.5))));
        try (var statement = connection.prepareStatement("INSERT INTO review_schedule(user_id, question_id, due_at, interval_days, last_correct, last_confidence) VALUES (?, ?, datetime('now', '+' || ? || ' days'), ?, ?, ?) ON CONFLICT(user_id, question_id) DO UPDATE SET due_at=excluded.due_at, interval_days=excluded.interval_days, last_correct=excluded.last_correct, last_confidence=excluded.last_confidence, updated_at=CURRENT_TIMESTAMP")) {
            statement.setString(1, userId); statement.setLong(2, questionId); statement.setInt(3, next); statement.setInt(4, next); statement.setBoolean(5, correct); statement.setInt(6, safeConfidence); statement.executeUpdate();
        }
    }
}
