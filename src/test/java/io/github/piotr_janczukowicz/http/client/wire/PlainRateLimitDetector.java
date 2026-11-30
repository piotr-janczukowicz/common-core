package io.github.piotr_janczukowicz.http.client.wire;

import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStatus;
import io.github.piotr_janczukowicz.http.client.internal.RateLimitHeaders;
import io.github.piotr_janczukowicz.http.transport.RateLimitDetector;
import io.github.piotr_janczukowicz.http.transport.RateLimitSignal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

final class PlainRateLimitDetector implements RateLimitDetector {

    static final String LIMIT = "X-RateLimit-Limit";
    static final String REMAINING = "X-RateLimit-Remaining";
    static final String RESET = "X-RateLimit-Reset";

    @Override
    public Optional<RateLimitSignal> detect(final HttpResponse response, final Clock clock) {
        if (!response.hasStatus(HttpStatus.TOO_MANY_REQUESTS)) {
            return Optional.empty();
        }
        final Duration retryAfter = response.retryAfter(clock)
                .filter(delay -> !delay.isZero() && !delay.isNegative())
                .orElse(null);
        final Instant resetAt = response.headers().getEpochSecond(RESET).orElse(null);
        return Optional.of(new RateLimitSignal(retryAfter, resetAt));
    }

    @Override
    public Optional<RateLimitSignal> detectSpent(
            final HttpResponse response, final HttpRequest request, final Clock clock) {
        if (!response.isSuccessful() && !isRedirect(response)) {
            return Optional.empty();
        }
        return RateLimitHeaders.read(response.headers(), LIMIT, REMAINING, RESET)
                .filter(quota -> quota.remaining() == 0 && quota.resetAt().isAfter(clock.instant()))
                .map(quota -> new RateLimitSignal(null, quota.resetAt()));
    }

    private static boolean isRedirect(final HttpResponse response) {
        return response.statusCode() >= 300 && response.statusCode() < 400;
    }
}
