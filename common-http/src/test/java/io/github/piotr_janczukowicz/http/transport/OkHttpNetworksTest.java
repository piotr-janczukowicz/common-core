package io.github.piotr_janczukowicz.http.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@UnitTest
class OkHttpNetworksTest {

    @Test
    void constructor_shouldThrow_whenInvoked() throws Exception {
        final Constructor<OkHttpNetworks> constructor = OkHttpNetworks.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    private static Response challenge(final String method, final String url, final @Nullable String authorization) {
        final Request.Builder request = new Request.Builder().url(url).method(method, null);
        if (authorization != null) {
            request.header("Proxy-Authorization", authorization);
        }
        return new Response.Builder()
                .request(request.build())
                .protocol(Protocol.HTTP_1_1)
                .code(407)
                .message("Proxy Authentication Required")
                .build();
    }

    @Test
    void proxyAnswer_shouldAddCredentials_whenRequestIsConnect() {
        final Response response = challenge("CONNECT", "https://example.com/", null);

        final Request answer = OkHttpNetworks.proxyAnswer(response, "Basic abc");

        assertThat(answer).isNotNull();
        assertThat(answer.header("Proxy-Authorization")).isEqualTo("Basic abc");
    }

    @Test
    void proxyAnswer_shouldAddCredentials_whenTargetIsPlainHttp() {
        final Response response = challenge("GET", "http://example.com/", null);

        final Request answer = OkHttpNetworks.proxyAnswer(response, "Basic abc");

        assertThat(answer).isNotNull();
        assertThat(answer.header("Proxy-Authorization")).isEqualTo("Basic abc");
    }

    @Test
    void proxyAnswer_shouldReturnNull_whenHttpsRequestIsNotConnect() {
        final Response response = challenge("GET", "https://example.com/", null);

        final Request answer = OkHttpNetworks.proxyAnswer(response, "Basic abc");

        assertThat(answer).isNull();
    }

    @Test
    void proxyAnswer_shouldReturnNull_whenCredentialsWereAlreadySent() {
        final Response response = challenge("CONNECT", "https://example.com/", "Basic abc");

        final Request answer = OkHttpNetworks.proxyAnswer(response, "Basic abc");

        assertThat(answer).isNull();
    }
}
