package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaderNames;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings.Defaults;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.time.Duration;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

@UnitTest
class ClientSettingsTest {

    private static final Defaults DEFAULTS = new Defaults(
            URI.create("https://api.example.test/"),
            transport -> transport.maxConcurrentRequests(1),
            Duration.ofSeconds(1));

    private static final Function<URI, Duration> GHES_ZERO =
            uri -> uri.getPath().startsWith("/api/v3") ? Duration.ZERO : Duration.ofSeconds(1);

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<ClientSettings> constructor = ClientSettings.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void requireNoUserAgent_shouldRefuse_whenTheHeadersSetUserAgentInAnyCase() {
        final HttpHeaders headers = HttpHeaders.of("user-agent", "mine");

        final Throwable thrown = catchThrowable(() -> ClientSettings.requireNoUserAgent(headers));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("defaultHeaders must not set User-Agent: it is an argument of the client");
    }

    @Test
    void requireNoUserAgent_shouldAccept_whenTheHeadersSetOthers() {
        final HttpHeaders headers = HttpHeaders.of(HttpHeaderNames.ACCEPT, "application/json");

        final Throwable thrown = catchThrowable(() -> ClientSettings.requireNoUserAgent(headers));

        assertThat(thrown).isNull();
    }

    @Test
    void requireNoHeader_shouldRefuseWithTheReason_whenTheHeaderIsSet() {
        final HttpHeaders headers = HttpHeaders.of("X-Api-Version", "1");

        final Throwable thrown =
                catchThrowable(() -> ClientSettings.requireNoHeader(headers, "x-api-version", "the client fixes it"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("defaultHeaders must not set x-api-version: the client fixes it");
    }

    @Test
    void requireNoHeader_shouldAccept_whenTheHeaderIsAbsent() {
        final Throwable thrown = catchThrowable(
                () -> ClientSettings.requireNoHeader(HttpHeaders.empty(), "X-Api-Version", "the client fixes it"));

        assertThat(thrown).isNull();
    }

    @Test
    void requireNoHeader_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final HttpHeaders headers = HttpHeaders.empty();

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> ClientSettings.requireNoHeader(null, "X", "r")))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("defaultHeaders");
            softly.assertThat(catchThrowable(() -> ClientSettings.requireNoHeader(headers, null, "r")))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("name");
            softly.assertThat(catchThrowable(() -> ClientSettings.requireNoHeader(headers, "X", null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("reason");
            softly.assertThat(catchThrowable(() -> ClientSettings.requireNoUserAgent(null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("defaultHeaders");
        });
    }

    @Test
    void requireNoHeaders_shouldRefuse_whenDefaultHeadersSetANamedHeaderInAnotherCase() {
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .defaultHeaders(HttpHeaders.of("private-token", "x"))
                .build();
        final Set<String> names = Set.of("PRIVATE-TOKEN");

        final Throwable thrown = catchThrowable(() -> ClientSettings.requireNoHeaders(settings, names, "r"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("defaultHeaders must not set PRIVATE-TOKEN: r");
    }

    @Test
    void requireNoHeaders_shouldAccept_whenNoNamedHeaderIsSet() {
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .defaultHeaders(HttpHeaders.of("X-Custom", "x"))
                .build();
        final Set<String> names = Set.of("PRIVATE-TOKEN", "Authorization");

        final Throwable thrown = catchThrowable(() -> ClientSettings.requireNoHeaders(settings, names, "r"));

        assertThat(thrown).isNull();
    }

    @Test
    void requireMinimum_shouldRefuse_whenTheIntervalIsBelowTheMinimum() {
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .mutationInterval(Duration.ofMillis(500))
                .build();
        final Duration minimum = Duration.ofSeconds(1);

        final Throwable thrown = catchThrowable(() -> ClientSettings.requireMinimum(settings, minimum));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mutationInterval");
    }

    @Test
    void requireMinimum_shouldAccept_whenTheIntervalEqualsTheMinimum() {
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .mutationInterval(Duration.ofSeconds(1))
                .build();
        final Duration minimum = Duration.ofSeconds(1);

        final Throwable thrown = catchThrowable(() -> ClientSettings.requireMinimum(settings, minimum));

        assertThat(thrown).isNull();
    }

    @Test
    void build_shouldUseTheDefaultForTheBaseUri_whenNoIntervalWasSet() {
        final ServiceClientSettings.Builder builder =
                ServiceClientSettings.builder(DEFAULTS).baseUri(URI.create("https://ghes.example.test/api/v3/"));

        final ServiceClientSettings settings = ClientSettings.build(builder, GHES_ZERO);

        assertThat(settings.mutationInterval()).isEqualTo(Duration.ZERO);
    }

    @Test
    void build_shouldKeepTheSetInterval_whenOneWasSet() {
        final ServiceClientSettings.Builder builder = ServiceClientSettings.builder(DEFAULTS)
                .baseUri(URI.create("https://ghes.example.test/api/v3/"))
                .mutationInterval(Duration.ofSeconds(1));

        final ServiceClientSettings settings = ClientSettings.build(builder, GHES_ZERO);

        assertThat(settings.mutationInterval()).isEqualTo(Duration.ofSeconds(1));
    }
}
