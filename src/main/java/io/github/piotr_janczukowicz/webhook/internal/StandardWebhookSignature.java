package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNegative;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.jspecify.annotations.Nullable;

/**
 * The Standard Webhooks signature: the sender signs {@code {id}.{timestamp}.{body}} with HMAC-SHA256 under a signing
 * token {@code whsec_<base64 key>} and sends the {@code webhook-id}, {@code webhook-timestamp} (seconds since the
 * epoch) and {@code webhook-signature} headers. The signature header holds one or more space-separated entries; an
 * entry {@code v1,<base64>} matches when it is the HMAC of the delivery, and entries of another version are skipped. A
 * timestamp further than the tolerance from the clock is refused, so a captured delivery cannot be replayed after the
 * tolerance; within it a repeat passes, and only a service that remembers the {@code webhook-id} can tell.
 *
 * <p>It is thread-safe.
 */
public final class StandardWebhookSignature {

    /** The tolerance the Standard Webhooks specification recommends. */
    public static final Duration DEFAULT_TOLERANCE = Duration.ofMinutes(5);

    private static final String TOKEN_PREFIX = "whsec_";
    private static final String VERSION = "v1,";
    private static final char DOT = '.';

    private final Hmac hmac;
    private final Duration tolerance;
    private final Clock clock;

    private StandardWebhookSignature(final Hmac hmac, final Duration tolerance, final Clock clock) {
        this.hmac = hmac;
        this.tolerance = tolerance;
        this.clock = clock;
    }

    /**
     * The check of deliveries signed with {@code signingToken}.
     *
     * @param signingToken the signing token, {@code whsec_} and the base64 of the key
     * @param tolerance how far the timestamp of a delivery may be from the clock, not negative
     * @param clock the clock the timestamp is compared with
     * @return the check, safe to share between threads
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if the token does not start with {@code whsec_}, its key is not base64 or is
     *     empty, or the tolerance is negative
     */
    public static StandardWebhookSignature of(final String signingToken, final Duration tolerance, final Clock clock) {
        requireNonNull(signingToken, "signingToken");
        if (!signingToken.startsWith(TOKEN_PREFIX)) {
            throw new IllegalArgumentException("signingToken must start with " + TOKEN_PREFIX);
        }
        final String encodedKey = signingToken.substring(TOKEN_PREFIX.length());
        if (!isBase64(encodedKey)) {
            throw new IllegalArgumentException("signingToken must hold a base64 key after " + TOKEN_PREFIX);
        }
        final byte[] key = Base64.getDecoder().decode(encodedKey);
        if (key.length == 0) {
            throw new IllegalArgumentException("signingToken must hold a key after " + TOKEN_PREFIX);
        }
        requireNonNegative(tolerance, "tolerance");
        requireNonNull(clock, "clock");
        return new StandardWebhookSignature(Hmac.of(key, Hmac.SHA_256), tolerance, clock);
    }

    /**
     * Checks one delivery.
     *
     * @param id the {@code webhook-id} header, or {@code null}
     * @param timestamp the {@code webhook-timestamp} header, or {@code null}
     * @param signatures the {@code webhook-signature} header, or {@code null}
     * @param body the raw request body, exactly as received
     * @return {@link Verdict#VALID}, or why the delivery is refused
     * @throws NullPointerException if {@code body} is {@code null}
     */
    public Verdict verify(
            final @Nullable String id,
            final @Nullable String timestamp,
            final @Nullable String signatures,
            final byte[] body) {
        requireNonNull(body, "body");
        if (id == null || timestamp == null || signatures == null) {
            return Verdict.MISSING_HEADER;
        }
        final long seconds;
        try {
            seconds = Long.parseLong(timestamp);
        } catch (final NumberFormatException notANumber) {
            return Verdict.MALFORMED_HEADER;
        }
        if (isOutsideTolerance(seconds)) {
            return Verdict.STALE_TIMESTAMP;
        }
        final byte[] expected = signatureOf(id, timestamp, body);
        for (final String entry : signatures.split(" ")) {
            if (entry.startsWith(VERSION) && isEqual(expected, entry.substring(VERSION.length()))) {
                return Verdict.VALID;
            }
        }
        return Verdict.NO_MATCH;
    }

    /**
     * The {@code webhook-signature} header a sender writes for a delivery: {@code v1,<base64>}.
     *
     * @param id the {@code webhook-id} header
     * @param timestamp the {@code webhook-timestamp} header
     * @param body the request body
     * @return the signature header
     * @throws NullPointerException if an argument is {@code null}
     */
    public String sign(final String id, final String timestamp, final byte[] body) {
        requireNonNull(id, "id");
        requireNonNull(timestamp, "timestamp");
        requireNonNull(body, "body");
        return VERSION + Base64.getEncoder().encodeToString(signatureOf(id, timestamp, body));
    }

    private boolean isOutsideTolerance(final long seconds) {
        final Instant now = clock.instant();
        try {
            return Duration.ofSeconds(Math.subtractExact(now.getEpochSecond(), seconds), now.getNano())
                            .abs()
                            .compareTo(tolerance)
                    > 0;
        } catch (final ArithmeticException beyondAnyTolerance) {
            return true;
        }
    }

    private byte[] signatureOf(final String id, final String timestamp, final byte[] body) {
        return hmac.compute((id + DOT + timestamp + DOT).getBytes(StandardCharsets.UTF_8), body);
    }

    private static boolean isBase64(final String encoded) {
        try {
            Base64.getDecoder().decode(encoded);
            return true;
        } catch (final IllegalArgumentException notBase64) {
            return false;
        }
    }

    private static boolean isEqual(final byte[] expected, final String encoded) {
        try {
            return MessageDigest.isEqual(expected, Base64.getDecoder().decode(encoded));
        } catch (final IllegalArgumentException notBase64) {
            return false;
        }
    }
}
