package com.learnvlc.server;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/** Tenant-aware persistence for the hosted service. */
public final class ServerDatabase implements AutoCloseable {
    private final Connection connection;

    public ServerDatabase(Path path) throws Exception {
        Path absolute = path.toAbsolutePath();
        if (absolute.getParent() != null) Files.createDirectories(absolute.getParent());
        connection = DriverManager.getConnection("jdbc:sqlite:" + absolute);
        try (var statement = connection.createStatement()) { statement.execute("PRAGMA foreign_keys = ON"); }
        try (var statement = connection.createStatement()) { statement.execute("PRAGMA journal_mode = WAL"); }
        createSchema();
    }

    public Connection connection() { return connection; }

    public void bootstrap(String rawToken, String tenantId, String userId) throws SQLException {
        if (rawToken == null || rawToken.isBlank()) return;
        try (var tenant = connection.prepareStatement("INSERT OR IGNORE INTO tenants(id, name) VALUES (?, ?)");) {
            tenant.setString(1, tenantId); tenant.setString(2, tenantId); tenant.executeUpdate();
        }
        try (var user = connection.prepareStatement("INSERT OR IGNORE INTO tenant_users(id, tenant_id, role) VALUES (?, ?, 'ADMIN')")) {
            user.setString(1, userId); user.setString(2, tenantId); user.executeUpdate();
        }
        try (var token = connection.prepareStatement("INSERT OR IGNORE INTO api_tokens(token_id, token_hash, tenant_id, user_id, expires_at, created_by) VALUES (?, ?, ?, ?, NULL, ?)")) {
            token.setString(1, "bootstrap-" + UUID.randomUUID()); token.setString(2, hash(rawToken)); token.setString(3, tenantId); token.setString(4, userId); token.setString(5, userId); token.executeUpdate();
        }
    }

    private void createSchema() throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS tenants (id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS tenant_users (id TEXT NOT NULL, tenant_id TEXT NOT NULL, role TEXT NOT NULL, enabled INTEGER NOT NULL DEFAULT 1, PRIMARY KEY(id, tenant_id), FOREIGN KEY(tenant_id) REFERENCES tenants(id) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS api_tokens (token_id TEXT UNIQUE, token_hash TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, user_id TEXT NOT NULL, expires_at TEXT, enabled INTEGER NOT NULL DEFAULT 1, created_by TEXT, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(tenant_id) REFERENCES tenants(id) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS sync_changes (change_id TEXT NOT NULL, tenant_id TEXT NOT NULL, user_id TEXT NOT NULL, entity_type TEXT NOT NULL, entity_id TEXT NOT NULL, operation TEXT NOT NULL, payload TEXT NOT NULL, created_at TEXT NOT NULL, received_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(tenant_id, change_id), FOREIGN KEY(tenant_id) REFERENCES tenants(id) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_sync_changes_pull ON sync_changes(tenant_id, user_id, received_at, change_id)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS media_objects (id TEXT NOT NULL, tenant_id TEXT NOT NULL, owner_user_id TEXT NOT NULL, course_id TEXT, lesson_id TEXT, filename TEXT NOT NULL, content_type TEXT NOT NULL, size_bytes INTEGER NOT NULL, sha256 TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY(tenant_id, id), FOREIGN KEY(tenant_id) REFERENCES tenants(id) ON DELETE CASCADE)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_media_objects_course ON media_objects(tenant_id, course_id, lesson_id)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS audit_events (id INTEGER PRIMARY KEY AUTOINCREMENT, request_id TEXT NOT NULL, tenant_id TEXT, user_id TEXT, event_type TEXT NOT NULL, resource_type TEXT, resource_id TEXT, remote_ip TEXT, success INTEGER NOT NULL, details TEXT NOT NULL DEFAULT '', occurred_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(tenant_id) REFERENCES tenants(id) ON DELETE SET NULL)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_audit_events_tenant_time ON audit_events(tenant_id, occurred_at DESC)");
        }
        addColumnIfMissing("api_tokens", "token_id TEXT");
        addColumnIfMissing("api_tokens", "created_by TEXT");
    }

    private void addColumnIfMissing(String table, String definition) throws SQLException {
        String column = definition.substring(0, definition.indexOf(' '));
        try (var statement = connection.prepareStatement("SELECT 1 FROM pragma_table_info(?) WHERE name=?")) {
            statement.setString(1, table); statement.setString(2, column);
            try (var rows = statement.executeQuery()) { if (rows.next()) return; }
        }
        try (var statement = connection.createStatement()) { statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + definition); }
    }

    static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    @Override public void close() throws SQLException { connection.close(); }
}
