package io.github.piotr_janczukowicz.test.http;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.LOCATION;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.http.HttpHeader;
import com.github.tomakehurst.wiremock.http.HttpHeaders;
import com.github.tomakehurst.wiremock.http.RequestListener;
import com.github.tomakehurst.wiremock.matching.RequestPattern;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;
import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpStatus;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.zip.GZIPOutputStream;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullUnmarked;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

@NullUnmarked
public final class StubHttpServer implements BeforeAllCallback, AfterAllCallback, BeforeEachCallback {

    private final String bindAddress;
    private final WireMockServer server;
    private final AtomicInteger sequences = new AtomicInteger();

    public StubHttpServer() {
        this("127.0.0.1");
    }

    public StubHttpServer(final String bindAddress) {
        this.bindAddress = requireNonNull(bindAddress, "bindAddress");
        this.server = new WireMockServer(wireMockConfig().dynamicPort().bindAddress(bindAddress));
    }

    public URI baseUri() {
        ensureStarted();
        return URI.create("http://" + bindAddress + ":" + server.port());
    }

    public URI uri(final String path) {
        return URI.create(baseUri() + normalize(path));
    }

    public static StubResponse status(final int status) {
        return new StubResponse().status(status);
    }

    public static StubResponse status(final HttpStatus status) {
        requireNonNull(status, "status");
        return status(status.code());
    }

    /**
     * Returns a response that resets the connection. A fault replaces the whole response: the status, headers and body
     * of the same stub are not sent.
     *
     * @return the response
     */
    public static StubResponse connectionReset() {
        return new StubResponse().connectionReset();
    }

    /**
     * Returns a response that closes the connection without a status line, as a fault does.
     *
     * @return the response
     */
    public static StubResponse emptyResponse() {
        return new StubResponse().fault(Fault.EMPTY_RESPONSE);
    }

    /**
     * Returns a response whose chunked body breaks off after the headers, as a fault does.
     *
     * @return the response
     */
    public static StubResponse malformedChunk() {
        return new StubResponse().fault(Fault.MALFORMED_RESPONSE_CHUNK);
    }

    /**
     * Creates a server that is another origin than this one: it listens on another port and under another host name.
     *
     * @return a server that is not started yet
     */
    public StubHttpServer secondOrigin() {
        return new StubHttpServer("localhost".equals(bindAddress) ? "127.0.0.1" : "localhost");
    }

    public void stub(final HttpMethod method, final String path, final int status) {
        stub(method, path, status(status));
    }

    public void stub(final HttpMethod method, final String path, final StubResponse... responses) {
        requireNonNull(method, "method");
        requireNonNull(responses, "responses");
        stubAll(() -> requestFor(method, path), responses);
    }

    public void stub(
            final HttpMethod method,
            final String path,
            final Map<String, String> query,
            final StubResponse... responses) {
        requireNonNull(method, "method");
        requireNonNull(query, "query");
        requireNonNull(responses, "responses");
        query.forEach((name, value) -> {
            requireNonNull(name, "query name");
            requireNonNull(value, "query value");
        });
        stubAll(
                () -> {
                    final MappingBuilder request = requestFor(method, path);
                    query.forEach((name, value) -> request.withQueryParam(name, equalTo(value)));
                    return request;
                },
                responses);
    }

    public List<RecordedRequest> requests() {
        ensureStarted();
        final List<ServeEvent> events = new ArrayList<>(server.getAllServeEvents());
        final List<RecordedRequest> recorded = new ArrayList<>(events.size());
        for (int i = events.size() - 1; i >= 0; i--) {
            recorded.add(RecordedRequest.of(events.get(i)));
        }
        return List.copyOf(recorded);
    }

    /**
     * Returns the most requests the server had in progress at the same moment since its last reset. A request is in
     * progress from its arrival until its response is sent, so a delayed response counts for the whole delay.
     *
     * @return the peak number of simultaneous requests, zero when none arrived
     */
    public int maxConcurrentRequests() {
        ensureStarted();
        final List<long[]> edges = new ArrayList<>();
        for (final ServeEvent event : server.getAllServeEvents()) {
            final long start = event.getRequest().getLoggedDate().getTime();
            final Integer total =
                    event.getTiming() == null ? null : event.getTiming().getTotalTime();
            final long end = total == null ? Long.MAX_VALUE : start + total;
            edges.add(new long[] {start, 1});
            edges.add(new long[] {end, -1});
        }
        edges.sort((left, right) ->
                left[0] != right[0] ? Long.compare(left[0], right[0]) : Long.compare(left[1], right[1]));
        int current = 0;
        int peak = 0;
        for (final long[] edge : edges) {
            current += (int) edge[1];
            peak = Math.max(peak, current);
        }
        return peak;
    }

    private void stubAll(final Supplier<MappingBuilder> request, final StubResponse... responses) {
        if (responses.length == 0) {
            throw new IllegalArgumentException("responses must not be empty");
        }
        ensureStarted();

        if (responses.length == 1) {
            server.stubFor(request.get().willReturn(responses[0].toResponse()));
            return;
        }

        final String scenario = "sequence-" + sequences.incrementAndGet();
        String fromState = Scenario.STARTED;
        for (int i = 0; i < responses.length; i++) {
            final String toState = String.valueOf(i + 1);
            server.stubFor(request.get()
                    .inScenario(scenario)
                    .whenScenarioStateIs(fromState)
                    .willSetStateTo(toState)
                    .willReturn(responses[i].toResponse()));
            fromState = toState;
        }
    }

    public void stubRedirect(final String path, final String location, final int status) {
        requireNonNull(location, "location");
        stub(HttpMethod.GET, path, status(status).header(LOCATION, location));
    }

    public void verifyRequested(final HttpMethod method, final String path) {
        verifyRequested(method, path, 1);
    }

    public void verifyRequested(final HttpMethod method, final String path, final int times) {
        requireNonNull(method, "method");
        ensureStarted();
        server.verify(times, pattern(method, path));
    }

    public void awaitRequested(final HttpMethod method, final String path, final Duration timeout)
            throws InterruptedException {
        requireNonNull(method, "method");
        requireNonNull(timeout, "timeout");
        ensureStarted();
        final RequestPattern requestPattern = pattern(method, path).build();
        final CountDownLatch requested = new CountDownLatch(1);
        final RequestListener listener = (request, response) -> {
            if (requestPattern.match(request).isExactMatch()) {
                requested.countDown();
            }
        };
        server.addMockServiceRequestListener(listener);
        if (server.countRequestsMatching(requestPattern).getCount() == 0
                && !requested.await(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
            throw new IllegalStateException("no " + method + " " + path + " request within " + timeout);
        }
    }

    public void verifyHeader(final HttpMethod method, final String path, final String name, final String value) {
        requireNonNull(method, "method");
        requireNonNull(name, "name");
        requireNonNull(value, "value");
        ensureStarted();
        server.verify(pattern(method, path).withHeader(name, equalTo(value)));
    }

    public void verifyNoHeader(final HttpMethod method, final String path, final String name) {
        requireNonNull(method, "method");
        requireNonNull(name, "name");
        ensureStarted();
        server.verify(pattern(method, path).withHeader(name, absent()));
    }

    public void verifyQueryParam(final HttpMethod method, final String path, final String name, final String value) {
        requireNonNull(method, "method");
        requireNonNull(name, "name");
        requireNonNull(value, "value");
        ensureStarted();
        server.verify(pattern(method, path).withQueryParam(name, equalTo(value)));
    }

    public void verifyNoQueryParam(final HttpMethod method, final String path, final String name) {
        requireNonNull(method, "method");
        requireNonNull(name, "name");
        ensureStarted();
        server.verify(pattern(method, path).withQueryParam(name, absent()));
    }

    public void verifyAbsentBody(final HttpMethod method, final String path) {
        requireNonNull(method, "method");
        ensureStarted();
        server.verify(pattern(method, path).withRequestBody(absent()));
    }

    public void verifyBody(final HttpMethod method, final String path, final String body) {
        requireNonNull(method, "method");
        requireNonNull(body, "body");
        ensureStarted();
        server.verify(pattern(method, path).withRequestBody(equalTo(body)));
    }

    public void verifyBody(final HttpMethod method, final String path, final byte[] body) {
        requireNonNull(method, "method");
        requireNonNull(body, "body");
        ensureStarted();
        server.verify(pattern(method, path).withRequestBody(binaryEqualTo(body)));
    }

    @Override
    public void beforeAll(final @NonNull ExtensionContext context) {
        ensureStarted();
    }

    @Override
    public void beforeEach(final @NonNull ExtensionContext context) {
        ensureStarted();
        sequences.set(0);
        server.resetAll();
    }

    @Override
    public void afterAll(final @NonNull ExtensionContext context) {
        server.stop();
    }

    private void ensureStarted() {
        if (!server.isRunning()) {
            server.start();
        }
    }

    private static MappingBuilder requestFor(final HttpMethod method, final String path) {
        return request(method.name(), urlPathEqualTo(normalize(path)));
    }

    private static RequestPatternBuilder pattern(final HttpMethod method, final String path) {
        return requestedFor(method.name(), urlPathEqualTo(normalize(path)));
    }

    private static String normalize(final String path) {
        requireNonNull(path, "path");
        return path.startsWith("/") ? path : "/" + path;
    }

    public static final class StubResponse {

        private int status = HttpStatus.OK.code();
        private final Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        private HttpBody body = HttpBody.absent();
        private Duration delay;
        private Duration chunkedDribbleDelay;
        private int chunkCount;
        private Fault fault;

        private StubResponse() {}

        public StubResponse status(final int status) {
            this.status = status;
            return this;
        }

        public StubResponse header(final String name, final String value) {
            requireNonNull(name, "name");
            requireNonNull(value, "value");
            headers.put(name, new ArrayList<>(List.of(value)));
            return this;
        }

        public StubResponse addHeader(final String name, final String value) {
            requireNonNull(name, "name");
            requireNonNull(value, "value");
            headers.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
            return this;
        }

        public StubResponse body(final byte[] bytes) {
            this.body = HttpBody.of(bytes);
            return this;
        }

        public StubResponse delay(final Duration delay) {
            this.delay = requireNonNull(delay, "delay");
            return this;
        }

        public StubResponse chunkedDribbleDelay(final int chunks, final Duration total) {
            this.chunkCount = chunks;
            this.chunkedDribbleDelay = requireNonNull(total, "total");
            return this;
        }

        public StubResponse connectionReset() {
            return fault(Fault.CONNECTION_RESET_BY_PEER);
        }

        public StubResponse gzipBody(final byte[] bytes) {
            requireNonNull(bytes, "bytes");
            final ByteArrayOutputStream compressed = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
                gzip.write(bytes);
            } catch (final IOException failure) {
                throw new UncheckedIOException(failure);
            }
            return header("Content-Encoding", "gzip").body(compressed.toByteArray());
        }

        private StubResponse fault(final Fault fault) {
            this.fault = fault;
            return this;
        }

        private ResponseDefinitionBuilder toResponse() {
            if (fault != null) {
                return aResponse().withFault(fault);
            }

            final ResponseDefinitionBuilder response = aResponse().withStatus(status);
            headers.forEach((name, values) -> response.withHeader(name, values.toArray(String[]::new)));
            if (!body.isAbsent()) {
                response.withBody(body.bytes());
            }
            if (delay != null) {
                response.withFixedDelay((int) delay.toMillis());
            }
            if (chunkedDribbleDelay != null) {
                response.withChunkedDribbleDelay(chunkCount, (int) chunkedDribbleDelay.toMillis());
            }
            return response;
        }
    }

    public record RecordedRequest(
            HttpMethod method,
            String path,
            String rawQuery,
            Map<String, List<String>> headers,
            byte[] body,
            Instant receivedAt) {

        public Optional<String> header(final String name) {
            requireNonNull(name, "name");
            return headers.entrySet().stream()
                    .filter(entry -> entry.getKey().equalsIgnoreCase(name))
                    .findFirst()
                    .flatMap(entry -> entry.getValue().stream().findFirst());
        }

        public String bodyText() {
            return new String(body, StandardCharsets.UTF_8);
        }

        private static RecordedRequest of(final ServeEvent event) {
            final var request = event.getRequest();
            final String url = request.getUrl();
            final int split = url.indexOf('?');
            final HttpHeaders requestHeaders = request.getHeaders();
            final Map<String, List<String>> headers = new LinkedHashMap<>();
            for (final HttpHeader header : requestHeaders.all()) {
                headers.put(header.key(), List.copyOf(header.values()));
            }
            return new RecordedRequest(
                    HttpMethod.valueOf(request.getMethod().getName()),
                    split < 0 ? url : url.substring(0, split),
                    split < 0 ? "" : url.substring(split + 1),
                    Map.copyOf(headers),
                    request.getBody(),
                    request.getLoggedDate().toInstant());
        }
    }
}
