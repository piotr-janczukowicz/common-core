package io.github.piotr_janczukowicz.http.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaderNames;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStatus;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.test.http.HttpTransportMocks;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import io.github.piotr_janczukowicz.uri.PathTemplate;
import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@UnitTest
class HttpResourceApiTest {

    private static final PathTemplate ITEM = PathTemplate.of("/items/{id}");

    private HttpTransport transport;

    @BeforeEach
    void setUpTransport() {
        transport = HttpTransportMocks.mock();
    }

    @Test
    void verbs_shouldSendExpandedPathWithMethod_whenAVerbIsCalled() throws IOException {
        when(transport.execute(any())).thenReturn(new HttpResponse(HttpStatus.OK.code(), HttpHeaders.empty(), null));
        final ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);

        try (final HttpClient client = client()) {
            final HttpClientCaller caller = new HttpClientCaller(client, PlainJsonCodec.create());
            final ItemApi api = new ItemApi(caller);
            caller.send(api.get(ITEM, 1));
            caller.send(api.post(ITEM, 2));
            caller.send(api.put(ITEM, 3));
            caller.send(api.patch(ITEM, 4));
            caller.send(api.delete(ITEM, 5));
            caller.send(api.post(URI.create("https://api.example.test/upload")));
            caller.send(HttpCall.of(HttpMethod.GET, "/raw"));
        }

        verify(transport, times(7)).execute(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(HttpRequest::method, request -> request.uri().getPath())
                .containsExactly(
                        tuple(HttpMethod.GET, "/items/1"),
                        tuple(HttpMethod.POST, "/items/2"),
                        tuple(HttpMethod.PUT, "/items/3"),
                        tuple(HttpMethod.PATCH, "/items/4"),
                        tuple(HttpMethod.DELETE, "/items/5"),
                        tuple(HttpMethod.POST, "/upload"),
                        tuple(HttpMethod.GET, "/raw"));
    }

    @Test
    void httpCaller_shouldReturnTheCallerOfTheConstructor_whenCalledBySubclass() {
        try (final HttpClient client = client()) {
            final HttpClientCaller caller = new HttpClientCaller(client, PlainJsonCodec.create());

            assertThat(new ItemApi(caller).callerOfThisApi()).isSameAs(caller);
        }
    }

    @Test
    void of_shouldThrow_whenPathIsNull() {
        final Throwable thrown = catchThrowable(() -> HttpCall.of(HttpMethod.GET, (String) null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("path");
    }

    @Test
    void constructor_shouldThrow_whenCallerIsNull() {
        final Throwable thrown = catchThrowable(() -> new ItemApi(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("caller");
    }

    @Test
    void fetchText_shouldDecodeTheBodyWithItsCharset_whenThereIsOne() throws IOException {
        final HttpHeaders headers = HttpHeaders.of(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=iso-8859-1");
        when(transport.execute(any()))
                .thenReturn(new HttpResponse(HttpStatus.OK.code(), headers, HttpBody.of(new byte[] {(byte) 0xE9})));

        try (final HttpClient client = client()) {
            final ItemApi api = new ItemApi(new HttpClientCaller(client, PlainJsonCodec.create()));

            final String text = api.fetchText(HttpCall.get("/raw"));

            assertThat(text).isEqualTo("é");
        }
    }

    @Test
    void fetchText_shouldBeEmpty_whenTheAnswerHasNoBody() throws IOException {
        when(transport.execute(any())).thenReturn(new HttpResponse(HttpStatus.OK.code(), HttpHeaders.empty(), null));

        try (final HttpClient client = client()) {
            final ItemApi api = new ItemApi(new HttpClientCaller(client, PlainJsonCodec.create()));

            final String text = api.fetchText(HttpCall.get("/raw"));

            assertThat(text).isEmpty();
        }
    }

    @Test
    void findText_shouldBeEmptyTextOrEmpty_whenTheAnswerHasNoBodyOrIsNotFound() throws IOException {
        when(transport.execute(any()))
                .thenReturn(
                        new HttpResponse(HttpStatus.OK.code(), HttpHeaders.empty(), null),
                        new HttpResponse(HttpStatus.NOT_FOUND.code(), HttpHeaders.empty(), null));

        try (final HttpClient client = client()) {
            final ItemApi api = new ItemApi(new HttpClientCaller(client, PlainJsonCodec.create()));

            final Optional<String> empty = api.findText(HttpCall.get("/raw"));
            final Optional<String> missing = api.findText(HttpCall.get("/raw"));

            assertSoftly(softly -> {
                softly.assertThat(empty).contains("");
                softly.assertThat(missing).isEmpty();
            });
        }
    }

    private HttpClient client() {
        return HttpClient.builder(transport, HttpClientConfiguration.of(URI.create("https://api.example.test/")))
                .build();
    }

    private static final class ItemApi extends HttpResourceApi {

        private ItemApi(final AbstractHttpCaller caller) {
            super(caller);
        }

        AbstractHttpCaller callerOfThisApi() {
            return httpCaller();
        }

        @Override
        public HttpCall get(final PathTemplate path, final Object... values) {
            return super.get(path, values);
        }

        @Override
        public HttpCall post(final PathTemplate path, final Object... values) {
            return super.post(path, values);
        }

        @Override
        public HttpCall post(final URI uri) {
            return super.post(uri);
        }

        @Override
        public HttpCall put(final PathTemplate path, final Object... values) {
            return super.put(path, values);
        }

        @Override
        public HttpCall patch(final PathTemplate path, final Object... values) {
            return super.patch(path, values);
        }

        @Override
        public HttpCall delete(final PathTemplate path, final Object... values) {
            return super.delete(path, values);
        }
    }
}
