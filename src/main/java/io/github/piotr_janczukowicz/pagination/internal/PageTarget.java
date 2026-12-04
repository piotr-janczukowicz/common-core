package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import java.util.List;
import java.util.Map;

/**
 * What a list request asks for besides its page: the path, the query that every page shares, and the headers that every
 * page is sent with, so that a list read as one principal is read as that principal throughout.
 *
 * <p>A {@code null} argument is refused with a {@link NullPointerException}.
 *
 * @param path the path of the list, relative to the API root, with its values encoded
 * @param query the query parameters of every page, in the order they are sent; a copy that cannot be changed
 * @param overlayHeaders the headers sent with every page
 */
public record PageTarget(String path, Map<String, List<String>> query, HttpHeaders overlayHeaders) {

    public PageTarget {
        requireNonNull(path, "path");
        query = HttpUris.unmodifiableQueryValues(requireNonNull(query, "query"));
        requireNonNull(overlayHeaders, "overlayHeaders");
    }

    /**
     * The target of a list call. Every page is a plain {@code GET} of the path, query and headers of the call, so a
     * call that asks for anything else is refused instead of being sent as a different request.
     *
     * @param call the {@code GET} of the list, without a body
     * @return the target
     * @throws NullPointerException if {@code call} is {@code null}
     * @throws IllegalArgumentException if {@code call} is not a {@code GET} or has a body; a call to an absolute URI is
     *     refused by {@link HttpCall#requirePath()}
     */
    public static PageTarget of(final HttpCall call) {
        final String path = requireNonNull(call, "call").requirePath();
        if (call.method() != HttpMethod.GET) {
            throw new IllegalArgumentException("a list call must be a GET, not " + call.method());
        }
        if (!call.body().isAbsent()) {
            throw new IllegalArgumentException("a list call must not have a body");
        }
        return new PageTarget(path, call.query(), call.headers());
    }
}
