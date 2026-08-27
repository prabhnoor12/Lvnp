package com.learnvlc.auth;

import javafx.stage.Stage;
import java.awt.Desktop;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Native-app bridge: opens hosted OIDC in the system browser and receives a loopback result. */
public final class OidcDesktopLogin {
    private OidcDesktopLogin() { }

    public static Optional<AuthSession> login(Stage owner, String provider, String hostedEndpoint) throws Exception {
        if (hostedEndpoint == null || hostedEndpoint.isBlank()) throw new IllegalArgumentException("LEARN_VLC_SYNC_ENDPOINT must point to the hosted Learn VLC service.");
        if (!Desktop.isDesktopSupported()) throw new IllegalStateException("This environment cannot open a system browser.");
        HttpServer callback = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        CompletableFuture<Map<String, String>> result = new CompletableFuture<>();
        callback.createContext("/learn-vlc-oidc-callback", exchange -> handleCallback(exchange, result));
        callback.start();
        try {
            String returnTo = "http://127.0.0.1:" + callback.getAddress().getPort() + "/learn-vlc-oidc-callback";
            URI start = URI.create(trimTrailingSlash(hostedEndpoint) + "/v1/auth/" + provider + "/start?returnTo=" + URLEncoder.encode(returnTo, StandardCharsets.UTF_8));
            Desktop.getDesktop().browse(start);
            Map<String, String> values = result.get(5, TimeUnit.MINUTES);
            if (values.containsKey("error")) throw new SecurityException(values.get("error"));
            String accessToken = required(values, "accessToken"); String userId = required(values, "userId"); String username = values.getOrDefault("email", userId);
            Role role = Role.valueOf(values.getOrDefault("role", "STUDENT"));
            return Optional.of(new AuthSession(userId, username, Set.of(role), accessToken));
        } finally { callback.stop(0); }
    }

    private static void handleCallback(HttpExchange exchange, CompletableFuture<Map<String, String>> result) throws java.io.IOException {
        Map<String, String> values = parse(exchange.getRequestURI().getRawQuery()); result.complete(values);
        byte[] body = "<html><body><h2>Learn VLC sign-in complete</h2><p>You can return to the Learn VLC application.</p></body></html>".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8"); exchange.sendResponseHeaders(200, body.length); try (var output = exchange.getResponseBody()) { output.write(body); }
    }

    private static Map<String, String> parse(String query) { java.util.Map<String, String> values = new java.util.HashMap<>(); if (query == null) return values; for (String item : query.split("&")) { String[] pair = item.split("=", 2); if (pair.length == 2) values.put(pair[0], URLDecoder.decode(pair[1], StandardCharsets.UTF_8)); } return values; }
    private static String required(Map<String, String> values, String name) { String value = values.get(name); if (value == null || value.isBlank()) throw new SecurityException("OIDC callback did not return " + name); return value; }
    private static String trimTrailingSlash(String value) { return value.replaceAll("/$", ""); }
}
