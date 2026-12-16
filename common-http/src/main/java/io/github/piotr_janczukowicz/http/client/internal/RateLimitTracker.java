package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Remembers the latest quota received per name and forwards every observed one to a listener. A later window wins and
 * an earlier one never does, so answers that arrive out of order do not bring an old quota back. Within one window the
 * quota that was received last is kept, whether its remaining count went up or down, because a service can answer from
 * several regions. A quota that only repeats the stored one leaves it in place, so a stored quota keeps the time of its
 * first observation.
 *
 * @param <S> the vendor's snapshot of a quota
 */
public final class RateLimitTracker<S> {

    private static final Logger LOG = LoggerFactory.getLogger(RateLimitTracker.class);

    private final Reader<S> reader;
    private final BiFunction<HttpHeaders, Instant, Optional<S>> parser;
    private final Clock clock;
    private final @Nullable Consumer<S> listener;
    private final ConcurrentMap<String, S> latest = new ConcurrentHashMap<>();
    private final AtomicReference<@Nullable S> last = new AtomicReference<>();

    /**
     * Creates a tracker.
     *
     * @param reader reads the fields of a snapshot
     * @param parser builds a snapshot from the headers of a response and the time they were received, or returns empty
     *     when the headers carry no quota
     * @param clock supplies the time a response is received
     * @param listener receives each observed quota, or {@code null} for none; a listener that throws is logged and
     *     ignored
     * @throws NullPointerException if {@code reader}, {@code parser} or {@code clock} is {@code null}
     */
    public RateLimitTracker(
            final Reader<S> reader,
            final BiFunction<HttpHeaders, Instant, Optional<S>> parser,
            final Clock clock,
            final @Nullable Consumer<S> listener) {
        this.reader = requireNonNull(reader, "reader");
        this.parser = requireNonNull(parser, "parser");
        this.clock = requireNonNull(clock, "clock");
        this.listener = listener;
    }

    /**
     * Records the quota of a response, if its headers carry one.
     *
     * @param headers headers of the response
     * @throws NullPointerException if {@code headers} is {@code null}
     */
    public void observe(final HttpHeaders headers) {
        parser.apply(requireNonNull(headers, "headers"), clock.instant()).ifPresent(this::observe);
    }

    /**
     * Records a quota and forwards it to the listener.
     *
     * @param observed the quota of a response
     * @throws NullPointerException if {@code observed} is {@code null}
     */
    public void observe(final S observed) {
        final String name = reader.name(requireNonNull(observed, "observed"));
        latest.compute(name, (unused, old) -> stored(name, observed, old));
        notifyListener(name, observed);
    }

    /**
     * Latest quota of one name.
     *
     * @param name name of the quota
     * @return the snapshot, or empty when none was seen
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public Optional<S> last(final String name) {
        return Optional.ofNullable(latest.get(requireNonNull(name, "name")));
    }

    /**
     * Latest quota of any name.
     *
     * @return the snapshot, or empty when none was seen
     */
    public Optional<S> last() {
        return Optional.ofNullable(last.get());
    }

    /**
     * Latest quota of every name seen.
     *
     * @return immutable copy, keyed by name
     */
    public Map<String, S> all() {
        return Map.copyOf(latest);
    }

    private S stored(final String name, final S observed, final @Nullable S old) {
        if (old != null && reader.resetAt(observed).isBefore(reader.resetAt(old))) {
            return old;
        }
        if (old != null && reader.isSameQuota(observed, old)) {
            last.set(old);
            return old;
        }
        last.set(observed);
        LOG.atDebug()
                .setMessage("Rate limit {}: {} of {} remaining, resets at {}")
                .addArgument(name)
                .addArgument(reader.remaining(observed))
                .addArgument(reader.limit(observed))
                .addArgument(reader.resetAt(observed))
                .log();
        return observed;
    }

    private void notifyListener(final String name, final S snapshot) {
        if (listener == null) {
            return;
        }
        try {
            listener.accept(snapshot);
        } catch (final RuntimeException failure) {
            LOG.atWarn()
                    .setMessage("Rate-limit listener failed for {}: {}")
                    .addArgument(name)
                    .addArgument(failure.toString())
                    .log();
        }
    }

    /**
     * Reads the vendor's snapshot of a quota.
     *
     * @param <S> the snapshot type
     */
    public interface Reader<S> {

        /**
         * The name that tells quotas apart.
         *
         * @param snapshot a snapshot
         * @return its name
         */
        String name(S snapshot);

        /**
         * Requests allowed in the window.
         *
         * @param snapshot a snapshot
         * @return the limit
         */
        int limit(S snapshot);

        /**
         * Requests left in the window.
         *
         * @param snapshot a snapshot
         * @return the requests left
         */
        int remaining(S snapshot);

        /**
         * When the window resets.
         *
         * @param snapshot a snapshot
         * @return the end of the window
         */
        Instant resetAt(S snapshot);

        /**
         * Whether two snapshots of one name show the same quota, whenever they were observed.
         *
         * @param first a snapshot
         * @param second another snapshot
         * @return {@code true} if window and counts are equal; the default compares the reset time, the requests left
         *     and the limit
         */
        default boolean isSameQuota(final S first, final S second) {
            return resetAt(first).equals(resetAt(second))
                    && remaining(first) == remaining(second)
                    && limit(first) == limit(second);
        }
    }
}
