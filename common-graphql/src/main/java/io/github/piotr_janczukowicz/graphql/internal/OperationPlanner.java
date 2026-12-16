package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Turns a selection over the root selector of a schema into a document by running it once with a recording cursor. The
 * selection must have no side effects and must not branch on a value it reads: {@link Planned#map} runs it a second
 * time over the response.
 *
 * @param <Q> the root selector of queries
 * @param <M> the root selector of mutations
 */
public final class OperationPlanner<Q, M> {

    private final Function<Cursor, Q> query;
    private final Function<Cursor, M> mutation;

    private OperationPlanner(final Function<Cursor, Q> query, final Function<Cursor, M> mutation) {
        this.query = query;
        this.mutation = mutation;
    }

    /**
     * Creates a planner over the root selectors of a schema.
     *
     * @param query builds the query root selector over a cursor
     * @param mutation builds the mutation root selector over a cursor
     * @param <Q> the root selector of queries
     * @param <M> the root selector of mutations
     * @return the planner
     */
    public static <Q, M> OperationPlanner<Q, M> of(
            final Function<Cursor, Q> query, final Function<Cursor, M> mutation) {
        return new OperationPlanner<>(requireNonNull(query, "query"), requireNonNull(mutation, "mutation"));
    }

    /**
     * Plans a query.
     *
     * @param selection reads the fields it needs from the root selector and builds the result
     * @param <R> the result type
     * @return the document and the mapping of the response
     * @throws IllegalArgumentException when the selection reads no field
     * @throws IllegalStateException when the same field is selected twice with different arguments
     */
    public <R extends @Nullable Object> Planned<R> planQuery(final Function<Q, R> selection) {
        return plan(true, cursor -> selection.apply(query.apply(cursor)));
    }

    /**
     * Plans a mutation.
     *
     * @param selection reads the fields it needs from the root selector and builds the result
     * @param <R> the result type
     * @return the document and the mapping of the response
     * @throws IllegalArgumentException when the selection reads no field
     * @throws IllegalStateException when the same field is selected twice with different arguments
     */
    public <R extends @Nullable Object> Planned<R> planMutation(final Function<M, R> selection) {
        return plan(false, cursor -> selection.apply(mutation.apply(cursor)));
    }

    @SuppressWarnings("ReturnValueIgnored") // Only the fields the selection reads are recorded.
    private static <R extends @Nullable Object> Planned<R> plan(
            final boolean query, final Function<Cursor, R> selection) {
        final FieldSelection root = FieldSelection.root(query ? "query" : "mutation");
        selection.apply(new RecordingCursor(root));
        if (root.isEmpty()) {
            throw new IllegalArgumentException("selection reads no field: " + root.path());
        }
        return new Planned<>(selection, root, QueryWriter.write(root), query);
    }
}
