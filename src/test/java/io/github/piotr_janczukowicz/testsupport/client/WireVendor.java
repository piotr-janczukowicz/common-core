package io.github.piotr_janczukowicz.testsupport.client;

import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a wire suite needs to know about one vendor client: how to build it over a stub server, how the vendor words its
 * rate limits and errors, and how it walks a list. The suites call it for every vendor-specific detail, so a suite
 * itself names no vendor type.
 *
 * @param <C> the vendor client, closed by the suite
 */
public interface WireVendor<C extends AutoCloseable> {

    /**
     * Creates a client whose API root is {@link #apiRoot()} on {@code server}.
     *
     * @param server the root of the stub server, without a path
     * @param options the settings the client applies; the vendor maps every one of them
     * @return the client
     */
    C client(URI server, WireOptions options);

    /**
     * Returns the caller of a client.
     *
     * @param client the vendor client
     * @return the caller that sends through the stack of the client
     */
    AbstractHttpCaller caller(C client);

    /**
     * Returns the path under which the client sends its requests.
     *
     * @return the API root with a leading slash and no trailing slash
     */
    String apiRoot();

    /**
     * Returns the headers that the client sends with the default options and that a redirect to another origin must
     * drop.
     *
     * @return the header names with the values the client sends
     */
    Map<String, String> credentialHeaders();

    /**
     * Returns the unsuccessful responses the client maps to its exception types. Every case ends the call with the
     * exception, even after the retries of the client.
     *
     * @return the cases
     */
    List<ErrorCase> errorCases();

    /**
     * Returns a response that rejects a request because of a rate limit, in the headers of the vendor.
     *
     * @param retryAfter how long the client must wait before it tries again; zero asks for no wait
     * @param reset when the limit resets
     * @param remaining the requests left in the window
     * @return the response
     */
    StubResponse rateLimited(Duration retryAfter, Instant reset, int remaining);

    /**
     * Returns a successful response that reports the quota of the vendor.
     *
     * @param remaining the requests left in the window
     * @param reset when the window resets
     * @return an empty JSON object with the quota headers
     */
    StubResponse quota(int remaining, Instant reset);

    /**
     * Returns the quota the client read from its latest response.
     *
     * @param client the vendor client
     * @return the quota, or empty when no response reported one
     */
    Optional<?> lastRateLimit(C client);

    /**
     * Starts a list walk over a JSON array of objects with an {@code id}, with the pagination of the client.
     *
     * @param client the vendor client
     * @param call a GET of the list
     * @return the first page
     * @throws IOException if the request fails
     */
    WireList list(C client, HttpCall call) throws IOException;

    /**
     * Returns the exception the client throws when a rate limit outlasts its retries.
     *
     * @return the exception type
     */
    Class<? extends RuntimeException> rateLimitException();

    /**
     * Returns the exception the client throws for a 404 that the call did not expect.
     *
     * @return the exception type
     */
    Class<? extends RuntimeException> notFoundException();
}
