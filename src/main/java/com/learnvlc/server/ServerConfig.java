package com.learnvlc.server;

import java.nio.file.Path;

/** Runtime configuration for the hosted sync service. */
public record ServerConfig(int port, Path database, String bootstrapToken,
                           String bootstrapTenantId, String bootstrapUserId,
                           Path mediaRoot, long maxMediaBytes, int requestsPerMinute) {
    public static ServerConfig fromEnvironment() {
        int port = integer("LEARN_VLC_SERVER_PORT", 8080);
        String database = value("LEARN_VLC_SERVER_DB", Path.of("server-data", "learn-vlc-server.db").toString());
        String token = System.getenv("LEARN_VLC_BOOTSTRAP_TOKEN");
        String tenant = value("LEARN_VLC_BOOTSTRAP_TENANT", "demo-school");
        String user = value("LEARN_VLC_BOOTSTRAP_USER", "bootstrap-admin");
        long maxMedia = longValue("LEARN_VLC_MAX_MEDIA_BYTES", 524_288_000L);
        int rate = integer("LEARN_VLC_REQUESTS_PER_MINUTE", 120);
        return new ServerConfig(port, Path.of(database), token, tenant, user,
                Path.of(value("LEARN_VLC_MEDIA_ROOT", "server-data/media")), maxMedia, rate);
    }

    private static String value(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static int integer(String name, int fallback) {
        try { return Integer.parseInt(value(name, Integer.toString(fallback))); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static long longValue(String name, long fallback) {
        try { return Long.parseLong(value(name, Long.toString(fallback))); }
        catch (NumberFormatException ignored) { return fallback; }
    }
}
