package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.LOCATION;
import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.test.http.StubHttpServer;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What every client does with a redirect: it drops the credentials of every way the vendor authenticates and the extra
 * headers when the target is on another origin or leaves the API root, and never brings them back, follows a
 * same-origin redirect with its method and body only where that is safe, stops at the hop limit, reopens a stream body
 * for a hop that repeats the method, and reports a failed redirect without the query of the target.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractRedirectIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    /** The second origin that redirects lead to; its stubs and journal are reset before each test. */
    @RegisterExtension
    protected static final StubHttpServer OTHER = HTTP.secondOrigin();

    private static final String START = "/start";
    private static final String TARGET = "/target";

    @ParameterizedTest(name = "{0}")
    @MethodSource("credentialCases")
    protected final void send_shouldDropTheCredentials_whenRedirectIsCrossOrigin(final CredentialCase<C> credentials)
            throws Exception {
        OTHER.stub(GET, onServer(TARGET), status(200));
        stub(GET, START, redirect(301, other(TARGET)));
        final C client = client(credentials);

        caller(client).send(get(START));

        final RecordedRequest first = requests().getFirst();
        final RecordedRequest second = OTHER.requests().getFirst();
        assertSoftly(softly -> {
            credentials.sentHeaders().forEach((name, value) -> {
                softly.assertThat(first.header(name))
                        .as(name + " on the first hop")
                        .contains(value);
                softly.assertThat(second.header(name))
                        .as(name + " on the cross-origin hop")
                        .isEmpty();
            });
            softly.assertThat(OTHER.requests()).hasSize(1);
        });
    }

    @Test
    protected final void send_shouldSendOnlyTheStandardHeaders_whenRedirectIsCrossOrigin() throws Exception {
        OTHER.stub(GET, onServer(TARGET), status(200));
        stub(GET, START, redirect(301, other(TARGET)));
        final C client = client();

        caller(client).send(get(START));

        final RecordedRequest crossOrigin = OTHER.requests().getFirst();
        final Set<String> allowed =
                new HashSet<>(Set.of("host", "connection", "accept-encoding", "content-length", "user-agent"));
        vendor().standardHeaders().keySet().forEach(name -> allowed.add(name.toLowerCase(Locale.ROOT)));
        assertSoftly(softly -> {
            vendor().standardHeaders()
                    .forEach((name, value) ->
                            softly.assertThat(crossOrigin.header(name)).as(name).contains(value));
            softly.assertThat(crossOrigin.headers().keySet().stream()
                            .map(name -> name.toLowerCase(Locale.ROOT))
                            .filter(name -> !allowed.contains(name)))
                    .as("headers beyond the standard ones")
                    .isEmpty();
        });
    }

    @Test
    protected final void send_shouldDropTheConfiguredDefaultHeaders_whenRedirectIsCrossOrigin() throws Exception {
        OTHER.stub(GET, onServer(TARGET), status(200));
        stub(GET, START, redirect(301, other(TARGET)));
        final C client = client(WireOptions.defaults().withDefaultHeaders(Map.of("X-Custom", "secret")));

        caller(client).send(get(START));

        assertSoftly(softly -> {
            softly.assertThat(requests().getFirst().header("X-Custom")).contains("secret");
            softly.assertThat(OTHER.requests().getFirst().header("X-Custom")).isEmpty();
        });
    }

    @Test
    protected final void send_shouldDropTheExtraHeaders_whenRedirectIsCrossOrigin() throws Exception {
        OTHER.stub(GET, onServer(TARGET), status(200));
        stub(GET, START, redirect(301, other(TARGET)));
        final C client = client();

        caller(client).send(get(START).withHeader("X-Extra", "secret"));

        assertSoftly(softly -> {
            softly.assertThat(requests().getFirst().header("X-Extra")).contains("secret");
            softly.assertThat(OTHER.requests().getFirst().header("X-Extra")).isEmpty();
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("credentialCases")
    protected final void send_shouldKeepTheCredentials_whenRedirectStaysOnTheOrigin(final CredentialCase<C> credentials)
            throws Exception {
        stub(GET, START, redirect(301, same(TARGET)));
        stub(GET, TARGET, status(200));
        final C client = client(credentials);

        caller(client).send(get(START));

        final RecordedRequest second = requests().get(1);
        assertSoftly(softly -> {
            softly.assertThat(second.path()).isEqualTo(onServer(TARGET));
            credentials
                    .sentHeaders()
                    .forEach((name, value) ->
                            softly.assertThat(second.header(name)).as(name).contains(value));
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("credentialCases")
    protected final void send_shouldDropTheCredentials_whenARedirectLeavesTheApiRootOnTheOrigin(
            final CredentialCase<C> credentials) throws Exception {
        stub(GET, START, redirect(301, HTTP.uri("/outside")));
        HTTP.stub(GET, "/outside", status(200));
        final C client = client(credentials);

        caller(client).send(get(START));

        final RecordedRequest followed = requests().get(1);
        assertSoftly(softly -> {
            softly.assertThat(followed.path()).isEqualTo("/outside");
            credentials
                    .sentHeaders()
                    .keySet()
                    .forEach(name ->
                            softly.assertThat(followed.header(name)).as(name).isEmpty());
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("credentialCases")
    protected final void send_shouldNotRestoreTheCredentials_whenALaterHopReturnsToTheOriginalOrigin(
            final CredentialCase<C> credentials) throws Exception {
        stub(GET, START, redirect(301, other("/middle")));
        OTHER.stub(GET, onServer("/middle"), redirect(301, same("/end")));
        stub(GET, "/end", status(200));
        final C client = client(credentials);

        caller(client).send(get(START));

        final RecordedRequest last = requests().get(1);
        assertSoftly(softly -> {
            softly.assertThat(last.path()).isEqualTo(onServer("/end"));
            credentials
                    .sentHeaders()
                    .keySet()
                    .forEach(name ->
                            softly.assertThat(last.header(name)).as(name).isEmpty());
        });
    }

    @Test
    protected final void send_shouldNotFollow_whenAFoundRedirectOfAPostWouldBecomeAGet() {
        OTHER.stub(GET, onServer(TARGET), status(200));
        OTHER.stub(POST, onServer(TARGET), status(200));
        stub(POST, START, redirect(302, other(TARGET)));
        final C client = client();

        final Throwable thrown =
                catchThrowable(() -> caller(client).send(HttpCall.post(START).withBody(HttpBody.of(new byte[] {1}))));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().apiException());
            softly.assertThat(thrown.getMessage()).contains("would be sent as GET");
            softly.assertThat(OTHER.requests()).isEmpty();
        });
    }

    @Test
    protected final void send_shouldNotFollow_whenATemporaryRedirectOfAPostIsCrossOrigin() {
        OTHER.stub(POST, onServer(TARGET), status(200));
        stub(POST, START, redirect(307, other(TARGET)));
        final C client = client();

        final Throwable thrown =
                catchThrowable(() -> caller(client).send(HttpCall.post(START).withBody(HttpBody.of(new byte[] {1}))));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().apiException());
            softly.assertThat(thrown.getMessage()).contains("cross-origin redirect not followed for POST");
            softly.assertThat(OTHER.requests()).isEmpty();
        });
    }

    @Test
    protected final void send_shouldRepeatTheBody_whenATemporaryRedirectStaysOnTheOrigin() throws Exception {
        stub(POST, START, redirect(307, same(TARGET)));
        stub(POST, TARGET, status(200));
        final C client = client();

        caller(client).send(HttpCall.post(START).withBody(HttpBody.of(new byte[] {7, 8})));

        final RecordedRequest repeated = requests().get(1);
        assertSoftly(softly -> {
            softly.assertThat(repeated.method()).isEqualTo(POST);
            softly.assertThat(repeated.path()).isEqualTo(onServer(TARGET));
            softly.assertThat(repeated.body()).containsExactly(7, 8);
        });
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"PUT,301", "PATCH,301", "PATCH,302", "DELETE,301", "DELETE,302"})
    protected final void send_shouldFollowWithMethodAndBody_whenTheResourceMovedOnTheOrigin(
            final HttpMethod method, final int status) throws Exception {
        stub(method, START, redirect(status, same("/renamed")));
        stub(method, "/renamed", status(200));
        final C client = client();

        caller(client).send(HttpCall.of(method, START).withBody(HttpBody.of(new byte[] {7, 8})));

        final RecordedRequest followed = requests().get(1);
        assertSoftly(softly -> {
            softly.assertThat(followed.method()).isEqualTo(method);
            softly.assertThat(followed.path()).isEqualTo(onServer("/renamed"));
            softly.assertThat(followed.body()).containsExactly(7, 8);
        });
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"POST,301", "POST,302", "POST,303", "PATCH,303", "DELETE,303"})
    protected final void send_shouldFailWithoutTheQuery_whenAWriteWouldBecomeAGet(
            final HttpMethod method, final int status) {
        stub(method, START, redirect(status, same("/target?token=signed")));
        stub(GET, TARGET, status(200));
        final C client = client();

        final Throwable thrown = catchThrowable(() ->
                caller(client).send(HttpCall.of(method, START).withBody(HttpBody.of(new byte[] {1}))));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().apiException());
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(status);
            softly.assertThat(((HttpException) thrown).body().orElse("")).doesNotContain("token");
            softly.assertThat(((HttpException) thrown).headers().get(LOCATION)).isEmpty();
            softly.assertThat(thrown.getMessage()).doesNotContain("token");
            softly.assertThat(requestCount(GET, TARGET)).isZero();
        });
    }

    @Test
    protected final void send_shouldNotFollow_whenSeeOtherAnswersAPost() {
        stub(POST, START, redirect(303, same(TARGET)));
        stub(GET, TARGET, status(200));
        final C client = client();

        final Throwable thrown =
                catchThrowable(() -> caller(client).send(HttpCall.post(START).withBody(HttpBody.of(new byte[] {1}))));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().apiException());
            softly.assertThat(thrown.getMessage()).contains("would be sent as GET");
            softly.assertThat(requestCount(GET, TARGET)).isZero();
        });
    }

    @Test
    protected final void send_shouldThrow_whenTheRedirectHopLimitIsExceeded() {
        for (int hop = 0; hop < 12; hop++) {
            stub(GET, "/h" + hop, redirect(301, same("/h" + (hop + 1))));
        }
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get("/h0")));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().apiException());
            softly.assertThat(thrown.getMessage()).contains("hop limit");
            softly.assertThat(((HttpException) thrown).headers().get(LOCATION)).isEmpty();
        });
    }

    @Test
    protected final void send_shouldDropTheQueryOfTheExceptionUri_whenACrossOriginRedirectEndsInError() {
        OTHER.stub(GET, onServer(TARGET), status(404));
        stub(GET, START, redirect(302, other(TARGET) + "?sig=secret"));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(START)));

        final HttpException failure = (HttpException) thrown;
        assertSoftly(softly -> {
            softly.assertThat(failure.uri().orElseThrow().getRawPath()).isEqualTo(onServer(TARGET));
            softly.assertThat(failure.uri().orElseThrow().getHost()).isEqualTo("localhost");
            softly.assertThat(failure.uri().orElseThrow().getRawQuery()).isNull();
        });
    }

    @Test
    protected final void send_shouldKeepTheQueryOfTheExceptionUri_whenARedirectStaysOnTheOrigin() {
        stub(GET, TARGET, status(404));
        stub(GET, START, redirect(302, same(TARGET) + "?page=2"));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(START)));

        assertThat(((HttpException) thrown).uri().orElseThrow().getRawQuery()).isEqualTo("page=2");
    }

    @ParameterizedTest
    @ValueSource(ints = {307, 308})
    protected final void send_shouldReopenTheStreamBody_whenARedirectKeepsTheMethod(final int status) throws Exception {
        final byte[] payload = {1, 2, 3, 4};
        stub(POST, START, redirect(status, same(TARGET)));
        stub(POST, TARGET, status(200));
        final AtomicInteger opened = new AtomicInteger();
        final HttpBody body = HttpBody.ofStream(
                () -> {
                    opened.incrementAndGet();
                    return new ByteArrayInputStream(payload);
                },
                payload.length);
        final C client = client();

        final int code =
                caller(client).send(HttpCall.post(START).withBody(body)).statusCode();

        assertSoftly(softly -> {
            softly.assertThat(code).isEqualTo(200);
            softly.assertThat(opened).hasValue(2);
            softly.assertThat(requests().get(1).body()).isEqualTo(payload);
        });
    }

    private URI same(final String path) {
        return HTTP.uri(onServer(path));
    }

    private String other(final String path) {
        return OTHER.uri(onServer(path)).toString();
    }

    private static StubHttpServer.StubResponse redirect(final int status, final Object location) {
        return status(status)
                .header(LOCATION, location.toString())
                .body(("Moved to " + location).getBytes(StandardCharsets.UTF_8));
    }
}
