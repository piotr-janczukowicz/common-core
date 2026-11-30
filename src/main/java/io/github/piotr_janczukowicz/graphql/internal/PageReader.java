package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.json.jackson.JsonNodes;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

final class PageReader {

    private PageReader() {}

    static <R extends @Nullable Object> Connection<R> read(
            final JsonNode connection, final FieldSelection recorded, final Function<Cursor, R> itemSelection) {
        final List<R> items = new MappingCursor(connection, recorded).list("nodes", itemSelection);
        final JsonNode pageInfo = requirePresent(connection, "pageInfo", recorded.path());
        final JsonNode nextPage = requirePresent(pageInfo, "hasNextPage", recorded.path() + ".pageInfo");
        final String cursor = JsonNodes.text(pageInfo, "endCursor");
        return new Connection<>(items, nextPage.asBoolean(), cursor);
    }

    private static JsonNode requirePresent(final JsonNode parent, final String field, final String path) {
        final JsonNode value = parent.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalStateException("non-null field " + path + "." + field + " is null in the response");
        }
        return value;
    }
}
