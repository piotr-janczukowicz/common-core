package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;

@UnitTest
class RateLimitTrackerTest {

    private static final Instant RESET = Instant.parse("2026-01-01T00:00:00Z");
    private static final Reading READER = new Reading();
    private static final Clock CLOCK = Clock.fixed(RESET, ZoneOffset.UTC);
    private static final BiFunction<HttpHeaders, Instant, Optional<Quota>> NO_QUOTA = (headers, at) -> Optional.empty();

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

    private static final class DefaultReading implements RateLimitTracker.Reader<Quota> {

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
    }

    private record Window(int limit, int remaining, Instant resetAt) {}

    private static final class WindowReading implements RateLimitTracker.Reader<Window> {

        @Override
        public String name(final Window snapshot) {
            return "window";
        }

        @Override
        public int limit(final Window snapshot) {
            return snapshot.limit();
        }

        @Override
        public int remaining(final Window snapshot) {
            return snapshot.remaining();
        }

        @Override
        public Instant resetAt(final Window snapshot) {
            return snapshot.resetAt();
        }
    }

    @Test
    void isSameQuota_shouldBeTrue_whenResetRemainingAndLimitAreEqual() {
        final RateLimitTracker.Reader<Window> reader = new WindowReading();

        final boolean isSame = reader.isSameQuota(new Window(10, 5, RESET), new Window(10, 5, RESET));

        assertThat(isSame).isTrue();
    }

    @Test
    void isSameQuota_shouldBeFalse_whenResetRemainingOrLimitDiffers() {
        final RateLimitTracker.Reader<Window> reader = new WindowReading();
        final Window base = new Window(10, 5, RESET);

        assertSoftly(softly -> {
            softly.assertThat(reader.isSameQuota(base, new Window(10, 5, RESET.plusSeconds(1))))
                    .isFalse();
            softly.assertThat(reader.isSameQuota(base, new Window(10, 4, RESET)))
                    .isFalse();
            softly.assertThat(reader.isSameQuota(base, new Window(11, 5, RESET)))
                    .isFalse();
        });
    }

    @Test
    void observe_shouldKeepTheStoredQuota_whenTheReaderComparesWindowAndCountsByDefault() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(new DefaultReading(), NO_QUOTA, CLOCK, null);
        final Quota first = new Quota("core", 90, RESET, 1);
        final Quota repeated = new Quota("core", 90, RESET, 2);

        tracker.observe(first);
        tracker.observe(repeated);

        assertThat(tracker.last("core")).containsSame(first);
    }

    @Test
    void observe_shouldReplaceTheStoredQuota_whenTheRemainingCountDiffersByDefault() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(new DefaultReading(), NO_QUOTA, CLOCK, null);
        final Quota first = new Quota("core", 90, RESET, 1);
        final Quota lower = new Quota("core", 80, RESET, 2);

        tracker.observe(first);
        tracker.observe(lower);

        assertThat(tracker.last("core")).containsSame(lower);
    }

    @Test
    void observe_shouldKeepTheLaterWindow_whenAnEarlierOneArrivesAfterIt() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, null);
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
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, null);

        tracker.observe(new Quota("core", 10, RESET, 1));
        tracker.observe(new Quota("core", 50, RESET, 2));

        assertThat(tracker.last("core").orElseThrow().remaining()).isEqualTo(50);
    }

    @Test
    void observe_shouldKeepTheFirstObservation_whenTheQuotaIsUnchanged() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, null);

        tracker.observe(new Quota("core", 10, RESET, 1));
        tracker.observe(new Quota("core", 10, RESET, 2));

        assertThat(tracker.last("core").orElseThrow().seen()).isEqualTo(1);
    }

    @Test
    void last_shouldBeTheQuotaSeenLast_whenNamesDiffer() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, null);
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
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, null);

        assertThat(tracker.last()).isEmpty();
    }

    @Test
    void observe_shouldForwardEveryQuota_whenThereIsAListener() {
        final List<Quota> seen = new ArrayList<>();
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, seen::add);
        final Quota quota = new Quota("core", 10, RESET, 1);

        tracker.observe(quota);
        tracker.observe(quota);

        assertThat(seen).containsExactly(quota, quota);
    }

    @Test
    void observe_shouldKeepTheQuota_whenTheListenerThrows() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, quota -> {
            throw new IllegalStateException("listener");
        });

        assertThatCode(() -> tracker.observe(new Quota("core", 10, RESET, 1))).doesNotThrowAnyException();

        assertThat(tracker.last("core")).isPresent();
    }

    @Test
    void observe_shouldRecordTheParsedQuota_whenTheHeadersCarryOne() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(
                READER,
                (headers, at) ->
                        headers.get("X-Remaining").map(value -> new Quota("core", Integer.parseInt(value), at, 1)),
                CLOCK,
                null);

        tracker.observe(HttpHeaders.of("X-Remaining", "4"));

        assertThat(tracker.last("core")).contains(new Quota("core", 4, RESET, 1));
    }

    @Test
    void observe_shouldRecordNothing_whenTheHeadersCarryNoQuota() {
        final RateLimitTracker<Quota> tracker = new RateLimitTracker<>(READER, NO_QUOTA, CLOCK, null);

        tracker.observe(HttpHeaders.empty());

        assertThat(tracker.last()).isEmpty();
    }
}
