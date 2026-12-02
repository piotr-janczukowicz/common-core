package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNoNullElements;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * One argument of a field in a GraphQL query. A {@code null} value means the argument is left out of the query.
 *
 * @param name argument name, as in the schema
 * @param graphqlType GraphQL type of the argument, such as {@code String!}
 * @param value the value sent as a query variable in its wire form, or {@code null} to omit the argument
 */
public record Argument(
        String name, String graphqlType, @Nullable Object value) {

    public Argument {
        requireNonNull(name, "name");
        requireNonNull(graphqlType, "graphqlType");
    }

    /**
     * Creates an argument and converts its value to the wire form: dates, times and big integers become text, a
     * collection is converted element by element, and any other value (text, a number, a JSON value, a value union, an
     * upload) is sent as it is.
     *
     * @param name argument name, as in the schema
     * @param graphqlType GraphQL type of the argument
     * @param value the value, or {@code null} to omit the argument
     * @return the argument
     * @throws IllegalArgumentException when a collection has a {@code null} element
     */
    public static Argument of(final String name, final String graphqlType, final @Nullable Object value) {
        return new Argument(name, graphqlType, wire(name, value));
    }

    /**
     * Creates an argument whose value, or each element of a collection value, is sent as {@code wire} gives it, such as
     * an enum constant by its wire value.
     *
     * @param name argument name, as in the schema
     * @param graphqlType GraphQL type of the argument
     * @param value the value or a collection of values, or {@code null} to omit the argument
     * @param wire gives the wire form of one value
     * @param <T> type of one value
     * @return the argument
     * @throws IllegalArgumentException when a collection has a {@code null} element, or {@code wire} refuses a value
     */
    @SuppressWarnings("unchecked")
    public static <T> Argument of(
            final String name, final String graphqlType, final @Nullable Object value, final Function<T, ?> wire) {
        requireNonNull(wire, "wire");
        if (value instanceof Collection<?> items) {
            return new Argument(
                    name,
                    graphqlType,
                    requireNoNullElements(items, name).stream()
                            .map(item -> (Object) wire.apply((T) item))
                            .toList());
        }
        return new Argument(name, graphqlType, value == null ? null : wire.apply((T) value));
    }

    private static @Nullable Object wire(final String name, final @Nullable Object value) {
        if (value instanceof Collection<?> items) {
            return requireNoNullElements(items, name).stream()
                    .map(Argument::single)
                    .toList();
        }
        return value == null ? null : single(value);
    }

    private static Object single(final Object value) {
        return isSentAsText(value) ? value.toString() : value;
    }

    private static boolean isSentAsText(final Object value) {
        return value instanceof Instant
                || value instanceof LocalDate
                || value instanceof OffsetDateTime
                || value instanceof BigInteger;
    }
}
