package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonEmpty;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.internal.Hmac;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.jspecify.annotations.Nullable;

/**
 * A signature header of a prefix and the hexadecimal HMAC-SHA256 of the raw body, such as {@code sha256=<hex>}. The
 * comparison takes the same time whatever the input.
 *
 * <p>It is thread-safe.
 */
public final class HexSignature {

    private static final HexFormat HEX = HexFormat.of();

    private final String prefix;
    private final Hmac hmac;

    private HexSignature(final String prefix, final Hmac hmac) {
        this.prefix = prefix;
        this.hmac = hmac;
    }

    /**
     * The check of deliveries signed with {@code secret}. The array is copied.
     *
     * @param prefix what the header starts with, before the hexadecimal digits
     * @param secret the secret
     * @return the check, safe to share between threads
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code secret} is empty
     */
    public static HexSignature of(final String prefix, final byte[] secret) {
        requireNonNull(prefix, "prefix");
        requireNonEmpty(secret, "secret");
        return new HexSignature(prefix, Hmac.of(secret, Hmac.SHA_256));
    }

    /**
     * Checks one delivery.
     *
     * @param signature the signature header, or {@code null}
     * @param body the raw request body, exactly as received
     * @return {@link Verdict#VALID}, or why the delivery is refused
     * @throws NullPointerException if {@code body} is {@code null}
     */
    public Verdict verify(final @Nullable String signature, final byte[] body) {
        requireNonNull(body, "body");
        if (signature == null) {
            return Verdict.MISSING_HEADER;
        }
        if (!signature.startsWith(prefix)) {
            return Verdict.MALFORMED_HEADER;
        }
        final byte[] provided;
        try {
            provided = HEX.parseHex(signature.substring(prefix.length()));
        } catch (final IllegalArgumentException notHex) {
            return Verdict.MALFORMED_HEADER;
        }
        return MessageDigest.isEqual(hmac.compute(body), provided) ? Verdict.VALID : Verdict.NO_MATCH;
    }

    /**
     * The signature header a sender writes for a delivery: the prefix and the lowercase hexadecimal digits.
     *
     * @param body the request body
     * @return the signature header
     * @throws NullPointerException if {@code body} is {@code null}
     */
    public String sign(final byte[] body) {
        requireNonNull(body, "body");
        return prefix + HEX.formatHex(hmac.compute(body));
    }
}
