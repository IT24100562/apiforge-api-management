package com.apiforge.service;

import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

@Component
public class ApiKeyCryptography {

    private static final String KEY_PREFIX = "afk_";
    private static final int KEY_ID_BYTES = 12;
    private static final int SECRET_BYTES = 32;
    private static final int KEY_ID_LENGTH = 16;
    private static final int SECRET_LENGTH = 43;
    private static final Pattern KEY_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{16}");

    private final SecureRandom secureRandom = new SecureRandom();

    public GeneratedKey generate() {
        byte[] keyIdBytes = new byte[KEY_ID_BYTES];
        byte[] secretBytes = new byte[SECRET_BYTES];
        secureRandom.nextBytes(keyIdBytes);
        secureRandom.nextBytes(secretBytes);

        String keyId = Base64.getUrlEncoder().withoutPadding().encodeToString(keyIdBytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);
        String presentedKey = KEY_PREFIX + keyId + "." + secret;
        return new GeneratedKey(keyId, presentedKey, digest(secretBytes));
    }

    public ParsedKey parse(String presentedKey) {
        if (presentedKey == null || !presentedKey.startsWith(KEY_PREFIX)) {
            throw new IllegalArgumentException("Invalid API key format");
        }

        int separator = presentedKey.indexOf('.', KEY_PREFIX.length());
        if (separator < 0 || presentedKey.indexOf('.', separator + 1) >= 0) {
            throw new IllegalArgumentException("Invalid API key format");
        }

        String keyId = presentedKey.substring(KEY_PREFIX.length(), separator);
        String encodedSecret = presentedKey.substring(separator + 1);
        if (keyId.length() != KEY_ID_LENGTH
                || !KEY_ID_PATTERN.matcher(keyId).matches()
                || encodedSecret.length() != SECRET_LENGTH) {
            throw new IllegalArgumentException("Invalid API key format");
        }

        try {
            byte[] keyIdBytes = Base64.getUrlDecoder().decode(keyId);
            byte[] secretBytes = Base64.getUrlDecoder().decode(encodedSecret);
            if (keyIdBytes.length != KEY_ID_BYTES
                    || secretBytes.length != SECRET_BYTES
                    || !Base64.getUrlEncoder().withoutPadding()
                            .encodeToString(keyIdBytes).equals(keyId)
                    || !Base64.getUrlEncoder().withoutPadding()
                            .encodeToString(secretBytes).equals(encodedSecret)) {
                throw new IllegalArgumentException("Invalid API key format");
            }
            return new ParsedKey(keyId, digest(secretBytes));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid API key format", exception);
        }
    }

    private byte[] digest(byte[] secret) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(secret);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record GeneratedKey(String keyId, String presentedKey, byte[] secretHash) {
        public GeneratedKey {
            secretHash = secretHash.clone();
        }

        @Override
        public byte[] secretHash() {
            return secretHash.clone();
        }

        @Override
        public String toString() {
            return "GeneratedKey[keyId=" + keyId + ", presentedKey=<redacted>]";
        }
    }

    public record ParsedKey(String keyId, byte[] secretHash) {
        public ParsedKey {
            secretHash = secretHash.clone();
        }

        @Override
        public byte[] secretHash() {
            return secretHash.clone();
        }
    }
}
