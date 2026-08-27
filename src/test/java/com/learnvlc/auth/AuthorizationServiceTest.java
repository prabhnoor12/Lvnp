package com.learnvlc.auth;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AuthorizationServiceTest {
    @Test
    void studentCannotAuthorOrManageSettings() {
        AuthorizationService authorization = new AuthorizationService();
        authorization.setSession(new AuthSession("student", "student", Set.of(Role.STUDENT)));

        assertTrue(authorization.allowed(Permission.PLAY_LESSONS));
        assertFalse(authorization.allowed(Permission.AUTHOR_COURSES));
        assertFalse(authorization.allowed(Permission.MANAGE_SETTINGS));
        assertThrows(SecurityException.class, () -> authorization.require(Permission.AUTHOR_COURSES));
    }
}
