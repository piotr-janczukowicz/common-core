package io.github.piotr_janczukowicz.http.client.wire;

import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.piotr_janczukowicz.http.HttpErrorBodies;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpClientCaller;
import io.github.piotr_janczukowicz.http.client.HttpClientConfiguration;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProviders;
import io.github.piotr_janczukowicz.http.client.internal.ClientStack;
import io.github.piotr_janczukowicz.http.client.internal.ErrorBodyReader;
import io.github.piotr_janczukowicz.http.client.internal.ErrorBodyReader.ErrorBody;
import io.github.piotr_janczukowicz.http.client.internal.RateLimitHeaders;
import io.github.piotr_janczukowicz.http.transport.ConditionalCacheConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransportConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransports;
import io.github.piotr_janczukowicz.http.transport.RetryingHttpTransport;
import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.pagination.AbstractPage;
import io.github.piotr_janczukowicz.pagination.PageWalk;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.internal.ListShape;
import io.github.piotr_janczukowicz.pagination.internal.ListWalks;
import io.github.piotr_janczukowicz.pagination.internal.NextPages;
import io.github.piotr_janczukowicz.pagination.internal.PageBody;
import io.github.piotr_janczukowicz.pagination.internal.PageDecoders;
import io.github.piotr_janczukowicz.pagination.internal.PageQuery;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import io.github.piotr_janczukowicz.test.model.TestErrorBody;
import io.github.piotr_janczukowicz.testsupport.client.CredentialCase;
import io.github.piotr_janczukowicz.testsupport.client.ErrorCase;
import io.github.piotr_janczukowicz.testsupport.client.WireList;
import io.github.piotr_janczukowicz.testsupport.client.WireOptions;
import io.github.piotr_janczukowicz.testsupport.client.WireVendor;
import io.github.piotr_janczukowicz.testsupport.model.TestItem;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

final class PlainWireVendor implements WireVendor<PlainWireVendor.PlainClient> {

    static final PlainWireVendor INSTANCE = new PlainWireVendor();

    private static final String API_ROOT = "/api/v1";
    private static final JsonCodec CODEC = PlainJsonCodec.create();
    private static final PlainRateLimitDetector DETECTOR = new PlainRateLimitDetector();
    private static final ListShape<Kind, TestItem, Void> SHAPE = ListShape.of(
            Kind.NONE,
            Set.of(Kind.PAGE),
            PageDecoders.array(JsonTypes.listOf(TestItem.class)),
            PaginationConfiguration.MAX_PER_PAGE);

    private PlainWireVendor() {}

    @Override
    public PlainClient client(final URI server, final WireOptions options) {
        final HttpTransportConfiguration transport = HttpTransportConfiguration.builder()
                .maxSlotWait(options.maxSlotWait())
                .connectTimeout(options.connectTimeout())
                .responseTimeout(options.responseTimeout())
                .maxResponseBytes(options.maxResponseBytes())
                .maxConcurrentRequests(options.maxConcurrentRequests())
                .build();
        final URI base = URI.create(server + API_ROOT + "/");
        final HttpTransport stack = ClientStack.assemble(
                HttpTransports.create(transport),
                transport,
                options.retry(),
                DETECTOR,
                options.mutationInterval(),
                ConditionalCacheConfiguration.defaults(),
                Set.of("Authorization"),
                RetryingHttpTransport::new,
                "Plain",
                base);
        final AtomicReference<RateLimitHeaders> quota = new AtomicReference<>();
        final HttpClient http = HttpClient.builder(
                        stack,
                        HttpClientConfiguration.builder(base)
                                .defaultHeaders(HttpHeaders.of(options.defaultHeaders()))
                                .build())
                .auth(AuthenticationProviders.bearer(options.token()))
                .errorMapper(PlainWireVendor::mapError)
                .responseHeadersObserver(headers -> RateLimitHeaders.read(
                                headers,
                                PlainRateLimitDetector.LIMIT,
                                PlainRateLimitDetector.REMAINING,
                                PlainRateLimitDetector.RESET)
                        .ifPresent(quota::set))
                .build();
        return new PlainClient(http, new HttpClientCaller(http, CODEC), options, quota);
    }

    private static HttpException mapError(final HttpMethod method, final HttpResponse response, final URI uri) {
        final ErrorBody<TestErrorBody> error = ErrorBodyReader.read(response, CODEC, TestErrorBody.class, "Plain");
        final String message = error.body() == null || error.body().message() == null
                ? error.fallbackMessage()
                : error.body().message();
        return new HttpException(
                response.statusCode(),
                HttpErrorBodies.scrubbed(HttpErrorBodies.truncated(message)),
                error.rawBody(),
                response.headers(),
                method,
                uri);
    }

    @Override
    public String graphqlPath() {
        return API_ROOT + "/graphql";
    }

    @Override
    public HttpCall graphqlCall(final PlainClient client) {
        return HttpCall.post("graphql");
    }

    @Override
    public AbstractHttpCaller caller(final PlainClient client) {
        return client.caller();
    }

    @Override
    public String apiRoot() {
        return API_ROOT;
    }

    @Override
    public List<CredentialCase<PlainClient>> credentialCases() {
        return List.of(new CredentialCase<>(
                "bearer",
                server -> client(server, WireOptions.defaults()),
                Map.of("Authorization", "Bearer " + WireOptions.defaults().token())));
    }

    @Override
    public List<ErrorCase> errorCases() {
        return Stream.of(400, 401, 403, 404, 409, 410, 422, 429, 500, 502, 503)
                .flatMap(code -> Stream.of(
                        new ErrorCase(
                                code + " with a body",
                                code,
                                Map.of("Content-Type", "application/json"),
                                "{\"message\":\"failed-" + code + "\"}",
                                HttpException.class,
                                "failed-" + code),
                        new ErrorCase(
                                code + " without a body", code, Map.of(), "", HttpException.class, "HTTP " + code)))
                .toList();
    }

    @Override
    public StubResponse rateLimited(final Duration retryAfter, final Instant reset, final int remaining) {
        return status(429)
                .header("Retry-After", String.valueOf(retryAfter.toSeconds()))
                .header(PlainRateLimitDetector.LIMIT, "60")
                .header(PlainRateLimitDetector.REMAINING, String.valueOf(remaining))
                .header(PlainRateLimitDetector.RESET, String.valueOf(reset.getEpochSecond()));
    }

    @Override
    public StubResponse quota(final int remaining, final Instant reset) {
        return status(200)
                .header("Content-Type", "application/json")
                .header(PlainRateLimitDetector.LIMIT, "60")
                .header(PlainRateLimitDetector.REMAINING, String.valueOf(remaining))
                .header(PlainRateLimitDetector.RESET, String.valueOf(reset.getEpochSecond()))
                .body("{}".getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public OptionalInt lastRemaining(final PlainClient client) {
        final RateLimitHeaders quota = client.quota().get();
        return quota == null ? OptionalInt.empty() : OptionalInt.of(quota.remaining());
    }

    @Override
    public WireList list(final PlainClient client, final HttpCall call) throws IOException {
        final PageQuery query =
                ListWalks.pageQuery(parameters -> parameters.put("page", "1"), OptionalInt.empty(), false, 1);
        final Page first = ListWalks.start(
                client.http(),
                CODEC,
                client.options().pagination(),
                call,
                Kind.PAGE,
                false,
                query,
                SHAPE,
                NextPages.link(),
                Page::new);
        return new PlainList(first);
    }

    @Override
    public void checkRateLimitException(final HttpException thrown, final Instant reset) {
        assertThat(thrown.headers().get(PlainRateLimitDetector.RESET)).contains(String.valueOf(reset.getEpochSecond()));
    }

    @Override
    public Class<HttpException> rateLimitException() {
        return HttpException.class;
    }

    @Override
    public Map<String, String> standardHeaders() {
        return Map.of();
    }

    @Override
    public Class<HttpException> apiException() {
        return HttpException.class;
    }

    @Override
    public Class<HttpException> notFoundException() {
        return HttpException.class;
    }

    enum Kind {
        NONE,
        PAGE
    }

    record PlainClient(
            HttpClient http, HttpClientCaller caller, WireOptions options, AtomicReference<RateLimitHeaders> quota)
            implements AutoCloseable {

        @Override
        public void close() {
            http.close();
        }
    }

    static final class Page extends AbstractPage<TestItem, Page> {

        Page(final PageBody<TestItem, Void> body, final PageWalk<Page> walk, final int pageCount) {
            super(body.items(), body.totalCount(), walk, pageCount);
        }

        @Override
        protected Page self() {
            return this;
        }
    }

    private record PlainList(Page page) implements WireList {

        @Override
        public List<Long> ids() {
            return page.items().stream().map(TestItem::id).toList();
        }

        @Override
        public int pageCount() {
            return page.pageCount();
        }

        @Override
        public Optional<WireList> next() throws IOException {
            return page.next().map(PlainList::new);
        }

        @Override
        public List<Long> all() throws IOException {
            return page.all().stream().map(TestItem::id).toList();
        }

        @Override
        public Stream<Long> stream() {
            return page.stream().map(TestItem::id);
        }
    }
}
