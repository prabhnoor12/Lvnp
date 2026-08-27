package com.learnvlc.auth;

import com.learnvlc.data.AuthRepository;
import com.learnvlc.auth.PasswordHasher.PasswordHash;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Local authentication provider. Replaceable later by school SSO/API provider. */
public final class AuthService {
    private static final int MAX_FAILURES = 5;
    private static final Duration LOCKOUT = Duration.ofMinutes(15);
    private final AuthRepository repository;
    private final PasswordHasher hasher = new PasswordHasher();

    public AuthService(AuthRepository repository) { this.repository = repository; }

    public boolean hasUsers() throws SQLException { return repository.hasUsers(); }

    public void createInitialAdmin(String username, char[] password) throws SQLException {
        if (hasUsers()) throw new SecurityException("The administrator account has already been created.");
        validateUsername(username); validatePassword(password);
        repository.createUser(username, hasher.hash(password), Role.ADMIN);
    }

    public void createUser(String username, char[] password, Role role) throws SQLException {
        if (role == null) throw new IllegalArgumentException("A role is required.");
        validateUsername(username); validatePassword(password);
        repository.createUser(username, hasher.hash(password), role);
    }

    public Optional<AuthSession> login(String username, char[] password) throws SQLException {
        if (username == null || password == null) return Optional.empty();
        Optional<UserAccount> found = repository.findByUsername(username);
        if (found.isEmpty()) return Optional.empty();
        UserAccount account = found.get();
        if (!account.enabled()) return Optional.empty();
        if (account.lockedUntil() != null && account.lockedUntil().isAfter(Instant.now())) {
            repository.audit(account.id(), "LOGIN_LOCKED", false);
            return Optional.empty();
        }
        boolean valid = hasher.verify(password, new PasswordHash(account.passwordSalt(), account.passwordHash(), account.passwordIterations()));
        if (!valid) {
            int attempts = account.failedAttempts() + 1;
            Instant lockedUntil = attempts >= MAX_FAILURES ? Instant.now().plus(LOCKOUT) : null;
            repository.recordFailedLogin(account.id(), attempts, lockedUntil);
            repository.audit(account.id(), attempts >= MAX_FAILURES ? "LOGIN_LOCKOUT" : "LOGIN_FAILED", false);
            return Optional.empty();
        }
        repository.recordSuccessfulLogin(account.id());
        repository.audit(account.id(), "LOGIN_SUCCESS", true);
        return Optional.of(new AuthSession(account.id(), account.username(), account.roles()));
    }

    private static void validateUsername(String username) {
        if (username == null || !username.matches("[A-Za-z0-9._-]{3,64}"))
            throw new IllegalArgumentException("Username must be 3-64 characters using letters, numbers, dot, underscore, or hyphen.");
    }

    private static void validatePassword(char[] password) {
        if (password == null || password.length < 12) throw new IllegalArgumentException("Password must be at least 12 characters.");
        boolean upper = false, lower = false, digit = false;
        for (char c : password) { upper |= Character.isUpperCase(c); lower |= Character.isLowerCase(c); digit |= Character.isDigit(c); }
        if (!upper || !lower || !digit) throw new IllegalArgumentException("Password must include uppercase, lowercase, and a number.");
    }
}
