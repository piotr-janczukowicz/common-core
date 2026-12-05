package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import java.time.Instant;
import java.util.Optional;

/**
 * The quota that a response reports in its limit, remaining and reset headers. Exported only to the modules that build
 * service clients; it is not part of the API.
 *
 * @param limit requests allowed in the window
 * @param remaining requests left in the window
 * @param resetAt when the window resets
 */
public record RateLimitHeaders(int limit, int remaining, Instant resetAt) {

    private static final int ABSENT = -1;

    public RateLimitHeaders {
        requireAtLeast(limit, 0, "limit");
        requireAtLeast(remaining, 0, "remaining");
        requireNonNull(resetAt, "resetAt");
    }

    /**
     * Reads the quota of a response.
     *
     * @param headers response headers
     * @param limitName name of the header with the limit, a whole number
     * @param remainingName name of the header with the requests left, a whole number
     * @param resetName name of the header with the reset time, a Unix time in seconds
     * @return the quota, or empty if one of the three is absent or not a usable number
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Optional<RateLimitHeaders> read(
            final HttpHeaders headers, final String limitName, final String remainingName, final String resetName) {
        requireNonNull(headers, "headers");
        requireNonNull(limitName, "limitName");
        requireNonNull(remainingName, "remainingName");
        requireNonNull(resetName, "resetName");
        final int limit = headers.getInt(limitName).orElse(ABSENT);
        final int remaining = headers.getInt(remainingName).orElse(ABSENT);
        final Optional<Instant> resetAt = headers.getEpochSecond(resetName);
        if (limit < 0 || remaining < 0 || resetAt.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new RateLimitHeaders(limit, remaining, resetAt.get()));
    }

    /**
     * Whether a response reports that no request is left.
     *
     * @param headers response headers
     * @param remainingName name of the header with the requests left
     * @return {@code true} if that header is a whole number equal to zero; {@code false} if it is absent, not a number
     *     or not zero
     * @throws NullPointerException if an argument is {@code null}
     */
    public static boolean isSpent(final HttpHeaders headers, final String remainingName) {
        requireNonNull(headers, "headers");
        requireNonNull(remainingName, "remainingName");
        return headers.getInt(remainingName).orElse(1) == 0;
    }
}
