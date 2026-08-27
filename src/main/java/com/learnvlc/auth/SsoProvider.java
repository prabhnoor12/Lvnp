package com.learnvlc.auth;

import java.util.Optional;

/** Provider boundary for OIDC, SAML, or a school-hosted identity adapter. */
public interface SsoProvider {
    String providerName();
    Optional<SsoIdentity> authenticate(SsoLoginRequest request) throws Exception;

    record SsoLoginRequest(String authorizationCode, String redirectUri, String state) {
        public SsoLoginRequest {
            if (authorizationCode == null || authorizationCode.isBlank()) throw new IllegalArgumentException("Authorization code is required");
            if (redirectUri == null || redirectUri.isBlank()) throw new IllegalArgumentException("Redirect URI is required");
            if (state == null || state.isBlank()) throw new IllegalArgumentException("SSO state is required");
        }
    }
}
