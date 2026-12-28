package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.client.ServiceClientSettings;
import io.github.piotr_janczukowicz.http.transport.ConditionalCacheConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.transport.HttpTransportConfiguration;
import io.github.piotr_janczukowicz.http.transport.RateLimitDetector;
import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.http.transport.RetryingHttpTransport;
import io.github.piotr_janczukowicz.test.http.HttpTransportMocks;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
@Isolated
class ClientStackLoggedTest {

    private static final URI BASE = URI.create("https://api.example.test/v1/?token=secret");

    @Test
    void assemble_shouldLogTheStackWithoutTheQuery_whenDebugIsOn() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientStack.class)) {
            captor.setLogLevelToDebug();
            assemble(scripted, Duration.ZERO, RetryingHttpTransport::new).close();
            logs = captor.getDebugLogs();
        }

        assertThat(logs)
                .singleElement()
                .asString()
                .contains("Sample client stack for https://api.example.test")
                .contains("mutation pacing off")
                .doesNotContain("secret");
    }

    @Test
    void assemble_shouldShowTheMutationInterval_whenOneIsSet() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientStack.class)) {
            captor.setLogLevelToDebug();
            assemble(scripted, Duration.ofSeconds(1), RetryingHttpTransport::new)
                    .close();
            logs = captor.getDebugLogs();
        }

        assertThat(logs).singleElement().asString().contains("mutation pacing PT1S");
    }

    @Test
    void assemble_shouldLogTheRefusalCloseTheBaseAndRethrow_whenTheRetryLayerRefuses() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown;
        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientStack.class)) {
            captor.setLogLevelToDebug();
            thrown = catchThrowable(() -> assemble(scripted, Duration.ZERO, (delegate, retry, detector) -> {
                throw new IllegalStateException("refused");
            }));
            logs = captor.getDebugLogs();
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("refused");
            softly.assertThat(scripted.isClosed()).isTrue();
            softly.assertThat(logs)
                    .anySatisfy(line -> assertThat(line)
                            .contains("The Sample client was refused with")
                            .contains("refused"));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"transport", "retry", "cache", "vendor", "baseUri"})
    void assemble_shouldCloseTheBaseAndThrowNullPointerException_whenAnArgumentIsNull(final String missing) {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> ClientStack.assemble(
                scripted.transport(),
                "transport".equals(missing) ? null : HttpTransportConfiguration.defaults(),
                "retry".equals(missing) ? null : RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                "cache".equals(missing) ? null : ConditionalCacheConfiguration.defaults(),
                Set.of(),
                RetryingHttpTransport::new,
                "vendor".equals(missing) ? null : "Sample",
                "baseUri".equals(missing) ? null : BASE));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining(missing);
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndThrowNullPointerException_whenTheMutationIntervalIsNullAtDebug() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown;
        try (LogCaptor captor = LogCaptor.forClass(ClientStack.class)) {
            captor.setLogLevelToDebug();
            thrown = catchThrowable(() -> assemble(scripted, null, RetryingHttpTransport::new));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("mutationInterval");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndThrowNullPointerException_whenTheDetectorIsNullAtDebug() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown;
        try (LogCaptor captor = LogCaptor.forClass(ClientStack.class)) {
            captor.setLogLevelToDebug();
            thrown = catchThrowable(() -> ClientStack.assemble(
                    scripted.transport(),
                    HttpTransportConfiguration.defaults(),
                    RetryConfiguration.defaults(),
                    null,
                    Duration.ZERO,
                    ConditionalCacheConfiguration.defaults(),
                    Set.of(),
                    RetryingHttpTransport::new,
                    "Sample",
                    BASE));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("detector");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndThrowNullPointerException_whenTheVaryingHeadersAreNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> ClientStack.assemble(
                scripted.transport(),
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                null,
                RetryingHttpTransport::new,
                "Sample",
                BASE));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("varyingHeaders");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldCloseTheBaseAndThrowNullPointerException_whenTheRetryLayerIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> assemble(scripted, Duration.ZERO, null));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("retryLayer");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assemble_shouldRethrowTheRefusalWithTheCloseFailureSuppressed_whenClosingTheBaseFails() {
        final RuntimeException closeFailure = new IllegalStateException("close failed");
        final RuntimeException refusal = new IllegalArgumentException("refused");

        final Throwable thrown = catchThrowable(() -> ClientStack.assemble(
                HttpTransportMocks.failingToClose(closeFailure),
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                Set.of(),
                (delegate, retry, detector) -> {
                    throw refusal;
                },
                "Sample",
                BASE));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isSameAs(refusal);
            softly.assertThat(thrown.getSuppressed()).containsExactly(closeFailure);
        });
    }

    @Test
    void assemble_shouldKeepTheNullPointerExceptionWithTheCloseFailureSuppressed_whenAnArgumentIsNullAndClosingFails() {
        final RuntimeException closeFailure = new IllegalStateException("close failed");

        final Throwable thrown = catchThrowable(() -> ClientStack.assemble(
                HttpTransportMocks.failingToClose(closeFailure),
                null,
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                Set.of(),
                RetryingHttpTransport::new,
                "Sample",
                BASE));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("transport");
            softly.assertThat(thrown.getSuppressed()).containsExactly(closeFailure);
        });
    }

    @Test
    void assembleClient_shouldReturnTheClientBuiltOverTheStack_whenNothingRefuses() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final HttpTransport[] built = new HttpTransport[1];
        final String client = assembleClient(scripted.transport(), stack -> {
            built[0] = stack;
            return "client";
        });

        assertSoftly(softly -> {
            softly.assertThat(client).isEqualTo("client");
            softly.assertThat(built[0]).isNotNull().isNotSameAs(scripted.transport());
            softly.assertThat(scripted.isClosed()).isFalse();
        });
    }

    @Test
    void assembleClient_shouldCloseTheStackAndRethrow_whenTheClientIsRefused() {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        final RuntimeException refusal = new IllegalArgumentException("refused");

        final Throwable thrown = catchThrowable(() -> assembleClient(scripted.transport(), stack -> {
            throw refusal;
        }));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isSameAs(refusal);
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assembleClient_shouldKeepTheRefusalWithTheCloseFailureSuppressed_whenClosingTheStackFails() {
        final RuntimeException closeFailure = new IllegalStateException("close failed");
        final RuntimeException refusal = new IllegalArgumentException("refused");

        final Throwable thrown =
                catchThrowable(() -> assembleClient(HttpTransportMocks.failingToClose(closeFailure), stack -> {
                    throw refusal;
                }));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isSameAs(refusal);
            softly.assertThat(thrown.getSuppressed()).containsExactly(closeFailure);
        });
    }

    @Test
    void assembleClient_shouldCloseTheBaseAndThrowNullPointerException_whenTheStackIsRefused() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> ClientStack.assembleClient(
                scripted.transport(),
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                null,
                ConditionalCacheConfiguration.defaults(),
                Set.of(),
                RetryingHttpTransport::new,
                "Sample",
                BASE,
                stack -> "client"));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("mutationInterval");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assembleClient_shouldCloseTheStackAndThrowNullPointerException_whenTheClientFunctionIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying();

        final Throwable thrown = catchThrowable(() -> assembleClient(scripted.transport(), null));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("client");
            softly.assertThat(scripted.isClosed()).isTrue();
        });
    }

    @Test
    void assembleClient_shouldLogTheProfileVendor_whenSettingsAreGiven() {
        final ScriptedTransport scripted = ScriptedTransport.replying();
        final ServiceClientSettings settings = ServiceClientSettings.builder(
                        new ServiceClientSettings.Defaults(BASE, UnaryOperator.identity(), Duration.ZERO))
                .build();

        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ClientStack.class)) {
            captor.setLogLevelToDebug();
            ClientStack.assembleClient(
                            scripted.transport(),
                            settings,
                            RateLimitDetector.defaults(),
                            FakeProfiles.profile(),
                            RetryingHttpTransport::new,
                            Function.<HttpTransport>identity())
                    .close();
            logs = captor.getDebugLogs();
        }

        assertThat(logs).singleElement().asString().startsWith("Fake client stack for");
    }

    @Test
    void assemble_shouldThrowNullPointerException_whenTheBaseIsNull() {
        final Throwable thrown = catchThrowable(() -> ClientStack.assemble(
                null,
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                Set.of(),
                RetryingHttpTransport::new,
                "Sample",
                BASE));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("base");
    }

    private static <C> C assembleClient(final HttpTransport base, final Function<HttpTransport, C> client) {
        return ClientStack.assembleClient(
                base,
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                Duration.ZERO,
                ConditionalCacheConfiguration.defaults(),
                Set.of(),
                RetryingHttpTransport::new,
                "Sample",
                BASE,
                client);
    }

    private static HttpTransport assemble(
            final ScriptedTransport scripted, final Duration mutationInterval, final ClientStack.RetryLayer layer) {
        return ClientStack.assemble(
                scripted.transport(),
                HttpTransportConfiguration.defaults(),
                RetryConfiguration.defaults(),
                RateLimitDetector.defaults(),
                mutationInterval,
                ConditionalCacheConfiguration.defaults(),
                Set.of(),
                layer,
                "Sample",
                BASE);
    }
}
