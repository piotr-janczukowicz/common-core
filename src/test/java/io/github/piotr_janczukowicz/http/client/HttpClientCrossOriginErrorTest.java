package io.github.piotr_janczukowicz.http.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.LOCATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStatus;
import io.github.piotr_janczukowicz.http.HttpStreamResponse;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.test.http.HttpTransportMocks;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@UnitTest
class HttpClientCrossOriginErrorTest {

    private static final URI BASE = URI.create("https://api.example.test/");
    private static final String SECRET_BODY = "<Error><AWSAccessKeyId>AKIAEXAMPLE</AWSAccessKeyId></Error>";

    private HttpTransport transport;

    @BeforeEach
    void setUpTransport() {
        transport = HttpTransportMocks.mock();
    }

    @Test
    void execute_shouldDropTheBody_whenTheErrorComesFromAnotherOrigin() throws IOException {
        when(transport.execute(any()))
                .thenReturn(redirectTo("https://cdn.example.test/file?X-Amz-Signature=abc"))
                .thenReturn(forbidden());

        final Throwable thrown;
        try (HttpClient client = client()) {
            thrown = catchThrowable(() -> client.execute(HttpCall.get("/file")));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class).hasMessage("HTTP 403");
            softly.assertThat(((HttpException) thrown).body()).isEmpty();
        });
    }

    @Test
    void stream_shouldDropTheBody_whenTheErrorComesFromAnotherOrigin() throws IOException {
        when(transport.stream(any()))
                .thenReturn(HttpStreamResponse.buffered(redirectTo("https://cdn.example.test/file")))
                .thenReturn(HttpStreamResponse.streaming(
                        HttpStatus.FORBIDDEN.code(),
                        HttpHeaders.empty(),
                        new ByteArrayInputStream(SECRET_BODY.getBytes(StandardCharsets.UTF_8))));

        final Throwable thrown;
        try (HttpClient client = client()) {
            thrown = catchThrowable(() -> client.stream(HttpCall.get("/file"), HttpStreamResponse::statusCode));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class).hasMessage("HTTP 403");
            softly.assertThat(((HttpException) thrown).body()).isEmpty();
        });
    }

    @Test
    void execute_shouldKeepTheBody_whenTheErrorComesFromTheRequestedOrigin() throws IOException {
        when(transport.execute(any())).thenReturn(forbidden());

        final Throwable thrown;
        try (HttpClient client = client()) {
            thrown = catchThrowable(() -> client.execute(HttpCall.get("/file")));
        }

        assertThat(thrown).isInstanceOf(HttpException.class).hasMessageContaining("AKIAEXAMPLE");
    }

    private static HttpResponse forbidden() {
        return new HttpResponse(
                HttpStatus.FORBIDDEN.code(),
                HttpHeaders.empty(),
                HttpBody.of(SECRET_BODY.getBytes(StandardCharsets.UTF_8)));
    }

    private static HttpResponse redirectTo(final String location) {
        return new HttpResponse(
                HttpStatus.FOUND.code(), HttpHeaders.ofLists(Map.of(LOCATION, List.of(location))), HttpBody.absent());
    }

    private HttpClient client() {
        return HttpClient.builder(
                        transport, HttpClientConfiguration.builder(BASE).build())
                .build();
    }
}
