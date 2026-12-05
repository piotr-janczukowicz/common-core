package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpOriginViolationException;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.http.uri.ParsedUrl;
import java.net.URI;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HttpOriginGuard {

    private static final Logger LOG = LoggerFactory.getLogger(HttpOriginGuard.class);
    private static final String HTTPS = "https";

    protected final String scheme;

    protected final String host;

    protected final int port;

    protected final String basePath;

    private final Set<String> postPaths;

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
     * Guard for {@code baseUri} that also lets a {@code POST} reach the exact paths of {@code postTargets}, which may
     * lie outside the base path, such as the GraphQL endpoint of a service. No other method, no other path under them
     * and no other origin is allowed, and a request URI with a dot segment is refused as everywhere else.
     *
     * @param baseUri API base URI
     * @param postTargets absolute URIs on the origin of {@code baseUri}; only their paths count, and their query and
     *     fragment are ignored
     * @throws NullPointerException if an argument is {@code null}, as for {@link #HttpOriginGuard(URI)}
     * @throws IllegalArgumentException if the scheme of {@code baseUri} is not http or https, or a target is not an
     *     absolute HTTP(S) URI on the origin of {@code baseUri}; the message names the target without its query or user
     *     info
     */
    public HttpOriginGuard(final URI baseUri, final Set<URI> postTargets) {
        requireNonNull(baseUri, "baseUri");
        requireNonNull(postTargets, "postTargets");
        this.scheme = requireHttpScheme(requireNonNull(baseUri.getScheme(), "scheme"));
        requireNonNull(baseUri.getHost(), "host");
        // Parsed like the targets, so a host or path that OkHttp writes differently, such as [0:0:0:0:0:0:0:1], still
        // matches.
        final ParsedUrl base = ParsedUrl.of(baseUri);
        this.host = base.host();
        this.port = base.port();
        this.basePath = withTrailingSlash(base.encodedPath());
        this.postPaths = postTargets.stream()
                .map(target -> requirePostPath(target, base))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Allows {@code uri} for {@code method}, given its already parsed form, so the URI is not parsed twice. The
     * dot-segment check runs on the raw {@code uri}, the origin and path prefix check on {@code parsed}, as in
     * {@link #requireApiTarget(ParsedUrl)}. A path containing a {@code .} or {@code ..} segment, literal or
     * percent-encoded, is rejected because the server would resolve it outside the checked prefix.
     *
     * <p>For {@link HttpCall.Path} targets OkHttp already normalises {@code ..} and {@code %2e%2e} while resolving,
     * before this guard runs, so for them the dot-segment check is unreachable and only the base path prefix check
     * keeps a {@code ../} escape out of a base such as {@code /api/v3/}. The dot-segment check still protects absolute
     * URI targets and subclasses that skip resolution. A {@code POST} to one of the post targets of
     * {@link #HttpOriginGuard(URI, Set)} is allowed too. Subclasses that admit other targets override this method.
     *
     * @param method HTTP method
     * @param uri absolute URI, as supplied
     * @param parsed {@link ParsedUrl#parse(URI) ParsedUrl.parse(uri)}, or {@code null} when {@code uri} is not an
     *     absolute HTTP(S) URL
     * @return the parsed target
     * @throws NullPointerException if {@code method} or {@code uri} is {@code null}
     * @throws HttpOriginViolationException if {@code uri} is not HTTP(S), has a dot segment, is off origin or outside
     *     the base path
     */
    public ParsedUrl requireTarget(final HttpMethod method, final URI uri, final @Nullable ParsedUrl parsed) {
        requireNonNull(method, "method");
        requireNonNull(uri, "uri");
        if (parsed == null || hasDotSegments(uri)) {
            throw violation(HttpUris.describeSafe(uri));
        }
        if (isPostTarget(method, parsed)) {
            return parsed;
        }
        return requireApiTarget(parsed);
    }

    /**
     * Allows {@code url} for {@code method}. Default: same as {@link #requireApiTarget(ParsedUrl)}, and a {@code POST}
     * to one of the post targets of {@link #HttpOriginGuard(URI, Set)}.
     *
     * @param method HTTP method
     * @param url absolute URL
     * @return {@code url}
     */
    public ParsedUrl requireTarget(final HttpMethod method, final ParsedUrl url) {
        requireNonNull(method, "method");
        requireNonNull(url, "url");
        if (isPostTarget(method, url)) {
            return url;
        }
        return requireApiTarget(url);
    }

    /**
     * Accepts {@code url} when it is on the API origin and under the base path. The URL is already normalised, so a
     * {@code .} or {@code ..} segment, literal or percent-encoded, has been resolved before this check and cannot lead
     * outside the checked prefix.
     *
     * @param url absolute URL
     * @return {@code url}
     * @throws NullPointerException if {@code url} is {@code null}
     * @throws HttpOriginViolationException if {@code url} is off origin or outside the base path
     */
    public ParsedUrl requireApiTarget(final ParsedUrl url) {
        requireNonNull(url, "url");
        if (isOffOrigin(url) || !url.encodedPath().startsWith(basePath)) {
            throw violation(url.describeSafe());
        }
        return url;
    }

    /**
     * Whether {@code actual} differs from the base URI in scheme, host, or effective port. Subclasses may widen what
     * counts as the same origin.
     *
     * @param actual absolute URL to test
     * @return {@code true} if {@code actual} is not on the API origin
     */
    protected boolean isOffOrigin(final ParsedUrl actual) {
        return !scheme.equalsIgnoreCase(actual.scheme())
                || !host.equalsIgnoreCase(actual.host())
                || port != actual.port();
    }

    /**
     * Whether the raw path of {@code uri} has a {@code .} or {@code ..} segment, also when percent-encoded.
     *
     * @param uri absolute URI
     * @return {@code true} if a dot segment is present
     */
    protected static boolean hasDotSegments(final URI uri) {
        for (final String segment : HttpUris.rawPath(uri).split("/", -1)) {
            final String decoded = segment.replace("%2e", ".").replace("%2E", ".");
            if (".".equals(decoded) || "..".equals(decoded)) {
                return true;
            }
        }
        return false;
    }

    private boolean isPostTarget(final HttpMethod method, final ParsedUrl url) {
        return method == HttpMethod.POST && !isOffOrigin(url) && postPaths.contains(url.encodedPath());
    }

    private static String requirePostPath(final URI target, final ParsedUrl base) {
        requireNonNull(target, "postTargets element");
        final ParsedUrl parsed = ParsedUrl.parse(target);
        if (parsed == null || isOffOriginOf(base, parsed)) {
            throw new IllegalArgumentException("postTargets must be absolute URIs on the origin of the base URI: "
                    + HttpUris.describeSafe(target));
        }
        return parsed.encodedPath();
    }

    private static boolean isOffOriginOf(final ParsedUrl base, final ParsedUrl actual) {
        return !base.scheme().equalsIgnoreCase(actual.scheme())
                || !base.host().equalsIgnoreCase(actual.host())
                || base.port() != actual.port();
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
}
