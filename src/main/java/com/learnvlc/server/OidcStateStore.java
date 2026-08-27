package com.learnvlc.server;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Short-lived, single-use OIDC state and nonce values. */
public final class OidcStateStore {
    public record State(String provider, String nonce, String returnTo, Instant expiresAt) {}
    private final Map<String, State> states = new ConcurrentHashMap<>();

    public String create(String provider, String nonce, String returnTo) {
        String state = UUID.randomUUID().toString(); states.put(state, new State(provider, nonce, returnTo, Instant.now().plusSeconds(300))); return state;
    }

    public Optional<State> consume(String value) {
        if (value == null || value.isBlank()) return Optional.empty();
        State state = states.remove(value); return state == null || state.expiresAt().isBefore(Instant.now()) ? Optional.empty() : Optional.of(state);
    }
}
