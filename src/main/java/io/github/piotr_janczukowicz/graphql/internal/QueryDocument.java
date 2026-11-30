package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.MapUtils;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A GraphQL operation ready to send.
 *
 * @param text the query text, with every argument value as a variable
 * @param variables the variable values by name, in the order of the query
 */
public record QueryDocument(String text, Map<String, Object> variables) {

    public QueryDocument {
        variables = requireNonNull(MapUtils.copyWithNullValues(variables), "variables");
    }

    /**
     * Returns the JSON body of a request that sends this document.
     *
     * @return the {@code query} text and the {@code variables}, in that order
     */
    public Map<String, Object> requestBody() {
        final Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", text);
        body.put("variables", variables);
        return Collections.unmodifiableMap(body);
    }
}
