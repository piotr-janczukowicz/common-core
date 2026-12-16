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
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings;
import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProviders;
import io.github.piotr_janczukowicz.http.client.internal.ClientStack;
import io.github.piotr_janczukowicz.http.client.internal.ErrorBodyReader;
import io.github.piotr_janczukowicz.http.client.internal.ErrorBodyReader.ErrorBody;
import io.github.piotr_janczukowicz.http.client.internal.HttpOriginGuard;
import io.github.piotr_janczukowicz.http.client.internal.RateLimitHeaders;
import io.github.piotr_janczukowicz.http.client.internal.RateLimitTracker;
import io.github.piotr_janczukowicz.http.client.internal.ServiceClient;
import io.github.piotr_janczukowicz.http.testsupport.CredentialCase;
import io.github.piotr_janczukowicz.http.testsupport.ErrorCase;
import io.github.piotr_janczukowicz.http.testsupport.WireList;
import io.github.piotr_janczukowicz.http.testsupport.WireOptions;
import io.github.piotr_janczukowicz.http.testsupport.WireVendor;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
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
import io.github.piotr_janczukowicz.pagination.internal.PageFactory;
import io.github.piotr_janczukowicz.pagination.internal.PageFactoryHolder;
import io.github.piotr_janczukowicz.pagination.internal.PageQuery;
import io.github.piotr_janczukowicz.pagination.internal.PageRequestBinding;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import io.github.piotr_janczukowicz.test.model.TestErrorBody;
import io.github.piotr_janczukowicz.testsupport.model.TestItem;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.UnaryOperator;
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
    private static final String RESOURCE = "X-RateLimit-Resource";
    private static final String DEFAULT_RESOURCE = "core";
    private static final ServiceClient.Profile<PlainQuota> PROFILE = new ServiceClient.Profile<>(
            "Plain",
            Set.of(),
            Set.of("Authorization"),
            new PlainQuotaReader(),
            (headers, receivedAt) -> readQuota(headers),
            headers -> {});
    private static final ServiceClientSettings.Defaults DEFAULTS = new ServiceClientSettings.Defaults(
            URI.create("http://localhost/"), UnaryOperator.identity(), Duration.ZERO);
    private static final PlainBinding BINDING = new PlainBinding();
    private static final PageFactoryHolder<PageFactory<PageBody<TestItem, Void>, Page>> PAGES =
            new PageFactoryHolder<>(() -> initialize(Page.class));

    private PlainWireVendor() {}

    @Override
    public PlainClient client(final URI server, final WireOptions options) {
        final ServiceClientSettings settings = options.settings(URI.create(server + API_ROOT + "/"))
                .apply(ServiceClientSettings.builder(DEFAULTS))
                .build();
        return ClientStack.assembleClient(
                HttpTransports.create(settings.transport()),
                settings,
                DETECTOR,
                PROFILE,
                RetryingHttpTransport::new,
                stack -> newClient(stack, settings, options.token()));
    }

    private static PlainClient newClient(
            final HttpTransport stack, final ServiceClientSettings settings, final String token) {
        final RateLimitTracker<PlainQuota> tracker = ServiceClient.tracker(PROFILE, Clock.systemUTC(), null);
        final HttpClient.Builder http = ServiceClient.http(
                stack,
                settings.baseUri(),
                settings.defaultHeaders(),
                new HttpOriginGuard(settings.baseUri()),
                PlainWireVendor::mapError,
                AuthenticationProviders.bearer(token),
                PROFILE,
                tracker,
                settings.callObserver());
        return new PlainClient(http, settings.pagination(), tracker);
    }

    private static Optional<PlainQuota> readQuota(final HttpHeaders headers) {
        return RateLimitHeaders.read(
                        headers,
                        PlainRateLimitDetector.LIMIT,
                        PlainRateLimitDetector.REMAINING,
                        PlainRateLimitDetector.RESET)
                .map(quota -> new PlainQuota(
                        RateLimitHeaders.name(headers, RESOURCE, DEFAULT_RESOURCE),
                        quota.limit(),
                        quota.remaining(),
                        quota.resetAt()));
    }

    private static HttpException mapError(final HttpMethod method, final HttpResponse response, final URI uri) {
        final ErrorBody<TestErrorBody> error = ErrorBodyReader.read(response, CODEC, TestErrorBody.class, "Plain");
        final String message = error.body() == null || error.body().message() == null
                ? error.fallbackMessage()
                : error.body().message();
        return new HttpException(
                response.statusCode(),
                HttpErrorBodies.truncated(message),
                error.rawBody(),
                response.headers(),
                method,
                uri);
    }

    private static void initialize(final Class<?> type) {
        try {
            MethodHandles.lookup().ensureInitialized(type);
        } catch (final IllegalAccessException denied) {
            throw new IllegalStateException("Cannot initialize " + type.getName(), denied);
        }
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
        return new HttpClientCaller(client, CODEC);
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
        return client.lastRateLimit()
                .map(quota -> OptionalInt.of(quota.remaining()))
                .orElseGet(OptionalInt::empty);
    }

    @Override
    public WireList list(final PlainClient client, final HttpCall call) throws IOException {
        final Page first = ListWalks.start(
                client,
                CODEC,
                client.pagination(),
                call,
                new PageRequest(1),
                BINDING,
                SHAPE,
                NextPages.link(),
                PAGES.get());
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

    record PageRequest(int page) {}

    record PlainQuota(String name, int limit, int remaining, Instant resetAt) {}

    static final class PlainClient extends ServiceClient<PlainQuota> {

        PlainClient(
                final HttpClient.Builder http,
                final PaginationConfiguration pagination,
                final RateLimitTracker<PlainQuota> rateLimits) {
            super(http, pagination, rateLimits);
        }
    }

    private static final class PlainQuotaReader implements RateLimitTracker.Reader<PlainQuota> {

        @Override
        public String name(final PlainQuota snapshot) {
            return snapshot.name();
        }

        @Override
        public int limit(final PlainQuota snapshot) {
            return snapshot.limit();
        }

        @Override
        public int remaining(final PlainQuota snapshot) {
            return snapshot.remaining();
        }

        @Override
        public Instant resetAt(final PlainQuota snapshot) {
            return snapshot.resetAt();
        }
    }

    private static final class PlainBinding implements PageRequestBinding<PageRequest, Kind> {

        @Override
        public Kind none() {
            return Kind.NONE;
        }

        @Override
        public Kind kindOf(final PageRequest request) {
            return Kind.PAGE;
        }

        @Override
        public OptionalInt pageSize(final PageRequest request) {
            return OptionalInt.empty();
        }

        @Override
        public void addQuery(final PageRequest request, final Map<String, String> query) {
            query.put("page", String.valueOf(request.page()));
        }

        @Override
        public int firstPage(final PageRequest request) {
            return request.page();
        }

        @Override
        public String pageSizeParameter() {
            return PageQuery.DEFAULT_PAGE_SIZE_PARAMETER;
        }
    }

    static final class Page extends AbstractPage<TestItem, Page> {

        static {
            PAGES.register(Page::new);
        }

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
