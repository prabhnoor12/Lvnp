package com.learnvlc.auth;

import java.net.URI;

/** Runtime sync endpoints supplied by school deployment configuration. */
public record SyncConfiguration(URI pushEndpoint, URI pullEndpoint, String accessToken) {
    public SyncConfiguration {
        if (pushEndpoint == null || pullEndpoint == null) throw new IllegalArgumentException("Sync endpoints are required");
        if (!"https".equalsIgnoreCase(pushEndpoint.getScheme()) || !"https".equalsIgnoreCase(pullEndpoint.getScheme())) {
            throw new IllegalArgumentException("Sync endpoints must use HTTPS");
        }
        if (accessToken == null || accessToken.isBlank()) throw new IllegalArgumentException("Sync access token is required");
    }

    public static SyncConfiguration fromRuntime(String endpoint, String token) {
        if (endpoint == null || endpoint.isBlank() || token == null || token.isBlank()) return null;
        URI base = URI.create(endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint);
        return new SyncConfiguration(URI.create(base + "/v1/sync/push"), URI.create(base + "/v1/sync/pull"), token);
    }
}
