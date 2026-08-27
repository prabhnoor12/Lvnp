package com.learnvlc.auth;

import java.util.Set;

/** Provider-neutral identity returned by a school SSO adapter. */
public record SsoIdentity(String provider, String subject, String email,
                          String displayName, String tenantId, Set<String> groups) {
    public SsoIdentity {
        if (provider == null || provider.isBlank()) throw new IllegalArgumentException("SSO provider is required");
        if (subject == null || subject.isBlank()) throw new IllegalArgumentException("SSO subject is required");
        if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("SSO tenant is required");
        groups = groups == null ? Set.of() : Set.copyOf(groups);
    }
}
