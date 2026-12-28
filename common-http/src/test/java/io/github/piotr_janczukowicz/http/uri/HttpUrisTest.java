package io.github.piotr_janczukowicz.http.uri;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import io.github.piotr_janczukowicz.uri.PathTemplate;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nl.altindag.log.LogCaptor;
import okhttp3.HttpUrl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class HttpUrisTest {

    @Test
    void describeSafe_shouldKeepRawAuthority_whenHostIsNotParsed() {
        final String description = HttpUris.describeSafe(URI.create("https://u@my_host/x"));

        assertThat(description).isEqualTo("https://my_host/x");
    }

    @Test
    void describeSafe_shouldBeUnsupported_whenAuthorityHasOnlyUserInfo() {
        final String description = HttpUris.describeSafe(URI.create("https://u@/x"));

        assertThat(description).isEqualTo("<unsupported-uri>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mailto:x@example.test", "ftp://example.test/", "/relative/path"})
    void withTrailingSlash_shouldThrowIllegalArgument_whenUriIsNotHttp(final String uri) {
        final URI uriValue = URI.create(uri);

        final Throwable thrown = catchThrowable(() -> HttpUris.withTrailingSlash(uriValue, "baseUri"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("baseUri must be an absolute HTTP(S) URL");
    }

    @Test
    void resolveApiPath_shouldThrowIllegalArgument_whenBaseIsNotHttp() {
        final URI uri = URI.create("ftp://example.test/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiPath(uri, "user", query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("baseUri");
    }

    @Test
    void resolveReference_shouldThrowIllegalArgument_whenBaseIsNotHttp() {
        final URI uri = URI.create("mailto:x@example.test");

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveReference(uri, "next"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("base");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mailto:a@b.c", "ftp://host/x"})
    void resolveReference_shouldThrowIllegalArgument_whenReferenceIsNotHttp(final String reference) {
        final URI base = URI.create("https://api.example.test/repos/o/r/tarball/main");

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveReference(base, reference));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("reference must resolve against the current request URI");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://user:s3cret@api.example.test/v1/",
                "https://api.example.test/v1/?token=s3cret",
                "https://api.example.test/v1/#s3cret"
            })
    void withTrailingSlash_shouldThrowIllegalArgumentWithoutTheSecret_whenUriCarriesUserInfoQueryOrFragment(
            final String uri) {
        final URI uriValue = URI.create(uri);

        final Throwable thrown = catchThrowable(() -> HttpUris.withTrailingSlash(uriValue, "baseUri"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("baseUri must not carry user info, a query or a fragment: https://api.example.test/v1/")
                .message()
                .doesNotContain("s3cret");
    }

    @Test
    void withTrailingSlash_shouldThrowIllegalArgument_whenHostHasAnUnderscore() {
        final Throwable thrown =
                catchThrowable(() -> HttpUris.withTrailingSlash(URI.create("https://my_host.example/api"), "baseUri"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("baseUri must have a host that Java can parse");
    }

    @Test
    void withTrailingSlash_shouldThrowNullPointer_whenUriNull() {
        final Throwable thrown = catchThrowable(() -> HttpUris.withTrailingSlash(null, "baseUri"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("baseUri");
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://api.example.test", "https://api.example.test/"})
    void withTrailingSlash_shouldEndWithSlash_whenCalled(final String uri) {
        final URI normalized = HttpUris.withTrailingSlash(URI.create(uri), "baseUri");

        assertThat(normalized).hasToString("https://api.example.test/");
    }

    @Test
    void resolve_shouldAppendQuery_whenRelativePathProvided() {
        final URI base = URI.create("https://api.example.test/");

        final URI uri = HttpUris.resolve(base, "users", Map.of("since", List.of("1")));

        assertThat(uri).hasToString("https://api.example.test/users?since=1");
    }

    @Test
    void resolve_shouldPercentEncodeQuery_whenValueHasReservedOrUnicode() {
        final URI base = URI.create("https://api.example.test/");

        final URI uri = HttpUris.resolve(
                base, "search", Map.of("q", List.of("a+b space", "café"), "labels[]", List.of("bug", "help")));

        assertSoftly(softly -> {
            softly.assertThat(uri.toString()).contains("q=a%2Bb%20space");
            softly.assertThat(uri.toString()).contains("q=caf%C3%A9");
            softly.assertThat(uri).hasParameter("labels[]", "bug");
            softly.assertThat(uri).hasParameter("labels[]", "help");
        });
    }

    @Test
    void resolve_shouldRepeatBracketArrayQuery_whenMultipleListValues() {
        final URI base = URI.create("https://api.example.test/");

        final URI uri = HttpUris.resolve(
                base, "orgs/example/personal-access-tokens", Map.of("owner[]", List.of("alice", "bob")));

        assertSoftly(softly -> {
            softly.assertThat(uri).hasParameter("owner[]", "alice");
            softly.assertThat(uri).hasParameter("owner[]", "bob");
        });
    }

    @Test
    void resolveReference_shouldResolveRelativeLocation_whenAgainstCurrentUri() {
        final URI resolved =
                HttpUris.resolveReference(URI.create("https://api.example.test/repos/o/r/tarball/main"), "../other");

        assertThat(resolved).hasToString("https://api.example.test/repos/o/r/other");
    }

    @Test
    void stripUriTemplate_shouldStripUriTemplate_whenUploadUrlHasNameLabelExpansion() {
        final String uploadUrl = "https://uploads.example.test/repos/o/r/releases/1/assets{?name,label}";

        final URI resolved = HttpUris.stripUriTemplate(uploadUrl);

        assertSoftly(softly -> {
            softly.assertThat(resolved.toString()).doesNotContain("{");
            softly.assertThat(resolved.getPath()).isEqualTo("/repos/o/r/releases/1/assets");
        });
    }

    @Test
    void stripUriTemplate_shouldThrow_whenUriStringNull() {
        final Throwable thrown = catchThrowable(() -> HttpUris.stripUriTemplate(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("uri");
    }

    @Test
    void stripUriTemplate_shouldThrowIllegalArgument_whenUriNotHttp() {
        final Throwable thrown = catchThrowable(() -> HttpUris.stripUriTemplate("mailto:dev@example.com"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("uri must be an absolute HTTP(S) URL");
    }

    @Test
    void resolveApiPath_shouldStripLeadingSlash_whenPathHasOne() {
        final URI uri = HttpUris.resolveApiPath(URI.create("https://api.example.test/"), "/users", Map.of());

        assertThat(uri).hasToString("https://api.example.test/users");
    }

    @Test
    void resolveApiPath_shouldKeepRelative_whenPathHasNoLeadingSlash() {
        final URI uri = HttpUris.resolveApiPath(
                URI.create("https://api.example.test/"), "users", Map.of("since", List.of("1")));

        assertThat(uri).hasToString("https://api.example.test/users?since=1");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "//example.com/other",
                "https://example.com/other",
                "mailto:someone@example.test",
                "users?since=1",
                "users#top",
                "../admin",
                "users/../../admin",
                "users/%2e%2E/admin",
                "users/./x",
                "\\\\h/x",
                "\\/h/x",
                " //h/x",
                "\t//h/x",
                "..\\..\\admin",
                "\\\\api.example.test:81/svc/v1/x"
            })
    void resolveApiPath_shouldReject_whenPathIsNotRelativeApiPath(final String path) {
        final URI uri = URI.create("https://api.example.test/svc/v1/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiPath(uri, path, query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("relative API path");
    }

    @Test
    void resolveApiPath_shouldKeepDotsInSegment_whenSegmentIsNotDotSegment() {
        final URI uri =
                HttpUris.resolveApiPath(URI.create("https://api.example.test/"), "repos/a..b/.hidden", Map.of());

        assertThat(uri).hasToString("https://api.example.test/repos/a..b/.hidden");
    }

    @Test
    void resolveApiPath_shouldAppendQuery_whenQueryPresent() {
        final URI uri = HttpUris.resolveApiPath(
                URI.create("https://api.example.test/"), "/search", Map.of("q", List.of("ruby")));

        assertThat(uri).hasToString("https://api.example.test/search?q=ruby");
    }

    @Test
    void resolveApiPath_shouldKeepEncodedSlash_whenTemplateExpanded() {
        final String path = PathTemplate.of("/repos/{owner}/{repo}").expand("octo", "a/b");

        final URI uri = HttpUris.resolveApiPath(URI.create("https://api.example.test/"), path, Map.of());

        assertThat(uri).hasToString("https://api.example.test/repos/octo/a%2Fb");
    }

    @Test
    void resolveApiPath_shouldRepeatQuery_whenMultipleValues() {
        final URI uri = HttpUris.resolveApiPath(
                URI.create("https://api.example.test/"), "/topics", Map.of("names", List.of("a", "b")));

        assertThat(uri).hasToString("https://api.example.test/topics?names=a&names=b");
    }

    @Test
    void resolveApiHttpUrl_shouldStripLeadingSlashAndAppendQuery_whenPathAndQueryGiven() {
        final HttpUrl base = HttpUrl.get("https://api.example.test/");

        final HttpUrl url = HttpUris.resolveApiHttpUrl(base, "/search", Map.of("q", List.of("a b", "c")));

        assertThat(url).hasToString("https://api.example.test/search?q=a%20b&q=c");
    }

    @Test
    void resolveApiHttpUrl_shouldThrow_whenBasePathHasNoTrailingSlash() {
        final HttpUrl base = HttpUrl.get("https://api.example.test/api/repos");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiHttpUrl(base, "-evil", query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("must end with /");
    }

    @Test
    void resolveApiHttpUrl_shouldKeepBasePath_whenBaseHasPathPrefix() {
        final HttpUrl base = HttpUrl.get("https://other.example.test/svc/v1/");

        final HttpUrl url = HttpUris.resolveApiHttpUrl(base, "/user", Map.of());

        assertThat(url).hasToString("https://other.example.test/svc/v1/user");
    }

    @Test
    void resolveApiHttpUrl_shouldReject_whenPathIsProtocolRelative() {
        final HttpUrl base = HttpUrl.get("https://api.example.test/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiHttpUrl(base, "//example.com/other", query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("relative API path");
    }

    @Test
    void resolveApiHttpUrl_shouldThrowIllegalArgument_whenPathIsNotHttpReference() {
        final HttpUrl base = HttpUrl.get("https://api.example.test/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiHttpUrl(base, "mailto:x@example.test", query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolveApiHttpUrl_shouldThrowNullPointer_whenPathNull() {
        final HttpUrl base = HttpUrl.get("https://api.example.test/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiHttpUrl(base, null, query));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("path");
    }

    @Test
    void urisConstructor_shouldThrow_whenInstantiatedViaReflection() throws Exception {
        final Constructor<HttpUris> constructor = HttpUris.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void copyQuery_shouldCopyLists_whenCalled() {
        final Map<String, List<String>> original = new LinkedHashMap<>();
        original.put("labels[]", new ArrayList<>(List.of("a")));

        final Map<String, List<String>> copy = HttpUris.copyQuery(original);
        original.get("labels[]").add("b");

        assertThat(copy.get("labels[]")).containsExactly("a");
    }

    @Test
    void copyQuery_shouldReturnImmutableValueLists_whenCalled() {
        final Map<String, List<String>> copy = HttpUris.copyQuery(Map.of("q", List.of("a")));

        final List<String> get = copy.get("q");

        final Throwable thrown = catchThrowable(() -> get.add("b"));

        assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void copyQuery_shouldThrow_whenQueryNull() {
        final Throwable thrown = catchThrowable(() -> HttpUris.copyQuery(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("query");
    }

    @ParameterizedTest
    @CsvSource({
        "https://user:pw@api.example.test/a/b?token=secret#frag, https://api.example.test/a/b",
        "http://localhost:8080/x, http://localhost:8080/x",
        "https://api.example.test, https://api.example.test",
        "https://api.example.test/a%20b?x=1, https://api.example.test/a%20b",
        "http://my_host.internal/x?token=secret, http://my_host.internal/x",
        "http://user:pw@my_host.internal:8080/x#frag, http://my_host.internal:8080/x"
    })
    void describeSafe_shouldDropUserInfoQueryAndFragment_whenUriIsAbsolute(final String uri, final String expected) {
        assertThat(HttpUris.describeSafe(URI.create(uri))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"/relative?token=secret", "mailto:someone@example.test"})
    void describeSafe_shouldHideEverything_whenUriHasNoHost(final String uri) {
        assertThat(HttpUris.describeSafe(URI.create(uri))).isEqualTo("<unsupported-uri>");
    }

    @Test
    void describeSafe_shouldThrow_whenUriNull() {
        final Throwable thrown = catchThrowable(() -> HttpUris.describeSafe(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("uri");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mailto:x", "ftp://h/x", "javascript:alert(1)"})
    void resolveApiPath_shouldThrowIllegalArgument_whenPathIsNotHttpReference(final String path) {
        final URI base = URI.create("https://api.example.test/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiPath(base, path, query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("path");
    }

    @Test
    void resolve_shouldThrowIllegalArgument_whenRelativePathIsNotHttpReference() {
        final URI uri = URI.create("https://api.example.test/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolve(uri, "ftp://h/x", query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("path");
    }

    @Test
    void requireAbsolute_shouldReturnUri_whenAbsolute() {
        final URI uri = URI.create("https://api.example.test/repos");

        final URI result = HttpUris.requireAbsolute(uri);

        assertThat(result).isSameAs(uri);
    }

    @Test
    void requireAbsolute_shouldThrow_whenRelative() {
        final URI uri = URI.create("/repos?token=secret");

        final Throwable thrown = catchThrowable(() -> HttpUris.requireAbsolute(uri));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("uri must be absolute: " + HttpUris.describeSafe(uri));
    }

    @Test
    void requireAbsolute_shouldThrow_whenNull() {
        final URI uri = null;

        final Throwable thrown = catchThrowable(() -> HttpUris.requireAbsolute(uri));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("uri must not be null");
    }

    @Test
    void rawPath_shouldReturnRawPath_whenPresent() {
        final URI uri = URI.create("https://api.example.test/a%20b/c");

        final String path = HttpUris.rawPath(uri);

        assertThat(path).isEqualTo("/a%20b/c");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mailto:dev@example.com", "https://api.example.test"})
    void rawPath_shouldReturnEmpty_whenUriHasNoPath(final String value) {
        final URI uri = URI.create(value);

        final String path = HttpUris.rawPath(uri);

        assertThat(path).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                " http://api.example.test/x",
                " https://other.example.test/x",
                " https://api.example.test:8443/x",
                " https://api.example.test/../x"
            })
    void resolveApiHttpUrl_shouldReject_whenLeadingSpaceHidesAnotherOrigin(final String path) {
        final HttpUrl base = HttpUrl.get("https://api.example.test/");

        final Map<String, List<String>> query = Map.of();

        final Throwable thrown = catchThrowable(() -> HttpUris.resolveApiHttpUrl(base, path, query));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("relative API path");
    }

    @ParameterizedTest
    @CsvSource({
        "https://Example.COM/path, https://example.com:443",
        "http://example.com/path, http://example.com:80",
        "HTTP://example.com:8080/x, http://example.com:8080",
        "https://example.com:8443, https://example.com:8443"
    })
    void originOf_shouldNameSchemeHostAndPort_whenUriIsAbsolute(final String uri, final String expected) {
        final String origin = HttpUris.originOf(URI.create(uri));

        assertThat(origin).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/path", "//host/path", "https:///path", "https://my_host/path"})
    void originOf_shouldThrow_whenUriHasNoSchemeOrNoHost(final String uri) {
        final URI target = URI.create(uri);

        final Throwable thrown = catchThrowable(() -> HttpUris.originOf(target));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("uri must have a scheme and a host");
    }

    @Test
    void originOf_shouldThrowNullPointerException_whenUriIsNull() {
        final Throwable thrown = catchThrowable(() -> HttpUris.originOf(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @Test
    void unmodifiableQueryValues_shouldKeepOrderAndRefuseChanges_whenQueryIsGiven() {
        final Map<String, List<String>> query = new LinkedHashMap<>();
        query.put("b", new ArrayList<>(List.of("1")));
        query.put("a", List.of("2", "3"));

        final Map<String, List<String>> copy = HttpUris.unmodifiableQueryValues(query);
        query.get("b").add("changed");

        assertSoftly(softly -> {
            softly.assertThat(copy.keySet()).containsExactly("b", "a");
            softly.assertThat(copy.get("b")).containsExactly("1");
            softly.assertThat(catchThrowable(() -> copy.put("c", List.of())))
                    .isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "https://gitlab.example.test/api",
                "HTTPS://gitlab.example.test",
                "http://localhost:8080/api",
                "http://127.0.0.1/api",
                "http://[::1]/api"
            })
    void requireSecureOrAllowed_shouldPass_whenTheUriIsHttpsOrLoopback(final String text) {
        final URI baseUri = URI.create(text);

        final Throwable thrown = catchThrowable(() -> HttpUris.requireSecureOrAllowed(baseUri, "GitLab", false));

        assertThat(thrown).isNull();
    }

    @Test
    void requireSecureOrAllowed_shouldThrowIllegalStateException_whenPlainHttpIsNotAllowed() {
        final URI baseUri = URI.create("http://user:secret@gitlab.example.test/api");

        final Throwable thrown = catchThrowable(() -> HttpUris.requireSecureOrAllowed(baseUri, "GitLab", false));

        assertThat(thrown)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("GitLab base URI http://gitlab.example.test")
                .hasMessageContaining("allowInsecureHttp(true)")
                .hasMessageNotContaining("secret");
    }

    @Test
    void requireSecureOrAllowed_shouldWarnWithoutCredentials_whenPlainHttpIsAllowed() {
        final URI baseUri = URI.create("http://user:secret@gitlab.example.test/api");
        final Throwable thrown;
        final List<String> warnings;

        try (LogCaptor logs = LogCaptor.forClass(HttpUris.class)) {
            thrown = catchThrowable(() -> HttpUris.requireSecureOrAllowed(baseUri, "GitLab", true));
            warnings = logs.getWarnLogs();
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isNull();
            softly.assertThat(warnings)
                    .singleElement()
                    .asString()
                    .contains("GitLab base URI http://gitlab.example.test")
                    .contains("credentials are sent unencrypted")
                    .doesNotContain("secret");
        });
    }

    @Test
    void requireSecureOrAllowed_shouldNotWarn_whenTheUriIsHttpsOrLoopback() {
        final List<String> warnings;

        try (LogCaptor logs = LogCaptor.forClass(HttpUris.class)) {
            HttpUris.requireSecureOrAllowed(URI.create("https://gitlab.example.test"), "GitLab", true);
            HttpUris.requireSecureOrAllowed(URI.create("http://localhost:8080"), "GitLab", true);
            warnings = logs.getWarnLogs();
        }

        assertThat(warnings).isEmpty();
    }

    @Test
    void requireSecureOrAllowed_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final URI baseUri = URI.create("https://gitlab.example.test");

        final Throwable noUri = catchThrowable(() -> HttpUris.requireSecureOrAllowed(null, "GitLab", false));
        final Throwable noName = catchThrowable(() -> HttpUris.requireSecureOrAllowed(baseUri, null, false));

        assertSoftly(softly -> {
            softly.assertThat(noUri).isInstanceOf(NullPointerException.class).hasMessageContaining("baseUri");
            softly.assertThat(noName).isInstanceOf(NullPointerException.class).hasMessageContaining("serviceName");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://gitlab.example.test/api", "http://localhost:8080", "ftp://files.example.test/x"})
    void hasOrigin_shouldBeTrue_whenTheUriHasASchemeAndAHost(final String text) {
        final boolean hasOrigin = HttpUris.hasOrigin(URI.create(text));

        assertThat(hasOrigin).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v4/projects?page=2", "projects?page=2", "urn:example:next", "https://my_host/api"})
    void hasOrigin_shouldBeFalse_whenTheUriHasNoSchemeOrNoReadableHost(final String text) {
        final boolean hasOrigin = HttpUris.hasOrigin(URI.create(text));

        assertThat(hasOrigin).isFalse();
    }

    @Test
    void hasOrigin_shouldThrowNullPointerException_whenUriIsNull() {
        final Throwable thrown = catchThrowable(() -> HttpUris.hasOrigin(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("uri");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://host.example.test/api", "ws://host.example.test/api", "//host.example.test/api"})
    void requireSecureOrAllowed_shouldThrowIllegalStateException_whenTheSchemeIsNotHttp(final String text) {
        final URI baseUri = URI.create(text);

        final Throwable thrown = catchThrowable(() -> HttpUris.requireSecureOrAllowed(baseUri, "GitLab", true));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("must use https");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://host.example.test/x", "HTTPS://host.example.test", "https://[::1]:8443/x"})
    void isHttpUrl_shouldBeTrue_whenTheUriIsHttpOrHttpsWithAHost(final String text) {
        assertThat(HttpUris.isHttpUrl(URI.create(text))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///etc/x", "mailto:a@b.test", "ftp://host.example.test", "/relative", "https:opaque"})
    void isHttpUrl_shouldBeFalse_whenTheUriIsNotAnHttpUrl(final String text) {
        assertThat(HttpUris.isHttpUrl(URI.create(text))).isFalse();
    }

    @Test
    void isHttpUrl_shouldThrowNullPointerException_whenTheUriIsNull() {
        final Throwable thrown = catchThrowable(() -> HttpUris.isHttpUrl(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/a?b",
                "/a#b",
                "/a\\b",
                "/a//b",
                "/a%2Fb",
                "/a%5cb",
                "/a/./b",
                "/a/../b",
                "/a/%2e%2E/b",
                "/a/%2E"
            })
    void isAmbiguousPath_shouldBeTrue_whenThePathCanBeReadDifferently(final String path) {
        assertThat(HttpUris.isAmbiguousPath(path)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/a/b", "/a.b/..c", "/a/%20"})
    void isAmbiguousPath_shouldBeFalse_whenThePathHasOneReading(final String path) {
        assertThat(HttpUris.isAmbiguousPath(path)).isFalse();
    }
}
