package com.learnvlc.server;

import com.sun.net.httpserver.HttpExchange;
import java.sql.SQLException;
import java.util.UUID;

/** Append-only audit writer. Secrets and request bodies are intentionally never recorded. */
public final class AuditService {
    private final ServerDatabase database;

    public AuditService(ServerDatabase database) { this.database = database; }

    public void record(HttpExchange exchange, BearerAuthenticator.Identity identity, String event,
                       String resourceType, String resourceId, boolean success, String details) {
        String requestId = exchange.getRequestHeaders().getFirst("X-Request-Id");
        if (requestId == null || requestId.isBlank()) requestId = UUID.randomUUID().toString();
        String ip = exchange.getRemoteAddress() == null || exchange.getRemoteAddress().getAddress() == null
                ? "unknown" : exchange.getRemoteAddress().getAddress().getHostAddress();
        try {
            synchronized (database) {
                try (var statement = database.connection().prepareStatement("INSERT INTO audit_events(request_id, tenant_id, user_id, event_type, resource_type, resource_id, remote_ip, success, details) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    statement.setString(1, requestId);
                    statement.setString(2, identity == null ? null : identity.tenantId());
                    statement.setString(3, identity == null ? null : identity.userId());
                    statement.setString(4, event); statement.setString(5, resourceType); statement.setString(6, resourceId);
                    statement.setString(7, ip); statement.setInt(8, success ? 1 : 0);
                    statement.setString(9, details == null ? "" : details.substring(0, Math.min(1000, details.length())));
                    statement.executeUpdate();
                }
            }
        } catch (SQLException e) {
            System.err.println("AUDIT_WRITE_FAILED requestId=" + requestId + " event=" + event + " message=" + e.getMessage());
        }
    }
}
