package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

final class MappingCursor implements Cursor {

    private static final String FIELD_PREFIX = "field ";
    private static final String FIELD_NODES = "nodes";

    private final JsonNode node;
    private final FieldSelection position;

    MappingCursor(final JsonNode node, final FieldSelection position) {
        this.node = node;
        this.position = position;
    }

    @Override
    public <T> @Nullable T scalar(final String field, final LeafType<T> type, final Argument... arguments) {
        requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return parse(field, value, type);
    }

    @Override
    public <T> T requiredScalar(final String field, final LeafType<T> type, final Argument... arguments) {
        final T value = scalar(field, type, arguments);
        if (value == null) {
            throw nullField(field);
        }
        return value;
    }

    @Override
    public <T> List<T> scalarList(final String field, final LeafType<T> type, final Argument... arguments) {
        requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return List.of();
        }
        return parseAll(field, value, type);
    }

    @Override
    public <T> List<T> requiredScalarList(final String field, final LeafType<T> type, final Argument... arguments) {
        requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw nullField(field);
        }
        return parseAll(field, value, type);
    }

    @Override
    public <R extends @Nullable Object> @Nullable R object(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return selection.apply(new MappingCursor(value, recorded));
    }

    @Override
    public <R extends @Nullable Object> R requiredObject(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw nullField(field);
        }
        return selection.apply(new MappingCursor(value, recorded));
    }

    @Override
    public <R extends @Nullable Object> @Nullable R branch(final String typeName, final Function<Cursor, R> selection) {
        final FieldSelection fragment = requireRecorded(FieldSelection.fragmentName(typeName));
        if (!typeName.equals(node.path("__typename").asString(""))) {
            return null;
        }
        return selection.apply(new MappingCursor(node, fragment));
    }

    @Override
    public <R extends @Nullable Object> List<R> list(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return List.of();
        }
        if (!value.isArray()) {
            throw notAList(field);
        }
        return value.valueStream()
                .filter(element -> !element.isNull())
                .map(element -> selection.apply(new MappingCursor(element, recorded)))
                .toList();
    }

    @Override
    public <R extends @Nullable Object> List<R> requiredList(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw nullField(field);
        }
        return list(field, selection, arguments);
    }

    @Override
    public <R extends @Nullable Object> List<List<R>> nestedList(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return List.of();
        }
        if (!value.isArray() || value.valueStream().anyMatch(inner -> !inner.isNull() && !inner.isArray())) {
            throw notAList(field);
        }
        return value.valueStream()
                .filter(inner -> !inner.isNull())
                .map(inner -> inner.valueStream()
                        .filter(element -> !element.isNull())
                        .map(element -> selection.apply(new MappingCursor(element, recorded)))
                        .toList())
                .toList();
    }

    @Override
    public <R extends @Nullable Object> List<List<R>> requiredNestedList(
            final String field, final Function<Cursor, R> selection, final Argument... arguments) {
        requireRecorded(field);
        final JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw nullField(field);
        }
        return nestedList(field, selection, arguments);
    }

    @Override
    public <R extends @Nullable Object> Connection<R> page(
            final String field, final Function<Cursor, R> itemSelection, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode connection = node.get(field);
        if (connection == null || connection.isNull()) {
            return new Connection<>(List.of(), false, null);
        }
        return PageReader.read(connection, recorded, cursor -> cursor.list(FIELD_NODES, itemSelection));
    }

    @Override
    public <R extends @Nullable Object> Connection<R> requiredPage(
            final String field, final Function<Cursor, R> itemSelection, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode connection = node.get(field);
        if (connection == null || connection.isNull()) {
            throw nullField(field);
        }
        return PageReader.read(connection, recorded, cursor -> cursor.list(FIELD_NODES, itemSelection));
    }

    @Override
    public <T> Connection<T> scalarPage(final String field, final LeafType<T> type, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode connection = node.get(field);
        if (connection == null || connection.isNull()) {
            return new Connection<>(List.of(), false, null);
        }
        return PageReader.read(connection, recorded, cursor -> cursor.scalarList(FIELD_NODES, type));
    }

    @Override
    public <T> Connection<T> requiredScalarPage(
            final String field, final LeafType<T> type, final Argument... arguments) {
        final FieldSelection recorded = requireRecorded(field);
        final JsonNode connection = node.get(field);
        if (connection == null || connection.isNull()) {
            throw nullField(field);
        }
        return PageReader.read(connection, recorded, cursor -> cursor.scalarList(FIELD_NODES, type));
    }

    private <T> List<T> parseAll(final String field, final JsonNode value, final LeafType<T> type) {
        if (!value.isArray()) {
            throw notAList(field);
        }
        return value.valueStream()
                .filter(element -> !element.isNull())
                .map(element -> parse(field, element, type))
                .toList();
    }

    private <T> T parse(final String field, final JsonNode value, final LeafType<T> type) {
        try {
            return type.read(value);
        } catch (final IllegalArgumentException failure) {
            throw new JsonDecodeException(
                    FIELD_PREFIX + position.path() + "." + field + " has an " + failure.getMessage(), failure);
        }
    }

    private JsonDecodeException notAList(final String field) {
        return new JsonDecodeException(FIELD_PREFIX + position.path() + "." + field + " is not a list in the response");
    }

    private JsonDecodeException nullField(final String field) {
        return new JsonDecodeException("non-null field " + position.path() + "." + field + " is null in the response");
    }

    private FieldSelection requireRecorded(final String field) {
        final FieldSelection recorded = position.child(field);
        if (recorded == null) {
            throw new IllegalStateException(FIELD_PREFIX + position.path() + "." + field
                    + " was not requested by the recording pass: the lambda must not branch on values it reads");
        }
        return recorded;
    }
}
