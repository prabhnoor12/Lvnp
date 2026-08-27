package com.learnvlc.auth;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** PBKDF2 password hashing with a per-password salt and constant-time verification. */
public final class PasswordHasher {
    public static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;
    private final SecureRandom random = new SecureRandom();

    public PasswordHash hash(char[] password) {
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        return new PasswordHash(encode(salt), encode(derive(password, salt, ITERATIONS)), ITERATIONS);
    }

    public boolean verify(char[] password, PasswordHash expected) {
        byte[] salt = decode(expected.salt());
        byte[] actual = derive(password, salt, expected.iterations());
        return MessageDigest.isEqual(actual, decode(expected.hash()));
    }

    private byte[] derive(char[] password, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, HASH_BITS);
            try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
            finally { spec.clearPassword(); }
        } catch (GeneralSecurityException e) { throw new IllegalStateException("Password hashing is unavailable", e); }
    }

    private static String encode(byte[] value) { return Base64.getEncoder().withoutPadding().encodeToString(value); }
    private static byte[] decode(String value) { return Base64.getDecoder().decode(value); }

    public record PasswordHash(String salt, String hash, int iterations) { }
}
