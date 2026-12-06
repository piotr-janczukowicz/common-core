package io.github.piotr_janczukowicz.json.jackson.internal;

import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/** Reads from Jackson trees. */
public final class JsonNodes {

    private JsonNodes() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Reads a string field of an object node.
     *
     * @param node object node to read from
     * @param field name of the field
     * @return the text of the field, or {@code null} if the field is missing, {@code null}, or not a JSON string
     * @throws NullPointerException if {@code node} is {@code null}
     */
    public static @Nullable String text(final JsonNode node, final String field) {
        final JsonNode value = node.get(field);
        if (value == null || !value.isString()) {
            return null;
        }
        return value.asString();
    }
}
