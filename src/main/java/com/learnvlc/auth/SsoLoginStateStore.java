package com.learnvlc.auth;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Single-use state storage for authorization-code SSO flows. */
public final class SsoLoginStateStore {
    private static final Duration MAX_AGE = Duration.ofMinutes(5);
    private final SecureRandom random = new SecureRandom();
    private final Map<String, PendingState> pending = new ConcurrentHashMap<>();

    public String issue(URI redirectUri) {
        if (redirectUri == null || !"https".equalsIgnoreCase(redirectUri.getScheme())) {
            throw new IllegalArgumentException("SSO redirect URI must use HTTPS");
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        pending.put(state, new PendingState(redirectUri, Instant.now()));
        return state;
    }

    public boolean consume(String state, URI redirectUri) {
        if (state == null || state.isBlank() || redirectUri == null) return false;
        PendingState expected = pending.get(state);
        if (expected == null || !expected.redirectUri().equals(redirectUri)) return false;
        if (Duration.between(expected.issuedAt(), Instant.now()).compareTo(MAX_AGE) > 0) {
            pending.remove(state, expected);
            return false;
        }
        return pending.remove(state, expected);
    }

    private record PendingState(URI redirectUri, Instant issuedAt) { }
}
