package com.learnvlc.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/** Browser OIDC login for Google Workspace, Microsoft Entra, or another OIDC provider. */
public final class OidcHandler implements HttpHandler {
    private final ServerDatabase database;
    private final AuditService audit;
    private final RateLimiter limiter;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final OidcStateStore stateStore = new OidcStateStore();
    private final java.util.Map<String, OidcConfig> providers;

    public OidcHandler(ServerDatabase database, AuditService audit, RateLimiter limiter) {
        this.database = database; this.audit = audit; this.limiter = limiter;
        this.providers = java.util.Map.of("google", OidcConfig.fromEnvironment("google"), "entra", OidcConfig.fromEnvironment("entra"));
    }

    @Override public void handle(HttpExchange exchange) throws IOException {
        RateLimiter.Decision decision = limiter.check(exchange);
        exchange.getResponseHeaders().set("X-RateLimit-Limit", Integer.toString(limiter.limit())); exchange.getResponseHeaders().set("X-RateLimit-Remaining", Long.toString(decision.remaining()));
        if (!decision.allowed()) { exchange.getResponseHeaders().set("Retry-After", Long.toString(decision.retryAfterSeconds())); audit.record(exchange, null, "RATE_LIMIT_REJECTED", "identity", null, false, "retryAfter=" + decision.retryAfterSeconds()); send(exchange, 429, error("Rate limit exceeded")); return; }
        String[] parts = exchange.getRequestURI().getPath().split("/");
        if (parts.length != 5 || !"GET".equals(exchange.getRequestMethod())) { send(exchange, 404, error("Not found")); return; }
        String provider = parts[3]; String action = parts[4]; OidcConfig config = providers.get(provider);
        try {
            if (config == null || !config.enabled()) { send(exchange, 503, error("OIDC provider is not configured")); return; }
            if ("start".equals(action)) start(exchange, config);
            else if ("callback".equals(action)) callback(exchange, config);
            else send(exchange, 404, error("Not found"));
        } catch (SecurityException e) { audit.record(exchange, null, "OIDC_LOGIN_REJECTED", "identity", provider, false, e.getMessage()); send(exchange, 401, error(e.getMessage())); }
        catch (IllegalArgumentException e) { audit.record(exchange, null, "OIDC_LOGIN_INVALID", "identity", provider, false, e.getMessage()); send(exchange, 400, error(e.getMessage())); }
        catch (Exception e) { audit.record(exchange, null, "OIDC_LOGIN_FAILURE", "identity", provider, false, "provider exchange failed"); send(exchange, 502, error("Identity provider login failed")); }
    }

    private void start(HttpExchange exchange, OidcConfig config) throws Exception {
        String returnTo = parameter(exchange.getRequestURI().getRawQuery(), "returnTo");
        if (returnTo != null && !returnTo.matches("http://127\\.0\\.0\\.1:\\d{1,5}/learn-vlc-oidc-callback")) throw new SecurityException("Invalid desktop callback");
        JsonNode discovery = discovery(config); String nonce = randomToken(24); String state = stateStore.create(config.name(), nonce, returnTo);
        String endpoint = required(discovery, "authorization_endpoint");
        String url = endpoint + "?response_type=code&client_id=" + enc(config.clientId()) + "&redirect_uri=" + enc(config.redirectUri().toString()) + "&scope=" + enc("openid profile email") + "&state=" + enc(state) + "&nonce=" + enc(nonce);
        exchange.getResponseHeaders().set("Location", url); exchange.sendResponseHeaders(302, -1); exchange.close();
    }

    private void callback(HttpExchange exchange, OidcConfig config) throws Exception {
        String query = exchange.getRequestURI().getRawQuery(); String state = parameter(query, "state");
        var saved = stateStore.consume(state).orElseThrow(() -> new SecurityException("Invalid or expired login state"));
        if (!config.name().equals(saved.provider())) throw new SecurityException("Provider state mismatch");
        String error = parameter(query, "error"); if (error != null) throw new SecurityException("Identity provider denied login: " + error);
        String code = parameter(query, "code"); if (code == null || code.isBlank()) throw new IllegalArgumentException("Authorization code is required");
        JsonNode discovery = discovery(config); JsonNode tokens = exchangeCode(config, discovery, code); String idToken = tokens.path("id_token").asText(); if (idToken.isBlank()) throw new SecurityException("Provider did not return an ID token");
        JsonNode claims = verifyIdToken(idToken, discovery, config, saved.nonce());
        String subject = required(claims, "sub"); String userId = config.name() + "-" + ServerDatabase.hash(subject).substring(0, 32); String tenantId = config.tenantId() == null ? "demo-school" : config.tenantId(); String role = provision(tenantId, userId, config.defaultRole());
        String raw = randomToken(32), tokenId = UUID.randomUUID().toString(), expiry = Instant.now().plus(Duration.ofHours(8)).toString();
        synchronized (database) { try (var statement = database.connection().prepareStatement("INSERT INTO api_tokens(token_id, token_hash, tenant_id, user_id, expires_at, created_by) VALUES (?, ?, ?, ?, ?, ? )")) { statement.setString(1, tokenId); statement.setString(2, ServerDatabase.hash(raw)); statement.setString(3, tenantId); statement.setString(4, userId); statement.setString(5, expiry); statement.setString(6, "oidc:" + config.name()); statement.executeUpdate(); } }
        audit.record(exchange, new BearerAuthenticator.Identity(tenantId, userId, role), "OIDC_LOGIN_SUCCESS", "identity", userId, true, "provider=" + config.name());
        ObjectNode response = json.createObjectNode(); response.put("accessToken", raw); response.put("tokenId", tokenId); response.put("expiresAt", expiry); response.put("userId", userId); response.put("tenantId", tenantId); response.put("role", role); response.put("email", claims.path("email").asText(claims.path("preferred_username").asText("")));
        if (saved.returnTo() != null) { String redirect = saved.returnTo() + "?accessToken=" + enc(raw) + "&userId=" + enc(userId) + "&tenantId=" + enc(tenantId) + "&role=" + enc(role) + "&email=" + enc(response.path("email").asText("")) + "&expiresAt=" + enc(expiry); exchange.getResponseHeaders().set("Location", redirect); exchange.sendResponseHeaders(302, -1); exchange.close(); }
        else send(exchange, 200, response);
    }

    private String provision(String tenantId, String userId, String defaultRole) throws Exception {
        synchronized (database) {
            try (var tenant = database.connection().prepareStatement("INSERT OR IGNORE INTO tenants(id, name) VALUES (?, ?)"); var user = database.connection().prepareStatement("INSERT INTO tenant_users(id, tenant_id, role, enabled) VALUES (?, ?, ?, 1) ON CONFLICT(id, tenant_id) DO UPDATE SET enabled=1")) {
                tenant.setString(1, tenantId); tenant.setString(2, tenantId); tenant.executeUpdate(); user.setString(1, userId); user.setString(2, tenantId); user.setString(3, defaultRole); user.executeUpdate();
            }
            try (var statement = database.connection().prepareStatement("SELECT role FROM tenant_users WHERE tenant_id=? AND id=?")) { statement.setString(1, tenantId); statement.setString(2, userId); try (var rows = statement.executeQuery()) { if (!rows.next()) throw new SecurityException("Could not provision user"); return rows.getString(1); } }
        }
    }

    private JsonNode discovery(OidcConfig config) throws Exception { HttpRequest request = HttpRequest.newBuilder(URI.create(config.issuer().toString().replaceAll("/$", "") + "/.well-known/openid-configuration")).timeout(Duration.ofSeconds(10)).GET().build(); return json.readTree(http.send(request, HttpResponse.BodyHandlers.ofString()).body()); }
    private JsonNode exchangeCode(OidcConfig config, JsonNode discovery, String code) throws Exception { String form = "grant_type=authorization_code&code=" + enc(code) + "&client_id=" + enc(config.clientId()) + "&redirect_uri=" + enc(config.redirectUri().toString()) + (config.clientSecret() == null ? "" : "&client_secret=" + enc(config.clientSecret())); HttpRequest request = HttpRequest.newBuilder(URI.create(required(discovery, "token_endpoint"))).header("Content-Type", "application/x-www-form-urlencoded").timeout(Duration.ofSeconds(15)).POST(HttpRequest.BodyPublishers.ofString(form)).build(); var response = http.send(request, HttpResponse.BodyHandlers.ofString()); if (response.statusCode() < 200 || response.statusCode() >= 300) throw new SecurityException("Token exchange rejected"); return json.readTree(response.body()); }
    private JsonNode verifyIdToken(String token, JsonNode discovery, OidcConfig config, String nonce) throws Exception {
        String[] parts = token.split("\\."); if (parts.length != 3) throw new SecurityException("Malformed ID token"); JsonNode header = json.readTree(decode(parts[0])); JsonNode claims = json.readTree(decode(parts[1])); if (!"RS256".equals(header.path("alg").asText())) throw new SecurityException("Unsupported ID token algorithm");
        String issuer = required(claims, "iss"); if (!config.issuer().toString().replaceAll("/$", "").equals(issuer.replaceAll("/$", ""))) throw new SecurityException("ID token issuer mismatch"); if (!audienceContains(claims.path("aud"), config.clientId())) throw new SecurityException("ID token audience mismatch"); if (!nonce.equals(claims.path("nonce").asText())) throw new SecurityException("ID token nonce mismatch"); if (claims.path("exp").asLong(0) <= Instant.now().getEpochSecond()) throw new SecurityException("ID token expired");
        JsonNode jwks = json.readTree(http.send(HttpRequest.newBuilder(URI.create(required(discovery, "jwks_uri"))).timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString()).body()); JsonNode key = null; for (JsonNode candidate : jwks.path("keys")) if (candidate.path("kid").asText().equals(header.path("kid").asText())) { key = candidate; break; } if (key == null) throw new SecurityException("Signing key not found");
        KeyFactory factory = KeyFactory.getInstance("RSA"); PublicKey publicKey = factory.generatePublic(new RSAPublicKeySpec(new BigInteger(1, Base64.getUrlDecoder().decode(key.path("n").asText())), new BigInteger(1, Base64.getUrlDecoder().decode(key.path("e").asText())))); Signature signature = Signature.getInstance("SHA256withRSA"); signature.initVerify(publicKey); signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII)); if (!signature.verify(Base64.getUrlDecoder().decode(parts[2]))) throw new SecurityException("Invalid ID token signature"); return claims;
    }

    private static boolean audienceContains(JsonNode audience, String expected) { if (audience.isArray()) { for (JsonNode value : audience) if (expected.equals(value.asText())) return true; return false; } return expected.equals(audience.asText()); }
    private static String randomToken(int bytes) { byte[] value = new byte[bytes]; new java.security.SecureRandom().nextBytes(value); return Base64.getUrlEncoder().withoutPadding().encodeToString(value); }
    private static String required(JsonNode node, String field) { String value = node.path(field).asText(); if (value.isBlank()) throw new IllegalArgumentException(field + " is missing"); return value; }
    private static String decode(String value) { return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8); }
    private static String enc(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
    private static String parameter(String query, String name) { if (query == null) return null; for (String item : query.split("&")) { String[] p = item.split("=", 2); if (p.length == 2 && p[0].equals(name)) return java.net.URLDecoder.decode(p[1], StandardCharsets.UTF_8); } return null; }
    private ObjectNode error(String message) { ObjectNode node = json.createObjectNode(); node.put("error", message); return node; }
    private void send(HttpExchange exchange, int status, JsonNode body) throws IOException { byte[] bytes = json.writeValueAsBytes(body); exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(status, bytes.length); try (var output = exchange.getResponseBody()) { output.write(bytes); } }
}
