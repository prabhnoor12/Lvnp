package com.learnvlc.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordHasherTest {
    @Test
    void hashesUseDifferentSaltsAndVerifyOnlyTheOriginalSecret() {
        PasswordHasher hasher = new PasswordHasher();
        char[] password = "CorrectHorseBattery9".toCharArray();
        PasswordHasher.PasswordHash first = hasher.hash(password);
        PasswordHasher.PasswordHash second = hasher.hash(password);

        assertNotEquals(first.salt(), second.salt());
        assertTrue(hasher.verify(password, first));
        assertFalse(hasher.verify("WrongPassword9".toCharArray(), first));
        assertEquals(PasswordHasher.ITERATIONS, first.iterations());
    }
}
