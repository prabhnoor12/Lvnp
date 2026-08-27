package com.learnvlc.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

/** Tenant administrator APIs for user membership and access-token lifecycle. */
public final class AdminHandler implements HttpHandler {
    private final ServerDatabase database;
    private final BearerAuthenticator authenticator;
    private final RateLimiter limiter;
    private final AuditService audit;
    private final ObjectMapper json = new ObjectMapper();
    private final SecureRandom random = new SecureRandom();

    public AdminHandler(ServerDatabase database, RateLimiter limiter, AuditService audit) {
        this.database = database; this.authenticator = new BearerAuthenticator(database); this.limiter = limiter; this.audit = audit;
    }

    @Override public void handle(HttpExchange exchange) throws IOException {
        BearerAuthenticator.Identity identity = null;
        try {
            RateLimiter.Decision decision = limiter.check(exchange);
            exchange.getResponseHeaders().set("X-RateLimit-Limit", Integer.toString(limiter.limit()));
            exchange.getResponseHeaders().set("X-RateLimit-Remaining", Long.toString(decision.remaining()));
            if (!decision.allowed()) { exchange.getResponseHeaders().set("Retry-After", Long.toString(decision.retryAfterSeconds())); audit.record(exchange, null, "RATE_LIMIT_REJECTED", "admin", null, false, "retryAfter=" + decision.retryAfterSeconds()); send(exchange, 429, error("Rate limit exceeded")); return; }
            var resolved = authenticator.authenticate(exchange);
            if (resolved.isEmpty()) { audit.record(exchange, null, "ADMIN_AUTH_FAILURE", "admin", null, false, "invalid bearer token"); send(exchange, 401, error("Unauthorized")); return; }
            identity = resolved.get(); requireAdmin(identity);
            String path = exchange.getRequestURI().getPath();
            if ("/v1/admin/users".equals(path) && "GET".equals(exchange.getRequestMethod())) listUsers(exchange, identity);
            else if ("/v1/admin/users".equals(path) && "POST".equals(exchange.getRequestMethod())) createUser(exchange, identity);
            else if (path.startsWith("/v1/admin/users/") && "DELETE".equals(exchange.getRequestMethod())) disableUser(exchange, identity, path.substring("/v1/admin/users/".length()));
            else if ("/v1/admin/tokens".equals(path) && "POST".equals(exchange.getRequestMethod())) issueToken(exchange, identity);
            else if (path.startsWith("/v1/admin/tokens/") && "DELETE".equals(exchange.getRequestMethod())) revokeToken(exchange, identity, path.substring("/v1/admin/tokens/".length()));
            else send(exchange, 404, error("Not found"));
        } catch (SecurityException e) { audit.record(exchange, identity, "ADMIN_FORBIDDEN", "admin", null, false, e.getMessage()); send(exchange, 403, error(e.getMessage())); }
        catch (IllegalArgumentException e) { audit.record(exchange, identity, "ADMIN_REQUEST_REJECTED", "admin", null, false, e.getMessage()); send(exchange, 400, error(e.getMessage())); }
        catch (SQLException e) { audit.record(exchange, identity, "ADMIN_STORAGE_FAILURE", "admin", null, false, "database failure"); send(exchange, 500, error("Storage failure")); }
        catch (Exception e) { audit.record(exchange, identity, "ADMIN_FAILURE", "admin", null, false, "unexpected failure"); send(exchange, 500, error("Administration operation failed")); }
    }

    private void listUsers(HttpExchange exchange, BearerAuthenticator.Identity identity) throws Exception {
        ArrayNode users = json.createArrayNode();
        synchronized (database) {
            try (var statement = database.connection().prepareStatement("SELECT id, role, enabled FROM tenant_users WHERE tenant_id=? ORDER BY id")) {
                statement.setString(1, identity.tenantId());
                try (var rows = statement.executeQuery()) { while (rows.next()) { ObjectNode user = json.createObjectNode(); user.put("userId", rows.getString(1)); user.put("role", rows.getString(2)); user.put("enabled", rows.getInt(3) == 1); users.add(user); } }
            }
        }
        ObjectNode response = json.createObjectNode(); response.set("users", users); audit.record(exchange, identity, "TENANT_USERS_LIST", "tenant", identity.tenantId(), true, "users=" + users.size()); send(exchange, 200, response);
    }

    private void createUser(HttpExchange exchange, BearerAuthenticator.Identity identity) throws Exception {
        JsonNode body = json.readTree(exchange.getRequestBody()); String userId = required(body, "userId"); String role = body.path("role").asText("STUDENT").toUpperCase();
        if (!userId.matches("[A-Za-z0-9._@-]{1,128}")) throw new IllegalArgumentException("Invalid userId");
        if (!role.matches("STUDENT|TEACHER|ADMIN")) throw new IllegalArgumentException("Invalid role");
        synchronized (database) { try (var statement = database.connection().prepareStatement("INSERT INTO tenant_users(id, tenant_id, role, enabled) VALUES (?, ?, ?, 1) ON CONFLICT(id, tenant_id) DO UPDATE SET role=excluded.role, enabled=1")) { statement.setString(1, userId); statement.setString(2, identity.tenantId()); statement.setString(3, role); statement.executeUpdate(); } }
        audit.record(exchange, identity, "TENANT_USER_UPSERT", "user", userId, true, "role=" + role);
        ObjectNode response = json.createObjectNode(); response.put("userId", userId); response.put("role", role); response.put("enabled", true); send(exchange, 200, response);
    }

    private void disableUser(HttpExchange exchange, BearerAuthenticator.Identity identity, String userId) throws Exception {
        if (userId.isBlank()) throw new IllegalArgumentException("User ID is required"); if (identity.userId().equals(userId)) throw new IllegalArgumentException("The current admin cannot disable itself");
        synchronized (database) {
            try (var user = database.connection().prepareStatement("UPDATE tenant_users SET enabled=0 WHERE tenant_id=? AND id=?"); var tokens = database.connection().prepareStatement("UPDATE api_tokens SET enabled=0 WHERE tenant_id=? AND user_id=?")) { user.setString(1, identity.tenantId()); user.setString(2, userId); user.executeUpdate(); tokens.setString(1, identity.tenantId()); tokens.setString(2, userId); tokens.executeUpdate(); }
        }
        audit.record(exchange, identity, "TENANT_USER_DISABLED", "user", userId, true, "tokens revoked"); send(exchange, 204, json.createObjectNode());
    }

    private void issueToken(HttpExchange exchange, BearerAuthenticator.Identity identity) throws Exception {
        JsonNode body = json.readTree(exchange.getRequestBody()); String userId = required(body, "userId"); String expiresAt = body.path("expiresAt").asText(Instant.now().plus(24, ChronoUnit.HOURS).toString());
        Instant expiry; try { expiry = Instant.parse(expiresAt); } catch (Exception e) { throw new IllegalArgumentException("expiresAt must be ISO-8601"); }
        if (expiry.isBefore(Instant.now()) || expiry.isAfter(Instant.now().plus(30, ChronoUnit.DAYS))) throw new IllegalArgumentException("Token expiry must be within the next 30 days");
        String tokenId = UUID.randomUUID().toString(), raw = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
        synchronized (database) {
            try (var statement = database.connection().prepareStatement("INSERT INTO api_tokens(token_id, token_hash, tenant_id, user_id, expires_at, created_by) SELECT ?, ?, ?, id, ?, ? FROM tenant_users WHERE tenant_id=? AND id=? AND enabled=1")) { statement.setString(1, tokenId); statement.setString(2, ServerDatabase.hash(raw)); statement.setString(3, identity.tenantId()); statement.setString(4, expiry.toString()); statement.setString(5, identity.userId()); statement.setString(6, identity.tenantId()); statement.setString(7, userId); if (statement.executeUpdate() != 1) throw new IllegalArgumentException("Enabled tenant user not found"); }
        }
        audit.record(exchange, identity, "TOKEN_ISSUED", "token", tokenId, true, "userId=" + userId + " expiresAt=" + expiry);
        ObjectNode response = json.createObjectNode(); response.put("tokenId", tokenId); response.put("userId", userId); response.put("expiresAt", expiry.toString()); response.put("accessToken", raw); send(exchange, 201, response);
    }

    private void revokeToken(HttpExchange exchange, BearerAuthenticator.Identity identity, String tokenId) throws Exception {
        if (tokenId.isBlank()) throw new IllegalArgumentException("Token ID is required");
        synchronized (database) { try (var statement = database.connection().prepareStatement("UPDATE api_tokens SET enabled=0 WHERE tenant_id=? AND token_id=?")) { statement.setString(1, identity.tenantId()); statement.setString(2, tokenId); if (statement.executeUpdate() == 0) { send(exchange, 404, error("Token not found")); return; } } }
        audit.record(exchange, identity, "TOKEN_REVOKED", "token", tokenId, true, ""); send(exchange, 204, json.createObjectNode());
    }

    private static void requireAdmin(BearerAuthenticator.Identity identity) { if (!"ADMIN".equals(identity.role())) throw new SecurityException("Tenant admin role required"); }
    private static String required(JsonNode body, String field) { String value = body == null ? "" : body.path(field).asText(); if (value.isBlank()) throw new IllegalArgumentException(field + " is required"); return value; }
    private static byte[] randomBytes(int size) { byte[] bytes = new byte[size]; new SecureRandom().nextBytes(bytes); return bytes; }
    private ObjectNode error(String message) { ObjectNode node = json.createObjectNode(); node.put("error", message == null ? "Request failed" : message); return node; }
    private void send(HttpExchange exchange, int status, ObjectNode body) throws IOException { byte[] bytes = json.writeValueAsBytes(body); exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length); if (status != 204) try (var out = exchange.getResponseBody()) { out.write(bytes); } else exchange.close(); }
}
