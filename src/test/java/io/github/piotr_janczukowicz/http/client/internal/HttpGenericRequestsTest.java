package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class HttpGenericRequestsTest {

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<HttpGenericRequests> constructor = HttpGenericRequests.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/user", "/repos/{owner}/{repo}", "/a/b/c", "/"})
    void requirePath_shouldReturnThePath_whenItIsAbsoluteAndUnambiguous(final String path) {
        assertThat(HttpGenericRequests.requirePath(path)).isEqualTo(path);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"user", "/user?x=1", "/user#frag", "/a//b", "/a/./b", "/a/../b", "/a\\b", "/a%2Fb", "/a/%2e%2e/b"
            })
    void requirePath_shouldRefuse_whenThePathIsNotAbsoluteOrIsAmbiguous(final String path) {
        final Throwable thrown = catchThrowable(() -> HttpGenericRequests.requirePath(path));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("path must be absolute below the API base, without query, fragment, backslash, empty or"
                        + " dot segments or encoded separator, but is: " + path);
    }

    @Test
    void requirePath_shouldThrowNullPointerException_whenThePathIsNull() {
        final Throwable thrown = catchThrowable(() -> HttpGenericRequests.requirePath(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("path");
    }

    @Test
    void requireNoReservedHeaders_shouldRefuseTheHeader_whenItsNameMatchesInAnyCase() {
        final HttpHeaders headers = HttpHeaders.of("Accept", "text/plain", "PRIVATE-token", "secret");

        final Throwable thrown = catchThrowable(
                () -> HttpGenericRequests.requireNoReservedHeaders(headers, Set.of("authorization", "private-token")));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("header is reserved and cannot be set on a generic request: PRIVATE-token");
    }

    @Test
    void requireNoReservedHeaders_shouldAccept_whenNoNameIsReserved() {
        final HttpHeaders headers = HttpHeaders.of("Accept", "text/plain");

        final Throwable thrown =
                catchThrowable(() -> HttpGenericRequests.requireNoReservedHeaders(headers, Set.of("authorization")));

        assertThat(thrown).isNull();
    }

    @Test
    void requireNoReservedHeaders_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> HttpGenericRequests.requireNoReservedHeaders(null, Set.of())))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("headers");
            softly.assertThat(catchThrowable(
                            () -> HttpGenericRequests.requireNoReservedHeaders(HttpHeaders.empty(), null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("reserved");
        });
    }

    @Test
    void copyQuery_shouldKeepTheOrderAndDetachFromTheSource_whenTheSourceChangesLater() {
        final Map<String, List<String>> source = new LinkedHashMap<>();
        source.put("b", new ArrayList<>(List.of("1", "2")));
        source.put("a", new ArrayList<>(List.of("3")));

        final Map<String, List<String>> copy = HttpGenericRequests.copyQuery(source);
        source.get("b").add("9");
        source.put("c", List.of("4"));

        assertThat(copy).containsExactly(Map.entry("b", List.of("1", "2")), Map.entry("a", List.of("3")));
    }

    @Test
    void copyQuery_shouldReturnAnUnmodifiableMapOfUnmodifiableLists_whenCalled() {
        final Map<String, List<String>> copy = HttpGenericRequests.copyQuery(Map.of("a", List.of("1")));

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> copy.put("b", List.of())))
                    .isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(catchThrowable(() -> copy.get("a").add("2")))
                    .isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void copyQuery_shouldThrowNullPointerException_whenTheQueryIsNull() {
        final Throwable thrown = catchThrowable(() -> HttpGenericRequests.copyQuery(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("query");
    }
}
