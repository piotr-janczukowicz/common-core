package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaderNames;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import org.junit.jupiter.api.Test;

@UnitTest
class ClientSettingsTest {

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
}
