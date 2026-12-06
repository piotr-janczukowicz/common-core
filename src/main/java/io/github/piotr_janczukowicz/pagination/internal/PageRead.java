package io.github.piotr_janczukowicz.pagination.internal;

import io.github.piotr_janczukowicz.http.HttpResponse;
import java.net.URI;
import java.util.Map;
import java.util.function.Function;

/**
 * A page that was just read, with what a {@link NextPage} needs to decide what follows.
 *
 * @param response the response of the page
 * @param body what the page decoded to
 * @param uri the URI the page was read from
 * @param pageCount the number of the page in its walk, counted from one
 * @param itemsSeen the items of this page and of the pages before it
 * @param firstPage the number of the page the walk started at
 * @param perPage the page size the walk asks for
 * @param resolver builds the URI of a page from its page parameters
 * @param <B> the decoded body of a page
 */
public record PageRead<B>(
        HttpResponse response,
        B body,
        URI uri,
        int pageCount,
        int itemsSeen,
        int firstPage,
        int perPage,
        Function<Map<String, String>, URI> resolver) {

    /**
     * The URI of a page of the same list: the path and query of the first request with {@code pageParameters}, and the
     * page size when the walk sends one.
     *
     * @param pageParameters the query parameters that name the page
     * @return the absolute URI
     * @throws NullPointerException if {@code pageParameters} is {@code null}
     * @throws IllegalArgumentException if the query of the list already holds one of the parameters
     */
    public URI uriWith(final Map<String, String> pageParameters) {
        return resolver.apply(pageParameters);
    }
}
