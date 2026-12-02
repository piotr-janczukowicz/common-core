package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

@UnitTest
class RateLimitTrackerTest {

    private static final Instant RESET = Instant.parse("2026-01-01T00:00:00Z");
    private static final Reading READER = new Reading();

    private record Quota(String name, int remaining, Instant resetAt, int seen) {}

    private static final class Reading implements RateLimitTracker.Reader<Quota> {

        @Override
        public String name(final Quota snapshot) {
            return snapshot.name();
        }

        @Override
        public int limit(final Quota snapshot) {
            return 100;
        }

        @Override
        public int remaining(final Quota snapshot) {
            return snapshot.remaining();
        }

        @Override
        public Instant resetAt(final Quota snapshot) {
            return snapshot.resetAt();
        }

        @Override
        public boolean isSameQuota(final Quota first, final Quota second) {
            return first.remaining() == second.remaining() && first.resetAt().equals(second.resetAt());
        }
    }

    @Test
    void observe_shouldKeepTheLaterWindow_whenAnEarlierOneArrivesAfterIt() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, null);
        final Quota later = new Quota("core", 90, RESET.plusSeconds(60), 1);

        tracker.observe(later);
        tracker.observe(new Quota("core", 5, RESET, 2));

        assertSoftly(softly -> {
            softly.assertThat(tracker.last("core")).containsSame(later);
            softly.assertThat(tracker.last()).containsSame(later);
        });
    }

    @Test
    void observe_shouldKeepTheLastReceived_whenTheWindowIsTheSame() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, null);

        tracker.observe(new Quota("core", 10, RESET, 1));
        tracker.observe(new Quota("core", 50, RESET, 2));

        assertThat(tracker.last("core").orElseThrow().remaining()).isEqualTo(50);
    }

    @Test
    void observe_shouldKeepTheFirstObservation_whenTheQuotaIsUnchanged() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, null);

        tracker.observe(new Quota("core", 10, RESET, 1));
        tracker.observe(new Quota("core", 10, RESET, 2));

        assertThat(tracker.last("core").orElseThrow().seen()).isEqualTo(1);
    }

    @Test
    void last_shouldBeTheQuotaSeenLast_whenNamesDiffer() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, null);
        final Quota core = new Quota("core", 10, RESET, 1);
        final Quota search = new Quota("search", 3, RESET, 2);

        tracker.observe(core);
        tracker.observe(search);
        tracker.observe(new Quota("core", 10, RESET, 3));

        assertSoftly(softly -> {
            softly.assertThat(tracker.last()).containsSame(core);
            softly.assertThat(tracker.all()).containsOnlyKeys("core", "search");
            softly.assertThat(tracker.last("graphql")).isEmpty();
        });
    }

    @Test
    void last_shouldBeEmpty_whenNothingWasObserved() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, null);

        assertThat(tracker.last()).isEmpty();
    }

    @Test
    void observe_shouldForwardEveryQuota_whenThereIsAListener() {
        final List<Quota> seen = new ArrayList<>();
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, seen::add);
        final Quota quota = new Quota("core", 10, RESET, 1);

        tracker.observe(quota);
        tracker.observe(quota);

        assertThat(seen).containsExactly(quota, quota);
    }

    @Test
    void observe_shouldKeepTheQuota_whenTheListenerThrows() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, quota -> {
            throw new IllegalStateException("listener");
        });

        assertThatCode(() -> tracker.observe(new Quota("core", 10, RESET, 1))).doesNotThrowAnyException();

        assertThat(tracker.last("core")).isPresent();
    }
}
