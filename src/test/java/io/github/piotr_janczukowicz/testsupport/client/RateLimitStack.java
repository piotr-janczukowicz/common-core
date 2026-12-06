package io.github.piotr_janczukowicz.testsupport.client;

import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProvider;
import io.github.piotr_janczukowicz.http.client.internal.RetryingTransports;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.transport.RateLimitDetector;
import io.github.piotr_janczukowicz.http.transport.RateLimitEvent;
import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.http.transport.RetryingHttpTransport;
import io.github.piotr_janczukowicz.test.http.SwitchableAuthenticationProvider;
import io.github.piotr_janczukowicz.test.http.TestRetryingTransports;
import io.github.piotr_janczukowicz.testsupport.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.UnaryOperator;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

/**
 * A client over a retry layer with a manual clock, a recording pause and a credential that can be switched, for the
 * rate-limit tests of a vendor client.
 *
 * @param <C> the vendor client
 * @param <L> the vendor's rate-limit listener
 */
public class RateLimitStack<C extends AutoCloseable, L> implements AutoCloseable {

    /**
     * Builds the vendor client over a transport.
     *
     * @param <C> the vendor client
     * @param <L> the vendor's rate-limit listener
     */
    @FunctionalInterface
    public interface ClientFactory<C, L> {

        /**
         * Builds a client.
         *
         * @param transport the transport the client sends through
         * @param credential the credential the client sends
         * @param listener the listener of the quota, or {@code null}
         * @return the client
         */
        C create(HttpTransport transport, AuthenticationProvider credential, @Nullable L listener);
    }

    private final Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private final MutableClock clock = new MutableClock(start);
    private final List<Duration> sleeps = new CopyOnWriteArrayList<>();
    private final List<RateLimitEvent> events = new CopyOnWriteArrayList<>();
    private final RetryingHttpTransport transport;
    private final SwitchableAuthenticationProvider credential;
    private final C client;

    /**
     * Builds the stack.
     *
     * @param delegate the transport below the retry layer
     * @param detector the vendor's rate-limit detector
     * @param auth the credential the client sends first
     * @param factory builds the client
     * @param customize adjusts the retry settings
     * @param random the source of jitter, or {@code null} for the default
     * @param pause replaces the recording pause, or {@code null}
     * @param listener the listener of the quota, or {@code null}
     */
    public RateLimitStack(
            final HttpTransport delegate,
            final RateLimitDetector detector,
            final AuthenticationProvider auth,
            final ClientFactory<C, L> factory,
            final UnaryOperator<RetryConfiguration.Builder> customize,
            final @Nullable RandomGenerator random,
            final TestRetryingTransports.@Nullable Pause pause,
            final @Nullable L listener) {
        final RetryConfiguration retry = customize
                .apply(RetryConfiguration.builder()
                        .rateLimitJitter(Duration.ZERO)
                        .rateLimitEventListener(events::add))
                .build();
        final TestRetryingTransports.Pause waits =
                pause == null ? TestRetryingTransports.recordingAndAdvancing(sleeps, clock) : pause;
        this.transport = random == null
                ? RetryingTransports.create(delegate, retry, detector, waits::sleep, clock)
                : RetryingTransports.create(delegate, retry, detector, waits::sleep, clock, random);
        this.credential = new SwitchableAuthenticationProvider(auth);
        this.client = factory.create(transport, credential, listener);
    }

    /**
     * The instant the clock started at.
     *
     * @return the start
     */
    public Instant start() {
        return start;
    }

    /**
     * The manual clock of the retry layer.
     *
     * @return the clock
     */
    public MutableClock clock() {
        return clock;
    }

    /**
     * The waits that the retry layer asked for.
     *
     * @return the durations, in order
     */
    public List<Duration> sleeps() {
        return sleeps;
    }

    /**
     * The rate-limit events that the retry layer reported.
     *
     * @return the events, in order
     */
    public List<RateLimitEvent> events() {
        return events;
    }

    /**
     * The client of the stack.
     *
     * @return the client
     */
    public C client() {
        return client;
    }

    /**
     * Switches the credential that the client sends.
     *
     * @param auth the new credential
     */
    public void use(final AuthenticationProvider auth) {
        credential.use(auth);
    }

    /**
     * The number of gates that hold requests back.
     *
     * @return the gate count
     */
    public int gateSize() {
        return TestRetryingTransports.gateSize(transport);
    }

    @Override
    public void close() {
        try {
            client.close();
        } catch (final RuntimeException failure) {
            throw failure;
        } catch (final Exception failure) {
            throw new IllegalStateException(failure);
        }
        transport.close();
    }
}
