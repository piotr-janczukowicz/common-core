package io.github.piotr_janczukowicz.http.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.test.model.TestItem;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@UnitTest
class HttpGenericApiTest {

    @Test
    void fetch_shouldDecodeTheBodyOfAnyMethod_whenTheAnswerIsSuccessful() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.ok("{\"id\":5}"));
        final SampleRequest request = SampleRequest.of(HttpMethod.PATCH, "/items/{id}", List.of("5"));

        final TestItem item;
        final HttpRequest sent;
        try (HttpClient client = client(scripted)) {
            item = new SampleApi(caller(client)).fetch(request, JsonTypes.of(TestItem.class));
            sent = scripted.request(0);
        }

        assertSoftly(softly -> {
            softly.assertThat(item).isEqualTo(new TestItem(5));
            softly.assertThat(sent.method()).isEqualTo(HttpMethod.PATCH);
            softly.assertThat(sent.uri().getRawPath()).isEqualTo("/api/items/5");
        });
    }

    @Test
    void fetch_shouldThrowNullPointerException_whenTheTypeIsNull() {
        final SampleRequest request = SampleRequest.of(HttpMethod.GET, "/items", List.of());

        final Throwable thrown;
        try (HttpClient client = client(ScriptedTransport.replying())) {
            final SampleApi api = new SampleApi(caller(client));
            thrown = catchThrowable(() -> api.fetch(request, null));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("type");
    }

    @Test
    void send_shouldReturnTheRawResponseWithQueryHeadersAndBody_whenTheRequestCarriesThem() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(202, null, "X-A", "b"));
        final SampleRequest request = new SampleRequest(
                HttpMethod.POST,
                "/items/{id}/jobs",
                List.of("a/b"),
                Map.of("q", List.of("1", "2")),
                HttpHeaders.of("X-Extra", "v"),
                HttpBody.of(new byte[] {1, 2}));

        final HttpResponse response;
        final HttpRequest sent;
        try (HttpClient client = client(scripted)) {
            response = new SampleApi(caller(client)).send(request);
            sent = scripted.request(0);
        }

        assertSoftly(softly -> {
            softly.assertThat(response.statusCode()).isEqualTo(202);
            softly.assertThat(response.header("X-A")).hasValue("b");
            softly.assertThat(sent.uri().getRawPath()).isEqualTo("/api/items/a%2Fb/jobs");
            softly.assertThat(sent.uri().getRawQuery()).isEqualTo("q=1&q=2");
            softly.assertThat(sent.headers().get("X-Extra")).hasValue("v");
            softly.assertThat(sent.body().mapBytes(bytes -> bytes.length, () -> 0))
                    .isEqualTo(2);
        });
    }

    @Test
    void send_shouldThrowNullPointerException_whenTheRequestIsNull() {
        final Throwable thrown;
        try (HttpClient client = client(ScriptedTransport.replying())) {
            final SampleApi api = new SampleApi(caller(client));
            thrown = catchThrowable(() -> api.send(null));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("request");
    }

    @Test
    void fetchText_shouldReturnTheBodyAsText_whenTheAnswerIsSuccessful() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.ok("plain text"));
        final SampleRequest request = SampleRequest.of(HttpMethod.GET, "/readme", List.of());

        final Optional<String> text;
        final HttpRequest sent;
        try (HttpClient client = client(scripted)) {
            text = new SampleApi(caller(client)).fetchText(request, "text/plain");
            sent = scripted.request(0);
        }

        assertSoftly(softly -> {
            softly.assertThat(text).hasValue("plain text");
            softly.assertThat(sent.headers().get("Accept")).hasValue("text/plain");
        });
    }

    @Test
    void fetchText_shouldReturnEmptyText_whenTheAnswerHasNoBody() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(200, null));
        final SampleRequest request = SampleRequest.of(HttpMethod.GET, "/readme", List.of());

        final Optional<String> text;
        try (HttpClient client = client(scripted)) {
            text = new SampleApi(caller(client)).fetchText(request, "text/plain");
        }

        assertThat(text).hasValue("");
    }

    @Test
    void fetchText_shouldReturnEmpty_whenTheAnswerIsNotFound() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(404, "gone"));
        final SampleRequest request = SampleRequest.of(HttpMethod.GET, "/readme", List.of());

        final Optional<String> text;
        try (HttpClient client = client(scripted)) {
            text = new SampleApi(caller(client)).fetchText(request, "text/plain");
        }

        assertThat(text).isEmpty();
    }

    @Test
    void fetchText_shouldThrowNullPointerException_whenTheMediaTypeIsNull() {
        final SampleRequest request = SampleRequest.of(HttpMethod.GET, "/readme", List.of());

        final Throwable thrown;
        try (HttpClient client = client(ScriptedTransport.replying())) {
            final SampleApi api = new SampleApi(caller(client));
            thrown = catchThrowable(() -> api.fetchText(request, null));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("mediaType");
    }

    @Test
    void toCall_shouldSendNoBody_whenTheRequestHasNone() {
        final SampleRequest request = SampleRequest.of(HttpMethod.DELETE, "/items/{id}", List.of("3"));

        final HttpCall call = request.toCall();

        assertSoftly(softly -> {
            softly.assertThat(call.method()).isEqualTo(HttpMethod.DELETE);
            softly.assertThat(call.requirePath()).isEqualTo("/items/3");
            softly.assertThat(call.body().isAbsent()).isTrue();
        });
    }

    @Test
    void toCall_shouldRefuse_whenThePathVariablesDoNotFitThePath() {
        final SampleRequest request = SampleRequest.of(HttpMethod.GET, "/items/{id}", List.of());

        final Throwable thrown = catchThrowable(request::toCall);

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    private static HttpClient client(final ScriptedTransport scripted) {
        return HttpClient.builder(scripted.transport(), HttpClientConfiguration.of(URI.create("https://x.test/api/")))
                .build();
    }

    private static HttpClientCaller caller(final HttpClient client) {
        return new HttpClientCaller(client, PlainJsonCodec.create());
    }

    private record SampleRequest(
            HttpMethod method,
            String path,
            List<String> pathVariables,
            Map<String, List<String>> query,
            HttpHeaders headers,
            @Nullable HttpBody body)
            implements HttpGenericRequest {

        static SampleRequest of(final HttpMethod method, final String path, final List<String> pathVariables) {
            return new SampleRequest(method, path, pathVariables, Map.of(), HttpHeaders.empty(), null);
        }
    }

    private static final class SampleApi extends HttpGenericApi<SampleRequest> {

        private SampleApi(final AbstractHttpCaller caller) {
            super(caller);
        }
    }
}
