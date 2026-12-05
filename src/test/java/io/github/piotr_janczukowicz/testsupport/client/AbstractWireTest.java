package io.github.piotr_janczukowicz.testsupport.client;

import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.test.http.StubHttpServer;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import io.github.piotr_janczukowicz.testsupport.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.parallel.ResourceLock;

/**
 * The common ground of the wire suites: a stub server that the clients of the tests send to, a vendor that builds the
 * client, and helpers that put every stub and every journal path under the API root of the vendor.
 *
 * <p>All subclasses in one JVM share {@link #HTTP} and run one after another.
 *
 * @param <C> the vendor client
 */
@IntegrationTest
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

    protected final void stub(final HttpMethod method, final String path, final StubResponse... responses) {
        HTTP.stub(method, onServer(path), responses);
    }

    protected final void stub(
            final HttpMethod method,
            final String path,
            final Map<String, String> query,
            final StubResponse... responses) {
        HTTP.stub(method, onServer(path), query, responses);
    }

    protected final List<RecordedRequest> requests() {
        return HTTP.requests();
    }

    protected final long requestCount(final HttpMethod method, final String path) {
        return requests().stream()
                .filter(request -> request.method() == method && request.path().equals(onServer(path)))
                .count();
    }

    protected static StubResponse json(final String body) {
        return json(200, body);
    }

    protected static StubResponse json(final int status, final String body) {
        return StubHttpServer.status(status)
                .header("Content-Type", "application/json")
                .body(body.getBytes(StandardCharsets.UTF_8));
    }

    protected static HttpCall get(final String path) {
        return HttpCall.get(path);
    }

    @AfterEach
    final void closeClients() throws Exception {
        for (final AutoCloseable client : opened) {
            client.close();
        }
        opened.clear();
    }
}
