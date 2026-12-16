package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

final class PageReader {

    private PageReader() {}

    static <R extends @Nullable Object> Connection<R> read(
            final JsonNode connection, final FieldSelection recorded, final Function<Cursor, List<R>> items) {
        final List<R> nodes = items.apply(new MappingCursor(connection, recorded));
        final JsonNode pageInfo = requirePresent(connection, "pageInfo", recorded.path());
        final JsonNode nextPage = requirePresent(pageInfo, "hasNextPage", recorded.path() + ".pageInfo");
        final String cursor = readEndCursor(pageInfo, recorded.path() + ".pageInfo");
        return new Connection<>(nodes, nextPage.asBoolean(), cursor);
    }

    private static @Nullable String readEndCursor(final JsonNode pageInfo, final String path) {
        final JsonNode value = pageInfo.get("endCursor");
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw new JsonDecodeException("field " + path + ".endCursor is not a string in the response");
        }
        return value.asString();
    }

    private static JsonNode requirePresent(final JsonNode parent, final String field, final String path) {
        final JsonNode value = parent.get(field);
        if (value == null || value.isNull()) {
            throw new JsonDecodeException("non-null field " + path + "." + field + " is null in the response");
        }
        return value;
    }
}
