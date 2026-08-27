package com.learnvlc.data;

import com.learnvlc.auth.PasswordHasher.PasswordHash;
import com.learnvlc.auth.Role;
import com.learnvlc.auth.UserAccount;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Persistence boundary for identities. It never stores plaintext passwords. */
public final class AuthRepository {
    private final Database database;

    public AuthRepository(Database database) { this.database = database; }

    public boolean hasUsers() throws SQLException {
        try (var statement = database.connection().prepareStatement("SELECT 1 FROM auth_users LIMIT 1");
             var rows = statement.executeQuery()) { return rows.next(); }
    }

    public Optional<UserAccount> findByUsername(String username) throws SQLException {
        String sql = "SELECT id, username, password_salt, password_hash, password_iterations, enabled, failed_attempts, locked_until FROM auth_users WHERE username=? COLLATE NOCASE";
        try (var statement = database.connection().prepareStatement(sql)) {
            statement.setString(1, username.trim());
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                String id = rows.getString(1);
                return Optional.of(new UserAccount(id, rows.getString(2), rows.getString(3), rows.getString(4),
                        rows.getInt(5), rows.getInt(6) != 0, rows.getInt(7),
                        rows.getTimestamp(8) == null ? null : rows.getTimestamp(8).toInstant(), roles(id)));
            }
        }
    }

    public void createUser(String username, PasswordHash password, Role role) throws SQLException {
        String id = UUID.randomUUID().toString();
        database.connection().setAutoCommit(false);
        try {
            try (var statement = database.connection().prepareStatement(
                    "INSERT INTO auth_users (id, username, password_salt, password_hash, password_iterations) VALUES (?, ?, ?, ?, ?)")) {
                statement.setString(1, id); statement.setString(2, username.trim());
                statement.setString(3, password.salt()); statement.setString(4, password.hash()); statement.setInt(5, password.iterations());
                statement.executeUpdate();
            }
            try (var statement = database.connection().prepareStatement("INSERT INTO auth_user_roles (user_id, role) VALUES (?, ?)")) {
                statement.setString(1, id); statement.setString(2, role.name()); statement.executeUpdate();
            }
            database.connection().commit();
        } catch (SQLException e) {
            database.connection().rollback();
            throw e;
        } finally { database.connection().setAutoCommit(true); }
    }

    public void recordFailedLogin(String userId, int failedAttempts, Instant lockedUntil) throws SQLException {
        try (var statement = database.connection().prepareStatement("UPDATE auth_users SET failed_attempts=?, locked_until=? WHERE id=?")) {
            statement.setInt(1, failedAttempts);
            if (lockedUntil == null) statement.setNull(2, java.sql.Types.TIMESTAMP); else statement.setTimestamp(2, Timestamp.from(lockedUntil));
            statement.setString(3, userId); statement.executeUpdate();
        }
    }

    public void recordSuccessfulLogin(String userId) throws SQLException {
        try (var statement = database.connection().prepareStatement("UPDATE auth_users SET failed_attempts=0, locked_until=NULL, last_login_at=CURRENT_TIMESTAMP WHERE id=?")) {
            statement.setString(1, userId); statement.executeUpdate();
        }
    }

    public void audit(String userId, String event, boolean success) throws SQLException {
        try (var statement = database.connection().prepareStatement("INSERT INTO auth_audit (user_id, event, success) VALUES (?, ?, ?)")) {
            statement.setString(1, userId); statement.setString(2, event); statement.setInt(3, success ? 1 : 0); statement.executeUpdate();
        }
    }

    private Set<Role> roles(String userId) throws SQLException {
        EnumSet<Role> result = EnumSet.noneOf(Role.class);
        try (var statement = database.connection().prepareStatement("SELECT role FROM auth_user_roles WHERE user_id=?")) {
            statement.setString(1, userId);
            try (var rows = statement.executeQuery()) { while (rows.next()) result.add(Role.valueOf(rows.getString(1))); }
        }
        return result;
    }
}
