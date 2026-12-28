package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.MapUtils;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The walk's view of a page request: the query parameters that name the first page, the page size the request asks for,
 * whether it asks for no paging at all, the number of the page it starts at, and the query parameter that carries the
 * page size.
 *
 * @param parameters the query parameters that name the page, in the order they are sent; a copy that cannot be changed
 * @param perPage the page size the request names, or empty if it names none
 * @param isNone whether the request asks for no paging, so that no page size is sent either
 * @param firstPage the number of the page the walk starts at, counted from one
 * @param pageSizeParameter the query parameter that carries the page size
 */
public record PageQuery(
        Map<String, String> parameters, OptionalInt perPage, boolean isNone, int firstPage, String pageSizeParameter) {

    /** The query parameter of the page size when a service names no other. */
    public static final String DEFAULT_PAGE_SIZE_PARAMETER = "per_page";

    public PageQuery {
        parameters = MapUtils.copyOfWithNullValues(parameters, "parameters");
        requireNonNull(perPage, "perPage");
        requireAtLeast(firstPage, 1, "firstPage");
        requireNonNull(pageSizeParameter, "pageSizeParameter");
    }

    /**
     * A page query that sends the page size under {@value #DEFAULT_PAGE_SIZE_PARAMETER}.
     *
     * @param parameters the query parameters that name the page, in the order they are sent; copied
     * @param perPage the page size the request names, or empty if it names none
     * @param isNone whether the request asks for no paging, so that no page size is sent either
     * @param firstPage the number of the page the walk starts at, counted from one
     * @throws NullPointerException if {@code parameters} or {@code perPage} is {@code null}
     * @throws IllegalArgumentException if {@code firstPage} is below one
     */
    public PageQuery(
            final Map<String, String> parameters,
            final OptionalInt perPage,
            final boolean isNone,
            final int firstPage) {
        this(parameters, perPage, isNone, firstPage, DEFAULT_PAGE_SIZE_PARAMETER);
    }
}
