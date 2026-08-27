package com.learnvlc.data;

import com.learnvlc.model.SyncChange;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Stores local changes until an authenticated sync client acknowledges them. */
public final class SyncOutboxRepository {
    private final Database database;

    public SyncOutboxRepository(Database database) { this.database = database; }

    public void enqueue(String userId, String entityType, String entityId, String operation, String payload) throws SQLException {
        if (userId == null || userId.isBlank()) throw new IllegalArgumentException("User ID is required");
        try (var cleanup = database.connection().prepareStatement(
                "DELETE FROM sync_outbox WHERE user_id=? AND entity_type=? AND entity_id=? AND operation=? AND synced_at IS NULL")) {
            cleanup.setString(1, userId); cleanup.setString(2, entityType); cleanup.setString(3, entityId); cleanup.setString(4, operation);
            cleanup.executeUpdate();
        }
        try (var statement = database.connection().prepareStatement(
                "INSERT INTO sync_outbox (id, user_id, entity_type, entity_id, operation, payload) VALUES (?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, UUID.randomUUID().toString());
            statement.setString(2, userId); statement.setString(3, entityType); statement.setString(4, entityId);
            statement.setString(5, operation); statement.setString(6, payload == null ? "" : payload);
            statement.executeUpdate();
        }
    }

    public List<SyncChange> pending(String userId, int limit) throws SQLException {
        List<SyncChange> result = new ArrayList<>();
        int safeLimit = Math.max(1, Math.min(limit, 500));
        String sql = "SELECT id, user_id, entity_type, entity_id, operation, payload, created_at, attempts, last_error "
                + "FROM sync_outbox WHERE user_id=? AND synced_at IS NULL ORDER BY created_at, id LIMIT ?";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, userId); statement.setInt(2, safeLimit);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.add(new SyncChange(rows.getString(1), rows.getString(2), rows.getString(3),
                        rows.getString(4), rows.getString(5), rows.getString(6), parseInstant(rows.getString(7)),
                        rows.getInt(8), rows.getString(9)));
            }
        }
        return result;
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) return Instant.EPOCH;
        try { return Instant.parse(value); }
        catch (Exception ignored) { return java.time.LocalDateTime.parse(value.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC); }
    }

    public void markSynced(String changeId) throws SQLException {
        try (var statement = database.connection().prepareStatement(
                "UPDATE sync_outbox SET synced_at=CURRENT_TIMESTAMP, last_error=NULL WHERE id=?")) {
            statement.setString(1, changeId); statement.executeUpdate();
        }
    }

    public void markFailed(String changeId, String error) throws SQLException {
        try (var statement = database.connection().prepareStatement(
                "UPDATE sync_outbox SET attempts=attempts+1, last_error=? WHERE id=?")) {
            statement.setString(1, error == null ? "Unknown sync error" : error); statement.setString(2, changeId);
            statement.executeUpdate();
        }
    }

    public int pendingCount(String userId) throws SQLException {
        try (var statement = database.connection().prepareStatement(
                "SELECT COUNT(*) FROM sync_outbox WHERE user_id=? AND synced_at IS NULL")) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) { return rows.next() ? rows.getInt(1) : 0; }
        }
    }
}
