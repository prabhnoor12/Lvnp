package com.learnvlc.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

/** Entry point for the hosted Learn VLC tenant sync service. */
public final class HostedServer {
    public static void main(String[] args) throws Exception {
        ServerConfig config = ServerConfig.fromEnvironment();
        try (ServerDatabase database = new ServerDatabase(config.database())) {
            database.bootstrap(config.bootstrapToken(), config.bootstrapTenantId(), config.bootstrapUserId());
            HttpServer server = HttpServer.create(new InetSocketAddress(config.port()), 0);
            server.createContext("/health", exchange -> json(exchange, 200, "{\"status\":\"ok\"}"));
            AuditService audit = new AuditService(database);
            RateLimiter rateLimiter = new RateLimiter(config.requestsPerMinute());
            SyncHandler sync = new SyncHandler(database, rateLimiter, audit);
            server.createContext("/v1/sync/push", sync);
            server.createContext("/v1/sync/pull", sync);
            server.createContext("/v1/media", new MediaHandler(database, config.mediaRoot(), config.maxMediaBytes(), audit));
            server.createContext("/v1/admin", new AdminHandler(database, rateLimiter, audit));
            server.createContext("/v1/auth", new OidcHandler(database, audit, rateLimiter));
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
            server.start();
            System.out.printf("Learn VLC hosted backend listening on http://127.0.0.1:%d (media limit %d bytes, %d requests/minute)%n", config.port(), config.maxMediaBytes(), config.requestsPerMinute());
            Thread.currentThread().join();
        }
    }

    private static void json(HttpExchange exchange, int status, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8); exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(status, bytes.length); try (var out = exchange.getResponseBody()) { out.write(bytes); }
    }
}
