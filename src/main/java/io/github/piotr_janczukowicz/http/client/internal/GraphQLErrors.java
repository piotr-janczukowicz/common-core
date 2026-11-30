package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.json.jackson.internal.JsonNodes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads the {@code errors} list of a GraphQL response body. */
public final class GraphQLErrors {

    private static final Logger LOG = LoggerFactory.getLogger(GraphQLErrors.class);

    private GraphQLErrors() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Reads the errors of a response body that may not be a GraphQL response at all, such as the answer of a proxy.
     *
     * @param body the response body
     * @param limit the most bytes to read; a longer body has no errors
     * @return the errors in the order the server sent them; empty when the body is longer than {@code limit}, is not
     *     JSON, or has no {@code errors} list. An entry is read as described for {@link #from(JsonNode)}.
     * @throws NullPointerException if {@code body} is {@code null}
     */
    public static List<GraphQLError> read(final byte[] body, final int limit) {
        requireNonNull(body, "body");
        if (body.length > limit) {
            return List.of();
        }
        try {
            return from(JsonMapper.shared().readTree(body));
        } catch (final RuntimeException unreadable) {
            LOG.atDebug()
                    .setMessage("A {} byte GraphQL answer is not a JSON object ({})")
                    .addArgument(body.length)
                    .addArgument(unreadable.getClass().getSimpleName())
                    .log();
            return List.of();
        }
    }

    /**
     * Reads the errors of a parsed response.
     *
     * @param root the parsed response body
     * @return the errors in the order the server sent them; empty when there are none. An entry without a message reads
     *     as {@code "GraphQL error"}, and its path steps are read as text (a step that is an object or an array keeps
     *     its JSON). Its type is the top-level {@code type} or else {@code extensions.code} when that is text, and its
     *     extensions are the {@code extensions} object when there is one.
     * @throws NullPointerException if {@code root} is {@code null}
     */
    public static List<GraphQLError> from(final JsonNode root) {
        return requireNonNull(root, "root")
                .path("errors")
                .valueStream()
                .map(GraphQLErrors::readError)
                .toList();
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
