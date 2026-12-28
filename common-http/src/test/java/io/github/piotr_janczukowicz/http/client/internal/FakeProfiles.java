package io.github.piotr_janczukowicz.http.client.internal;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;

final class FakeProfiles {

    static final String NAME = "X-Fake-Name";
    static final String REMAINING = "X-Fake-Remaining";
    static final String DEFAULT_NAME = "core";
    static final RateLimitTracker.Reader<FakeSnapshot> READER = new FakeReader();
    static final BiFunction<HttpHeaders, Instant, Optional<FakeSnapshot>> PARSER =
            (headers, receivedAt) -> headers.getInt(REMAINING).stream()
                    .mapToObj(remaining ->
                            new FakeSnapshot(RateLimitHeaders.name(headers, NAME, DEFAULT_NAME), remaining, receivedAt))
                    .findFirst();

    private FakeProfiles() {}

    static ServiceClient.Profile<FakeSnapshot> profile(
            final Set<String> credentialHeaders, final Consumer<HttpHeaders> extraHeadersObserver) {
        return new ServiceClient.Profile<>(
                "Fake", credentialHeaders, Set.of("Authorization"), READER, PARSER, extraHeadersObserver);
    }

    static ServiceClient.Profile<FakeSnapshot> profile() {
        return profile(Set.of(), headers -> {});
    }

    record FakeSnapshot(String name, int remaining, Instant resetAt) {}

    private static final class FakeReader implements RateLimitTracker.Reader<FakeSnapshot> {

        @Override
        public String name(final FakeSnapshot snapshot) {
            return snapshot.name();
        }

        @Override
        public int limit(final FakeSnapshot snapshot) {
            return snapshot.remaining();
        }

        @Override
        public int remaining(final FakeSnapshot snapshot) {
            return snapshot.remaining();
        }

        @Override
        public Instant resetAt(final FakeSnapshot snapshot) {
            return snapshot.resetAt();
        }
    }
}
