package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The checks and copies that the generic request of a service shares with the generic requests of other services.
 * Exported only to the modules that build service clients; it is not part of the API.
 */
public final class HttpGenericRequests {

    private HttpGenericRequests() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Requires a path template below the API base to be absolute and unambiguous.
     *
     * @param path path template
     * @return {@code path}
     * @throws NullPointerException if {@code path} is {@code null}
     * @throws IllegalArgumentException if {@code path} does not start with {@code /}, or has a query, a fragment, a
     *     backslash, an empty or dot segment, or an encoded separator; the message names the path
     */
    public static String requirePath(final String path) {
        requireNonNull(path, "path");
        if (!path.startsWith("/") || HttpUris.isAmbiguousPath(path)) {
            throw new IllegalArgumentException("path must be absolute below the API base, without query, fragment,"
                    + " backslash, empty or dot segments or encoded separator, but is: " + path);
        }
        return path;
    }

    /**
     * Refuses request headers that the client sets itself.
     *
     * @param headers the extra headers of a request
     * @param reserved the reserved header names, compared without regard to case
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code headers} holds a reserved name; the message names the header as given
     *     in {@code headers}
     */
    public static void requireNoReservedHeaders(final HttpHeaders headers, final Set<String> reserved) {
        requireNonNull(headers, "headers");
        final Set<String> lowerCase = requireNonNull(reserved, "reserved").stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        for (final String name : headers.asMap().keySet()) {
            if (lowerCase.contains(name.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(
                        "header is reserved and cannot be set on a generic request: " + name);
            }
        }
    }

    /**
     * Copies query parameters.
     *
     * @param query parameter name to values
     * @return unmodifiable copy in the order of {@code query}, whose value lists cannot change either
     * @throws NullPointerException if {@code query} or one of its values is {@code null}
     */
    public static Map<String, List<String>> copyQuery(final Map<String, List<String>> query) {
        requireNonNull(query, "query");
        final Map<String, List<String>> copy = LinkedHashMap.newLinkedHashMap(query.size());
        query.forEach((name, values) -> copy.put(name, List.copyOf(values)));
        return Collections.unmodifiableMap(copy);
    }
}
