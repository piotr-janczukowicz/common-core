package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpCallEvent;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.client.HttpOriginViolationException;
import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProviders;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.http.HttpTransportMocks;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.Test;

@UnitTest
class ClientBuildsTest {

    private static final URI BASE = URI.create("https://api.example.test/v1/");

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<ClientBuilds> constructor = ClientBuilds.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void http_shouldWireTheGuardTheMapperTheAuthAndTheObservers_whenAllAreGiven() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(200, "", "X-Seen", "1"));
        final AtomicReference<HttpHeaders> observed = new AtomicReference<>();
        final List<HttpCallEvent> events = new ArrayList<>();
        final HttpClient.Builder builder = ClientBuilds.http(
                scripted.transport(),
                BASE,
                HttpHeaders.of("X-Default", "d"),
                new HttpOriginGuard(BASE),
                HttpException::from,
                AuthenticationProviders.bearer("token"),
                Set.of(),
                observed::set,
                events::add);

        try (HttpClient client = builder.build()) {
            client.execute(HttpCall.get("/ping"));
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).headers().get("X-Default")).hasValue("d");
            softly.assertThat(scripted.request(0).headers().get("Authorization"))
                    .hasValue("Bearer token");
            softly.assertThat(observed.get().get("X-Seen")).hasValue("1");
            softly.assertThat(events).hasSize(1);
        });
    }

    @Test
    void http_shouldAcceptTheOriginOfTheGuard_whenItIsNotTheBaseOrigin() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.ok(""));
        final URI other = URI.create("https://other.example.test/");
        final HttpClient.Builder builder = ClientBuilds.http(
                scripted.transport(),
                BASE,
                HttpHeaders.empty(),
                new HttpOriginGuard(other),
                HttpException::from,
                AuthenticationProviders.none(),
                Set.of(),
                headers -> {},
                null);

        final HttpResponse response;
        try (HttpClient client = builder.build()) {
            response = client.execute(HttpCall.of(HttpMethod.GET, other.resolve("/user")));
        }

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @Test
    void http_shouldRefuseTheBaseOrigin_whenTheGuardAcceptsAnotherOrigin() {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.ok(""));
        final HttpClient.Builder builder = ClientBuilds.http(
                scripted.transport(),
                BASE,
                HttpHeaders.empty(),
                new HttpOriginGuard(URI.create("https://other.example.test/")),
                HttpException::from,
                AuthenticationProviders.none(),
                Set.of(),
                headers -> {},
                null);

        final Throwable thrown;
        try (HttpClient client = builder.build()) {
            thrown = catchThrowable(() -> client.execute(HttpCall.get("/ping")));
        }

        assertThat(thrown).isInstanceOf(HttpOriginViolationException.class);
    }

    @Test
    void http_shouldBuildWithoutACallObserver_whenNoneIsGiven() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.ok(""));
        final HttpClient.Builder builder = ClientBuilds.http(
                scripted.transport(),
                BASE,
                HttpHeaders.empty(),
                new HttpOriginGuard(BASE),
                HttpException::from,
                AuthenticationProviders.none(),
                Set.of(),
                headers -> {},
                null);

        final HttpResponse response;
        try (HttpClient client = builder.build()) {
            response = client.execute(HttpCall.get("/ping"));
        }

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @Test
    void build_shouldReturnTheClientAndLogTheBuild_whenTheBuildSucceeds() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final String client;
        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientBuilds.class)) {
            captor.setLogLevelToDebug();
            client = ClientBuilds.build(scripted.transport(), "Sample", BASE, false, "agent", null, agent -> "client");
            logs = captor.getDebugLogs();
        }

        assertSoftly(softly -> {
            softly.assertThat(client).isEqualTo("client");
            softly.assertThat(scripted.isClosed()).isFalse();
            softly.assertThat(logs)
                    .singleElement()
                    .asString()
                    .contains("Building a Sample client for https://api.example.test");
        });
    }

    @Test
    void build_shouldCloseTheTransportLogAndRethrow_whenTheBuildRefuses() {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        final Function<String, String> refusing = agent -> {
            throw new IllegalStateException("refused");
        };

        final Throwable thrown;
        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientBuilds.class)) {
            captor.setLogLevelToDebug();
            thrown = catchThrowable(
                    () -> ClientBuilds.build(scripted.transport(), "Sample", BASE, false, "agent", null, refusing));
            logs = captor.getDebugLogs();
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("refused");
            softly.assertThat(scripted.isClosed()).isTrue();
            softly.assertThat(logs)
                    .anySatisfy(line -> assertThat(line)
                            .contains("Building the Sample client failed with")
                            .contains("refused"));
        });
    }

    @Test
    void build_shouldRethrowTheBuildFailureWithTheCloseFailureSuppressed_whenClosingTheTransportFails() {
        final RuntimeException closeFailure = new IllegalStateException("close failed");
        final RuntimeException buildFailure = new IllegalArgumentException("refused");
        final HttpTransport transport = HttpTransportMocks.failingToClose(closeFailure);

        final Throwable thrown =
                catchThrowable(() -> ClientBuilds.build(transport, "Sample", BASE, false, "agent", null, agent -> {
                    throw buildFailure;
                }));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isSameAs(buildFailure);
            softly.assertThat(thrown.getSuppressed()).containsExactly(closeFailure);
        });
    }

    @Test
    void build_shouldPassTheUserAgentAndLogTheDetails_whenTheChecksPass() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final String client;
        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientBuilds.class)) {
            captor.setLogLevelToDebug();
            client = ClientBuilds.build(
                    scripted.transport(),
                    "Sample",
                    BASE,
                    false,
                    "agent/1",
                    () -> "flavor cloud",
                    agent -> "client " + agent);
            logs = captor.getDebugLogs();
        }

        assertSoftly(softly -> {
            softly.assertThat(client).isEqualTo("client agent/1");
            softly.assertThat(scripted.isClosed()).isFalse();
            softly.assertThat(logs)
                    .singleElement()
                    .asString()
                    .contains("Building a Sample client for https://api.example.test")
                    .contains("flavor cloud");
        });
    }

    @Test
    void build_shouldLogWithoutDetails_whenNoneAreGiven() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientBuilds.class)) {
            captor.setLogLevelToDebug();
            ClientBuilds.build(scripted.transport(), "Sample", BASE, false, "agent", null, agent -> agent);
            logs = captor.getDebugLogs();
        }

        assertThat(logs)
                .singleElement()
                .asString()
                .isEqualTo("Building a Sample client for https://api.example.test/v1/");
    }

    @Test
    void build_shouldCloseTheTransportAndThrowNullPointerException_whenTheUserAgentIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(
                () -> ClientBuilds.build(scripted.transport(), "Sample", BASE, false, null, null, agent -> agent));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("userAgent");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void build_shouldCloseTheTransportAndRefuse_whenTheBaseUriIsPlainHttpToARemoteHostAndNotAllowed() {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        final URI plain = URI.create("http://api.example.test/v1/");

        final Throwable thrown = catchThrowable(
                () -> ClientBuilds.build(scripted.transport(), "Sample", plain, false, "agent", null, agent -> agent));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("plain http");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void build_shouldKeepTheRefusalWithTheCloseFailureSuppressed_whenClosingTheTransportFails() {
        final RuntimeException closeFailure = new IllegalStateException("close failed");
        final HttpTransport transport = HttpTransportMocks.failingToClose(closeFailure);
        final URI plain = URI.create("http://api.example.test/v1/");

        final Throwable thrown = catchThrowable(
                () -> ClientBuilds.build(transport, "Sample", plain, false, "agent", null, agent -> agent));

        assertSoftly(softly -> {
            softly.assertThat(thrown).hasMessageContaining("plain http");
            softly.assertThat(thrown.getSuppressed()).containsExactly(closeFailure);
        });
    }

    @Test
    void build_shouldBuildTheClient_whenPlainHttpIsAllowed() {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        final URI plain = URI.create("http://api.example.test/v1/");

        final String client = ClientBuilds.build(scripted.transport(), "Sample", plain, true, "agent", null, a -> a);

        assertSoftly(softly -> {
            softly.assertThat(client).isEqualTo("agent");
            softly.assertThat(scripted.isClosed()).isFalse();
        });
    }

    @Test
    void build_shouldCloseTheTransportAndRethrow_whenTheBuilderRefuses() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(
                () -> ClientBuilds.build(scripted.transport(), "Sample", BASE, false, "agent", null, agent -> {
                    throw new IllegalStateException("refused");
                }));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("refused");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void build_shouldThrowNullPointerException_whenAnArgumentOfTheCheckedBuildIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable transport =
                catchThrowable(() -> ClientBuilds.build(null, "Sample", BASE, false, "a", null, agent -> agent));
        final Throwable vendor = catchThrowable(
                () -> ClientBuilds.build(scripted.transport(), null, BASE, false, "a", null, agent -> agent));
        final Throwable baseUri = catchThrowable(
                () -> ClientBuilds.build(scripted.transport(), "Sample", null, false, "a", null, agent -> agent));
        final Throwable build = catchThrowable(() ->
                ClientBuilds.build(scripted.transport(), "Sample", BASE, false, "a", null, (Function<String, ?>) null));

        assertSoftly(softly -> {
            softly.assertThat(transport)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("transport");
            softly.assertThat(vendor).isInstanceOf(NullPointerException.class).hasMessageContaining("vendor");
            softly.assertThat(baseUri).isInstanceOf(NullPointerException.class).hasMessageContaining("baseUri");
            softly.assertThat(build).isInstanceOf(NullPointerException.class).hasMessageContaining("build");
        });
    }
}
