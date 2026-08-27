package com.learnvlc.auth;

import java.net.URI;
import java.util.Set;

/** Validated configuration shared by future school SSO adapters. */
public record SsoConfiguration(String provider, URI issuer, String clientId,
                               URI redirectUri, Set<String> scopes) {
    public SsoConfiguration {
        if (provider == null || provider.isBlank()) throw new IllegalArgumentException("SSO provider is required");
        if (issuer == null || !"https".equalsIgnoreCase(issuer.getScheme())) throw new IllegalArgumentException("SSO issuer must use HTTPS");
        if (clientId == null || clientId.isBlank()) throw new IllegalArgumentException("SSO client ID is required");
        if (redirectUri == null || !"https".equalsIgnoreCase(redirectUri.getScheme())) throw new IllegalArgumentException("SSO redirect URI must use HTTPS");
        scopes = scopes == null || scopes.isEmpty() ? Set.of("openid", "profile", "email") : Set.copyOf(scopes);
    }
}
