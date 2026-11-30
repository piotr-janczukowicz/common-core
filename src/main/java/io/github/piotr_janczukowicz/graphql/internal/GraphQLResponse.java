package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class GraphQLResponse {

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
     * @throws tools.jackson.core.JacksonException when the body is not JSON
     */
    public static GraphQLResponse read(final byte[] body) {
        return new GraphQLResponse(MAPPER.readTree(requireNonNull(body, "body")));
    }

    /**
     * Returns the entries of the {@code errors} list.
     *
     * @return the errors in the order the server sent them; empty when there are none. An entry without a message reads
     *     as {@code "GraphQL error"}, and its path steps are read as text.
     */
    public List<GraphQLError> errors() {
        return root.path("errors").valueStream().map(GraphQLResponse::readError).toList();
    }

    /**
     * Returns the {@code data} object.
     *
     * @return the data
     * @throws IllegalStateException when the response has no data
     */
    public JsonNode requireData() {
        final JsonNode data = root.get("data");
        if (data == null || data.isNull()) {
            throw new IllegalStateException("the response has no data");
        }
        return data;
    }

    private static GraphQLError readError(final JsonNode error) {
        final List<String> path = new ArrayList<>();
        for (final JsonNode step : error.path("path")) {
            path.add(step.asString());
        }
        return new GraphQLError(error.path("message").asString("GraphQL error"), path);
    }
}
