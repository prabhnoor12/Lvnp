package com.learnvlc.server;

import com.sun.net.httpserver.HttpExchange;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

/** Resolves the bearer token to a server-owned tenant and user identity. */
public final class BearerAuthenticator {
    public record Identity(String tenantId, String userId, String role) {}
    private final ServerDatabase database;

    public BearerAuthenticator(ServerDatabase database) { this.database = database; }

    public Optional<Identity> authenticate(HttpExchange exchange) throws SQLException {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) return Optional.empty();
        String token = header.substring(7).trim();
        if (token.isBlank()) return Optional.empty();
        try (var statement = database.connection().prepareStatement("SELECT t.tenant_id, t.user_id, COALESCE(u.role, 'STUDENT'), t.expires_at FROM api_tokens t LEFT JOIN tenant_users u ON u.id=t.user_id AND u.tenant_id=t.tenant_id WHERE t.token_hash=? AND t.enabled=1 AND u.enabled=1")) {
            statement.setString(1, ServerDatabase.hash(token));
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                String expiry = rows.getString(4);
                if (expiry != null && !expiry.isBlank() && Instant.parse(expiry).isBefore(Instant.now())) return Optional.empty();
                return Optional.of(new Identity(rows.getString(1), rows.getString(2), rows.getString(3)));
            }
        }
    }
}
