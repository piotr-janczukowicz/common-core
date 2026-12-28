package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ACCEPT;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.USER_AGENT;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.HttpCallObserver;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpErrorMapper;
import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProvider;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The HTTP client of a service that reports its quotas in response headers and pages its lists. It keeps the latest
 * quota of every name the service reports and the pagination settings of its lists, and offers the wiring that builds
 * such a client. Exported only to the modules that build service clients; it is not part of the API.
 *
 * @param <S> the vendor's snapshot of a quota
 */
public abstract class ServiceClient<S> extends HttpClient {

    private final PaginationConfiguration pagination;
    private final RateLimitTracker<S> rateLimits;

    /**
     * Client over the given parts.
     *
     * @param http builder of the underlying HTTP client, whose response headers observer feeds {@code rateLimits}
     * @param pagination page size and page-follow limits of list endpoints
     * @param rateLimits the quotas of this client
     * @throws NullPointerException if an argument is {@code null}
     */
    protected ServiceClient(
            final HttpClient.Builder http,
            final PaginationConfiguration pagination,
            final RateLimitTracker<S> rateLimits) {
        super(http);
        this.pagination = requireNonNull(pagination, "pagination");
        this.rateLimits = requireNonNull(rateLimits, "rateLimits");
    }

    /**
     * The tracker of a service's quotas.
     *
     * @param profile reads and parses the quotas of the service
     * @param clock stamps each observed quota
     * @param listener receives each observed quota, or {@code null} for none
     * @return a new tracker
     * @param <S> the vendor's snapshot of a quota
     * @throws NullPointerException if {@code profile} or {@code clock} is {@code null}
     */
    public static <S> RateLimitTracker<S> tracker(
            final Profile<S> profile, final Clock clock, final @Nullable Consumer<S> listener) {
        requireNonNull(profile, "profile");
        return new RateLimitTracker<>(profile.quotaReader(), profile.quotaParser(), clock, listener);
    }

    /**
     * The builder of a service's HTTP client. The headers of every final response go to {@code tracker}, then to the
     * extra headers observer of the profile; a call that sets one of the profile's credential headers is sent with none
     * of the client's credentials.
     *
     * @param transport the transport stack the client owns
     * @param apiUri the API base URI
     * @param headers the default headers of every request
     * @param guard decides which resolved request URIs may be sent
     * @param errors turns an unsuccessful response into the exception of the service
     * @param auth source of the credentials
     * @param profile the credential headers and the extra headers observer of the service
     * @param tracker records the quotas of the responses
     * @param callObserver reports every finished call, or {@code null} for none
     * @return the builder
     * @param <S> the vendor's snapshot of a quota
     * @throws NullPointerException if an argument other than {@code callObserver} is {@code null}
     */
    public static <S> HttpClient.Builder http(
            final HttpTransport transport,
            final URI apiUri,
            final HttpHeaders headers,
            final HttpOriginGuard guard,
            final HttpErrorMapper errors,
            final AuthenticationProvider auth,
            final Profile<S> profile,
            final RateLimitTracker<S> tracker,
            final @Nullable HttpCallObserver callObserver) {
        requireNonNull(profile, "profile");
        requireNonNull(tracker, "tracker");
        final Consumer<HttpHeaders> extra = profile.extraHeadersObserver();
        return ClientBuilds.http(
                transport,
                apiUri,
                headers,
                guard,
                errors,
                auth,
                profile.credentialHeaders(),
                observed -> {
                    tracker.observe(observed);
                    extra.accept(observed);
                },
                callObserver);
    }

    /**
     * The default headers of a service's client: {@code Accept}, {@code User-Agent}, then the headers the client always
     * sends, then the configured ones, each layer replacing a header of the same name in the ones before.
     *
     * @param accept the {@code Accept} value
     * @param userAgent the {@code User-Agent} value
     * @param clientHeaders the headers the client always sends, such as an API version
     * @param configured the default headers of the configuration
     * @return the merged headers
     * @throws NullPointerException if an argument is {@code null}
     */
    public static HttpHeaders defaultHeaders(
            final String accept,
            final String userAgent,
            final HttpHeaders clientHeaders,
            final HttpHeaders configured) {
        requireNonNull(accept, "accept");
        requireNonNull(userAgent, "userAgent");
        return HttpHeaders.of(ACCEPT, accept, USER_AGENT, userAgent).merge(clientHeaders, configured);
    }

    /**
     * Latest quota of any name.
     *
     * @return the snapshot, or empty when no response carried one
     */
    public final Optional<S> lastRateLimit() {
        return rateLimits.last();
    }

    /**
     * Latest quota of one name.
     *
     * @param name name of the quota
     * @return the snapshot, or empty when no response carried one of that name
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public final Optional<S> lastRateLimit(final String name) {
        return rateLimits.last(name);
    }

    /**
     * Latest quota of every name seen.
     *
     * @return immutable copy, keyed by name
     */
    public final Map<String, S> lastRateLimits() {
        return rateLimits.all();
    }

    /**
     * Page size and page-follow limits of list endpoints.
     *
     * @return the pagination settings
     */
    public final PaginationConfiguration pagination() {
        return pagination;
    }

    /**
     * What a service client needs to know about its service. The constructor refuses a {@code null} component with a
     * {@link NullPointerException} and keeps unmodifiable copies of the two sets.
     *
     * @param vendor name of the service, for logs and messages
     * @param credentialHeaders every header in which the service accepts credentials, besides {@code Authorization} and
     *     the header of the client's authentication provider, which always count
     * @param cacheVaryingHeaders request header names whose values key the conditional cache
     * @param quotaReader reads the fields of a quota snapshot
     * @param quotaParser builds a quota snapshot from the headers of a response and the time they were received, or
     *     returns empty when the headers carry no quota
     * @param extraHeadersObserver observes the headers of every final response after the quota is recorded
     * @param <S> the vendor's snapshot of a quota
     */
    public record Profile<S>(
            String vendor,
            Set<String> credentialHeaders,
            Set<String> cacheVaryingHeaders,
            RateLimitTracker.Reader<S> quotaReader,
            BiFunction<HttpHeaders, Instant, Optional<S>> quotaParser,
            Consumer<HttpHeaders> extraHeadersObserver) {

        public Profile {
            requireNonNull(vendor, "vendor");
            credentialHeaders = Set.copyOf(requireNonNull(credentialHeaders, "credentialHeaders"));
            cacheVaryingHeaders = Set.copyOf(requireNonNull(cacheVaryingHeaders, "cacheVaryingHeaders"));
            requireNonNull(quotaReader, "quotaReader");
            requireNonNull(quotaParser, "quotaParser");
            requireNonNull(extraHeadersObserver, "extraHeadersObserver");
        }
    }
}
