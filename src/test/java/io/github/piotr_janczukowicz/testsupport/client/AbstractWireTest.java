package io.github.piotr_janczukowicz.testsupport.client;

import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.test.http.StubHttpServer;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import io.github.piotr_janczukowicz.testsupport.IntegrationTest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.parallel.ResourceLock;

/**
 * The common ground of the wire suites: a stub server that the clients of the tests send to, a vendor that builds the
 * client, and helpers that put every stub and every journal path under the API root of the vendor.
 *
 * <p>All subclasses in one JVM share {@link #HTTP} and run one after another. A test class has one instance for all its
 * tests, so that parameterized tests can take their cases from the vendor; a subclass must not keep state in fields
 * between tests.
 *
 * @param <C> the vendor client
 */
@IntegrationTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ResourceLock("io.github.piotr_janczukowicz.testsupport.client.AbstractWireTest")
public abstract class AbstractWireTest<C extends AutoCloseable> {

    /** The server the clients of the tests send to; its stubs and journal are reset before each test. */
    @RegisterExtension
    protected static final StubHttpServer HTTP = new StubHttpServer();

    private final List<AutoCloseable> opened = new ArrayList<>();

    /**
     * Returns the vendor under test.
     *
     * @return the vendor, the same one for every call
     */
    protected abstract WireVendor<C> vendor();

    /**
     * Creates a client over {@link #HTTP} with the default options. The suite closes it after the test.
     *
     * @return the client
     */
    protected final C client() {
        return client(WireOptions.defaults());
    }

    /**
     * Creates a client over {@link #HTTP}. The suite closes it after the test.
     *
     * @param options the settings of the client
     * @return the client
     */
    protected final C client(final WireOptions options) {
        final C client = vendor().client(HTTP.baseUri(), options);
        opened.add(client);
        return client;
    }

    /**
     * Creates a client over another server root than {@link #HTTP}'s. The suite closes it after the test.
     *
     * @param server the root of the server, which may have a path
     * @param options the settings of the client
     * @return the client
     */
    protected final C client(final URI server, final WireOptions options) {
        final C client = vendor().client(server, options);
        opened.add(client);
        return client;
    }

    /**
     * Creates the client of a credential case over {@link #HTTP}. The suite closes it after the test.
     *
     * @param credentials the case
     * @return the client
     */
    final C client(final CredentialCase<C> credentials) {
        final C client = credentials.client().apply(HTTP.baseUri());
        opened.add(client);
        return client;
    }

    final Stream<CredentialCase<C>> credentialCases() {
        return vendor().credentialCases().stream();
    }

    /**
     * Returns the caller of a client.
     *
     * @param client a client made by {@link #client()}
     * @return the caller that sends through the stack of the client
     */
    protected final AbstractHttpCaller caller(final C client) {
        return vendor().caller(client);
    }

    /**
     * Prefixes a path with the API root of the vendor.
     *
     * @param path a path that starts with a slash
     * @return the path on the server
     */
    protected final String onServer(final String path) {
        return vendor().apiRoot() + path;
    }

    /**
     * Stubs a path under the API root of the vendor; the responses are served in order and the last one repeats.
     *
     * @param method the method to match
     * @param path a path that starts with a slash, relative to the API root
     * @param responses the responses to serve
     */
    protected final void stub(final HttpMethod method, final String path, final StubResponse... responses) {
        HTTP.stub(method, onServer(path), responses);
    }

    /**
     * Stubs a path under the API root of the vendor for requests that carry the given query parameters.
     *
     * @param method the method to match
     * @param path a path that starts with a slash, relative to the API root
     * @param query the query parameters the request must carry
     * @param responses the responses to serve
     */
    protected final void stub(
            final HttpMethod method,
            final String path,
            final Map<String, String> query,
            final StubResponse... responses) {
        HTTP.stub(method, onServer(path), query, responses);
    }

    /**
     * Returns the requests the server received since the start of the test.
     *
     * @return the journal, oldest first
     */
    protected final List<RecordedRequest> requests() {
        return HTTP.requests();
    }

    /**
     * Counts the requests the server received for a path under the API root of the vendor.
     *
     * @param method the method of the requests
     * @param path a path that starts with a slash, relative to the API root
     * @return the number of matching requests
     */
    protected final long requestCount(final HttpMethod method, final String path) {
        return requests().stream()
                .filter(request -> request.method() == method && request.path().equals(onServer(path)))
                .count();
    }

    /**
     * Returns a 200 response with a JSON body.
     *
     * @param body the JSON text
     * @return the response
     */
    protected static StubResponse json(final String body) {
        return json(200, body);
    }

    /**
     * Returns a response with a JSON body.
     *
     * @param status the status code
     * @param body the JSON text
     * @return the response
     */
    protected static StubResponse json(final int status, final String body) {
        return StubHttpServer.status(status)
                .header("Content-Type", "application/json")
                .body(body.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Returns a GET call.
     *
     * @param path the path of the call, relative to the API root
     * @return the call
     */
    protected static HttpCall get(final String path) {
        return HttpCall.get(path);
    }

    @AfterEach
    final void closeClients() throws Exception {
        ClientClosing.closeAll(opened);
    }
}
