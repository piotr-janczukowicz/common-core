package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.http.uri.ParsedUrl;
import io.github.piotr_janczukowicz.pagination.PaginationException;
import java.net.URI;

/**
 * Reads and checks the next-page URIs that a server names, in a {@code Link} header or in a response body, and sets the
 * page parameter on them.
 */
final class PageLinks {

    private PageLinks() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * The absolute form of {@code link}: {@code link} itself when it is absolute, otherwise {@code link} resolved
     * against the URI of the request that returned it.
     *
     * @param currentRequest URI of the request whose response carried the link
     * @param link the next page that the response names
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
                throw new PaginationException("The next page is not an http(s) URL: " + HttpUris.describeSafe(link));
            }
            return link;
        }
        try {
            return HttpUris.resolveReference(currentRequest, link.toString());
        } catch (final IllegalArgumentException ex) {
            throw new PaginationException(
                    "The next page cannot be resolved against the request URI: " + HttpUris.describeSafe(link), ex);
        }
    }

    /**
     * Requires {@code link} to be on the origin of {@code base}, so that a walk never sends its credentials to the host
     * that a server names as the next page. {@link #absolute(URI, URI)} does not check this.
     *
     * @param base base URI of the API
     * @param link absolute URI of the next page that a response names
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code base} is not an absolute HTTP(S) URL
     * @throws PaginationException if {@code link} is not an absolute HTTP(S) URL, or has another origin than
     *     {@code base}; the message names both origins without query or user info
     */
    public static void requireSameOrigin(final URI base, final URI link) {
        requireNonNull(base, "base");
        requireNonNull(link, "link");
        final String baseOrigin = HttpUris.originOf(base);
        if (!hasSameOrigin(base, link)) {
            throw new PaginationException(
                    "The next page leaves the origin " + baseOrigin + ": " + HttpUris.describeSafe(link));
        }
    }

    /**
     * Whether {@code link} names the API under another origin than {@code base} does, such as a server that links to
     * its own internal host name. The path of {@code link} must start with the path of {@code base}: a link that leaves
     * the base path as well is not the same API under another name. A walk uses this to add a hint about the configured
     * host name to the message that refuses the link.
     *
     * @param base base URI of the API
     * @param link absolute URI of the next page that a response names
     * @return {@code true} if {@code link} has a scheme and a host, its origin differs from that of {@code base}, and
     *     its path is under the path of {@code base}; {@code false} otherwise, also when {@code link} has no host
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code base} is not an absolute HTTP(S) URL
     */
    public static boolean differsOnlyByOrigin(final URI base, final URI link) {
        requireNonNull(base, "base");
        requireNonNull(link, "link");
        if (!HttpUris.hasOrigin(link) || hasSameOrigin(base, link)) {
            return false;
        }
        final String basePath = withTrailingSlash(base.normalize().getPath());
        return withTrailingSlash(link.normalize().getPath()).startsWith(basePath);
    }

    /**
     * Sets one query parameter of {@code uri} and leaves the rest of the URI as it is: the path and the other query
     * parameters keep their encoded form and their order. Every parameter of that name is removed and the new one is
     * appended to the end of the query.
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
        return ParsedUrl.of(uri, "uri").withQueryValue(name, value).toUri();
    }

    private static boolean hasSameOrigin(final URI base, final URI link) {
        final ParsedUrl parsedLink = ParsedUrl.parse(link);
        return parsedLink != null && ParsedUrl.of(base, "base").hasSameOrigin(parsedLink);
    }

    private static String withTrailingSlash(final String path) {
        return path.endsWith("/") ? path : path + "/";
    }
}
