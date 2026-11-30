package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;

/** Checks the retry settings of a client that always waits out the rate limits of its service. */
public final class RateLimitSettings {

    private static final int MIN_RATE_LIMIT_ATTEMPTS = 2;

    private RateLimitSettings() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Refuses settings that switch rate-limit handling off.
     *
     * @param retry retry settings
     * @return {@code retry}
     * @throws NullPointerException if {@code retry} is {@code null}
     * @throws IllegalArgumentException if {@code retry} does not retry rate-limited responses, does not coordinate rate
     *     limits across calls, or allows fewer than two rate-limit attempts
     */
    public static RetryConfiguration requireHandling(final RetryConfiguration retry) {
        requireNonNull(retry, "retry");
        if (!retry.retryable().retryRateLimitedResponses()) {
            throw new IllegalArgumentException(
                    "retry must retry rate-limited responses: rate limits are always waited out");
        }
        if (!retry.coordinateRateLimits()) {
            throw new IllegalArgumentException("retry must coordinate rate limits across calls");
        }
        requireAtLeast(retry.attempts().maxRateLimitAttempts(), MIN_RATE_LIMIT_ATTEMPTS, "maxRateLimitAttempts");
        return retry;
    }
}
