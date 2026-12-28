package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings;
import io.github.piotr_janczukowicz.http.transport.ConcurrencyLimitingHttpTransport;
import io.github.piotr_janczukowicz.http.transport.ConditionalCacheConfiguration;
import io.github.piotr_janczukowicz.http.transport.ConditionalCachingHttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransportConfiguration;
import io.github.piotr_janczukowicz.http.transport.MutationPacingHttpTransport;
import io.github.piotr_janczukowicz.http.transport.RateLimitDetector;
import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.util.IoUtils;
import java.net.URI;
import java.time.Duration;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator stack of the vendor clients. Outermost first: the conditional cache, retry with rate-limit waits, pacing of
 * requests that change state, a limit on the requests in flight, and the base transport. An optional request rule sits
 * directly over the base transport. Exported only to the modules that build vendor clients; it is not part of the API.
 *
 * <p>Pacing sits above the concurrency limit, so a pause holds no slot, and below retry, so retries are paced too.
 * Read-only requests, such as a GraphQL query sent with POST, are never paced. The waits and blocks of the retry layer
 * and the cached responses are kept per stack and per credential: a limit or a cached copy of one credential never
 * applies to another, and requests without credentials share one anonymous bucket per origin. A client built on the
 * stack is thread-safe and meant to be shared per credential. Responses that are not streamed are buffered in memory up
 * to the transport's response size limit.
 */
public final class ClientStack {

    private static final Logger LOG = LoggerFactory.getLogger(ClientStack.class);

    private ClientStack() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Stacks the decorators over {@code base} and logs the stack at debug level, and a refusal as well. If a decorator
     * refuses an argument, {@code base} is closed and the refusal is rethrown. The log shows the base URI without its
     * query or user info.
     *
     * @param base transport at the bottom of the stack, closed with the stack or on a refusal
     * @param transport limit on requests in flight and the wait for a slot
     * @param retry retry settings
     * @param detector recognizes rate-limited responses
     * @param mutationInterval least time between the starts of two mutations; zero leaves mutations unpaced
     * @param cache limits of the conditional cache
     * @param varyingHeaders request header names whose values key the conditional cache
     * @param retryLayer adds the retry layer over the pacing layer
     * @param vendor name of the service, for the log
     * @param baseUri base URI of the client, for the log
     * @return the top of the stack, which closes {@code base} when it is closed
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if a decorator refuses its settings
     */
    public static HttpTransport assemble(
            final HttpTransport base,
            final HttpTransportConfiguration transport,
            final RetryConfiguration retry,
            final RateLimitDetector detector,
            final Duration mutationInterval,
            final ConditionalCacheConfiguration cache,
            final Set<String> varyingHeaders,
            final RetryLayer retryLayer,
            final String vendor,
            final URI baseUri) {
        requireNonNull(base, "base");
        try {
            requireNonNull(transport, "transport");
            requireNonNull(retry, "retry");
            requireNonNull(detector, "detector");
            requireNonNull(mutationInterval, "mutationInterval");
            requireNonNull(cache, "cache");
            requireNonNull(varyingHeaders, "varyingHeaders");
            requireNonNull(retryLayer, "retryLayer");
            requireNonNull(vendor, "vendor");
            requireNonNull(baseUri, "baseUri");
        } catch (final RuntimeException rejected) {
            IoUtils.closeSuppressing(base, rejected);
            throw rejected;
        }
        try {
            LOG.atDebug()
                    .setMessage("{} client stack for {}: at most {} concurrent request(s), mutation pacing {}, retry"
                            + " attempts {}, conditional cache {} entries")
                    .addArgument(vendor)
                    .addArgument(() -> HttpUris.describeSafe(baseUri))
                    .addArgument(transport.maxConcurrentRequests())
                    .addArgument(() -> mutationInterval.isZero() ? "off" : mutationInterval)
                    .addArgument(retry.attempts())
                    .addArgument(cache.maxEntries())
                    .log();
            return stack(base, transport, retry, detector, mutationInterval, cache, varyingHeaders, retryLayer);
        } catch (final RuntimeException rejected) {
            LOG.atDebug()
                    .setMessage("The {} client was refused with {}: {}; the transport is closed")
                    .addArgument(vendor)
                    .addArgument(rejected.getClass().getName())
                    .addArgument(rejected.getMessage())
                    .log();
            IoUtils.closeSuppressing(base, rejected);
            throw rejected;
        }
    }

    /**
     * Stacks the decorators like {@link #assemble}, then builds the client over the stack. If the client is refused,
     * the stack and so {@code base} are closed, a close failure is suppressed under the refusal, and the refusal is
     * rethrown.
     *
     * @param base transport at the bottom of the stack, closed with the stack or on a refusal
     * @param transport limit on requests in flight and the wait for a slot
     * @param retry retry settings
     * @param detector recognizes rate-limited responses
     * @param mutationInterval least time between the starts of two mutations; zero leaves mutations unpaced
     * @param cache limits of the conditional cache
     * @param varyingHeaders request header names whose values key the conditional cache
     * @param retryLayer adds the retry layer over the pacing layer
     * @param vendor name of the service, for the log
     * @param baseUri base URI of the client, for the log
     * @param client builds the client over the top of the stack
     * @param <C> the client type
     * @return what {@code client} returned
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if a decorator refuses its settings
     */
    // One argument per layer of the stack, as in assemble, plus the client.
    @SuppressWarnings("PMD.ExcessiveParameterList")
    public static <C> C assembleClient(
            final HttpTransport base,
            final HttpTransportConfiguration transport,
            final RetryConfiguration retry,
            final RateLimitDetector detector,
            final Duration mutationInterval,
            final ConditionalCacheConfiguration cache,
            final Set<String> varyingHeaders,
            final RetryLayer retryLayer,
            final String vendor,
            final URI baseUri,
            final Function<HttpTransport, C> client) {
        final HttpTransport stack = assemble(
                base, transport, retry, detector, mutationInterval, cache, varyingHeaders, retryLayer, vendor, baseUri);
        try {
            return requireNonNull(client, "client").apply(stack);
        } catch (final RuntimeException refused) {
            IoUtils.closeSuppressing(stack, refused);
            throw refused;
        }
    }

    /**
     * Stacks the decorators like {@link #assembleClient(HttpTransport, HttpTransportConfiguration, RetryConfiguration,
     * RateLimitDetector, Duration, ConditionalCacheConfiguration, Set, RetryLayer, String, URI, Function)}, with the
     * transport, retry, mutation interval, cache and base URI of {@code settings} and the vendor name and cache-varying
     * headers of {@code profile}.
     *
     * @param base transport at the bottom of the stack, closed with the stack or on a refusal
     * @param settings the shared settings of the client
     * @param detector recognizes rate-limited responses
     * @param profile the vendor name and the cache-varying headers of the service
     * @param retryLayer adds the retry layer over the pacing layer
     * @param client builds the client over the top of the stack
     * @param <C> the client type
     * @return what {@code client} returned
     * @throws NullPointerException if an argument is {@code null}; {@code base} is closed first
     * @throws IllegalArgumentException if a decorator refuses its settings
     */
    public static <C> C assembleClient(
            final HttpTransport base,
            final ServiceClientSettings settings,
            final RateLimitDetector detector,
            final ServiceClient.Profile<?> profile,
            final RetryLayer retryLayer,
            final Function<HttpTransport, C> client) {
        requireNonNull(base, "base");
        try {
            requireNonNull(settings, "settings");
            requireNonNull(profile, "profile");
        } catch (final RuntimeException rejected) {
            IoUtils.closeSuppressing(base, rejected);
            throw rejected;
        }
        return assembleClient(
                base,
                settings.transport(),
                settings.retry(),
                detector,
                settings.mutationInterval(),
                settings.conditionalCache(),
                profile.cacheVaryingHeaders(),
                retryLayer,
                profile.vendor(),
                settings.baseUri(),
                client);
    }

    /**
     * Stacks the decorators like the overload without a request rule, with {@code requestRule} directly over
     * {@code base}. The rule applies to every request the client sends, including retries and redirect hops.
     *
     * @param base transport at the bottom of the stack, closed with the stack or on a refusal
     * @param settings the shared settings of the client
     * @param detector recognizes rate-limited responses
     * @param profile the vendor name and the cache-varying headers of the service
     * @param requestRule rewrites each request just before the base transport sends it, below the cache, retry, pacing
     *     and concurrency layers
     * @param retryLayer adds the retry layer over the pacing layer
     * @param client builds the client over the top of the stack
     * @param <C> the client type
     * @return what {@code client} returned
     * @throws NullPointerException if an argument is {@code null}; {@code base} is closed first
     * @throws IllegalArgumentException if a decorator refuses its settings
     */
    public static <C> C assembleClient(
            final HttpTransport base,
            final ServiceClientSettings settings,
            final RateLimitDetector detector,
            final ServiceClient.Profile<?> profile,
            final UnaryOperator<HttpRequest> requestRule,
            final RetryLayer retryLayer,
            final Function<HttpTransport, C> client) {
        requireNonNull(base, "base");
        try {
            requireNonNull(requestRule, "requestRule");
        } catch (final RuntimeException rejected) {
            IoUtils.closeSuppressing(base, rejected);
            throw rejected;
        }
        return assembleClient(
                new RequestRulesHttpTransport(base, requestRule), settings, detector, profile, retryLayer, client);
    }

    private static HttpTransport stack(
            final HttpTransport base,
            final HttpTransportConfiguration transport,
            final RetryConfiguration retry,
            final RateLimitDetector detector,
            final Duration mutationInterval,
            final ConditionalCacheConfiguration cache,
            final Set<String> varyingHeaders,
            final RetryLayer retryLayer) {
        final HttpTransport retried = retryLayer.apply(
                MutationPacingHttpTransport.pacedBy(
                        new ConcurrencyLimitingHttpTransport(
                                base, transport.maxConcurrentRequests(), transport.maxSlotWait()),
                        mutationInterval),
                retry,
                detector);
        return new ConditionalCachingHttpTransport(retried, cache, varyingHeaders);
    }

    /** Wraps a transport in the retry layer of a client stack. */
    @FunctionalInterface
    public interface RetryLayer {

        /**
         * Wraps {@code delegate} in a retry layer.
         *
         * @param delegate transport to retry
         * @param retry retry settings
         * @param detector recognizes rate-limited responses
         * @return transport that closes {@code delegate} when it is closed
         */
        HttpTransport apply(HttpTransport delegate, RetryConfiguration retry, RateLimitDetector detector);
    }
}
