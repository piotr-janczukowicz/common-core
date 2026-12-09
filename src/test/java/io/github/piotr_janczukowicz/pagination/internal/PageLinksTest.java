package io.github.piotr_janczukowicz.pagination.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.pagination.PaginationException;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@UnitTest
class PageLinksTest {

    private static final URI BASE = URI.create("https://gitlab.example.test/api/v4/");
    private static final URI CURRENT = URI.create("https://gitlab.example.test/api/v4/projects?page=1");

    @Test
    void absolute_shouldReturnTheLink_whenItIsAbsolute() {
        final URI link = URI.create("https://gitlab.example.test/api/v4/projects?page=2");

        final URI absolute = PageLinks.absolute(CURRENT, link);

        assertThat(absolute).isSameAs(link);
    }

    @Test
    void absolute_shouldResolveAgainstTheRequest_whenTheLinkIsRelative() {
        final URI absolute = PageLinks.absolute(CURRENT, URI.create("/api/v4/projects?page=2"));

        assertThat(absolute).isEqualTo(URI.create("https://gitlab.example.test/api/v4/projects?page=2"));
    }

    @Test
    void absolute_shouldThrowPaginationExceptionWithoutTheQuery_whenTheLinkCannotBeResolved() {
        final URI link = URI.create("//host:99999/api/v4/projects?page=2&token=secret");

        final Throwable thrown = catchThrowable(() -> PageLinks.absolute(CURRENT, link));

        assertThat(thrown)
                .isInstanceOf(PaginationException.class)
                .hasMessageContaining("cannot be resolved")
                .hasMessageNotContaining("secret")
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "https://other.example.test/api/v4/projects?page=2, true",
        "http://gitlab.example.test/api/v4/projects?page=2, true",
        "https://gitlab.example.test:8443/api/v4/projects, true",
        "https://gitlab.example.test/api/v4/projects?page=2, false",
        "https://other.example.test/elsewhere/projects, false",
        "https://my_host/api/v4/projects, false",
        "/api/v4/projects?page=2, false"
    })
    void differsOnlyByOrigin_shouldTellWhetherOnlyTheOriginDiffers_whenTheLinkIsGiven(
            final String link, final boolean expected) {
        final boolean differs = PageLinks.differsOnlyByOrigin(BASE, URI.create(link));

        assertThat(differs).isEqualTo(expected);
    }

    @Test
    void differsOnlyByOrigin_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final Throwable noBase = catchThrowable(() -> PageLinks.differsOnlyByOrigin(null, CURRENT));
        final Throwable noLink = catchThrowable(() -> PageLinks.differsOnlyByOrigin(BASE, null));
        final Throwable noCurrent = catchThrowable(() -> PageLinks.absolute(null, CURRENT));
        final Throwable noTarget = catchThrowable(() -> PageLinks.absolute(CURRENT, null));

        assertSoftly(softly -> {
            softly.assertThat(noBase).isInstanceOf(NullPointerException.class).hasMessageContaining("base");
            softly.assertThat(noLink).isInstanceOf(NullPointerException.class).hasMessageContaining("link");
            softly.assertThat(noCurrent)
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("currentRequest");
            softly.assertThat(noTarget).isInstanceOf(NullPointerException.class).hasMessageContaining("link");
        });
    }

    @Test
    void constructor_shouldThrow_whenCalledThroughReflection() throws Exception {
        final Constructor<PageLinks> constructor = PageLinks.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "https://other.example.test/api/v4/projects, true",
        "https://other.example.test/api/v4, true",
        "https://other.example.test/api/v4-internal/projects, false",
        "https://other.example.test/api/v4/../admin, false"
    })
    void differsOnlyByOrigin_shouldRespectPathSegments_whenTheOriginDiffers(final String link, final boolean expected) {
        assertThat(PageLinks.differsOnlyByOrigin(BASE, URI.create(link))).isEqualTo(expected);
    }

    @Test
    void differsOnlyByOrigin_shouldThrowIllegalArgumentException_whenTheBaseIsOpaque() {
        final URI opaque = URI.create("urn:x");
        final URI link = URI.create("https://other.example.test/api/v4/");

        final Throwable thrown = catchThrowable(() -> PageLinks.differsOnlyByOrigin(opaque, link));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({"file:///etc/passwd", "mailto:a@b.test", "ftp://host.example.test/x", "https:opaque", "http:opaque"})
    void absolute_shouldThrowPaginationException_whenTheLinkIsNotHttp(final String link) {
        final Throwable thrown = catchThrowable(() -> PageLinks.absolute(CURRENT, URI.create(link)));

        assertThat(thrown).isInstanceOf(PaginationException.class).hasMessageContaining("not an http(s) URL");
    }

    @ParameterizedTest
    @CsvSource({
        "https://gitlab.example.test/api/v4/projects?page=2",
        "https://GITLAB.example.test:443/elsewhere",
    })
    void requireSameOrigin_shouldPass_whenTheLinkIsOnTheOriginOfTheBase(final String link) {
        final Throwable thrown = catchThrowable(() -> PageLinks.requireSameOrigin(BASE, URI.create(link)));

        assertThat(thrown).isNull();
    }

    @Test
    void requireSameOrigin_shouldPass_whenTheLinkWritesTheIpv6HostOfTheBaseAnotherWay() {
        final URI base = URI.create("https://[::1]/api/v4/");
        final URI link = URI.create("https://[0:0:0:0:0:0:0:1]:443/api/v4/projects?page=2");

        final Throwable thrown = catchThrowable(() -> PageLinks.requireSameOrigin(base, link));

        assertThat(thrown).isNull();
    }

    @ParameterizedTest
    @CsvSource({
        "https://evil.example.test/api/v4/projects?token=secret",
        "http://gitlab.example.test/api/v4/projects",
        "https://gitlab.example.test:8443/api/v4/projects",
        "mailto:a@b.test"
    })
    void requireSameOrigin_shouldThrowPaginationException_whenTheLinkLeavesTheOrigin(final String link) {
        final Throwable thrown = catchThrowable(() -> PageLinks.requireSameOrigin(BASE, URI.create(link)));

        assertThat(thrown)
                .isInstanceOf(PaginationException.class)
                .hasMessageContaining("https://gitlab.example.test:443")
                .hasMessageNotContaining("secret");
    }

    @Test
    void requireSameOrigin_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final Throwable noBase = catchThrowable(() -> PageLinks.requireSameOrigin(null, CURRENT));
        final Throwable noLink = catchThrowable(() -> PageLinks.requireSameOrigin(BASE, null));

        assertSoftly(softly -> {
            softly.assertThat(noBase).isInstanceOf(NullPointerException.class);
            softly.assertThat(noLink).isInstanceOf(NullPointerException.class);
        });
    }

    @Test
    void withQueryParameter_shouldMoveTheParameterToTheEndAndKeepTheRawQuery_whenTheNameIsThere() {
        final URI uri = PageLinks.withQueryParameter(
                URI.create("https://api.example.test/v1/g%2Fh/items?a=1&page=3&cursor=ab%2Bc%3D%3D%2Fd%7Ce"),
                "page",
                "4");

        assertThat(uri).hasToString("https://api.example.test/v1/g%2Fh/items?a=1&cursor=ab%2Bc%3D%3D%2Fd%7Ce&page=4");
    }

    @Test
    void withQueryParameter_shouldDropTheOtherValuesOfTheName_whenTheNameIsRepeated() {
        final URI uri = PageLinks.withQueryParameter(
                URI.create("https://api.example.test/items?page=1&a=1&page=2"), "page", "5");

        assertThat(uri).hasToString("https://api.example.test/items?a=1&page=5");
    }

    @Test
    void withQueryParameter_shouldAppendTheParameter_whenTheNameIsAbsent() {
        final URI withQuery =
                PageLinks.withQueryParameter(URI.create("https://api.example.test/items?a=1"), "page", "2");
        final URI withoutQuery =
                PageLinks.withQueryParameter(URI.create("https://api.example.test/items"), "page", "2");

        assertSoftly(softly -> {
            softly.assertThat(withQuery).hasToString("https://api.example.test/items?a=1&page=2");
            softly.assertThat(withoutQuery).hasToString("https://api.example.test/items?page=2");
        });
    }

    @Test
    void withQueryParameter_shouldEncodeTheValue_whenItHoldsReservedCharacters() {
        final URI uri = PageLinks.withQueryParameter(URI.create("https://api.example.test/items"), "q", "a&b=c d");

        assertThat(uri.getRawQuery()).isEqualTo("q=a%26b%3Dc%20d");
    }

    @Test
    void withQueryParameter_shouldThrowIllegalArgument_whenUriIsNotHttp() {
        final Throwable thrown =
                catchThrowable(() -> PageLinks.withQueryParameter(URI.create("mailto:a@b.test"), "page", "2"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void withQueryParameter_shouldThrowNullPointer_whenAnArgumentIsNull() {
        final URI uri = URI.create("https://api.example.test/items");
        final Throwable noUri = catchThrowable(() -> PageLinks.withQueryParameter(null, "page", "2"));
        final Throwable noName = catchThrowable(() -> PageLinks.withQueryParameter(uri, null, "2"));
        final Throwable noValue = catchThrowable(() -> PageLinks.withQueryParameter(uri, "page", null));

        assertSoftly(softly -> {
            softly.assertThat(noUri).isInstanceOf(NullPointerException.class);
            softly.assertThat(noName).isInstanceOf(NullPointerException.class);
            softly.assertThat(noValue).isInstanceOf(NullPointerException.class);
        });
    }
}
