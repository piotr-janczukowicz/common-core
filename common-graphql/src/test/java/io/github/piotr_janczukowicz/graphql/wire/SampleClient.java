package io.github.piotr_janczukowicz.graphql.wire;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpClientCaller;
import io.github.piotr_janczukowicz.http.client.HttpClientConfiguration;
import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProviders;
import io.github.piotr_janczukowicz.http.testsupport.WireOptions;
import io.github.piotr_janczukowicz.http.transport.ConcurrencyLimitingHttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransportConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransports;
import io.github.piotr_janczukowicz.http.transport.MutationPacingHttpTransport;
import io.github.piotr_janczukowicz.http.transport.RateLimitDetector;
import io.github.piotr_janczukowicz.http.transport.RetryingHttpTransport;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import java.net.URI;

record SampleClient(HttpClient http, HttpClientCaller caller, WireOptions options) implements AutoCloseable {

    private static final String API_ROOT = "/api/v1";

    static SampleClient of(final URI server, final WireOptions options) {
        final HttpTransportConfiguration transport = HttpTransportConfiguration.builder()
                .maxSlotWait(options.maxSlotWait())
                .connectTimeout(options.connectTimeout())
                .responseTimeout(options.responseTimeout())
                .maxResponseBytes(options.maxResponseBytes())
                .maxConcurrentRequests(options.maxConcurrentRequests())
                .build();
        final HttpTransport limited = new ConcurrencyLimitingHttpTransport(
                HttpTransports.create(transport), transport.maxConcurrentRequests(), transport.maxSlotWait());
        final HttpTransport paced = MutationPacingHttpTransport.pacedBy(limited, options.mutationInterval());
        final HttpTransport stack = new RetryingHttpTransport(paced, options.retry(), RateLimitDetector.defaults());
        final URI base = URI.create(server + API_ROOT + "/");
        final HttpClientConfiguration configuration = HttpClientConfiguration.builder(base)
                .defaultHeaders(HttpHeaders.of(options.defaultHeaders()))
                .build();
        final HttpClient http = HttpClient.builder(stack, configuration)
                .auth(AuthenticationProviders.bearer(options.token()))
                .build();
        return new SampleClient(http, new HttpClientCaller(http, PlainJsonCodec.create()), options);
    }

    @Override
    public void close() {
        http.close();
    }
}
