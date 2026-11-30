package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpErrorBodies;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

/**
 * What every client does with an unsuccessful answer: it maps each status to the exception of the vendor, keeps the raw
 * body and a message made of the body or the status, caps a huge body, survives a body that is not the error object of
 * the vendor, and strips control and invisible characters from the message.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractErrorMappingIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    private static final String ITEM = "/items/1";

    final Stream<ErrorCase> errorCases() {
        return vendor().errorCases().stream();
    }

    @Test
    protected final void errorCases_shouldCoverTheStatusTable_whenTheVendorListsItsCases() {
        final List<ErrorCase> cases = vendor().errorCases();

        final Set<Integer> statuses = Set.of(400, 401, 403, 404, 409, 410, 422, 429, 500, 502, 503);
        assertSoftly(softly -> {
            softly.assertThat(
                            cases.stream().filter(errorCase -> !errorCase.body().isEmpty()))
                    .extracting(ErrorCase::status)
                    .containsAll(statuses);
            softly.assertThat(
                            cases.stream().filter(errorCase -> errorCase.body().isEmpty()))
                    .extracting(ErrorCase::status)
                    .containsAll(statuses);
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("errorCases")
    protected final void fetch_shouldThrowTheMappedException_whenTheStatusIsUnsuccessful(final ErrorCase errorCase) {
        stub(GET, ITEM, response(errorCase));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(errorCase.type());
        final HttpException failure = (HttpException) thrown;
        assertSoftly(softly -> {
            softly.assertThat(failure.statusCode()).isEqualTo(errorCase.status());
            softly.assertThat(failure.getMessage()).contains(errorCase.messageFragment());
        });
        errorCase.check().accept(failure);
    }

    @Test
    protected final void fetch_shouldKeepTheRawBody_whenAProxyAnswersWithHtml() {
        final String page = "<html><body>502 Bad Gateway</body></html>";
        stub(GET, ITEM, status(502).header("Content-Type", "text/html").body(bytes(page)));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(((HttpException) thrown).body()).contains(page);
            softly.assertThat(thrown.getMessage()).doesNotContain("<html");
        });
    }

    @Test
    protected final void fetch_shouldUseTheStatusInTheMessage_whenTheErrorBodyIsEmpty() {
        stub(GET, ITEM, status(409));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(thrown.getMessage()).contains("409");
            softly.assertThat(((HttpException) thrown).body()).isEmpty();
        });
    }

    @Test
    protected final void fetch_shouldCapTheRawBody_whenTheErrorBodyIsHuge() {
        stub(GET, ITEM, json(400, "{\"message\":\"" + "x".repeat(200_000) + "\"}"));
        final C client = client(WireOptions.defaults().withMaxResponseBytes(1024L * 1024));

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(400);
            softly.assertThat(((HttpException) thrown).body().orElseThrow())
                    .hasSizeLessThanOrEqualTo(HttpErrorBodies.MAX_RAW_BODY_CHARS);
        });
    }

    @Test
    protected final void fetch_shouldMapTheStatusAndTruncateTheBody_whenTheErrorBodyExceedsTheLimit() {
        stub(GET, ITEM, json(400, "{\"message\":\"" + "x".repeat(10_000) + "\"}"));
        final C client = client(WireOptions.defaults().withMaxResponseBytes(64));

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOfSatisfying(HttpException.class, failure -> {
            assertThat(failure.statusCode()).isEqualTo(400);
            assertThat(failure.body().orElseThrow()).hasSizeLessThanOrEqualTo(64);
        });
    }

    @Test
    protected final void stream_shouldMapTheStatusAndTruncateTheBody_whenTheErrorBodyExceedsTheLimit() {
        stub(GET, ITEM, json(400, "{\"message\":\"" + "x".repeat(10_000) + "\"}"));
        final C client = client(WireOptions.defaults().withMaxResponseBytes(64));

        final Throwable thrown = catchThrowable(() -> caller(client).stream(get(ITEM), response -> "unused"));

        assertThat(thrown).isInstanceOfSatisfying(HttpException.class, failure -> {
            assertThat(failure.statusCode()).isEqualTo(400);
            assertThat(failure.body().orElseThrow()).hasSizeLessThanOrEqualTo(64);
        });
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{\"message\":", "[1,2,3]", "\"just text\"", "null", "{\"message\":42}"})
    protected final void fetch_shouldMapTheStatus_whenTheErrorBodyIsNotTheErrorObject(final String body) {
        stub(GET, ITEM, json(422, body));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(422);
            softly.assertThat(((HttpException) thrown).body()).contains(body);
        });
    }

    @Test
    protected final void fetch_shouldMapTheStatus_whenTheErrorBodyIsNotUtf8() {
        final byte[] body = {(byte) 0xFF, (byte) 0xFE, '{', (byte) 0xC3, '}'};
        stub(GET, ITEM, status(400).header("Content-Type", "application/json").body(body));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(400);
            softly.assertThat(((HttpException) thrown).body()).isPresent();
        });
    }

    @Test
    protected final void fetch_shouldScrubTheMessageAndKeepTheRawBody_whenTheMessageHasControlOrInvisibleCharacters() {
        final String raw = "{\"message\":\"bad\\u0007thing\\u202Ehere\\u200Bnow\"}";
        stub(GET, ITEM, json(400, raw));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(thrown.getMessage()).doesNotContain("\u0007", "\u202E", "\u200B");
            softly.assertThat(thrown.getMessage()).contains("bad", "thing", "here", "now");
            softly.assertThat(((HttpException) thrown).body()).contains(raw);
        });
    }

    @Test
    protected final void fetch_shouldCarryTheMethodTheUriAndTheResponseHeaders_whenTheCallFails() {
        stub(GET, ITEM, status(500).header("X-Trace", "trace-1"));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        final HttpException failure = (HttpException) thrown;
        assertSoftly(softly -> {
            softly.assertThat(failure.method()).contains(GET);
            softly.assertThat(failure.uri().orElseThrow().getRawPath()).isEqualTo(onServer(ITEM));
            softly.assertThat(failure.headers().get("X-Trace")).contains("trace-1");
        });
    }

    private static StubResponse response(final ErrorCase errorCase) {
        final StubResponse response = status(errorCase.status());
        errorCase.headers().forEach(response::header);
        return response.body(bytes(errorCase.body()));
    }

    private static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
