package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.pagination.PaginationException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;

/** Reads and checks the {@code Link rel="next"} URIs that a server names, and sets the page parameter on them. */
final class PageLinks {

    private PageLinks() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * The absolute form of {@code link}: {@code link} itself when it is absolute, otherwise {@code link} resolved
     * against the URI of the request that returned it.
     *
     * @param currentRequest URI of the request whose response carried the link
     * @param link target of {@code Link rel="next"}
     * @return an absolute URI
     * @throws NullPointerException if an argument is {@code null}
     * @throws PaginationException if an absolute {@code link} is not an {@code http} or {@code https} URL with a host,
     *     or a relative one cannot be resolved against {@code currentRequest}; the message names the link without its
     *     query
     */
    public static URI absolute(final URI currentRequest, final URI link) {
        requireNonNull(currentRequest, "currentRequest");
        requireNonNull(link, "link");
        if (link.isAbsolute()) {
            if (!HttpUris.isHttpUrl(link)) {
                throw new PaginationException(
                        "Link rel=\"next\" is not an http(s) URL: " + HttpUris.describeSafe(link));
            }
            return link;
        }
        try {
            return HttpUris.resolveReference(currentRequest, link.toString());
        } catch (final IllegalArgumentException ex) {
            throw new PaginationException(
                    "Link rel=\"next\" cannot be resolved against the request URI: " + HttpUris.describeSafe(link), ex);
        }
    }

    /**
     * Requires {@code link} to be on the origin of {@code base}, so that a walk never sends its credentials to the host
     * that a server names in {@code Link rel="next"}. {@link #absolute(URI, URI)} does not check this.
     *
     * @param base base URI of the API
     * @param link absolute target of {@code Link rel="next"}
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code base} has no scheme or no host
     * @throws PaginationException if {@code link} has no scheme or no host, or another origin than {@code base}; the
     *     message names both origins without query or user info
     */
    public static void requireSameOrigin(final URI base, final URI link) {
        requireNonNull(base, "base");
        requireNonNull(link, "link");
        final String baseOrigin = HttpUris.originOf(base);
        if (!HttpUris.hasOrigin(link) || !baseOrigin.equals(HttpUris.originOf(link))) {
            throw new PaginationException(
                    "Link rel=\"next\" leaves the origin " + baseOrigin + ": " + HttpUris.describeSafe(link));
        }
    }

    /**
     * Whether {@code link} names the API under another origin than {@code base} does, such as a server that links to
     * its own internal host name. The path of {@code link} must start with the path of {@code base}: a link that leaves
     * the base path as well is not the same API under another name. A walk uses this to add a hint about the configured
     * host name to the message that refuses the link.
     *
     * @param base base URI of the API
     * @param link absolute target of {@code Link rel="next"}
     * @return {@code true} if {@code link} has a scheme and a host, its origin differs from that of {@code base}, and
     *     its path is under the path of {@code base}; {@code false} otherwise, also when {@code link} has no host
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code base} has no scheme or no host
     */
    public static boolean differsOnlyByOrigin(final URI base, final URI link) {
        requireNonNull(base, "base");
        requireNonNull(link, "link");
        final String baseOrigin = HttpUris.originOf(base);
        if (!HttpUris.hasOrigin(link) || baseOrigin.equals(HttpUris.originOf(link))) {
            return false;
        }
        final String basePath = withTrailingSlash(base.normalize().getPath());
        return withTrailingSlash(link.normalize().getPath()).startsWith(basePath);
    }

    /**
     * Sets one query parameter of {@code uri} and leaves the rest of the URI as it is: the path and the other query
     * parameters keep their encoded form and their order. The value replaces the first parameter of that name in place
     * and removes the others; a name that is not in the query is appended.
     *
     * @param uri absolute HTTP(S) URI, such as the URI a page was read from
     * @param name the decoded name of the parameter
     * @param value the decoded value, which is encoded here
     * @return the URI with the parameter set
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code uri} is not an absolute HTTP(S) URL
     */
    public static URI withQueryParameter(final URI uri, final String name, final String value) {
        requireNonNull(uri, "uri");
        requireNonNull(name, "name");
        requireNonNull(value, "value");
        final HttpUrl url = HttpUrl.get(uri);
        if (url == null) {
            throw new IllegalArgumentException("uri must be an absolute HTTP(S) URL");
        }
        final String pair = HttpUrl.get("http://pair.invalid")
                .newBuilder()
                .addQueryParameter(name, value)
                .build()
                .encodedQuery();
        final List<String> parts = new ArrayList<>();
        boolean isSet = false;
        final String current = url.encodedQuery();
        for (final String part : current == null ? new String[0] : current.split("&", -1)) {
            if (isNamed(part, name)) {
                if (!isSet) {
                    parts.add(pair);
                    isSet = true;
                }
            } else {
                parts.add(part);
            }
        }
        if (!isSet) {
            parts.add(pair);
        }
        return url.newBuilder().encodedQuery(String.join("&", parts)).build().uri();
    }

    private static boolean isNamed(final String part, final String name) {
        final int equals = part.indexOf('=');
        final String rawName = equals < 0 ? part : part.substring(0, equals);
        return URLDecoder.decode(rawName, StandardCharsets.UTF_8).equals(name);
    }

    private static String withTrailingSlash(final String path) {
        return path.endsWith("/") ? path : path + "/";
    }
}
