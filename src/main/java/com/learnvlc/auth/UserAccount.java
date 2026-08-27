package com.learnvlc.auth;

import java.time.Instant;
import java.util.Set;

public record UserAccount(
        String id,
        String username,
        String passwordSalt,
        String passwordHash,
        int passwordIterations,
        boolean enabled,
        int failedAttempts,
        Instant lockedUntil,
        Set<Role> roles) { }
