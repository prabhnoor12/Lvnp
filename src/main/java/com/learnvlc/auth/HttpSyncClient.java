package com.learnvlc.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.learnvlc.model.SyncChange;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** JSON/HTTP adapter for a hosted Learn VLC sync API. */
public final class HttpSyncClient implements SyncClient {
    private final HttpClient http;
    private final ObjectMapper json;
    private final URI pushEndpoint;
    private final URI pullEndpoint;
    private final Supplier<String> accessToken;

    public HttpSyncClient(URI pushEndpoint, URI pullEndpoint, Supplier<String> accessToken) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), new ObjectMapper(), pushEndpoint, pullEndpoint, accessToken);
    }

    public HttpSyncClient(HttpClient http, ObjectMapper json, URI pushEndpoint, URI pullEndpoint, Supplier<String> accessToken) {
        if (pushEndpoint == null || pullEndpoint == null
                || !"https".equalsIgnoreCase(pushEndpoint.getScheme())
                || !"https".equalsIgnoreCase(pullEndpoint.getScheme())) {
            throw new IllegalArgumentException("Sync endpoints must use HTTPS");
        }
        this.http = http; this.json = json; this.pushEndpoint = pushEndpoint; this.pullEndpoint = pullEndpoint; this.accessToken = accessToken;
    }

    @Override public SyncPushResult push(List<SyncChange> changes) throws Exception {
        ObjectNode root = json.createObjectNode();
        ArrayNode array = root.putArray("changes");
        for (SyncChange change : changes) array.add(changeNode(change));
        JsonNode response = send(pushEndpoint, root);
        List<String> acknowledged = new ArrayList<>();
        response.path("acknowledgedIds").forEach(node -> acknowledged.add(node.asText()));
        return new SyncPushResult(acknowledged);
    }

    @Override public SyncPullResult pull(String cursor, int limit) throws Exception {
        String separator = pullEndpoint.toString().contains("?") ? "&" : "?";
        URI target = URI.create(pullEndpoint + separator + "limit=" + Math.max(1, Math.min(limit, 500))
                + (cursor == null || cursor.isBlank() ? "" : "&cursor=" + java.net.URLEncoder.encode(cursor, java.nio.charset.StandardCharsets.UTF_8)));
        JsonNode response = send(target, null);
        List<SyncChange> changes = new ArrayList<>();
        for (JsonNode node : response.path("changes")) {
            changes.add(new SyncChange(node.path("id").asText(), node.path("userId").asText(), node.path("entityType").asText(),
                    node.path("entityId").asText(), node.path("operation").asText(), node.path("payload").asText(),
                    parseInstant(node.path("createdAt").asText()), node.path("attempts").asInt(), node.path("lastError").isNull() ? null : node.path("lastError").asText()));
        }
        return new SyncPullResult(changes, response.path("nextCursor").isMissingNode() ? cursor : response.path("nextCursor").asText());
    }

    private JsonNode send(URI target, JsonNode body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json");
        String token = accessToken == null ? null : accessToken.get();
        if (token == null || token.isBlank()) throw new SecurityException("A sync access token is required");
        request.header("Authorization", "Bearer " + token);
        if (body == null) request.GET();
        else request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300)
            throw new IllegalStateException("Sync service returned HTTP " + response.statusCode());
        return response.body().isBlank() ? json.createObjectNode() : json.readTree(response.body());
    }

    private ObjectNode changeNode(SyncChange change) {
        ObjectNode node = json.createObjectNode();
        node.put("id", change.id()); node.put("userId", change.userId()); node.put("entityType", change.entityType());
        node.put("entityId", change.entityId()); node.put("operation", change.operation()); node.put("payload", change.payload());
        node.put("createdAt", change.createdAt().toString());
        return node;
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) return Instant.EPOCH;
        try { return Instant.parse(value); }
        catch (Exception ignored) { return java.time.LocalDateTime.parse(value.replace(' ', 'T')).toInstant(java.time.ZoneOffset.UTC); }
    }
}
