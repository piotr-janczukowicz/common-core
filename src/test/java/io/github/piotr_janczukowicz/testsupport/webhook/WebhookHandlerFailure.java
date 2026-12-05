package io.github.piotr_janczukowicz.testsupport.webhook;

import com.sun.net.httpserver.HttpServer;
import io.github.piotr_janczukowicz.testsupport.IoFunction;
import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Pins what an example webhook server answers when the code that handles an accepted event throws: the answer must be a
 * status, so that the sender sees a failure it can retry and not a dropped connection.
 */
public final class WebhookHandlerFailure {

    private WebhookHandlerFailure() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Starts an example whose handler throws a {@link RuntimeException} for every accepted event, posts one delivery
     * and stops the example.
     *
     * @param start starts the example on a free loopback port with the given line sink as its handler
     * @param path the path the example listens on, with a leading slash
     * @param headers the headers of a delivery the example accepts
     * @param body the body of that delivery
     * @return the status of the answer
     * @throws IOException if the example cannot be started, or answers with no status
     */
    public static int statusWhenTheHandlerFails(
            final IoFunction<Consumer<String>, HttpServer> start,
            final String path,
            final Map<String, String> headers,
            final byte[] body)
            throws IOException {
        final HttpServer server = start.apply(line -> {
            throw new IllegalStateException("the handler failed");
        });
        try {
            return WebhookRequests.send(server, "POST", path, headers, body);
        } finally {
            server.stop(0);
        }
    }
}
