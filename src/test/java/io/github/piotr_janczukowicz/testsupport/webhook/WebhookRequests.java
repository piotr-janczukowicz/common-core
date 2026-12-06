package io.github.piotr_janczukowicz.testsupport.webhook;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Map;
import org.jspecify.annotations.Nullable;

final class WebhookRequests {

    private WebhookRequests() {
        throw new UnsupportedOperationException("Utility class");
    }

    static int send(
            final HttpServer server,
            final String method,
            final String path,
            final Map<String, String> headers,
            final byte @Nullable [] body)
            throws IOException {
        final HttpURLConnection connection = (HttpURLConnection)
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path)
                        .toURL()
                        .openConnection();
        try {
            connection.setRequestMethod(method);
            headers.forEach(connection::setRequestProperty);
            if (body != null) {
                connection.setDoOutput(true);
                connection.getOutputStream().write(body);
            }
            return connection.getResponseCode();
        } finally {
            connection.disconnect();
        }
    }
}
