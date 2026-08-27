package com.learnvlc.server;

import java.net.URI;

/** OIDC provider settings loaded from environment variables. */
public record OidcConfig(String name, URI issuer, String clientId, String clientSecret,
                         URI redirectUri, String tenantId, String defaultRole) {
    public boolean enabled() { return issuer != null && clientId != null && !clientId.isBlank() && redirectUri != null; }

    public static OidcConfig fromEnvironment(String name) {
        String prefix = "LEARN_VLC_" + name.toUpperCase() + "_";
        String issuer = value(prefix + "ISSUER");
        String clientId = value(prefix + "CLIENT_ID");
        String secret = value(prefix + "CLIENT_SECRET");
        String redirect = value(prefix + "REDIRECT_URI");
        if (issuer == null || clientId == null || redirect == null) return new OidcConfig(name, null, clientId, secret, null, null, "STUDENT");
        return new OidcConfig(name, URI.create(issuer), clientId, secret, URI.create(redirect), value(prefix + "TENANT"), role(value(prefix + "DEFAULT_ROLE")));
    }

    private static String value(String key) { String value = System.getenv(key); return value == null || value.isBlank() ? null : value; }
    private static String role(String role) { return role != null && role.matches("STUDENT|TEACHER|ADMIN") ? role : "STUDENT"; }
}
