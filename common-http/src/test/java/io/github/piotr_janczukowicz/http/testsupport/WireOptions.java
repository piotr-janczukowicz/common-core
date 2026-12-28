package io.github.piotr_janczukowicz.http.testsupport;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings;
import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * The settings a wire test gives to the client under test. A vendor maps them to its own configuration. The defaults
 * make a client fast against a stub server: no wait between retries, short timeouts and no pause between mutations.
 *
 * @param token the bearer token the client sends
 * @param pagination the pagination of the client
 * @param maxResponseBytes the largest response body the client reads
 * @param connectTimeout the time to connect
 * @param responseTimeout the time to wait for the next bytes of a response
 * @param maxConcurrentRequests the number of requests in flight at most
 * @param maxSlotWait the longest wait of a call for a free request slot
 * @param mutationInterval the least time between the starts of two requests that change state
 * @param retry the retry settings
 * @param defaultHeaders the headers the client adds to every request
 */
public record WireOptions(
        String token,
        PaginationConfiguration pagination,
        long maxResponseBytes,
        Duration connectTimeout,
        Duration responseTimeout,
        int maxConcurrentRequests,
        Duration maxSlotWait,
        Duration mutationInterval,
        RetryConfiguration retry,
        Map<String, String> defaultHeaders) {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);
    private static final Duration SLOT_WAIT = Duration.ofSeconds(10);
    private static final long MAX_RESPONSE_BYTES = 1024L * 1024;

    public WireOptions {
        requireNonNull(token, "token");
        requireNonNull(pagination, "pagination");
        requireNonNull(connectTimeout, "connectTimeout");
        requireNonNull(responseTimeout, "responseTimeout");
        requireNonNull(maxSlotWait, "maxSlotWait");
        requireNonNull(mutationInterval, "mutationInterval");
        requireNonNull(retry, "retry");
        defaultHeaders = Map.copyOf(requireNonNull(defaultHeaders, "defaultHeaders"));
    }

    /**
     * The settings that keep a test fast: rate-limited requests are retried at once up to two attempts, a rate limit
     * that asks for more than two seconds is not waited for, timeouts are two seconds, a call waits ten seconds for a
     * request slot, and mutations are not paced.
     *
     * @return the default options
     */
    public static WireOptions defaults() {
        return new WireOptions(
                "test-token",
                PaginationConfiguration.defaults(),
                MAX_RESPONSE_BYTES,
                TIMEOUT,
                TIMEOUT,
                100,
                SLOT_WAIT,
                Duration.ZERO,
                fastRetry().build(),
                Map.of());
    }

    /**
     * A retry configuration builder without waits: rate-limit waits and jitter are zero, backoff is at most one
     * millisecond, the clock skew margin is zero, and a rate limit that asks for more than two seconds is not waited
     * for.
     *
     * @return a builder to adjust
     */
    public static RetryConfiguration.Builder fastRetry() {
        return RetryConfiguration.builder()
                .minRateLimitWait(Duration.ZERO)
                .rateLimitJitter(Duration.ZERO)
                .defaultBackoff(Duration.ZERO)
                .maxBackoff(Duration.ofMillis(1))
                .maxRateLimitWait(Duration.ofSeconds(2))
                .clockSkewMargin(Duration.ZERO)
                .maxRateLimitAttempts(2);
    }

    /**
     * The shared client settings of these options: the base URI, the transport limits and timeouts, retry, pagination,
     * the mutation interval and the default headers.
     *
     * @param baseUri the API base of the vendor under test, not the root of the stub server
     * @return applies these options to a settings builder and returns it
     */
    public UnaryOperator<ServiceClientSettings.Builder> settings(final URI baseUri) {
        requireNonNull(baseUri, "baseUri");
        return builder -> builder.baseUri(baseUri)
                .transport(transport -> transport
                        .maxSlotWait(maxSlotWait)
                        .connectTimeout(connectTimeout)
                        .responseTimeout(responseTimeout)
                        .maxResponseBytes(maxResponseBytes)
                        .maxConcurrentRequests(maxConcurrentRequests))
                .retry(retry)
                .pagination(pagination)
                .mutationInterval(mutationInterval)
                .defaultHeaders(HttpHeaders.of(defaultHeaders));
    }

    /** A copy of these options with the given token. */
    public WireOptions withToken(final String token) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    /** A copy of these options with the given pagination settings. */
    public WireOptions withPagination(final PaginationConfiguration pagination) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    /** A copy of these options with the given limit of response body bytes. */
    public WireOptions withMaxResponseBytes(final long maxResponseBytes) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    WireOptions withTimeouts(final Duration connectTimeout, final Duration responseTimeout) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    WireOptions withMaxConcurrentRequests(final int maxConcurrentRequests) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    WireOptions withMaxSlotWait(final Duration maxSlotWait) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    /** A copy of these options with the given least time between two mutations. */
    public WireOptions withMutationInterval(final Duration mutationInterval) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    /** A copy of these options with the given retry settings. */
    public WireOptions withRetry(final RetryConfiguration retry) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }

    WireOptions withDefaultHeaders(final Map<String, String> defaultHeaders) {
        return new WireOptions(
                token,
                pagination,
                maxResponseBytes,
                connectTimeout,
                responseTimeout,
                maxConcurrentRequests,
                maxSlotWait,
                mutationInterval,
                retry,
                defaultHeaders);
    }
}
