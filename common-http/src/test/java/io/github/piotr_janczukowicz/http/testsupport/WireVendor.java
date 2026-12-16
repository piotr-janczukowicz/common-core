package io.github.piotr_janczukowicz.http.testsupport;

import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import tools.jackson.core.io.JsonStringEncoder;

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
     * Returns the ways the client authenticates. Every case sends credentials that a redirect to another origin must
     * drop and that key the conditional cache; a call that sets the same headers itself replaces them.
     *
     * @return the cases, at least one
     */
    List<CredentialCase<C>> credentialCases();

    /**
     * Returns the path of the GraphQL endpoint on a server whose root has no path.
     *
     * @return the path with a leading slash and no trailing slash
     */
    String graphqlPath();

    /**
     * Returns the call to the GraphQL endpoint of a client, without a body.
     *
     * @param client the vendor client
     * @return a {@code POST} call to the endpoint
     */
    HttpCall graphqlCall(C client);

    /**
     * Tells whether the GraphQL endpoint lies below the path of the server root of the client, as it does when an
     * instance runs under a relative URL root. A vendor whose endpoint is on the host root answers {@code false}.
     *
     * @return {@code true} if the endpoint keeps the path of the server root
     */
    default boolean graphqlKeepsServerPath() {
        return true;
    }

    /**
     * Returns the headers, other than credentials, that every request of a default client carries and that a redirect
     * to another origin keeps.
     *
     * @return the header names with their values
     */
    Map<String, String> standardHeaders();

    /**
     * Returns the body of an error response whose message the client puts in its exception. The default is the flat
     * {@code {"message": ...}} object; a vendor whose error bodies have another shape overrides it.
     *
     * @param message the message to carry; it is escaped as JSON text
     * @return the JSON body, with the message in the place where the vendor reports it
     */
    default String errorBody(final String message) {
        return "{\"message\":\"" + new String(JsonStringEncoder.getInstance().quoteAsCharArray(message)) + "\"}";
    }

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
     * @param retryAfter how long the client must wait before it tries again; a zero is written the way the vendor asks
     *     for no wait, for example by leaving the header out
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
     * Returns the remaining requests of the quota that the client read from its latest response.
     *
     * @param client the vendor client
     * @return the remaining requests, or empty when no response reported a quota
     */
    OptionalInt lastRemaining(C client);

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
     * Asserts the vendor details of the exception that the client throws when a rate limit outlasts its retries.
     *
     * @param thrown the exception, of type {@link #rateLimitException()}
     * @param reset the reset time of the response that caused it
     */
    void checkRateLimitException(HttpException thrown, Instant reset);

    /**
     * Returns the exception the client throws when a rate limit outlasts its retries.
     *
     * @return the exception type
     */
    Class<? extends HttpException> rateLimitException();

    /**
     * Returns the base exception of the vendor, which the client throws for every unsuccessful answer that has no more
     * specific type.
     *
     * @return the exception type
     */
    Class<? extends HttpException> apiException();

    /**
     * Returns the exception the client throws for a 404 that the call did not expect.
     *
     * @return the exception type
     */
    Class<? extends HttpException> notFoundException();
}
