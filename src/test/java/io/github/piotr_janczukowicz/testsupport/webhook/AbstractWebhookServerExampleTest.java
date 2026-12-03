package io.github.piotr_janczukowicz.testsupport.webhook;

import static io.github.piotr_janczukowicz.testsupport.webhook.WebhookBodies.bytes;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

/**
 * What every example webhook server does: it prints one line per accepted event and answers 200, answers 401 to a
 * delivery it cannot authenticate, 400 to a body it cannot decode and 405 to a method other than POST. A subclass
 * starts the example and gives its events.
 */
@UnitTest
@Isolated
public abstract class AbstractWebhookServerExampleTest {

    private final List<String> printed = new CopyOnWriteArrayList<>();
    private @Nullable HttpServer server;

    /**
     * Starts the example on a free loopback port.
     *
     * @param out takes the lines the example prints
     * @return the started server
     * @throws IOException if the server cannot be started
     */
    protected abstract HttpServer start(Consumer<String> out) throws IOException;

    /**
     * Returns the path the example listens on.
     *
     * @return the path, with a leading slash
     */
    protected abstract String path();

    /**
     * Returns the headers of a signed delivery.
     *
     * @param event the value of the event header
     * @param body the body that is signed
     * @return the headers, with {@link #signatureHeader()}
     */
    protected abstract Map<String, String> headers(String event, byte[] body);

    /**
     * Returns the header that carries the signature.
     *
     * @return the name of the header
     */
    protected abstract String signatureHeader();

    /**
     * Returns the event header of a push.
     *
     * @return the value of the header
     */
    protected abstract String pushEvent();

    /**
     * Returns the body of a push.
     *
     * @return the body
     */
    protected abstract byte[] pushBody();

    /**
     * Returns the event header of a family with a selector.
     *
     * @return the value of the header
     */
    protected abstract String selectedEvent();

    /**
     * Returns a body of {@link #selectedEvent()}.
     *
     * @return the body
     */
    protected abstract byte[] selectedBody();

    /**
     * Returns the line the example prints for {@link #selectedBody()}.
     *
     * @return the whole line
     */
    protected abstract String selectedLine();

    /**
     * Returns the lines the example printed since the test started.
     *
     * @return the lines, in order
     */
    protected final List<String> printed() {
        return printed;
    }

    @BeforeEach
    final void startServer() throws IOException {
        server = start(printed::add);
    }

    @AfterEach
    final void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    protected final void post_shouldPrintThePushedRef_whenSignedPushSent() throws IOException {
        final byte[] body = pushBody();

        final int status = post(headers(pushEvent(), body), body);

        assertThat(status).isEqualTo(200);
        assertThat(printed).singleElement().asString().startsWith("push to ");
    }

    @Test
    protected final void post_shouldPrintTheRecordOfAFamilyWithASelector_whenSignedEventSent() throws IOException {
        final byte[] body = selectedBody();

        final int status = post(headers(selectedEvent(), body), body);

        assertThat(status).isEqualTo(200);
        assertThat(printed).containsExactly(selectedLine());
    }

    @Test
    protected final void post_shouldPrintAnUnknownEventAndAnswer200_whenTheEventIsNotKnown() throws IOException {
        final byte[] body = bytes("{\"hello\":\"world\"}");

        final int status = post(headers("no_such_event", body), body);

        assertThat(status).isEqualTo(200);
        assertThat(printed).containsExactly("unknown event no_such_event");
    }

    @Test
    protected final void post_shouldAnswer401AndPrintNothing_whenSignatureWrong() throws IOException {
        final Map<String, String> headers = headers(pushEvent(), bytes("{}"));

        final int status = post(headers, pushBody());

        assertThat(status).isEqualTo(401);
        assertThat(printed).isEmpty();
    }

    @Test
    protected final void post_shouldAnswer401_whenSignatureMissing() throws IOException {
        final byte[] body = pushBody();
        final Map<String, String> headers = new HashMap<>(headers(pushEvent(), body));
        headers.remove(signatureHeader());

        final int status = post(headers, body);

        assertThat(status).isEqualTo(401);
        assertThat(printed).isEmpty();
    }

    @Test
    protected final void post_shouldAnswer400_whenSignedBodyIsNotJson() throws IOException {
        final byte[] body = bytes("not json");

        final int status = post(headers(pushEvent(), body), body);

        assertThat(status).isEqualTo(400);
        assertThat(printed).isEmpty();
    }

    @Test
    protected final void get_shouldAnswer405_whenTheMethodIsNotPost() throws IOException {
        final int status = send("GET", Map.of(), null);

        assertThat(status).isEqualTo(405);
    }

    /**
     * Posts a body to the example.
     *
     * @param headers the request headers
     * @param body the request body
     * @return the status of the answer
     * @throws IOException if the request fails
     */
    protected final int post(final Map<String, String> headers, final byte[] body) throws IOException {
        return send("POST", headers, body);
    }

    private int send(final String method, final Map<String, String> headers, final byte @Nullable [] body)
            throws IOException {
        final HttpURLConnection connection = (HttpURLConnection)
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path())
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
