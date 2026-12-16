package io.github.piotr_janczukowicz.http.uri;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Checks, resolution and copying of URIs and queries. */
public final class HttpUris {

    private static final Pattern URI_TEMPLATE = Pattern.compile("\\{[^}]*}");
    private static final Pattern API_SCHEME = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:");
    private static final Pattern IPV4_LOOPBACK = Pattern.compile("127(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}");
    private static final String API_PATH_MESSAGE =
            "path must be a relative API path with no scheme, authority, query, fragment or dot segment";
    private static final String QUERY = "query";
    private static final String BASE_URI = "baseUri";
    private static final String PATH = "path";
    private static final String URI_ARG = "uri";
    private static final String HTTP = "http";
    private static final String HTTPS = "https";

    private static final Logger LOG = LoggerFactory.getLogger(HttpUris.class);

    private HttpUris() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Guards a base URI that credentials are sent to: {@code https} always passes, and so does {@code http} to a
     * loopback host (see {@link #isLoopbackHost(String)}). Any other {@code http} URI is refused, unless the caller
     * allowed it, in which case it passes with a warning in the log.
     *
     * @param baseUri base URI of the service
     * @param serviceName name of the service in the messages, such as {@code GitHub}
     * @param isInsecureHttpAllowed whether plain {@code http} to a host that is not loopback is allowed
     * @throws NullPointerException if {@code baseUri} or {@code serviceName} is {@code null}
     * @throws IllegalStateException if the URI is plain {@code http} to a host that is not loopback and
     *     {@code isInsecureHttpAllowed} is {@code false}, or the scheme is neither {@code http} nor {@code https}
     */
    public static void requireSecureOrAllowed(
            final URI baseUri, final String serviceName, final boolean isInsecureHttpAllowed) {
        requireNonNull(baseUri, BASE_URI);
        requireNonNull(serviceName, "serviceName");
        final String scheme = baseUri.getScheme();
        if (HTTPS.equalsIgnoreCase(scheme)) {
            return;
        }
        if (!HTTP.equalsIgnoreCase(scheme)) {
            throw new IllegalStateException(serviceName + " base URI " + describeSafe(baseUri) + " must use https");
        }
        if (isLoopbackHost(baseUri.getHost())) {
            return;
        }
        if (!isInsecureHttpAllowed) {
            throw new IllegalStateException(serviceName + " base URI " + describeSafe(baseUri)
                    + " is plain http, which would send the credentials unencrypted;"
                    + " use https, or call allowInsecureHttp(true) for a trusted network");
        }
        LOG.atWarn()
                .setMessage("{} base URI {} is plain http: the credentials are sent unencrypted")
                .addArgument(serviceName)
                .addArgument(describeSafe(baseUri))
                .log();
    }

    /**
     * Scheme, host, port, and path of {@code uri}. User info, query, and fragment are dropped because they often carry
     * credentials or signed tokens. A host that {@link URI#getHost()} cannot read, such as {@code my_host.internal}
     * with its underscore, is taken from the raw authority, still without user info.
     *
     * @param uri URI to describe
     * @return {@code scheme://host[:port]path}, or {@code <unsupported-uri>} when {@code uri} has no scheme or no host
     * @throws NullPointerException if {@code uri} is {@code null}
     */
    public static String describeSafe(final URI uri) {
        requireNonNull(uri, URI_ARG);
        final String authority = authorityWithoutUserInfo(uri);
        if (uri.getScheme() == null || authority == null) {
            return "<unsupported-uri>";
        }
        return uri.getScheme() + "://" + authority + Objects.toString(uri.getRawPath(), "");
    }

    /**
     * Whether {@code host} names the local machine: {@code localhost}, a name ending in {@code .localhost}, an IPv4
     * address in {@code 127.0.0.0/8}, or an IPv6 loopback literal in brackets. An IP literal is parsed and never
     * resolved, so a host name such as {@code 127.evil.example} cannot pass as one.
     *
     * @param host host as {@link URI#getHost()} returns it, with brackets around an IPv6 literal; may be {@code null}
     * @return {@code true} if it is a loopback host; {@code false} for anything else, including {@code null}
     */
    public static boolean isLoopbackHost(final @Nullable String host) {
        final String name = host == null ? "" : host;
        return "localhost".equalsIgnoreCase(name)
                || name.toLowerCase(Locale.ROOT).endsWith(".localhost")
                || IPV4_LOOPBACK.matcher(name).matches()
                || (name.startsWith("[") && name.endsWith("]") && isLoopbackIpv6(name));
    }

    /**
     * {@code uri} with a trailing {@code /} on the path.
     *
     * @param uri HTTP(S) base URI, without user info, query or fragment
     * @param name argument name for null / invalid failures
     * @return normalized URI
     * @throws NullPointerException if {@code uri} is null
     * @throws IllegalArgumentException if {@code uri} is not an absolute HTTP(S) URL, has a host that {@link URI}
     *     cannot parse (a name with an underscore), or carries user info, a query or a fragment; the message names the
     *     URI without them
     */
    public static URI withTrailingSlash(final URI uri, final String name) {
        requireNonNull(uri, name);
        final HttpUrl url = requireHttpUrl(uri, name);
        if (uri.getHost() == null) {
            throw new IllegalArgumentException(name + " must have a host that Java can parse, which a name with an"
                    + " underscore does not have: " + describeSafe(uri));
        }
        if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(
                    name + " must not carry user info, a query or a fragment: " + describeSafe(uri));
        }
        final String path = url.encodedPath();
        if (path.endsWith("/")) {
            return url.uri();
        }
        return url.newBuilder().encodedPath(path + "/").build().uri();
    }

    /**
     * Resolves {@code relativePath} against {@code baseWithTrailingSlash} and appends {@code query}.
     *
     * @param baseWithTrailingSlash base URI whose path ends with {@code /}
     * @param relativePath path without a leading {@code /}
     * @param query query parameters
     * @return absolute URI
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if the base is not an absolute HTTP(S) URL
     * @throws IllegalArgumentException if {@code relativePath} does not resolve to an HTTP(S) URL
     */
    public static URI resolve(
            final URI baseWithTrailingSlash, final String relativePath, final Map<String, List<String>> query) {
        requireNonNull(baseWithTrailingSlash, BASE_URI);
        requireNonNull(relativePath, PATH);
        requireNonNull(query, QUERY);
        return resolveHttpUrl(requireHttpUrl(baseWithTrailingSlash, BASE_URI), relativePath, query)
                .uri();
    }

    /**
     * Resolves {@code reference} against absolute HTTP(S) {@code base}.
     *
     * @param base current request URI
     * @param reference {@code Location} or other URI reference
     * @return absolute URI
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if {@code base} is not an absolute HTTP(S) URL
     * @throws IllegalArgumentException if {@code reference} cannot be resolved
     */
    public static URI resolveReference(final URI base, final String reference) {
        requireNonNull(base, "base");
        requireNonNull(reference, "reference");
        final HttpUrl url = requireHttpUrl(base, "base");
        final HttpUrl resolved = url.resolve(reference);
        if (resolved == null) {
            throw new IllegalArgumentException("reference must resolve against the current request URI");
        }
        return resolved.uri();
    }

    /**
     * Resolves {@code path} against {@code baseWithTrailingSlash} and appends {@code query}.
     *
     * <p>Strips one leading {@code /}. The path must be a relative API path: it may not start with {@code //}, carry a
     * scheme, or contain a query ({@code ?}), a fragment ({@code #}) or a dot segment. Put the query in {@code query}.
     *
     * @param baseWithTrailingSlash base URI whose path ends with {@code /}
     * @param path API path or URI reference
     * @param query query parameters
     * @return absolute URI
     * @throws NullPointerException if any argument is {@code null}
     * @throws IllegalArgumentException if the base is not an absolute HTTP(S) URL, {@code path} is not a relative API
     *     path (see above), or {@code path} does not resolve to an HTTP(S) URL, for example {@code mailto:x}
     */
    public static URI resolveApiPath(
            final URI baseWithTrailingSlash, final String path, final Map<String, List<String>> query) {
        requireNonNull(path, PATH);
        return resolveApiHttpUrl(requireHttpUrl(baseWithTrailingSlash, BASE_URI), path, query)
                .uri();
    }

    /**
     * Removes RFC 6570 URI Template expansions and requires an absolute HTTP(S) URL.
     *
     * @param uri absolute HTTP(S) URI string, optionally containing template expansions
     * @return URI with template text stripped
     * @throws NullPointerException if {@code uri} is {@code null}
     * @throws IllegalArgumentException if {@code uri} is not an HTTP(S) URL after stripping
     */
    public static URI stripUriTemplate(final String uri) {
        requireNonNull(uri, URI_ARG);
        final String stripped = URI_TEMPLATE.matcher(uri).replaceAll("");
        final HttpUrl parsed = HttpUrl.parse(stripped);
        if (parsed == null) {
            throw notAbsoluteHttpUrl(URI_ARG);
        }
        return parsed.uri();
    }

    /**
     * Requires {@code uri} to be absolute.
     *
     * @param uri URI to check
     * @return {@code uri}
     * @throws NullPointerException if {@code uri} is {@code null}
     * @throws IllegalArgumentException if {@code uri} is relative
     */
    public static URI requireAbsolute(final URI uri) {
        requireNonNull(uri, URI_ARG);
        if (!uri.isAbsolute()) {
            throw new IllegalArgumentException("uri must be absolute: " + describeSafe(uri));
        }
        return uri;
    }

    /**
     * Raw path of {@code uri}, or an empty string when it has none, as for {@code mailto:} or {@code https://host}
     * written without a path.
     *
     * @param uri URI to read
     * @return raw path, never {@code null}
     * @throws NullPointerException if {@code uri} is {@code null}
     */
    public static String rawPath(final URI uri) {
        final String path = requireNonNull(uri, URI_ARG).getRawPath();
        return path == null ? "" : path;
    }

    /**
     * Copies {@code query} into a new mutable map, in the order of {@code query}, with immutable value lists. Callers
     * that share the result wrap it with {@link java.util.Collections#unmodifiableMap}.
     *
     * @param query name to values
     * @return copy
     * @throws NullPointerException if {@code query} is {@code null}
     */
    public static Map<String, List<String>> copyQuery(final Map<String, List<String>> query) {
        requireNonNull(query, QUERY);
        final Map<String, List<String>> copy = new LinkedHashMap<>();
        query.forEach((name, values) -> copy.put(name, List.copyOf(values)));
        return copy;
    }

    /**
     * Copies {@code query} like {@link #copyQuery(Map)}, and wraps the copy so that it cannot be changed.
     *
     * @param query name to values
     * @return unmodifiable copy, in the order of {@code query}, with immutable value lists
     * @throws NullPointerException if {@code query} is {@code null}
     */
    public static Map<String, List<String>> unmodifiableQueryValues(final Map<String, List<String>> query) {
        return Collections.unmodifiableMap(copyQuery(query));
    }

    /**
     * Whether {@code uri} is an {@code http} or {@code https} URL with a host. A relative reference, another scheme
     * such as {@code file} or {@code mailto}, and a URI without a readable host are not.
     *
     * @param uri URI to inspect
     * @return {@code true} if the scheme is {@code http} or {@code https} (in any case) and the host is present
     * @throws NullPointerException if {@code uri} is {@code null}
     */
    public static boolean isHttpUrl(final URI uri) {
        requireNonNull(uri, URI_ARG);
        final String scheme = uri.getScheme();
        return uri.getHost() != null && (HTTP.equalsIgnoreCase(scheme) || HTTPS.equalsIgnoreCase(scheme));
    }

    /**
     * Whether {@code uri} has both a scheme and a host, so that {@link #originOf(URI)} can name its origin. A relative
     * reference, an opaque URI such as {@code urn:example:x}, and a host that {@link URI#getHost()} cannot read, such
     * as {@code my_host} with its underscore, have none.
     *
     * @param uri URI to inspect
     * @return {@code true} if {@code uri} has a scheme and a host
     * @throws NullPointerException if {@code uri} is {@code null}
     */
    public static boolean hasOrigin(final URI uri) {
        requireNonNull(uri, URI_ARG);
        return uri.getScheme() != null && uri.getHost() != null;
    }

    /**
     * Whether {@code path} could be read differently by a client, a proxy and the server: it contains a query, a
     * fragment, a backslash, an empty segment, a dot segment (also percent-encoded) or an encoded path separator.
     *
     * @param path absolute path to check
     * @return {@code true} if the path is ambiguous and must be refused
     * @throws NullPointerException if {@code path} is {@code null}
     */
    public static boolean isAmbiguousPath(final String path) {
        final String lower = requireNonNull(path, PATH).toLowerCase(Locale.ROOT);
        return lower.contains("?")
                || lower.contains("#")
                || lower.contains("\\")
                || lower.contains("//")
                || lower.contains("%2f")
                || lower.contains("%5c")
                || Arrays.stream(lower.split("/"))
                        .map(segment -> segment.replace("%2e", "."))
                        .anyMatch(segment -> ".".equals(segment) || "..".equals(segment));
    }

    /**
     * Names the origin of {@code uri} as {@code scheme://host:port}, in lower case, with the default port of the scheme
     * when the URI has none: 443 for {@code https}, 80 otherwise.
     *
     * <p>Two URIs have the same origin exactly when the results are equal, so a URI without a scheme or a host, which
     * has no origin, is refused.
     *
     * @param uri URI to inspect
     * @return the origin text
     * @throws NullPointerException if {@code uri} is {@code null}
     * @throws IllegalArgumentException if {@code uri} has no scheme or no host
     */
    public static String originOf(final URI uri) {
        requireNonNull(uri, URI_ARG);
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalArgumentException("uri must have a scheme and a host");
        }
        final String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        final int defaultPort = HTTPS.equals(scheme) ? 443 : 80;
        final int port = uri.getPort() == -1 ? defaultPort : uri.getPort();
        return scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + ":" + port;
    }

    /**
     * Resolves {@code path} against {@code baseWithTrailingSlash} and appends {@code query}, keeping the parsed form.
     *
     * <p>Strips one leading {@code /}. The path must be a relative API path: it may not start with {@code //}, carry a
     * scheme, or contain a query ({@code ?}), a fragment ({@code #}) or a dot segment. Put the query in {@code query}.
     * Whatever the text of {@code path}, the result must be on the origin of the base and below its path, so a
     * backslash or leading space that makes the path leave them is refused too.
     *
     * @param baseWithTrailingSlash base URL whose path ends with {@code /}
     * @param path API path or URI reference
     * @param query query parameters
     * @return absolute URL
     * @throws NullPointerException if any argument is {@code null}
     * @throws IllegalArgumentException if the path of the base does not end with {@code /}, or {@code path} does not
     *     resolve to an HTTP(S) URL
     */
    static HttpUrl resolveApiHttpUrl(
            final HttpUrl baseWithTrailingSlash, final String path, final Map<String, List<String>> query) {
        requireNonNull(path, PATH);
        if (!requireNonNull(baseWithTrailingSlash, BASE_URI).encodedPath().endsWith("/")) {
            throw new IllegalArgumentException("the base URL path must end with /");
        }
        requireApiPath(path);
        final String relative = path.startsWith("/") ? path.substring(1) : path;
        final HttpUrl resolved = resolveHttpUrl(baseWithTrailingSlash, relative, query);
        requireUnderBase(baseWithTrailingSlash, resolved);
        return resolved;
    }

    // The one wording for a value that must be an absolute HTTP(S) URL.
    static HttpUrl requireHttpUrl(final URI uri, final String name) {
        requireNonNull(uri, name);
        final HttpUrl url = HttpUrl.get(uri);
        if (url == null) {
            throw notAbsoluteHttpUrl(name);
        }
        return url;
    }

    private static @Nullable String authorityWithoutUserInfo(final URI uri) {
        final String host = uri.getHost();
        if (host != null) {
            return host + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        }
        final String raw = uri.getRawAuthority();
        if (raw == null) {
            return null;
        }
        final String withoutUserInfo = raw.substring(raw.lastIndexOf('@') + 1);
        return withoutUserInfo.isEmpty() ? null : withoutUserInfo;
    }

    // OkHttp reads a backslash as a slash and trims leading and trailing control characters and spaces, so the text
    // checks of requireApiPath do not see everything that resolution does. What counts is where the path ends up: on
    // the origin of the base and below its path.
    private static void requireUnderBase(final HttpUrl base, final HttpUrl resolved) {
        final boolean isSameOrigin = resolved.scheme().equals(base.scheme())
                && resolved.host().equals(base.host())
                && resolved.port() == base.port();
        if (!isSameOrigin || !resolved.encodedPath().startsWith(base.encodedPath())) {
            throw new IllegalArgumentException(API_PATH_MESSAGE);
        }
    }

    // The base and the query map decide the origin, the path below the base and the query, so a path that carries any
    // of them, or a dot segment that could leave the base path, is refused rather than resolved.
    @SuppressWarnings("PMD.CyclomaticComplexity") // one flat list of the forbidden shapes, clearer than split up
    private static void requireApiPath(final String path) {
        if (path.startsWith("//")
                || API_SCHEME.matcher(path).lookingAt()
                || path.indexOf('?') >= 0
                || path.indexOf('#') >= 0) {
            throw new IllegalArgumentException(API_PATH_MESSAGE);
        }
        for (final String segment : path.split("/", -1)) {
            final String decoded = segment.replace("%2e", ".").replace("%2E", ".");
            if (".".equals(decoded) || "..".equals(decoded)) {
                throw new IllegalArgumentException(API_PATH_MESSAGE);
            }
        }
    }

    private static HttpUrl resolveHttpUrl(
            final HttpUrl baseWithTrailingSlash, final String relativePath, final Map<String, List<String>> query) {
        requireNonNull(baseWithTrailingSlash, BASE_URI);
        requireNonNull(relativePath, PATH);
        requireNonNull(query, QUERY);
        final HttpUrl resolved = baseWithTrailingSlash.resolve(relativePath);
        if (resolved == null) {
            // OkHttp returns null for a path that parses as another scheme, such as mailto:x or ftp://h/x.
            throw new IllegalArgumentException("path must be a relative path or an http(s) URI reference");
        }
        final HttpUrl.Builder builder = resolved.newBuilder();
        addQueryParameters(builder, query);
        return builder.build();
    }

    private static void addQueryParameters(final HttpUrl.Builder builder, final Map<String, List<String>> query) {
        query.forEach((name, values) -> values.forEach(value -> builder.addQueryParameter(name, value)));
    }

    private static IllegalArgumentException notAbsoluteHttpUrl(final String name) {
        return new IllegalArgumentException(name + " must be an absolute HTTP(S) URL");
    }

    private static boolean isLoopbackIpv6(final String literal) {
        try {
            return InetAddress.getByName(literal).isLoopbackAddress();
        } catch (final UnknownHostException unused) {
            // Not an IPv6 literal.
            return false;
        }
    }
}
