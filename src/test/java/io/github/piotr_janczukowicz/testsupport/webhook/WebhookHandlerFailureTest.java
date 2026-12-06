package io.github.piotr_janczukowicz.testsupport.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.sun.net.httpserver.HttpServer;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

@UnitTest
class WebhookHandlerFailureTest {

    private static HttpServer example(final Consumer<String> out, final boolean answerFailures) throws IOException {
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/hook", exchange -> {
            try (exchange) {
                try {
                    out.accept("event");
                    exchange.sendResponseHeaders(200, -1);
                } catch (RuntimeException e) {
                    if (answerFailures) {
                        exchange.sendResponseHeaders(500, -1);
                    }
                }
            }
        });
        server.start();
        return server;
    }

    @Test
    void statusWhenTheHandlerFails_shouldGiveTheStatus_whenTheExampleAnswersAFailure() throws IOException {
        final int status = WebhookHandlerFailure.statusWhenTheHandlerFails(
                out -> example(out, true), "/hook", Map.of("X-Event", "push"), new byte[] {'{', '}'});

        assertThat(status).isEqualTo(500);
    }

    @Test
    void statusWhenTheHandlerFails_shouldFail_whenTheExampleAnswersNothing() {
        final Throwable thrown = catchThrowable(() -> WebhookHandlerFailure.statusWhenTheHandlerFails(
                out -> example(out, false), "/hook", Map.of("X-Event", "push"), new byte[] {'{', '}'}));

        assertThat(thrown).isInstanceOf(IOException.class);
    }
}
