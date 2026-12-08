package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.http.client.internal.GraphQLErrors;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The parsed body of a GraphQL response: its {@code data} and its {@code errors}. */
final class GraphQLResponse {

    private final JsonNode root;

    private GraphQLResponse(final JsonNode root) {
        this.root = root;
    }

    /**
     * Reads a response body.
     *
     * @param body the JSON body
     * @return the response
     * @throws JsonDecodeException when the body is not valid JSON; the cause is the parse failure
     */
    static GraphQLResponse read(final byte[] body) {
        try {
            return new GraphQLResponse(JsonMapper.shared().readTree(requireNonNull(body, "body")));
        } catch (final JacksonException failure) {
            throw new JsonDecodeException("the response body is not valid JSON", failure);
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
        return GraphQLErrors.from(root);
    }

    /**
     * Returns the {@code data} object.
     *
     * @return the data
     * @throws JsonDecodeException when the response has no data
     */
    JsonNode requireData() {
        final JsonNode data = root.get("data");
        if (data == null || data.isNull()) {
            throw new JsonDecodeException("the response has no data");
        }
        return data;
    }
}
