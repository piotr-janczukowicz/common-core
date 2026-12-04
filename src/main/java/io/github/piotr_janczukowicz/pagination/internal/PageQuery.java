package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireAtLeast;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The walk's view of a page request: the query parameters that name the first page, the page size the request asks for,
 * whether it asks for no paging at all, and the number of the page it starts at.
 *
 * @param parameters the query parameters that name the page, in the order they are sent; a copy that cannot be changed
 * @param perPage the page size the request names, or empty if it names none
 * @param isNone whether the request asks for no paging, so that no page size is sent either
 * @param firstPage the number of the page the walk starts at, counted from one
 */
public record PageQuery(Map<String, String> parameters, OptionalInt perPage, boolean isNone, int firstPage) {

    public PageQuery {
        parameters = Collections.unmodifiableMap(new LinkedHashMap<>(requireNonNull(parameters, "parameters")));
        requireNonNull(perPage, "perPage");
        requireAtLeast(firstPage, 1, "firstPage");
    }

    /**
     * A page request that starts at the first page.
     *
     * @param parameters the query parameters that name the page
     * @param perPage the page size the request names, or empty if it names none
     * @param isNone whether the request asks for no paging
     * @return the page query
     * @throws NullPointerException if an argument is {@code null}
     */
    public static PageQuery of(final Map<String, String> parameters, final OptionalInt perPage, final boolean isNone) {
        return new PageQuery(parameters, perPage, isNone, 1);
    }
}
