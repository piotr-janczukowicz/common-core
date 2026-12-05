package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.json.jackson.JsonNodes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The parsed body of a GraphQL response: its {@code data} and its {@code errors}. */
final class GraphQLResponse {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final JsonNode root;

    private GraphQLResponse(final JsonNode root) {
        this.root = root;
    }

    /**
     * Reads a response body.
     *
     * @param body the JSON body
     * @return the response
     * @throws IllegalStateException when the body is not valid JSON; the cause is the parse failure
     */
    static GraphQLResponse read(final byte[] body) {
        try {
            return new GraphQLResponse(MAPPER.readTree(requireNonNull(body, "body")));
        } catch (final JacksonException failure) {
            throw new IllegalStateException("the response body is not valid JSON", failure);
        }
    }

    /**
     * Returns the entries of the {@code errors} list.
     *
     * @return the errors in the order the server sent them; empty when there are none. An entry without a message reads
     *     as {@code "GraphQL error"}, and its path steps are read as text (a step that is an object or an array keeps
     *     its JSON). Its type is the top-level {@code type} or else {@code extensions.code} when that is text, and its
     *     extensions are the {@code extensions} object when there is one.
     */
    List<GraphQLError> errors() {
        return root.path("errors").valueStream().map(GraphQLResponse::readError).toList();
    }

    /**
     * Returns the {@code data} object.
     *
     * @return the data
     * @throws IllegalStateException when the response has no data
     */
    JsonNode requireData() {
        final JsonNode data = root.get("data");
        if (data == null || data.isNull()) {
            throw new IllegalStateException("the response has no data");
        }
        return data;
    }

    private static GraphQLError readError(final JsonNode error) {
        final List<String> path = new ArrayList<>();
        for (final JsonNode step : error.path("path")) {
            path.add(step.isValueNode() ? step.asString() : step.toString());
        }
        final JsonNode extensions = error.path("extensions");
        String type = JsonNodes.text(error, "type");
        if (type == null && extensions.isObject()) {
            type = JsonNodes.text(extensions, "code");
        }
        return new GraphQLError(
                error.path("message").asString("GraphQL error"),
                path,
                type,
                extensions.isObject() ? toMap(extensions) : Map.of());
    }

    private static Map<String, @Nullable Object> toMap(final JsonNode object) {
        final Map<String, @Nullable Object> map = new LinkedHashMap<>();
        object.properties().forEach(entry -> map.put(entry.getKey(), toValue(entry.getValue())));
        return map;
    }

    private static @Nullable Object toValue(final JsonNode node) {
        if (node.isObject()) {
            return toMap(node);
        }
        if (node.isArray()) {
            final List<@Nullable Object> items = new ArrayList<>();
            node.forEach(item -> items.add(toValue(item)));
            return items;
        }
        if (node.isString()) {
            return node.asString();
        }
        if (node.isNumber()) {
            return node.numberValue();
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        return null;
    }
}
