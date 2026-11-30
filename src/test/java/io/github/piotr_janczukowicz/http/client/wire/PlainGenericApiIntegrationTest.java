package io.github.piotr_janczukowicz.http.client.wire;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.client.HttpGenericApi;
import io.github.piotr_janczukowicz.http.client.HttpGenericRequest;
import io.github.piotr_janczukowicz.http.client.internal.HttpGenericRequests;
import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import io.github.piotr_janczukowicz.testsupport.client.AbstractGenericApiIntegrationTest;
import io.github.piotr_janczukowicz.testsupport.client.CredentialCase;
import io.github.piotr_janczukowicz.testsupport.client.WireOptions;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

class PlainGenericApiIntegrationTest
        extends AbstractGenericApiIntegrationTest<PlainClient, PlainGenericApiIntegrationTest.PlainRequest> {

    @Override
    protected PlainClient client(final URI server, final WireOptions options) {
        return PlainWireVendor.INSTANCE.client(server, options);
    }

    @Override
    protected HttpGenericApi<PlainRequest> api(final PlainClient client) {
        return new PlainApi(PlainWireVendor.INSTANCE.caller(client));
    }

    @Override
    protected PlainRequest request(
            final HttpMethod method,
            final String path,
            final List<String> pathVariables,
            final Map<String, List<String>> query,
            final HttpHeaders headers,
            final @Nullable HttpBody body) {
        return new PlainRequest(method, path, pathVariables, query, headers, body);
    }

    @Override
    protected String apiRoot() {
        return PlainWireVendor.INSTANCE.apiRoot();
    }

    @Override
    protected List<CredentialCase<PlainClient>> credentialCases() {
        return PlainWireVendor.INSTANCE.credentialCases();
    }

    @Override
    protected StubResponse rateLimitedResponse() {
        return PlainWireVendor.INSTANCE.rateLimited(Duration.ZERO, Instant.now(), 0);
    }

    @Override
    protected Class<HttpException> notFoundException() {
        return HttpException.class;
    }

    @Override
    protected Class<HttpException> badRequestException() {
        return HttpException.class;
    }

    record PlainRequest(
            HttpMethod method,
            String path,
            List<String> pathVariables,
            Map<String, List<String>> query,
            HttpHeaders headers,
            @Nullable HttpBody body)
            implements HttpGenericRequest {

        PlainRequest {
            HttpGenericRequests.requirePath(path);
            query = HttpUris.unmodifiableQueryValues(query);
        }
    }

    private static final class PlainApi extends HttpGenericApi<PlainRequest> {

        private PlainApi(final AbstractHttpCaller caller) {
            super(caller);
        }
    }
}
