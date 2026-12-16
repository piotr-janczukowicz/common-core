package io.github.piotr_janczukowicz.http.client;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.internal.ClientSettings;
import io.github.piotr_janczukowicz.http.client.internal.RateLimitSettings;
import io.github.piotr_janczukowicz.http.transport.ConditionalCacheConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransportConfiguration;
import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import java.net.URI;
import java.time.Duration;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * The settings every service client shares: where requests go, which headers are added, how requests are limited,
 * retried, paced and cached, who observes them, and how lists are paged. A vendor configuration holds one and adds the
 * settings of its service.
 *
 * <p>The constructor refuses a {@code null} component other than {@code callObserver} with a
 * {@link NullPointerException}. It then refuses, with an {@link IllegalArgumentException} and in this order, default
 * headers that set {@code User-Agent}, retry settings that switch off the handling of rate limits (see
 * {@link Builder#retry(RetryConfiguration)}), and a negative mutation interval.
 *
 * @param baseUri the base URI as the user gave it; each vendor documents how it reads it
 * @param defaultHeaders headers sent with every request; never contains {@code User-Agent}, which is an argument of the
 *     client
 * @param transport timeouts, proxy, TLS, response size limit, connection pool, and the limit on requests in flight with
 *     the wait for a slot
 * @param retry retry settings; rate-limited responses are always retried and rate limits are always coordinated across
 *     calls
 * @param mutationInterval least time between the starts of two mutations of a client, zero for no pacing
 * @param conditionalCache limits of the conditional cache
 * @param callObserver observer that gets every finished call, or {@code null} for none
 * @param allowInsecureHttp whether a plain-{@code http} base URI on a host other than loopback is accepted
 * @param pagination page size and page-follow limits of list endpoints
 */
public record ServiceClientSettings(
        URI baseUri,
        HttpHeaders defaultHeaders,
        HttpTransportConfiguration transport,
        RetryConfiguration retry,
        Duration mutationInterval,
        ConditionalCacheConfiguration conditionalCache,
        @Nullable HttpCallObserver callObserver,
        boolean allowInsecureHttp,
        PaginationConfiguration pagination) {

    private static final String BASE_URI = "baseUri";
    private static final String MUTATION_INTERVAL = "mutationInterval";

    static {
        ClientSettings.registerBuild(Builder::build);
    }

    public ServiceClientSettings {
        requireNonNull(baseUri, BASE_URI);
        requireNonNull(defaultHeaders, "defaultHeaders");
        requireNonNull(transport, "transport");
        requireNonNull(retry, "retry");
        requireNonNull(mutationInterval, MUTATION_INTERVAL);
        requireNonNull(conditionalCache, "conditionalCache");
        requireNonNull(pagination, "pagination");
        ClientSettings.requireNoUserAgent(defaultHeaders);
        RateLimitSettings.requireHandling(retry);
        requireAtLeast(mutationInterval, Duration.ZERO, MUTATION_INTERVAL);
    }

    /**
     * Builder initialized to {@code defaults} for the base URI, the transport and the mutation interval, and to no
     * default headers, {@link RetryConfiguration#defaults()}, {@link ConditionalCacheConfiguration#defaults()},
     * {@link PaginationConfiguration#defaults()}, no call observer and no plain {@code http} to remote hosts for the
     * rest.
     *
     * @param defaults the defaults of the service
     * @return a new builder
     * @throws NullPointerException if {@code defaults} is {@code null}
     */
    public static Builder builder(final Defaults defaults) {
        return new Builder(requireNonNull(defaults, "defaults"));
    }

    /**
     * The defaults of a service that differ between services. The constructor refuses a {@code null} component with a
     * {@link NullPointerException} and a negative mutation interval with an {@link IllegalArgumentException}.
     *
     * @param baseUri the base URI of the service
     * @param transport presets a fresh {@link HttpTransportConfiguration#builder()} with the transport defaults of the
     *     service and returns the builder to build from
     * @param mutationInterval least time between the starts of two mutations, zero or more
     */
    public record Defaults(
            URI baseUri, UnaryOperator<HttpTransportConfiguration.Builder> transport, Duration mutationInterval) {

        public Defaults {
            requireNonNull(baseUri, BASE_URI);
            requireNonNull(transport, "transport");
            requireAtLeast(mutationInterval, Duration.ZERO, MUTATION_INTERVAL);
        }
    }

    /** Collects the settings of a {@link ServiceClientSettings}; {@link #build()} checks them. */
    public static final class Builder {

        private final Defaults defaults;
        private URI baseUri;
        private HttpHeaders defaultHeaders = HttpHeaders.empty();
        private UnaryOperator<HttpTransportConfiguration.Builder> transport = UnaryOperator.identity();
        private RetryConfiguration retry = RetryConfiguration.defaults();
        private @Nullable Duration mutationInterval;
        private ConditionalCacheConfiguration conditionalCache = ConditionalCacheConfiguration.defaults();
        private @Nullable HttpCallObserver callObserver;
        private boolean isInsecureHttpAllowed;
        private PaginationConfiguration pagination = PaginationConfiguration.defaults();

        private Builder(final Defaults defaults) {
            this.defaults = defaults;
            this.baseUri = defaults.baseUri();
        }

        /**
         * Base URI of the service. Defaults to the base URI of the defaults.
         *
         * @param baseUri the base URI
         * @return this builder
         * @throws NullPointerException if {@code baseUri} is {@code null}
         */
        public Builder baseUri(final URI baseUri) {
            this.baseUri = requireNonNull(baseUri, BASE_URI);
            return this;
        }

        /**
         * Headers to send with every request. Defaults to none.
         *
         * @param defaultHeaders the headers; they must not set {@code User-Agent}, which is an argument of the client
         * @return this builder
         * @throws NullPointerException if {@code defaultHeaders} is {@code null}
         */
        public Builder defaultHeaders(final HttpHeaders defaultHeaders) {
            this.defaultHeaders = requireNonNull(defaultHeaders, "defaultHeaders");
            return this;
        }

        /**
         * Transport of the client: timeouts, proxy, TLS, response size limit, connection pool, and the limit on
         * requests in flight with the wait for a slot. At {@link #build()}, {@code customiser} receives a fresh builder
         * that already has the transport defaults of the service, so a setting it does not touch keeps its default. A
         * later call replaces the customiser of an earlier one.
         *
         * @param customiser changes the builder it is given and returns the builder to build from
         * @return this builder
         * @throws NullPointerException if {@code customiser} is {@code null}
         */
        public Builder transport(final UnaryOperator<HttpTransportConfiguration.Builder> customiser) {
            this.transport = requireNonNull(customiser, "customiser");
            return this;
        }

        /**
         * Retry settings. Defaults to {@link RetryConfiguration#defaults()}. A service client always waits out the rate
         * limits of its service: {@link #build()} refuses settings that do not retry rate-limited responses, do not
         * coordinate rate limits across calls, or allow fewer than two rate-limit attempts.
         *
         * @param retry retry configuration
         * @return this builder
         * @throws NullPointerException if {@code retry} is {@code null}
         */
        public Builder retry(final RetryConfiguration retry) {
            this.retry = requireNonNull(retry, "retry");
            return this;
        }

        /**
         * Least time between the starts of two mutations; zero switches the pacing off. Defaults to the interval of the
         * defaults; a vendor may document another default or a higher minimum.
         *
         * @param mutationInterval duration of zero or more
         * @return this builder
         * @throws NullPointerException if {@code mutationInterval} is {@code null}
         */
        public Builder mutationInterval(final Duration mutationInterval) {
            this.mutationInterval = requireNonNull(mutationInterval, MUTATION_INTERVAL);
            return this;
        }

        /**
         * Limits of the conditional cache. Defaults to {@link ConditionalCacheConfiguration#defaults()}.
         *
         * @param conditionalCache cache limits
         * @return this builder
         * @throws NullPointerException if {@code conditionalCache} is {@code null}
         */
        public Builder conditionalCache(final ConditionalCacheConfiguration conditionalCache) {
            this.conditionalCache = requireNonNull(conditionalCache, "conditionalCache");
            return this;
        }

        /**
         * Observer that gets every finished call; see {@link HttpCallObserver}. Defaults to none.
         *
         * @param callObserver observer, or {@code null} for none
         * @return this builder
         */
        public Builder callObserver(final @Nullable HttpCallObserver callObserver) {
            this.callObserver = callObserver;
            return this;
        }

        /**
         * Allows a plain-{@code http} base URI on a host other than loopback. Refused by default, because every request
         * would send the credentials unencrypted; use it only on a trusted network.
         *
         * @param allowInsecureHttp {@code true} to accept such a base URI
         * @return this builder
         */
        public Builder allowInsecureHttp(final boolean allowInsecureHttp) {
            this.isInsecureHttpAllowed = allowInsecureHttp;
            return this;
        }

        /**
         * Page size and page-follow limits of list endpoints. Defaults to {@link PaginationConfiguration#defaults()}.
         *
         * @param pagination pagination settings
         * @return this builder
         * @throws NullPointerException if {@code pagination} is {@code null}
         */
        public Builder pagination(final PaginationConfiguration pagination) {
            this.pagination = requireNonNull(pagination, "pagination");
            return this;
        }

        /**
         * Builds and checks the settings.
         *
         * @return the settings
         * @throws NullPointerException if the transport preset or customiser returns {@code null}
         * @throws IllegalArgumentException if the built transport is invalid, or a check of the settings fails; see the
         *     constructor of {@link ServiceClientSettings}
         */
        public ServiceClientSettings build() {
            return build(uri -> defaults.mutationInterval());
        }

        private ServiceClientSettings build(final Function<URI, Duration> defaultMutationInterval) {
            final HttpTransportConfiguration.Builder preset = requireNonNull(
                    defaults.transport().apply(HttpTransportConfiguration.builder()), "preset transport");
            final HttpTransportConfiguration.Builder customised =
                    requireNonNull(transport.apply(preset), "customised transport");
            return new ServiceClientSettings(
                    baseUri,
                    defaultHeaders,
                    customised.build(),
                    retry,
                    mutationInterval != null ? mutationInterval : defaultMutationInterval.apply(baseUri),
                    conditionalCache,
                    callObserver,
                    isInsecureHttpAllowed,
                    pagination);
        }
    }
}
