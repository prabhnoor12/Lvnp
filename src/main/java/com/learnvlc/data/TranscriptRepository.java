package com.learnvlc.data;

import com.learnvlc.model.TranscriptCue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Stores one WebVTT transcript per lesson. */
public final class TranscriptRepository {
    private final Database database;

    public TranscriptRepository(Database database) { this.database = database; }

    public List<TranscriptCue> find(String lessonId) throws SQLException {
        List<TranscriptCue> result = new ArrayList<>();
        try (var statement = database.connection().prepareStatement(
                "SELECT start_ms, end_ms, text FROM transcript_cues WHERE lesson_id=? ORDER BY start_ms, id")) {
            statement.setString(1, lessonId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new TranscriptCue(rows.getLong(1), rows.getLong(2), rows.getString(3)));
            }
        }
        return result;
    }

    /** Replaces the complete transcript in one transaction. */
    public void replace(String lessonId, List<TranscriptCue> cues) throws SQLException {
        var connection = database.connection();
        boolean previousAutoCommit = connection.getAutoCommit();
        try {
            connection.setAutoCommit(false);
            try (var delete = connection.prepareStatement("DELETE FROM transcript_cues WHERE lesson_id=?")) {
                delete.setString(1, lessonId);
                delete.executeUpdate();
            }
            try (var insert = connection.prepareStatement(
                    "INSERT INTO transcript_cues (lesson_id, start_ms, end_ms, text) VALUES (?, ?, ?, ?)")) {
                for (var cue : cues) {
                    insert.setString(1, lessonId);
                    insert.setLong(2, cue.startMs());
                    insert.setLong(3, cue.endMs());
                    insert.setString(4, cue.text());
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            connection.commit();
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(previousAutoCommit);
        }
    }
}
