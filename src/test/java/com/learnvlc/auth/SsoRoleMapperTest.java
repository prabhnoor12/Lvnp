package com.learnvlc.auth;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SsoRoleMapperTest {
    @Test void mapsDirectoryGroupsAndDefaultsToStudent() {
        var mapper = new SsoRoleMapper(Map.of(Role.TEACHER, Set.of("Faculty"), Role.ADMIN, Set.of("IT-Admins")));
        assertEquals(Set.of(Role.TEACHER), mapper.rolesFor(Set.of("faculty")));
        assertEquals(Set.of(Role.STUDENT), mapper.rolesFor(Set.of("Year 9")));
    }

    @Test void requiresSecureSsoEndpoints() {
        assertThrows(IllegalArgumentException.class, () -> new SsoConfiguration(
                "school", java.net.URI.create("http://issuer"), "client", java.net.URI.create("https://app/callback"), null));
    }

    @Test void requiresTenantAndStateForFederatedLogin() {
        assertThrows(IllegalArgumentException.class, () -> new SsoIdentity("school", "subject", "student@school", "Student", "", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new SsoProvider.SsoLoginRequest("code", "https://app/callback", ""));
    }

    @Test void ssoStateIsSingleUseAndBoundToRedirect() {
        var store = new SsoLoginStateStore();
        var redirect = java.net.URI.create("https://app.example/callback");
        String state = store.issue(redirect);
        assertThrows(IllegalArgumentException.class, () -> store.issue(java.net.URI.create("http://app.example/callback")));
        assertFalse(store.consume(state, java.net.URI.create("https://other.example/callback")));
        assertTrue(store.consume(state, redirect));
        assertFalse(store.consume(state, redirect));
    }
}
