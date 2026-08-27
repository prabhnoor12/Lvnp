package com.learnvlc.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.util.HexFormat;

/** Tenant-scoped course media object storage backed by the local filesystem. */
public final class MediaHandler implements HttpHandler {
    private final ServerDatabase database;
    private final BearerAuthenticator authenticator;
    private final AuditService audit;
    private final Path root;
    private final long maxBytes;
    private final ObjectMapper json = new ObjectMapper();

    public MediaHandler(ServerDatabase database, Path root, long maxBytes, AuditService audit) throws IOException {
        this.database = database; this.authenticator = new BearerAuthenticator(database); this.audit = audit;
        this.root = root.toAbsolutePath().normalize(); this.maxBytes = maxBytes; Files.createDirectories(this.root);
    }

    @Override public void handle(HttpExchange exchange) throws IOException {
        BearerAuthenticator.Identity identity = null;
        try {
            var resolved = authenticator.authenticate(exchange);
            if (resolved.isEmpty()) { audit.record(exchange, null, "MEDIA_AUTH_FAILURE", "media", null, false, "invalid bearer token"); sendJson(exchange, 401, error("Unauthorized")); return; }
            identity = resolved.get();
            String id = mediaId(exchange);
            switch (exchange.getRequestMethod()) {
                case "PUT" -> { requireAuthor(identity); upload(exchange, identity, id); }
                case "GET" -> download(exchange, identity, id);
                case "DELETE" -> { requireAuthor(identity); delete(exchange, identity, id); }
                default -> sendJson(exchange, 405, error("Method not allowed"));
            }
        } catch (IllegalArgumentException e) { audit.record(exchange, identity, "MEDIA_REQUEST_REJECTED", "media", null, false, e.getMessage()); sendJson(exchange, 400, error(e.getMessage())); }
        catch (SecurityException e) { audit.record(exchange, identity, "MEDIA_FORBIDDEN", "media", null, false, e.getMessage()); sendJson(exchange, 403, error(e.getMessage())); }
        catch (SQLException e) { audit.record(exchange, identity, "MEDIA_STORAGE_FAILURE", "media", null, false, "database failure"); sendJson(exchange, 500, error("Storage failure")); }
        catch (Exception e) { audit.record(exchange, identity, "MEDIA_FAILURE", "media", null, false, "unexpected failure"); sendJson(exchange, 500, error("Media operation failed")); }
    }

    private static void requireAuthor(BearerAuthenticator.Identity identity) {
        if (!"ADMIN".equals(identity.role()) && !"TEACHER".equals(identity.role())) throw new SecurityException("Only teachers and admins can manage course media");
    }

    private void upload(HttpExchange exchange, BearerAuthenticator.Identity identity, String id) throws Exception {
        long declared = exchange.getRequestHeaders().getFirst("Content-Length") == null ? -1 : Long.parseLong(exchange.getRequestHeaders().getFirst("Content-Length"));
        if (declared < 0 || declared > maxBytes) throw new IllegalArgumentException("Content-Length must be between 0 and " + maxBytes + " bytes");
        String filename = safeText(exchange.getRequestHeaders().getFirst("X-Media-Filename"), id);
        String contentType = safeText(exchange.getRequestHeaders().getFirst("Content-Type"), "application/octet-stream");
        Path tenantRoot = tenantPath(identity.tenantId()); Files.createDirectories(tenantRoot);
        Path temp = Files.createTempFile(tenantRoot, ".upload-", ".tmp"); long size; String digest;
        try (InputStream input = exchange.getRequestBody(); var output = Files.newOutputStream(temp)) {
            MessageDigest sha = MessageDigest.getInstance("SHA-256"); byte[] buffer = new byte[8192]; size = 0; int read;
            while ((read = input.read(buffer)) != -1) { size += read; if (size > maxBytes) throw new IllegalArgumentException("Media object exceeds the configured size limit"); output.write(buffer, 0, read); sha.update(buffer, 0, read); }
            digest = HexFormat.of().formatHex(sha.digest());
        } catch (Exception e) { Files.deleteIfExists(temp); throw e; }
        Path target = tenantRoot.resolve(id + ".bin").normalize(); if (!target.getParent().equals(tenantRoot)) throw new SecurityException("Invalid media path");
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        String courseId = queryParameter(exchange, "courseId"), lessonId = queryParameter(exchange, "lessonId");
        synchronized (database) {
            try (var statement = database.connection().prepareStatement("INSERT INTO media_objects(id, tenant_id, owner_user_id, course_id, lesson_id, filename, content_type, size_bytes, sha256) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(tenant_id, id) DO UPDATE SET owner_user_id=excluded.owner_user_id, course_id=excluded.course_id, lesson_id=excluded.lesson_id, filename=excluded.filename, content_type=excluded.content_type, size_bytes=excluded.size_bytes, sha256=excluded.sha256, updated_at=CURRENT_TIMESTAMP")) {
                statement.setString(1, id); statement.setString(2, identity.tenantId()); statement.setString(3, identity.userId()); statement.setString(4, courseId); statement.setString(5, lessonId); statement.setString(6, filename); statement.setString(7, contentType); statement.setLong(8, size); statement.setString(9, digest); statement.executeUpdate();
            }
        }
        audit.record(exchange, identity, "MEDIA_UPSERT", "media", id, true, "size=" + size + " sha256=" + digest);
        ObjectNode response = json.createObjectNode(); response.put("id", id); response.put("sizeBytes", size); response.put("sha256", digest); response.put("contentType", contentType); sendJson(exchange, 200, response);
    }

    private void download(HttpExchange exchange, BearerAuthenticator.Identity identity, String id) throws Exception {
        var metadata = metadata(identity.tenantId(), id); if (metadata == null) { sendJson(exchange, 404, error("Media not found")); return; }
        Path file = tenantPath(identity.tenantId()).resolve(id + ".bin").normalize(); if (!file.startsWith(tenantPath(identity.tenantId())) || !Files.isRegularFile(file)) { sendJson(exchange, 404, error("Media not found")); return; }
        exchange.getResponseHeaders().set("Content-Type", metadata.contentType()); exchange.getResponseHeaders().set("Content-Disposition", "inline; filename=\"" + metadata.filename().replace("\"", "") + "\""); exchange.getResponseHeaders().set("X-Media-SHA256", metadata.sha256()); exchange.sendResponseHeaders(200, Files.size(file)); try (var output = exchange.getResponseBody(); var input = Files.newInputStream(file)) { input.transferTo(output); }
        audit.record(exchange, identity, "MEDIA_DOWNLOAD", "media", id, true, "size=" + metadata.sizeBytes());
    }

    private void delete(HttpExchange exchange, BearerAuthenticator.Identity identity, String id) throws Exception {
        Path file = tenantPath(identity.tenantId()).resolve(id + ".bin").normalize(); boolean existed = Files.deleteIfExists(file);
        synchronized (database) { try (var statement = database.connection().prepareStatement("DELETE FROM media_objects WHERE tenant_id=? AND id=?")) { statement.setString(1, identity.tenantId()); statement.setString(2, id); statement.executeUpdate(); } }
        audit.record(exchange, identity, "MEDIA_DELETE", "media", id, existed, existed ? "deleted" : "not found");
        sendJson(exchange, existed ? 204 : 404, error(existed ? "" : "Media not found"));
    }

    private record Metadata(String filename, String contentType, long sizeBytes, String sha256) {}
    private Metadata metadata(String tenantId, String id) throws SQLException { synchronized (database) { try (var statement = database.connection().prepareStatement("SELECT filename, content_type, size_bytes, sha256 FROM media_objects WHERE tenant_id=? AND id=?")) { statement.setString(1, tenantId); statement.setString(2, id); try (var rows = statement.executeQuery()) { return rows.next() ? new Metadata(rows.getString(1), rows.getString(2), rows.getLong(3), rows.getString(4)) : null; } } } }
    private Path tenantPath(String tenantId) { return root.resolve(tenantId.replaceAll("[^A-Za-z0-9_-]", "_")).normalize(); }
    private static String mediaId(HttpExchange exchange) { String[] parts = exchange.getRequestURI().getPath().split("/"); if (parts.length != 4 || parts[3].isBlank() || !parts[3].matches("[A-Za-z0-9._-]{1,128}")) throw new IllegalArgumentException("Invalid media ID"); return parts[3]; }
    private static String queryParameter(HttpExchange exchange, String name) { String query = exchange.getRequestURI().getRawQuery(); if (query == null) return null; for (String item : query.split("&")) { String[] p = item.split("=", 2); if (p.length == 2 && p[0].equals(name)) return java.net.URLDecoder.decode(p[1], java.nio.charset.StandardCharsets.UTF_8); } return null; }
    private static String safeText(String value, String fallback) { return value == null || value.isBlank() ? fallback : value.substring(0, Math.min(255, value.length())); }
    private ObjectNode error(String message) { ObjectNode node = json.createObjectNode(); if (message != null && !message.isBlank()) node.put("error", message); return node; }
    private void sendJson(HttpExchange exchange, int status, ObjectNode body) throws IOException { byte[] bytes = json.writeValueAsBytes(body); exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length); if (status != 204) try (var out = exchange.getResponseBody()) { out.write(bytes); } else exchange.close(); }
}
