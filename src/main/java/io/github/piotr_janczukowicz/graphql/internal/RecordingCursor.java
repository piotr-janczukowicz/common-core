package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.graphql.Connection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

final class RecordingCursor implements Cursor {

    private static final String FIELD_TYPENAME = "__typename";
    private static final String READS_NO_FIELD = "selection reads no field: ";

    private final FieldSelection position;

    RecordingCursor(final FieldSelection position) {
        this.position = position;
    }

    @Override
    public <T> T scalar(final String field, final LeafType<T> type, final Argument... arguments) {
        position.select(field, List.of(arguments));
        return type.placeholder();
    }

    @Override
    public <T> T requiredScalar(final String field, final LeafType<T> type, final Argument... arguments) {
        return scalar(field, type, arguments);
    }

    @Override
    public <R extends @Nullable Object> R object(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        final FieldSelection child = position.select(field, List.of(arguments));
        final R result = selection.apply(new RecordingCursor(child));
        if (child.isEmpty()) {
            throw new IllegalArgumentException(READS_NO_FIELD + child.path());
        }
        return result;
    }

    @Override
    public <R extends @Nullable Object> R requiredObject(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        return object(field, selection, arguments);
    }

    @Override
    public <R extends @Nullable Object> R branch(final String typeName, final Function<Cursor, R> selection) {
        position.select(FIELD_TYPENAME, List.of());
        final FieldSelection fragment = position.select(FieldSelection.fragmentName(typeName), List.of());
        final R result = selection.apply(new RecordingCursor(fragment));
        if (fragment.isEmpty()) {
            throw new IllegalArgumentException(READS_NO_FIELD + fragment.path());
        }
        return result;
    }

    @Override
    public <R extends @Nullable Object> List<R> list(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        return Collections.singletonList(object(field, selection, arguments));
    }

    @Override
    public <R extends @Nullable Object> List<R> requiredList(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        return list(field, selection, arguments);
    }

    @Override
    public <R extends @Nullable Object> List<List<R>> nestedList(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        return Collections.singletonList(list(field, selection, arguments));
    }

    @Override
    public <R extends @Nullable Object> List<List<R>> requiredNestedList(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        return nestedList(field, selection, arguments);
    }

    @Override
    public <T> List<T> scalarList(final String field, final LeafType<T> type, final Argument... arguments) {
        position.select(field, List.of(arguments));
        return Collections.singletonList(type.placeholder());
    }

    @Override
    public <T> List<T> requiredScalarList(final String field, final LeafType<T> type, final Argument... arguments) {
        return scalarList(field, type, arguments);
    }

    @Override
    public <R extends @Nullable Object> Connection<R> requiredPage(
            final String field, final Function<Cursor, R> itemSelection, final Argument... arguments) {
        return page(field, itemSelection, arguments);
    }

    @Override
    public <R extends @Nullable Object> Connection<R> page(
            final String field, final Function<Cursor, R> itemSelection, final Argument... arguments) {
        final FieldSelection connection = position.select(field, List.of(arguments));
        final FieldSelection nodes = connection.select("nodes", List.of());
        final R item = itemSelection.apply(new RecordingCursor(nodes));
        if (nodes.isEmpty()) {
            throw new IllegalArgumentException(READS_NO_FIELD + nodes.path());
        }
        final FieldSelection pageInfo = connection.select("pageInfo", List.of());
        pageInfo.select("hasNextPage", List.of());
        pageInfo.select("endCursor", List.of());
        return new Connection<>(Collections.singletonList(item), false, null);
    }
}
