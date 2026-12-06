package io.github.piotr_janczukowicz.graphql;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.ListUtils;
import io.github.piotr_janczukowicz.util.MapUtils;
import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One entry of the {@code errors} list of a GraphQL response.
 *
 * @param message the error message
 * @param path the path of the field that failed, as field names and list indexes written as numbers; empty when the
 *     server gives none
 * @param type the kind of the error that the server names: the top-level {@code type} of the entry (GitHub), else
 *     {@code extensions.code}; {@code null} when the entry has neither as text
 * @param extensions the {@code extensions} object of the entry as plain maps, lists, strings, numbers and booleans, at
 *     any depth unmodifiable, with {@code null} for a JSON {@code null}; empty when the entry has none
 */
public record GraphQLError(
        String message, List<String> path, @Nullable String type, Map<String, @Nullable Object> extensions)
        implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public GraphQLError {
        requireNonNull(message, "message");
        path = ListUtils.copyOf(path, "path");
        extensions = requireNonNull(MapUtils.<String, @Nullable Object>deepCopy(extensions), "extensions");
    }
}
