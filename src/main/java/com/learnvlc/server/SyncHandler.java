package com.learnvlc.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Base64;

/** Implements the documented push/pull sync contract with tenant isolation. */
public final class SyncHandler implements HttpHandler {
    private final ServerDatabase database;
    private final BearerAuthenticator authenticator;
    private final RateLimiter rateLimiter;
    private final AuditService audit;
    private final ObjectMapper json = new ObjectMapper();

    public SyncHandler(ServerDatabase database, RateLimiter rateLimiter, AuditService audit) {
        this.database = database; this.authenticator = new BearerAuthenticator(database); this.rateLimiter = rateLimiter; this.audit = audit;
    }

    @Override public void handle(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        try {
            RateLimiter.Decision decision = rateLimiter.check(exchange);
            exchange.getResponseHeaders().set("X-RateLimit-Limit", Integer.toString(rateLimiter.limit()));
            exchange.getResponseHeaders().set("X-RateLimit-Remaining", Long.toString(decision.remaining()));
            if (!decision.allowed()) {
                exchange.getResponseHeaders().set("Retry-After", Long.toString(decision.retryAfterSeconds()));
                audit.record(exchange, null, "RATE_LIMIT_REJECTED", "http", exchange.getRequestURI().getPath(), false, "retryAfter=" + decision.retryAfterSeconds());
                send(exchange, 429, error("Rate limit exceeded")); return;
            }
            var identity = authenticator.authenticate(exchange);
            if (identity.isEmpty()) { audit.record(exchange, null, "SYNC_AUTH_FAILURE", "http", exchange.getRequestURI().getPath(), false, "invalid bearer token"); send(exchange, 401, error("Unauthorized")); return; }
            String path = exchange.getRequestURI().getPath();
            if ("/v1/sync/push".equals(path) && "POST".equals(exchange.getRequestMethod())) push(exchange, identity.get());
            else if ("/v1/sync/pull".equals(path) && "GET".equals(exchange.getRequestMethod())) pull(exchange, identity.get());
            else send(exchange, 404, error("Not found"));
        } catch (SecurityException e) { send(exchange, 403, error(e.getMessage())); }
        catch (IllegalArgumentException e) { send(exchange, 400, error(e.getMessage())); }
        catch (SQLException e) { send(exchange, 500, error("Storage failure")); }
        catch (Exception e) { send(exchange, 400, error("Invalid request")); }
    }

    private void push(HttpExchange exchange, BearerAuthenticator.Identity identity) throws Exception {
        JsonNode root = json.readTree(exchange.getRequestBody());
        if (!root.isObject() || !root.path("changes").isArray()) throw new IllegalArgumentException("changes must be an array");
        ArrayNode acknowledged = json.createArrayNode();
        database.connection().setAutoCommit(false);
        try (var insert = database.connection().prepareStatement("INSERT OR IGNORE INTO sync_changes(change_id, tenant_id, user_id, entity_type, entity_id, operation, payload, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            for (JsonNode change : root.path("changes")) {
                String id = required(change, "id"), userId = required(change, "userId");
                if (!identity.userId().equals(userId)) throw new SecurityException("Change user does not match token");
                String operation = required(change, "operation");
                if (!"UPSERT".equals(operation) && !"DELETE".equals(operation)) throw new IllegalArgumentException("Invalid operation");
                insert.setString(1, id); insert.setString(2, identity.tenantId()); insert.setString(3, identity.userId());
                insert.setString(4, required(change, "entityType")); insert.setString(5, required(change, "entityId")); insert.setString(6, operation);
                insert.setString(7, change.path("payload").asText("")); insert.setString(8, instant(change.path("createdAt").asText())); insert.executeUpdate();
                acknowledged.add(id);
            }
            database.connection().commit();
        } catch (Exception e) { database.connection().rollback(); throw e; }
        finally { database.connection().setAutoCommit(true); }
        ObjectNode response = json.createObjectNode(); response.set("acknowledgedIds", acknowledged); audit.record(exchange, identity, "SYNC_PUSH", "sync", null, true, "changes=" + acknowledged.size()); send(exchange, 200, response);
    }

    private void pull(HttpExchange exchange, BearerAuthenticator.Identity identity) throws Exception {
        var query = java.net.URLDecoder.decode(exchange.getRequestURI().getRawQuery() == null ? "" : exchange.getRequestURI().getRawQuery(), StandardCharsets.UTF_8);
        String cursor = parameter(query, "cursor"); int limit = Math.max(1, Math.min(500, parseInt(parameter(query, "limit"), 100)));
        long after = decodeCursor(cursor);
        ArrayNode changes = json.createArrayNode(); long next = after;
        try (var statement = database.connection().prepareStatement("SELECT rowid, change_id, user_id, entity_type, entity_id, operation, payload, created_at FROM sync_changes WHERE tenant_id=? AND user_id=? AND rowid>? ORDER BY rowid LIMIT ?")) {
            statement.setString(1, identity.tenantId()); statement.setString(2, identity.userId()); statement.setLong(3, after); statement.setInt(4, limit);
            try (var rows = statement.executeQuery()) { while (rows.next()) { next = rows.getLong(1); ObjectNode node = json.createObjectNode(); node.put("id", rows.getString(2)); node.put("userId", rows.getString(3)); node.put("entityType", rows.getString(4)); node.put("entityId", rows.getString(5)); node.put("operation", rows.getString(6)); node.put("payload", rows.getString(7)); node.put("createdAt", rows.getString(8)); changes.add(node); } }
        }
        ObjectNode response = json.createObjectNode(); response.set("changes", changes); response.put("nextCursor", encodeCursor(next)); audit.record(exchange, identity, "SYNC_PULL", "sync", null, true, "changes=" + changes.size()); send(exchange, 200, response);
    }

    private static String required(JsonNode node, String name) { String value = node.path(name).asText(); if (value.isBlank()) throw new IllegalArgumentException(name + " is required"); return value; }
    private static String instant(String value) { try { return value == null || value.isBlank() ? Instant.now().toString() : Instant.parse(value).toString(); } catch (Exception e) { throw new IllegalArgumentException("createdAt must be an ISO-8601 instant"); } }
    private static String parameter(String query, String name) { for (String item : query.split("&")) { String[] pair = item.split("=", 2); if (pair.length == 2 && pair[0].equals(name)) return pair[1]; } return null; }
    private static int parseInt(String value, int fallback) { try { return Integer.parseInt(value); } catch (Exception e) { return fallback; } }
    private static long decodeCursor(String cursor) { if (cursor == null || cursor.isBlank()) return 0; try { return Long.parseLong(new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8)); } catch (Exception e) { throw new IllegalArgumentException("Invalid cursor"); } }
    private static String encodeCursor(long value) { return Base64.getUrlEncoder().withoutPadding().encodeToString(Long.toString(value).getBytes(StandardCharsets.UTF_8)); }
    private ObjectNode error(String message) { ObjectNode node = json.createObjectNode(); node.put("error", message == null ? "Request failed" : message); return node; }
    private void send(HttpExchange exchange, int status, JsonNode body) throws IOException { byte[] bytes = json.writeValueAsBytes(body); exchange.sendResponseHeaders(status, bytes.length); try (var out = exchange.getResponseBody()) { out.write(bytes); } }
}
