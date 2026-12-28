package io.github.piotr_janczukowicz.http.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.internal.Hmac;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;

public final class Digests {

    // Random for each process and never written out: a digest that leaks into a log or an event cannot be matched
    // against guessed credentials by anyone who does not hold this key.
    private static final Hmac PROCESS_HMAC = Hmac.of(newKey(), Hmac.SHA_256);

    private Digests() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * HMAC-SHA-256 of {@code value} encoded as UTF-8, in lowercase hexadecimal, under a random key that is made once
     * for each process. The same text gives the same result for as long as the process lives, and a different one in
     * the next process, so use it for in-memory keys and for identities that may reach a log, and never for anything
     * that is stored or compared across processes. Unlike a plain digest it cannot be matched against guessed
     * credentials offline.
     *
     * @param value text to digest
     * @return 64 hexadecimal characters
     * @throws NullPointerException if {@code value} is {@code null}
     */
    public static String keyedSha256Hex(final String value) {
        return HexFormat.of()
                .formatHex(PROCESS_HMAC.compute(requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8)));
    }

    @SuppressWarnings("java:S2119") // Called once, for the key of the process; there is no later use of the random.
    private static byte[] newKey() {
        final byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }
}
