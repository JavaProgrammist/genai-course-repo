package com.techorda.neuro.module3.ingestion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Content hashes used to detect changed documents and chunks (change detection, not security). */
final class Hashing {

    private Hashing() {
    }

    /** @return the SHA-256 of the UTF-8 bytes of {@code text} as 64 lowercase hex characters */
    static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is required by the Java platform specification.
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
