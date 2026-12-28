package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStreamResponse;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.uri.ParsedUrl;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.net.URI;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

@UnitTest
class RequestRulesHttpTransportTest {

    private static final String RULE_HEADER = "X-Rule";
    private static final UnaryOperator<HttpRequest> ADD_HEADER = request ->
            new HttpRequest(request.method(), request.url(), request.headers().with(RULE_HEADER, "on"), request.body());

    @Test
    void execute_shouldSendTheRewrittenRequest_whenARuleIsSet() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying(reply());
        final HttpResponse response;
        try (HttpTransport transport = new RequestRulesHttpTransport(scripted.transport(), ADD_HEADER)) {
            response = transport.execute(request());
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).headers().get(RULE_HEADER)).contains("on");
            softly.assertThat(response.statusCode()).isEqualTo(202);
        });
    }

    @Test
    void stream_shouldSendTheRewrittenRequest_whenARuleIsSet() throws Exception {
        final ScriptedTransport scripted = ScriptedTransport.replying(reply());
        final int status;
        try (HttpTransport transport = new RequestRulesHttpTransport(scripted.transport(), ADD_HEADER);
                HttpStreamResponse response = transport.stream(request())) {
            status = response.statusCode();
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).headers().get(RULE_HEADER)).contains("on");
            softly.assertThat(status).isEqualTo(202);
        });
    }

    @Test
    void execute_shouldThrowNullPointerException_whenTheRuleReturnsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying(reply());
        final HttpTransport transport = new RequestRulesHttpTransport(scripted.transport(), request -> null);

        final Throwable thrown = catchThrowable(() -> transport.execute(request()));

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessage("the request rule returned null");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void execute_shouldSendNothing_whenTheRuleThrows() {
        final ScriptedTransport scripted = ScriptedTransport.replying(reply());
        final HttpTransport transport = new RequestRulesHttpTransport(scripted.transport(), request -> {
            throw new IllegalStateException("refused");
        });

        final Throwable thrown = catchThrowable(() -> transport.execute(request()));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("refused");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void close_shouldCloseTheDelegate_whenClosed() {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        final HttpTransport transport = new RequestRulesHttpTransport(scripted.transport(), ADD_HEADER);

        transport.close();

        assertThat(scripted.isClosed()).isTrue();
    }

    @Test
    void constructor_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final HttpTransport delegate = ScriptedTransport.replying().transport();

        final Throwable withoutDelegate = catchThrowable(() -> new RequestRulesHttpTransport(null, ADD_HEADER));
        final Throwable withoutRule = catchThrowable(() -> new RequestRulesHttpTransport(delegate, null));

        assertSoftly(softly -> {
            softly.assertThat(withoutDelegate)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("delegate");
            softly.assertThat(withoutRule)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("rule");
        });
    }

    private static HttpRequest request() {
        return new HttpRequest(
                HttpMethod.GET,
                ParsedUrl.of(URI.create("https://api.example.test/user")),
                HttpHeaders.empty(),
                HttpBody.absent());
    }

    private static HttpResponse reply() {
        return new HttpResponse(202, HttpHeaders.empty(), HttpBody.absent());
    }
}
