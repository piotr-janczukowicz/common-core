package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ACCEPT;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.CONTENT_TYPE;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.LOCATION;
import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.HEAD;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.HttpEmptyResponseException;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.client.HttpGenericApi;
import io.github.piotr_janczukowicz.http.client.HttpGenericRequest;
import io.github.piotr_janczukowicz.json.JsonType;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.test.http.StubHttpServer;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import io.github.piotr_janczukowicz.testsupport.IntegrationTest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What every generic API does: it sends a call of any method through the stack of its client, so the call carries the
 * credentials and the headers of the request, replays its body after a rate limit, maps an unsuccessful status to the
 * exception of the vendor, drops the credentials at a redirect to another origin, and hands back the decoded body, the
 * raw response or the text of the answer. It also refuses a request whose path could leave the API base or whose path
 * variable is a dot segment, before anything is sent. A subclass gives the client, its generic API and its request
 * type.
 *
 * <p>All subclasses in one JVM share {@link #HTTP} and run one after another. A test class has one instance for all its
 * tests, so that parameterized tests can take their cases from the subclass; a subclass must not keep state in fields
 * between tests. A subclass that adds list or search tests builds on {@link #client()}, {@link #onServer(String)} and
 * {@link #stub(HttpMethod, String, StubResponse...)}.
 *
 * @param <C> the vendor client, closed by the suite
 * @param <R> the request type of the vendor generic API
 */
@IntegrationTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ResourceLock("io.github.piotr_janczukowicz.testsupport.client.AbstractGenericApiIntegrationTest")
public abstract class AbstractGenericApiIntegrationTest<C extends AutoCloseable, R extends HttpGenericRequest> {

    /** The server the clients of the tests send to; its stubs and journal are reset before each test. */
    @RegisterExtension
    protected static final StubHttpServer HTTP = new StubHttpServer();

    /** The second origin that a redirect can lead to; its stubs and journal are reset before each test. */
    @RegisterExtension
    protected static final StubHttpServer OTHER = HTTP.secondOrigin();

    private static final String ITEMS = "/items";
    private static final JsonType<List<String>> STRINGS = JsonTypes.listOf(String.class);

    private final List<AutoCloseable> opened = new ArrayList<>();

    /**
     * Creates a vendor client whose API root is {@link #apiRoot()} on {@code server}. The client must honour every
     * setting, the retry settings, the token and the response limit included.
     *
     * @param server the root of the stub server, without a path
     * @param options the settings of the client
     * @return the client
     */
    protected abstract C client(URI server, WireOptions options);

    /**
     * Creates the generic API of a client.
     *
     * @param client a client made by {@link #client(URI, WireOptions)}
     * @return the generic API that sends through the client
     */
    protected abstract HttpGenericApi<R> api(C client);

    /**
     * Creates a request.
     *
     * @param method the method
     * @param path the path template below the API base
     * @param pathVariables the values of the placeholders of the path
     * @param query the query parameters
     * @param headers the extra headers
     * @param body the body, or {@code null} for none
     * @return the request
     * @throws IllegalArgumentException if the vendor refuses the path or a header
     */
    protected abstract R request(
            HttpMethod method,
            String path,
            List<String> pathVariables,
            Map<String, List<String>> query,
            HttpHeaders headers,
            @Nullable HttpBody body);

    /**
     * Returns the path under which the client sends its requests.
     *
     * @return the API root with a leading slash and no trailing slash
     */
    protected abstract String apiRoot();

    /**
     * Returns the ways the client authenticates. Every case sends credentials that a redirect to another origin must
     * drop.
     *
     * @return the cases, at least one
     */
    protected abstract List<CredentialCase<C>> credentialCases();

    /**
     * Returns the answer of the vendor to a request that exceeds a rate limit, with the headers that make the client
     * retry the request without delay.
     *
     * @return the stub response
     */
    protected abstract StubResponse rateLimitedResponse();

    /**
     * Returns the exception the client throws for a 404 that the call did not expect.
     *
     * @return the exception type
     */
    protected abstract Class<? extends HttpException> notFoundException();

    /**
     * Returns the exception the client throws for a 400 answer.
     *
     * @return the exception type
     */
    protected abstract Class<? extends HttpException> badRequestException();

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
        final C client = client(HTTP.baseUri(), options);
        opened.add(client);
        return client;
    }

    /**
     * Creates the client of a credential case over {@link #HTTP}. The suite closes it after the test.
     *
     * @param credentials the case
     * @return the client
     */
    protected final C client(final CredentialCase<C> credentials) {
        final C client = credentials.client().apply(HTTP.baseUri());
        opened.add(client);
        return client;
    }

    /**
     * Prefixes a path with the API root of the vendor.
     *
     * @param path a path that starts with a slash
     * @return the path on the server
     */
    protected final String onServer(final String path) {
        return apiRoot() + path;
    }

    /** Answers the requests of a method and a path, below the API root, with the given responses in turn. */
    protected final void stub(final HttpMethod method, final String path, final StubResponse... responses) {
        HTTP.stub(method, onServer(path), responses);
    }

    /** A 200 response with a JSON body. */
    protected static StubResponse json(final String body) {
        return StubHttpServer.status(200)
                .header(CONTENT_TYPE, "application/json")
                .body(body.getBytes(StandardCharsets.UTF_8));
    }

    /** Sends a GET to a path below the API root, with no query or headers, through the vendor operation. */
    protected final R get(final String path) {
        return request(GET, path, List.of(), Map.of(), HttpHeaders.empty(), null);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(
            value = HttpMethod.class,
            names = {"GET", "POST", "PUT", "PATCH", "DELETE"})
    protected final void fetch_shouldSendTheMethodAndDecodeTheBody_whenTheCallSucceeds(final HttpMethod method)
            throws Exception {
        stub(method, ITEMS, json("[\"a\",\"b\"]"));
        final C client = client();

        final List<String> items =
                api(client).fetch(request(method, ITEMS, List.of(), Map.of(), headers(), null), STRINGS);

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a", "b");
            softly.assertThat(HTTP.requests())
                    .extracting(RecordedRequest::method)
                    .containsExactly(method);
        });
    }

    @Test
    protected final void fetch_shouldThrowHttpEmptyResponseException_whenTheAnswerIs204() {
        stub(GET, ITEMS, status(204));
        final C client = client();
        final HttpGenericApi<R> api = api(client);
        final R request = get(ITEMS);

        final Throwable thrown = catchThrowable(() -> api.fetch(request, STRINGS));

        assertThat(thrown).isInstanceOf(HttpEmptyResponseException.class);
    }

    @Test
    protected final void fetch_shouldThrowTheNotFoundException_whenTheAnswerIs404() {
        stub(
                GET,
                ITEMS,
                status(404).header(CONTENT_TYPE, "application/json").body(bytes("{\"message\":\"Not Found\"}")));
        final C client = client();
        final HttpGenericApi<R> api = api(client);
        final R request = get(ITEMS);

        final Throwable thrown = catchThrowable(() -> api.fetch(request, STRINGS));

        assertThat(thrown).isExactlyInstanceOf(notFoundException());
    }

    @Test
    protected final void send_shouldThrowTheVendorException_whenTheAnswerIs400() {
        stub(
                POST,
                ITEMS,
                status(400).header(CONTENT_TYPE, "application/json").body(bytes("{\"message\":\"Bad Request\"}")));
        final C client = client();
        final HttpGenericApi<R> api = api(client);
        final R request = request(POST, ITEMS, List.of(), Map.of(), HttpHeaders.empty(), HttpBody.of(bytes("{}")));

        final Throwable thrown = catchThrowable(() -> api.send(request));

        assertThat(thrown).isInstanceOf(badRequestException());
    }

    @Test
    protected final void send_shouldReturnTheStatusAndTheHeaders_whenTheAnswerHasNoBody() throws Exception {
        stub(GET, ITEMS, status(204).header("X-Total", "3"));
        final C client = client();

        final HttpResponse response = api(client).send(get(ITEMS));

        assertSoftly(softly -> {
            softly.assertThat(response.statusCode()).isEqualTo(204);
            softly.assertThat(response.headers().get("X-Total")).contains("3");
        });
    }

    @Test
    protected final void send_shouldReturnTheHeaders_whenTheMethodIsHead() throws Exception {
        stub(HEAD, ITEMS, status(200).header("X-Total", "7"));
        final C client = client();

        final HttpResponse response = api(client).send(request(HEAD, ITEMS, List.of(), Map.of(), headers(), null));

        assertThat(response.headers().get("X-Total")).contains("7");
    }

    @Test
    protected final void send_shouldReturnTheRawBytes_whenTheBodyIsNotJson() throws Exception {
        final byte[] bytes = {0, 1, 2, (byte) 0xFF, (byte) 0xFE};
        stub(
                GET,
                ITEMS,
                status(200).header(CONTENT_TYPE, "application/octet-stream").body(bytes));
        final C client = client();

        final HttpResponse response = api(client).send(get(ITEMS));

        assertThat(response.requireBodyBytes()).containsExactly(bytes);
    }

    @Test
    protected final void findText_shouldReturnTheTextWithTheAcceptHeader_whenTheAnswerIsOk() throws Exception {
        stub(
                GET,
                ITEMS,
                status(200).header(CONTENT_TYPE, "text/plain; charset=utf-8").body(bytes("plain é")));
        final C client = client();

        final Optional<String> text = api(client).findText(get(ITEMS), "text/plain");

        assertSoftly(softly -> {
            softly.assertThat(text).contains("plain é");
            softly.assertThat(HTTP.requests().getFirst().header(ACCEPT)).contains("text/plain");
        });
    }

    @Test
    protected final void findText_shouldReturnEmptyText_whenTheAnswerHasNoBody() throws Exception {
        stub(GET, ITEMS, status(200));
        final C client = client();

        final Optional<String> text = api(client).findText(get(ITEMS), "text/plain");

        assertThat(text).contains("");
    }

    @Test
    protected final void findText_shouldReturnEmpty_whenTheAnswerIs404() throws Exception {
        stub(
                GET,
                ITEMS,
                status(404).header(CONTENT_TYPE, "application/json").body(bytes("{\"message\":\"Not Found\"}")));
        final C client = client();

        final Optional<String> text = api(client).findText(get(ITEMS), "text/plain");

        assertThat(text).isEmpty();
    }

    @Test
    protected final void findText_shouldThrowTheVendorException_whenTheAnswerIs400() {
        stub(
                GET,
                ITEMS,
                status(400).header(CONTENT_TYPE, "application/json").body(bytes("{\"message\":\"Bad Request\"}")));
        final C client = client();
        final HttpGenericApi<R> api = api(client);
        final R request = get(ITEMS);

        final Throwable thrown = catchThrowable(() -> api.findText(request, "text/plain"));

        assertThat(thrown).isInstanceOf(badRequestException());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("credentialCases")
    protected final void fetch_shouldSendTheCredentialsAndTheExtraHeader_whenTheRequestHasHeaders(
            final CredentialCase<C> credentials) throws Exception {
        stub(GET, ITEMS, json("[]"));
        final C client = client(credentials);

        api(client).fetch(request(GET, ITEMS, List.of(), Map.of(), HttpHeaders.of("X-Custom", "1"), null), STRINGS);

        final RecordedRequest sent = HTTP.requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(sent.header("X-Custom")).contains("1");
            credentials
                    .sentHeaders()
                    .forEach((name, value) ->
                            softly.assertThat(sent.header(name)).as(name).contains(value));
        });
    }

    @Test
    protected final void fetch_shouldSendTheBodyBytes_whenTheMethodIsPost() throws Exception {
        final byte[] bytes = {0, 1, (byte) 0xFF, 10, 13};
        stub(POST, ITEMS, json("[]"));
        final C client = client();
        final R request = request(
                POST,
                ITEMS,
                List.of(),
                Map.of(),
                HttpHeaders.of(CONTENT_TYPE, "application/octet-stream"),
                HttpBody.of(bytes));

        api(client).fetch(request, STRINGS);

        final RecordedRequest sent = HTTP.requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(sent.body()).containsExactly(bytes);
            softly.assertThat(sent.header(CONTENT_TYPE)).contains("application/octet-stream");
        });
    }

    @Test
    protected final void fetch_shouldSendEveryQueryValue_whenTheQueryHasSeveralValuesAndSpecialCharacters()
            throws Exception {
        stub(GET, ITEMS, json("[]"));
        final C client = client();
        final R request = request(
                GET,
                ITEMS,
                List.of(),
                Map.of("ids", List.of("1", "2"), "q", List.of("a b&c")),
                HttpHeaders.empty(),
                null);

        api(client).fetch(request, STRINGS);

        final String rawQuery = HTTP.requests().getFirst().rawQuery();
        assertSoftly(softly -> {
            softly.assertThat(rawQuery).contains("ids=1").contains("ids=2");
            softly.assertThat(rawQuery).doesNotContain("a b").doesNotContain("&c");
            softly.assertThat(rawQuery).containsAnyOf("q=a%20b%26c", "q=a+b%26c");
        });
    }

    @Test
    protected final void fetch_shouldEncodeThePathVariableAsOneSegment_whenTheValueHasASlash() throws Exception {
        HTTP.stub(GET, onServer("/items/a%2Fb"), json("[]"));
        final C client = client();
        final R request = request(GET, "/items/{id}", List.of("a/b"), Map.of(), HttpHeaders.empty(), null);

        api(client).fetch(request, STRINGS);

        assertThat(HTTP.requests()).extracting(RecordedRequest::path).containsExactly(onServer("/items/a%2Fb"));
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {".", ".."})
    protected final void fetch_shouldRefuseTheCall_whenAPathVariableIsADotSegment(final String variable) {
        final C client = client();
        final HttpGenericApi<R> api = api(client);
        final R request = request(GET, "/items/{id}", List.of(variable), Map.of(), HttpHeaders.empty(), null);

        final Throwable thrown = catchThrowable(() -> api.fetch(request, STRINGS));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(HTTP.requests()).isEmpty();
        });
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(
            strings = {
                "//other.example/items",
                "items",
                "http://other.example/items",
                "/a/../b",
                "/a/./b",
                "/a//b",
                "/a?x=1",
                "/a#fragment",
                "/a\\b",
                "/a%2Fb"
            })
    protected final void request_shouldBeRefused_whenThePathCouldLeaveTheApiBase(final String path) {
        final Throwable thrown =
                catchThrowable(() -> request(GET, path, List.of(), Map.of(), HttpHeaders.empty(), null));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(HTTP.requests()).isEmpty();
        });
    }

    @Test
    protected final void fetch_shouldRetryTheCall_whenTheAnswerIsRateLimited() throws Exception {
        stub(GET, ITEMS, rateLimitedResponse(), json("[\"a\"]"));
        final C client = client();

        final List<String> items = api(client).fetch(get(ITEMS), STRINGS);

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a");
            softly.assertThat(HTTP.requests()).hasSize(2);
        });
    }

    @Test
    protected final void send_shouldSendTheBodyAgain_whenAPostIsRateLimited() throws Exception {
        final byte[] bytes = {1, 2, 3, (byte) 0x80};
        stub(POST, ITEMS, rateLimitedResponse(), status(200));
        final C client = client();
        final R request = request(POST, ITEMS, List.of(), Map.of(), headers(), HttpBody.of(bytes));

        final HttpResponse response = api(client).send(request);

        final List<RecordedRequest> sent = HTTP.requests();
        assertSoftly(softly -> {
            softly.assertThat(response.statusCode()).isEqualTo(200);
            softly.assertThat(sent).hasSize(2);
            softly.assertThat(sent.getFirst().body()).containsExactly(bytes);
            softly.assertThat(sent.get(1).body()).containsExactly(bytes);
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("credentialCases")
    protected final void send_shouldDropTheCredentials_whenTheAnswerRedirectsToAnotherOrigin(
            final CredentialCase<C> credentials) throws Exception {
        OTHER.stub(GET, onServer("/target"), status(200));
        stub(GET, ITEMS, status(302).header(LOCATION, OTHER.baseUri() + onServer("/target")));
        final C client = client(credentials);

        api(client).send(get(ITEMS));

        final RecordedRequest first = HTTP.requests().getFirst();
        final RecordedRequest second = OTHER.requests().getFirst();
        assertSoftly(softly -> {
            credentials.sentHeaders().forEach((name, value) -> {
                softly.assertThat(first.header(name))
                        .as(name + " on the first hop")
                        .contains(value);
                softly.assertThat(second.header(name))
                        .as(name + " on the other origin")
                        .isEmpty();
            });
            softly.assertThat(OTHER.requests()).hasSize(1);
        });
    }

    @AfterEach
    final void closeClients() throws Exception {
        ClientClosing.closeAll(opened);
    }

    private static HttpHeaders headers() {
        return HttpHeaders.empty();
    }

    private static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
