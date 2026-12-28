package io.github.piotr_janczukowicz.pagination.internal;

import java.util.Map;
import java.util.OptionalInt;

/**
 * How the page requests of a service become a page kind and the query parameters of a list call.
 *
 * @param <R> the page request type of the service
 * @param <K> the enum of page request kinds of the service
 */
public interface PageRequestBinding<R, K extends Enum<K>> {

    /**
     * The kind of a request without paging, which every list accepts.
     *
     * @return the kind
     */
    K none();

    /**
     * The kind of a page request.
     *
     * @param request the page request
     * @return the kind
     */
    K kindOf(R request);

    /**
     * The page size a request names.
     *
     * @param request the page request
     * @return the page size, or empty if the request names none
     */
    OptionalInt pageSize(R request);

    /**
     * Adds the query parameters that name the page of a request, in the order they are sent.
     *
     * @param request the page request
     * @param query receives the parameters
     */
    void addQuery(R request, Map<String, String> query);

    /**
     * The number of the page a request starts at, counted from one.
     *
     * @param request the page request
     * @return the page number, {@code 1} when the request names none
     */
    int firstPage(R request);

    /**
     * The query parameter that carries the page size.
     *
     * @return the parameter name
     */
    String pageSizeParameter();
}
