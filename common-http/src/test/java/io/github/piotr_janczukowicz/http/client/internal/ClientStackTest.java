package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ACCEPT;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ETAG;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.IF_NONE_MATCH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpClientConfiguration;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings;
import io.github.piotr_janczukowicz.http.transport.ConditionalCacheConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransportConfiguration;
import io.github.piotr_janczukowicz.http.transport.RateLimitDetector;
import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.http.transport.RetryingHttpTransport;
import io.github.piotr_janczukowicz.http.uri.ParsedUrl;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.test.http.TestRetryingTransports;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class ClientStackTest {

    private static final String URL = "https://api.example.test/user";
    private static final String ETAG_VALUE = "W/\"user-1\"";
    private static final String VERSION = "X-Version";
    private static final String RULE_HEADER = "X-Rule";
    private static final URI BASE = URI.create("https://api.example.test/");
    private static final ServiceClientSettings.Defaults DEFAULTS =
            new ServiceClientSettings.Defaults(BASE, UnaryOperator.identity(), Duration.ZERO);

    @Test
    void assemble_shouldRevalidateTheCachedResponse_whenTheVaryingHeaderIsTheSame() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying(cacheable(), notModified());
        try (HttpTransport stack = stack(scripted, Duration.ZERO, ConditionalCacheConfiguration.defaults())) {
            stack.execute(get(URL, HttpHeaders.of(VERSION, "1")));
            stack.execute(get(URL, HttpHeaders.of(VERSION, "1")));
        }

        assertThat(scripted.request(1).headers().get(IF_NONE_MATCH)).contains(ETAG_VALUE);
    }

    @Test
    void assemble_shouldNotShareCachedResponses_whenAVaryingHeaderDiffers() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying(cacheable(), cacheable());
        try (HttpTransport stack = stack(scripted, Duration.ZERO, ConditionalCacheConfiguration.defaults())) {
            stack.execute(get(URL, HttpHeaders.of(VERSION, "1")));
            stack.execute(get(URL, HttpHeaders.of(VERSION, "2")));
        }

        assertThat(scripted.request(1).headers().get(IF_NONE_MATCH)).isEmpty();
    }

    @Test
    void assemble_shouldKeepAtMostTheConfiguredEntries_whenTheCacheIsSmall() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying(cacheable(), cacheable(), cacheable());
        final ConditionalCacheConfiguration cache =
                ConditionalCacheConfiguration.builder().maxEntries(1).build();
        try (HttpTransport stack = stack(scripted, Duration.ZERO, cache)) {
            stack.execute(get(URL + "?a", HttpHeaders.empty()));
            stack.execute(get(URL + "?b", HttpHeaders.empty()));
            stack.execute(get(URL + "?a", HttpHeaders.empty()));
        }

        assertThat(scripted.request(2).headers().get(IF_NONE_MATCH)).isEmpty();
    }

    @Test
    void assemble_shouldPaceRequestsThatChangeState_whenAMutationIntervalIsSet() throws Exception {
        final ScriptedTransport scripted =
                ScriptedTransport.replying(new HttpResponse(200, HttpHeaders.empty(), HttpBody.absent()));
        try (HttpTransport stack = stack(scripted, Duration.ofMillis(200), ConditionalCacheConfiguration.defaults())) {
            stack.execute(request(HttpMethod.POST));
            stack.execute(request(HttpMethod.POST));
        }

        final List<Long> starts = scripted.startNanos();
        assertThat(Duration.ofNanos(starts.get(1) - starts.get(0))).isGreaterThanOrEqualTo(Duration.ofMillis(150));
    }

    @Test
    void assemble_shouldPassTheRetrySettingsAndTheDetectorToTheRetryLayer_whenBuilt() {
        final AtomicReference<RetryConfiguration> seenRetry = new AtomicReference<>();
        final AtomicReference<RateLimitDetector> seenDetector = new AtomicReference<>();
        final RetryConfiguration retry =
                RetryConfiguration.builder().maxRateLimitAttempts(3).build();
        final RateLimitDetector detector = (response, clock) -> Optional.empty();
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final HttpTransport stack = ClientStack.assemble(
                scripted.transport(),
                HttpTransportConfiguration.defaults(),
                retry,
                detector,
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                Set.of(ACCEPT),
                (delegate, configuration, rateLimitDetector) -> {
                    seenRetry.set(configuration);
                    seenDetector.set(rateLimitDetector);
                    return delegate;
                },
                "Sample",
                BASE);
        stack.close();

        assertSoftly(softly -> {
            softly.assertThat(seenRetry.get()).isSameAs(retry);
            softly.assertThat(seenDetector.get()).isSameAs(detector);
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndRethrow_whenTheRetryLayerRefuses() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown =
                catchThrowable(() -> assembleWith(scripted, Set.of(ACCEPT), (delegate, configuration, detector) -> {
                    throw new IllegalStateException("refused");
                }));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("refused");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndRethrow_whenAVaryingHeaderIsBlank() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> assembleWith(scripted, Set.of(" "), RetryingHttpTransport::new));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndRethrow_whenTheRetryLayerIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> assembleWith(scripted, Set.of(ACCEPT), null));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class);
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndRethrow_whenTheTransportIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> ClientStack.assemble(
                scripted.transport(),
                null,
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                Set.of(ACCEPT),
                RetryingHttpTransport::new,
                "Sample",
                BASE));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class);
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldThrowNullPointerException_whenTheBaseIsNull() {
        final Throwable thrown = catchThrowable(() -> ClientStack.assemble(
                null,
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                Set.of(ACCEPT),
                RetryingHttpTransport::new,
                "Sample",
                BASE));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("base");
    }

    @Test
    void assembleClient_shouldReadTheStackFromTheSettings_whenSettingsAreGiven() throws Exception {
        final CountDownLatch gate = new CountDownLatch(1);
        final ScriptedTransport scripted = ScriptedTransport.replying().gatedFromCall(1, gate);
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .transport(transport -> transport.maxConcurrentRequests(2).maxSlotWait(Duration.ofSeconds(10)))
                .mutationInterval(Duration.ZERO)
                .build();

        final boolean isTwoStarted;
        final boolean isThirdStarted;
        final int calls;
        try (HttpTransport stack = ClientStack.assembleClient(
                        scripted.transport(),
                        settings,
                        RateLimitDetector.defaults(),
                        FakeProfiles.profile(),
                        RetryingHttpTransport::new,
                        Function.<HttpTransport>identity());
                ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            final List<Future<HttpResponse>> responses = List.of(
                    executor.submit(() -> stack.execute(get(URL, HttpHeaders.empty()))),
                    executor.submit(() -> stack.execute(get(URL, HttpHeaders.empty()))),
                    executor.submit(() -> stack.execute(get(URL, HttpHeaders.empty()))));
            isTwoStarted = scripted.awaitCall(2, Duration.ofSeconds(10));
            isThirdStarted = scripted.awaitCall(3, Duration.ofMillis(300));
            gate.countDown();
            for (final Future<HttpResponse> response : responses) {
                response.get(10, TimeUnit.SECONDS);
            }
            calls = scripted.calls();
        }

        assertSoftly(softly -> {
            softly.assertThat(isTwoStarted).isTrue();
            softly.assertThat(isThirdStarted).isFalse();
            softly.assertThat(calls).isEqualTo(3);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"settings", "profile"})
    void assembleClient_shouldCloseTheBaseAndThrowNullPointerException_whenSettingsOrProfileIsNull(
            final String missing) {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        final ServiceClientSettings settings = "settings".equals(missing)
                ? null
                : ServiceClientSettings.builder(DEFAULTS).build();
        final ServiceClient.Profile<?> profile = "profile".equals(missing) ? null : FakeProfiles.profile();

        final Throwable thrown = catchThrowable(() -> ClientStack.assembleClient(
                scripted.transport(),
                settings,
                RateLimitDetector.defaults(),
                profile,
                RetryingHttpTransport::new,
                stack -> "client"));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining(missing);
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assembleClient_shouldApplyTheRuleToADirectCall_whenTheClientExecutes() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        try (HttpClient client = ruledClient(scripted, RetryingHttpTransport::new)) {
            client.execute(HttpCall.post("items"));
        }

        assertThat(scripted.request(0).headers().get(RULE_HEADER)).contains("on");
    }

    @Test
    void assembleClient_shouldApplyTheRuleToEveryAttempt_whenARequestIsRetried() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                new HttpResponse(503, HttpHeaders.empty(), HttpBody.absent()),
                new HttpResponse(200, HttpHeaders.empty(), HttpBody.absent()));
        try (HttpClient client = ruledClient(
                scripted,
                (delegate, retry, detector) ->
                        TestRetryingTransports.create(delegate, retry, detector, duration -> {}, Clock.systemUTC()))) {
            client.execute(HttpCall.get("items"));
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.calls()).isEqualTo(2);
            softly.assertThat(scripted.request(0).headers().get(RULE_HEADER)).contains("on");
            softly.assertThat(scripted.request(1).headers().get(RULE_HEADER)).contains("on");
        });
    }

    @Test
    void assembleClient_shouldApplyTheRuleToTheRedirectHop_whenTheClientFollowsARedirect() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                new HttpResponse(
                        307, HttpHeaders.of("Location", BASE.resolve("moved").toString()), HttpBody.absent()),
                new HttpResponse(200, HttpHeaders.empty(), HttpBody.absent()));
        try (HttpClient client = ruledClient(scripted, RetryingHttpTransport::new)) {
            client.execute(HttpCall.post("items"));
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.calls()).isEqualTo(2);
            softly.assertThat(scripted.request(0).headers().get(RULE_HEADER)).contains("on");
            softly.assertThat(scripted.request(1).headers().get(RULE_HEADER)).contains("on");
            softly.assertThat(scripted.request(1).url().toString()).endsWith("/moved");
        });
    }

    @Test
    void assembleClient_shouldCloseTheBaseAndThrowNullPointerException_whenTheRequestRuleIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> ClientStack.assembleClient(
                scripted.transport(),
                ServiceClientSettings.builder(DEFAULTS).build(),
                RateLimitDetector.defaults(),
                FakeProfiles.profile(),
                null,
                RetryingHttpTransport::new,
                stack -> "client"));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("requestRule");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<ClientStack> constructor = ClientStack.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    private static HttpClient ruledClient(final ScriptedTransport scripted, final ClientStack.RetryLayer retryLayer) {
        final HttpTransport stack = ClientStack.assembleClient(
                scripted.transport(),
                ServiceClientSettings.builder(DEFAULTS).build(),
                RateLimitDetector.defaults(),
                FakeProfiles.profile(),
                request -> new HttpRequest(
                        request.method(),
                        request.url(),
                        request.headers().with(RULE_HEADER, "on"),
                        request.body(),
                        request.credentialId(),
                        request.readOnly()),
                retryLayer,
                Function.<HttpTransport>identity());
        return HttpClient.builder(stack, HttpClientConfiguration.of(BASE)).build();
    }

    private static HttpTransport stack(
            final ScriptedTransport scripted,
            final Duration mutationInterval,
            final ConditionalCacheConfiguration cache) {
        return ClientStack.assemble(
                scripted.transport(),
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                mutationInterval,
                cache,
                Set.of(ACCEPT, VERSION),
                RetryingHttpTransport::new,
                "Sample",
                BASE);
    }

    private static HttpTransport assembleWith(
            final ScriptedTransport scripted,
            final Set<String> varyingHeaders,
            final ClientStack.RetryLayer retryLayer) {
        return ClientStack.assemble(
                scripted.transport(),
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                varyingHeaders,
                retryLayer,
                "Sample",
                BASE);
    }

    private static HttpRequest get(final String url, final HttpHeaders headers) {
        return new HttpRequest(HttpMethod.GET, ParsedUrl.of(URI.create(url)), headers, HttpBody.absent());
    }

    private static HttpRequest request(final HttpMethod method) {
        return new HttpRequest(method, ParsedUrl.of(URI.create(URL)), HttpHeaders.empty(), HttpBody.absent());
    }

    private static HttpResponse cacheable() {
        return new HttpResponse(
                200, HttpHeaders.of(ETAG, ETAG_VALUE), HttpBody.of("body".getBytes(StandardCharsets.UTF_8)));
    }

    private static HttpResponse notModified() {
        return new HttpResponse(304, HttpHeaders.of(ETAG, ETAG_VALUE), HttpBody.absent());
    }
}
