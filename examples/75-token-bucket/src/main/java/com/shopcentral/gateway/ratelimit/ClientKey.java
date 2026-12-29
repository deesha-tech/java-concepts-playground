package com.shopcentral.gateway.ratelimit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Who is asking, for the rate limit: the shopper's session cookie when the request has one, the client's address
 * otherwise. The key holds a hash of the cookie, never the cookie itself: a Redis key is readable by anyone who can
 * list keys, and the cookie is the session.
 */
public final class ClientKey {

    private ClientKey() {
    }

    public static String of(String sessionCookie, String remoteAddress) {
        if (sessionCookie != null && !sessionCookie.isBlank()) {
            return "session:" + sha256(sessionCookie);
        }
        return "address:" + remoteAddress;
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
