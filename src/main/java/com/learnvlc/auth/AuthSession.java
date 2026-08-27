package com.learnvlc.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Short-lived in-memory session. Passwords and password hashes never enter this object. */
public final class AuthSession {
    private static final Duration MAX_LIFETIME = Duration.ofHours(8);
    private static final Duration IDLE_TIMEOUT = Duration.ofMinutes(30);

    private final String token = UUID.randomUUID().toString();
    private final String userId;
    private final String username;
    private final Set<Role> roles;
    private final String externalAccessToken;
    private final Instant issuedAt = Instant.now();
    private Instant lastActivity = issuedAt;
    private boolean invalidated;

    public AuthSession(String userId, String username, Set<Role> roles) {
        this(userId, username, roles, null);
    }

    public AuthSession(String userId, String username, Set<Role> roles, String externalAccessToken) {
        this.userId = userId;
        this.username = username;
        this.roles = Set.copyOf(roles);
        this.externalAccessToken = externalAccessToken;
    }

    public synchronized boolean isValid() {
        Instant now = Instant.now();
        return !invalidated && Duration.between(issuedAt, now).compareTo(MAX_LIFETIME) < 0
                && Duration.between(lastActivity, now).compareTo(IDLE_TIMEOUT) < 0;
    }

    public synchronized void touch() {
        if (isValid()) lastActivity = Instant.now();
    }

    public synchronized void invalidate() { invalidated = true; }

    public String token() { return token; }
    public String userId() { return userId; }
    public String username() { return username; }
    public Set<Role> roles() { return roles; }
    public String externalAccessToken() { return externalAccessToken; }
}
