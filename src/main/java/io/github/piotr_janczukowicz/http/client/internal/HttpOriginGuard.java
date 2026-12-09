package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.HttpOriginViolationException;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.http.uri.ParsedUrl;
import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decides which request targets a client may send to: the API origin under its base path, plus the extra bases that a
 * {@code POST} may reach, such as a GraphQL endpoint or an uploads host.
 */
public final class HttpOriginGuard {

    private static final Logger LOG = LoggerFactory.getLogger(HttpOriginGuard.class);
    private static final String HTTPS = "https";

    private final String scheme;

    private final String host;

    private final int port;

    private final String basePath;

    private final Set<Base> postBases;

    /**
     * Guard for {@code baseUri}. A base path without a trailing slash gets one, so {@code /api/v3} accepts
     * {@code /api/v3/x} but not {@code /api/v3evil/x}.
     *
     * @param baseUri API base URI
     * @throws NullPointerException if {@code baseUri}, its scheme or its host is {@code null}; {@link URI#getHost()}
     *     returns {@code null} for a host it cannot read, for example an internationalized host name, which must be
     *     written in punycode
     * @throws IllegalArgumentException if the scheme is not http or https
     */
    public HttpOriginGuard(final URI baseUri) {
        this(baseUri, Set.of());
    }

    /**
     * Guard for {@code baseUri} that also lets a {@code POST} reach the bases of {@code postBases}, which may lie
     * outside the API base path or on another origin, such as the GraphQL endpoint or the uploads host of a service. A
     * {@code POST} is allowed when it is on the origin of a base and its path is the path of the base, or below it when
     * the path of the base ends with a slash. No other method, no other path and no other origin is allowed, and a
     * request URI with a dot segment is refused as everywhere else.
     *
     * @param baseUri API base URI
     * @param postBases absolute HTTP(S) URIs; their origin and path count, and their query and fragment are ignored
     * @throws NullPointerException if an argument is {@code null}, as for {@link #HttpOriginGuard(URI)}
     * @throws IllegalArgumentException if the scheme of {@code baseUri} is not http or https, or a post base is not an
     *     absolute HTTP(S) URI; the message names the base without its query or user info
     */
    public HttpOriginGuard(final URI baseUri, final Set<URI> postBases) {
        requireNonNull(baseUri, "baseUri");
        requireNonNull(postBases, "postBases");
        this.scheme = requireHttpScheme(requireNonNull(baseUri.getScheme(), "scheme"));
        requireNonNull(baseUri.getHost(), "host");
        // Parsed like the targets, so a host or path that OkHttp writes differently, such as [0:0:0:0:0:0:0:1], still
        // matches.
        final ParsedUrl base = ParsedUrl.of(baseUri);
        this.host = base.host();
        this.port = base.port();
        this.basePath = withTrailingSlash(base.encodedPath());
        this.postBases =
                postBases.stream().map(HttpOriginGuard::requirePostBase).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Allows {@code uri} for {@code method}, given its already parsed form, so the URI is not parsed twice. The
     * dot-segment check runs on the raw {@code uri}, the origin and path prefix check on {@code parsed}, as in
     * {@link #requireTarget(HttpMethod, ParsedUrl)}. A path containing a {@code .} or {@code ..} segment, literal or
     * percent-encoded, is rejected because the server would resolve it outside the checked prefix.
     *
     * <p>Path targets are checked by {@link #requireTarget(HttpMethod, ParsedUrl)} after {@code ParsedUrl.resolveApi},
     * which refuses dot segments itself; this overload serves absolute URI targets.
     *
     * @param method HTTP method
     * @param uri absolute URI, as supplied
     * @param parsed {@link ParsedUrl#parse(URI) ParsedUrl.parse(uri)}, or {@code null} when {@code uri} is not an
     *     absolute HTTP(S) URL
     * @return the parsed target
     * @throws NullPointerException if {@code method} or {@code uri} is {@code null}
     * @throws HttpOriginViolationException if {@code uri} is not HTTP(S), has a dot segment, is off origin or outside
     *     the base path and the post bases
     */
    public ParsedUrl requireTarget(final HttpMethod method, final URI uri, final @Nullable ParsedUrl parsed) {
        requireNonNull(method, "method");
        requireNonNull(uri, "uri");
        if (parsed == null || hasDotSegments(uri)) {
            throw violation(HttpUris.describeSafe(uri));
        }
        return requireTarget(method, parsed);
    }

    /**
     * Allows {@code url} for {@code method}: a URL on the API origin and under the base path, and a {@code POST} to a
     * URL on a post base. The URL is already normalised, so a {@code .} or {@code ..} segment, literal or
     * percent-encoded, has been resolved before this check and cannot lead outside the checked prefix.
     *
     * @param method HTTP method
     * @param url absolute URL
     * @return {@code url}
     * @throws NullPointerException if an argument is {@code null}
     * @throws HttpOriginViolationException if {@code url} is off origin or outside the base path and the post bases
     */
    public ParsedUrl requireTarget(final HttpMethod method, final ParsedUrl url) {
        requireNonNull(method, "method");
        requireNonNull(url, "url");
        if (isApiTarget(url) || (method == HttpMethod.POST && isPostTarget(url))) {
            return url;
        }
        throw violation(url.describeSafe());
    }

    private boolean isApiTarget(final ParsedUrl url) {
        return scheme.equalsIgnoreCase(url.scheme())
                && host.equalsIgnoreCase(url.host())
                && port == url.port()
                && url.encodedPath().startsWith(basePath);
    }

    private boolean isPostTarget(final ParsedUrl url) {
        return postBases.stream().anyMatch(base -> base.contains(url));
    }

    // An encoded slash or backslash also separates segments here, so a dot segment hidden behind one is refused, while
    // an encoded slash inside a name, such as a project path, still passes.
    private static boolean hasDotSegments(final URI uri) {
        final String path = HttpUris.rawPath(uri)
                .toLowerCase(Locale.ROOT)
                .replace("%2f", "/")
                .replace("%5c", "/");
        for (final String segment : path.split("/", -1)) {
            final String decoded = segment.replace("%2e", ".");
            if (".".equals(decoded) || "..".equals(decoded)) {
                return true;
            }
        }
        return false;
    }

    private static Base requirePostBase(final URI postBase) {
        requireNonNull(postBase, "postBases element");
        final ParsedUrl parsed = ParsedUrl.parse(postBase);
        if (parsed == null) {
            throw new IllegalArgumentException(
                    "postBases must be absolute HTTP(S) URIs: " + HttpUris.describeSafe(postBase));
        }
        return new Base(
                parsed.scheme().toLowerCase(Locale.ROOT),
                parsed.host().toLowerCase(Locale.ROOT),
                parsed.port(),
                parsed.encodedPath());
    }

    private static String withTrailingSlash(final String path) {
        return path.endsWith("/") ? path : path + "/";
    }

    private HttpOriginViolationException violation(final String describedTarget) {
        LOG.atDebug()
                .setMessage("Refused {}: it is not under the API base {}://{}:{}{}")
                .addArgument(describedTarget)
                .addArgument(scheme)
                .addArgument(host)
                .addArgument(port)
                .addArgument(basePath)
                .log();
        return new HttpOriginViolationException("request URI is not under the API base URI: " + describedTarget);
    }

    private static String requireHttpScheme(final String scheme) {
        if ("http".equalsIgnoreCase(scheme) || HTTPS.equalsIgnoreCase(scheme)) {
            return scheme;
        }
        throw new IllegalArgumentException("baseUri scheme must be http or https: " + scheme);
    }

    private record Base(String scheme, String host, int port, String path) {

        boolean contains(final ParsedUrl url) {
            final String target = url.encodedPath();
            return scheme.equalsIgnoreCase(url.scheme())
                    && host.equalsIgnoreCase(url.host())
                    && port == url.port()
                    && (target.equals(path) || (path.endsWith("/") && target.startsWith(path)));
        }
    }
}
