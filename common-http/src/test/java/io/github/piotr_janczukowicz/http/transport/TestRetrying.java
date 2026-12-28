package io.github.piotr_janczukowicz.http.transport;

import io.github.piotr_janczukowicz.http.internal.Sleeper;
import java.time.Clock;
import java.util.random.RandomGenerator;

final class TestRetrying {

    private TestRetrying() {
        throw new AssertionError("no instances");
    }

    static RetryingHttpTransport of(
            final HttpTransport delegate, final RetryConfiguration configuration, final Sleeper sleeper) {
        return of(delegate, configuration, RateLimitDetector.defaults(), sleeper, Clock.systemUTC());
    }

    static RetryingHttpTransport of(
            final HttpTransport delegate,
            final RetryConfiguration configuration,
            final Sleeper sleeper,
            final Clock clock) {
        return of(delegate, configuration, RateLimitDetector.defaults(), sleeper, clock);
    }

    static RetryingHttpTransport of(
            final HttpTransport delegate,
            final RetryConfiguration configuration,
            final Sleeper sleeper,
            final Clock clock,
            final RandomGenerator random) {
        return of(delegate, configuration, RateLimitDetector.defaults(), sleeper, clock, random);
    }

    static RetryingHttpTransport of(
            final HttpTransport delegate,
            final RetryConfiguration configuration,
            final RateLimitDetector detector,
            final Sleeper sleeper,
            final Clock clock) {
        return of(delegate, configuration, detector, sleeper, clock, RetryPolicy.defaultRandom());
    }

    static RetryingHttpTransport of(
            final HttpTransport delegate,
            final RetryConfiguration configuration,
            final RateLimitDetector detector,
            final Sleeper sleeper,
            final Clock clock,
            final RandomGenerator random) {
        return new RetryingHttpTransport(delegate, configuration, detector, sleeper, clock, clock, random);
    }
}
