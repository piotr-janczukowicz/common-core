package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.internal.ErrorBodyReader.ErrorBody;
import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.test.model.TestErrorBody;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.util.List;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class ErrorBodyReaderTest {

    private static final JsonCodec CODEC = PlainJsonCodec.create();

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<ErrorBodyReader> constructor = ErrorBodyReader.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void read_shouldDecodeTheBodyAndKeepTheRawText_whenTheBodyIsAnErrorObject() {
        final HttpResponse response = HttpResponses.response(422, "{\"message\":\"bad\"}");

        final ErrorBody<TestErrorBody> read = ErrorBodyReader.read(response, CODEC, TestErrorBody.class, "Sample");

        assertSoftly(softly -> {
            softly.assertThat(read.body()).isEqualTo(new TestErrorBody("bad"));
            softly.assertThat(read.rawBody()).isEqualTo("{\"message\":\"bad\"}");
            softly.assertThat(read.fallbackMessage()).isEqualTo("Sample API request failed with HTTP 422");
        });
    }

    @Test
    void read_shouldGiveNoRawText_whenTheResponseHasNoBody() {
        final HttpResponse response = HttpResponses.response(500, null);

        final ErrorBody<TestErrorBody> read = ErrorBodyReader.read(response, CODEC, TestErrorBody.class, "Sample");

        assertSoftly(softly -> {
            softly.assertThat(read.body()).isNull();
            softly.assertThat(read.rawBody()).isNull();
            softly.assertThat(read.fallbackMessage()).isEqualTo("Sample API request failed with HTTP 500");
        });
    }

    @Test
    void read_shouldNotParse_whenTheBodyIsEmpty() {
        final HttpResponse response = new HttpResponse(502, HttpHeaders.empty(), HttpBody.zeroLength());

        final ErrorBody<TestErrorBody> read;
        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ErrorBodyReader.class)) {
            captor.setLogLevelToDebug();
            read = ErrorBodyReader.read(response, CODEC, TestErrorBody.class, "Sample");
            logs = captor.getDebugLogs();
        }

        assertSoftly(softly -> {
            softly.assertThat(read.body()).isNull();
            softly.assertThat(read.rawBody()).isEmpty();
            softly.assertThat(logs)
                    .singleElement()
                    .asString()
                    .contains("HTTP 502")
                    .contains("0 bytes")
                    .contains("Sample");
        });
    }

    @Test
    void read_shouldNotParse_whenTheBodyIsOverTheLimit() {
        final HttpResponse response = HttpResponses.response(500, "x".repeat(ErrorBodyReader.MAX_JSON_BYTES + 1));

        final ErrorBody<TestErrorBody> read = ErrorBodyReader.read(response, CODEC, TestErrorBody.class, "Sample");

        assertSoftly(softly -> {
            softly.assertThat(read.body()).isNull();
            softly.assertThat(read.rawBody()).isNotNull().hasSizeLessThan(ErrorBodyReader.MAX_JSON_BYTES);
        });
    }

    @Test
    void read_shouldGiveNoBodyAndLog_whenTheBodyIsNotAnErrorObject() {
        final HttpResponse response = HttpResponses.response(503, "<html>down</html>");

        final ErrorBody<TestErrorBody> read;
        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ErrorBodyReader.class)) {
            captor.setLogLevelToDebug();
            read = ErrorBodyReader.read(response, CODEC, TestErrorBody.class, "Sample");
            logs = captor.getDebugLogs();
        }

        assertSoftly(softly -> {
            softly.assertThat(read.body()).isNull();
            softly.assertThat(read.rawBody()).isEqualTo("<html>down</html>");
            softly.assertThat(logs)
                    .singleElement()
                    .asString()
                    .contains("not a Sample error object")
                    .doesNotContain("down");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"response", "codec", "type", "vendor"})
    void read_shouldThrowNullPointerException_whenAnArgumentIsNull(final String missing) {
        final HttpResponse response = HttpResponses.response(500, null);

        final Throwable thrown = catchThrowable(() -> ErrorBodyReader.read(
                "response".equals(missing) ? null : response,
                "codec".equals(missing) ? null : CODEC,
                "type".equals(missing) ? null : TestErrorBody.class,
                "vendor".equals(missing) ? null : "Sample"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining(missing);
    }
}
