package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpResponse;
import java.time.Clock;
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

    private static final String HEADERS_ARGUMENT = "headers";
    private static final int ABSENT = -1;
    private static final int FIRST_SUCCESS = 200;
    private static final int FIRST_ERROR = 400;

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
        requireNonNull(headers, HEADERS_ARGUMENT);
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
     * The name of a quota, read from a response header.
     *
     * @param headers response headers
     * @param header name of the header with the quota name
     * @param unknown the name when the header is absent or blank
     * @return the header value without surrounding whitespace, or {@code unknown}
     * @throws NullPointerException if an argument is {@code null}
     */
    public static String name(final HttpHeaders headers, final String header, final String unknown) {
        requireNonNull(headers, HEADERS_ARGUMENT);
        requireNonNull(header, "header");
        requireNonNull(unknown, "unknown");
        return headers.get(header)
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .orElse(unknown);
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
        requireNonNull(headers, HEADERS_ARGUMENT);
        requireNonNull(remainingName, "remainingName");
        return headers.getInt(remainingName).orElse(1) == 0;
    }

    /**
     * The reset time of a response, if it is still ahead of the server's clock.
     *
     * @param response the response
     * @param clock local clock, used when the response carries no {@code Date} header
     * @param resetName name of the header with the reset time, a Unix time in seconds
     * @return the reset time as the server reported it, or empty if the header is absent, not a Unix time, or not after
     *     the server's current time
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Optional<Instant> resetAfter(final HttpResponse response, final Clock clock, final String resetName) {
        requireNonNull(response, "response");
        requireNonNull(clock, "clock");
        requireNonNull(resetName, "resetName");
        final Instant serverNow = response.serverDate().orElseGet(clock::instant);
        return response.headers().getEpochSecond(resetName).filter(resetAt -> resetAt.isAfter(serverNow));
    }

    /**
     * The reset time of a successful or redirecting response whose quota is spent.
     *
     * @param response the response
     * @param clock local clock, used when the response carries no {@code Date} header
     * @param remainingName name of the header with the requests left
     * @param resetName name of the header with the reset time, a Unix time in seconds
     * @return the reset time, or empty unless the status is 2xx or 3xx, no request is left and the reset is still ahead
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Optional<Instant> spentReset(
            final HttpResponse response, final Clock clock, final String remainingName, final String resetName) {
        requireNonNull(response, "response");
        final int status = response.statusCode();
        if (status < FIRST_SUCCESS || status >= FIRST_ERROR || !isSpent(response.headers(), remainingName)) {
            return Optional.empty();
        }
        return resetAfter(response, clock, resetName);
    }
}
