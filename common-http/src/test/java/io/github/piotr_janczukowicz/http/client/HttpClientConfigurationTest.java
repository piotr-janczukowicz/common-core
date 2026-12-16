package io.github.piotr_janczukowicz.http.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ACCEPT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class HttpClientConfigurationTest {

    private static final URI BASE = URI.create("https://api.example.test/v3");

    @Test
    void of_shouldHaveNoDefaultHeaders_whenOnlyBaseUriGiven() {
        final HttpClientConfiguration config = HttpClientConfiguration.of(BASE);

        assertSoftly(softly -> {
            softly.assertThat(config.baseUri()).isEqualTo(URI.create("https://api.example.test/v3/"));
            softly.assertThat(config.defaultHeaders()).isEqualTo(HttpHeaders.empty());
        });
    }

    @Test
    void build_shouldStoreFields_whenAllSet() {
        final HttpHeaders headers = HttpHeaders.of(ACCEPT, "application/json");

        final HttpClientConfiguration config =
                HttpClientConfiguration.builder(BASE).defaultHeaders(headers).build();

        assertSoftly(softly -> {
            softly.assertThat(config.baseUri()).isEqualTo(URI.create("https://api.example.test/v3/"));
            softly.assertThat(config.defaultHeaders()).isSameAs(headers);
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://user:s3cret@api.example.test/v1/",
                "https://api.example.test/v1/?token=s3cret",
                "https://api.example.test/v1/#s3cret"
            })
    void constructor_shouldThrowWithoutTheSecret_whenBaseUriCarriesUserInfoQueryOrFragment(final String uri) {
        final URI baseUri = URI.create(uri);
        final HttpHeaders headers = HttpHeaders.empty();

        final Throwable thrown = catchThrowable(() -> new HttpClientConfiguration(baseUri, headers));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("baseUri must not carry user info, a query or a fragment")
                .message()
                .doesNotContain("s3cret");
    }

    @Test
    void builder_shouldThrow_whenBaseUriNull() {
        final Throwable thrown = catchThrowable(() -> HttpClientConfiguration.builder(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("baseUri");
    }

    @Test
    void defaultHeaders_shouldThrow_whenNull() {
        final HttpClientConfiguration.Builder builder = HttpClientConfiguration.builder(BASE);

        final Throwable thrown = catchThrowable(() -> builder.defaultHeaders(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("defaultHeaders");
    }

    @Test
    void constructor_shouldThrow_whenBaseUriNull() {
        final HttpHeaders headers = HttpHeaders.empty();

        final Throwable thrown = catchThrowable(() -> new HttpClientConfiguration(null, headers));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("baseUri");
    }

    @Test
    void constructor_shouldThrow_whenDefaultHeadersNull() {
        final Throwable thrown = catchThrowable(() -> new HttpClientConfiguration(BASE, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("defaultHeaders");
    }
}
