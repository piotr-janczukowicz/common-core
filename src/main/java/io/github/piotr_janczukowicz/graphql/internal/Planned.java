package io.github.piotr_janczukowicz.graphql.internal;

import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * A planned operation, a query or a mutation: the document to send and the way to map the response into the caller's
 * type.
 *
 * @param <R> the caller's result type
 */
public final class Planned<R extends @Nullable Object> {

    private final Function<Cursor, R> replay;
    private final FieldSelection root;
    private final QueryDocument document;
    private final boolean query;

    Planned(
            final Function<Cursor, R> replay,
            final FieldSelection root,
            final QueryDocument document,
            final boolean query) {
        this.replay = replay;
        this.root = root;
        this.document = document;
        this.query = query;
    }

    /**
     * Returns the document to send.
     *
     * @return the query text and variables
     */
    public QueryDocument document() {
        return document;
    }

    /**
     * Runs the caller's lambda again, this time over the response.
     *
     * @param data the {@code data} object of the response
     * @return what the lambda builds from the response
     */
    public R map(final JsonNode data) {
        return replay.apply(new MappingCursor(data, root));
    }

    /**
     * Whether this operation is a query rather than a mutation.
     *
     * @return {@code true} for a query
     */
    boolean isQuery() {
        return query;
    }
}
