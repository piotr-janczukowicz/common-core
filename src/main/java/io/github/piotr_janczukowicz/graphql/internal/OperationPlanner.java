package io.github.piotr_janczukowicz.graphql.internal;

import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Turns a selection over a {@link Cursor} into a document by running it once with a recording cursor. The selection
 * must have no side effects and must not branch on a value it reads: {@link Planned#map} runs it a second time over the
 * response.
 */
public final class OperationPlanner {

    private OperationPlanner() {}

    /**
     * Plans a query.
     *
     * @param selection reads the fields it needs through the cursor and builds the result
     * @param <R extends @Nullable Object> the result type
     * @return the document and the mapping of the response
     * @throws IllegalArgumentException when the selection reads no field
     * @throws IllegalStateException when the same field is selected twice with different arguments
     */
    public static <R extends @Nullable Object> Planned<R> planQuery(final Function<Cursor, R> selection) {
        return planOperation("query", selection);
    }

    /**
     * Plans a mutation.
     *
     * @param selection reads the fields it needs through the cursor and builds the result
     * @param <R extends @Nullable Object> the result type
     * @return the document and the mapping of the response
     * @throws IllegalArgumentException when the selection reads no field
     * @throws IllegalStateException when the same field is selected twice with different arguments
     */
    public static <R extends @Nullable Object> Planned<R> planMutation(final Function<Cursor, R> selection) {
        return planOperation("mutation", selection);
    }

    @SuppressWarnings("ReturnValueIgnored") // Only the fields the selection reads are recorded.
    private static <R extends @Nullable Object> Planned<R> planOperation(
            final String operation, final Function<Cursor, R> selection) {
        final FieldSelection root = FieldSelection.root(operation);
        selection.apply(new RecordingCursor(root));
        if (root.isEmpty()) {
            throw new IllegalArgumentException("selection reads no field: " + root.path());
        }
        return new Planned<>(selection, root, QueryWriter.write(root));
    }
}
