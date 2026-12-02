package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import org.jspecify.annotations.Nullable;

/**
 * A secret token a sender puts in a header as plain text. Both sides are compared as their HMAC-SHA256 under a random
 * key of this instance, so the comparison takes the same time whatever the input and a length difference does not end
 * it early.
 */
public final class SecretToken {

    private static final int KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Hmac hmac;
    private final byte[] expected;

    private SecretToken(final Hmac hmac, final byte[] expected) {
        this.hmac = hmac;
        this.expected = expected;
    }

    /**
     * The token a delivery must carry.
     *
     * @param token the token
     * @return the token, safe to share between threads
     * @throws NullPointerException if {@code token} is {@code null}
     * @throws IllegalArgumentException if {@code token} is empty
     */
    public static SecretToken of(final String token) {
        requireNonNull(token, "token");
        if (token.isEmpty()) {
            throw new IllegalArgumentException("token must not be empty");
        }
        final byte[] key = new byte[KEY_BYTES];
        RANDOM.nextBytes(key);
        final Hmac hmac = Hmac.of(key, Hmac.SHA_256);
        return new SecretToken(hmac, hmac.compute(token.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * Checks one delivery.
     *
     * @param header the value of the token header, or {@code null} when it is missing
     * @return {@link Verdict#VALID} only for the token itself, or why the delivery is refused
     */
    public Verdict verify(final @Nullable String header) {
        if (header == null) {
            return Verdict.MISSING_HEADER;
        }
        return MessageDigest.isEqual(expected, hmac.compute(header.getBytes(StandardCharsets.UTF_8)))
                ? Verdict.VALID
                : Verdict.NO_MATCH;
    }
}
