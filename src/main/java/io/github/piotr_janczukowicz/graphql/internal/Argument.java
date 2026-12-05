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
     * upload) is sent as it is. An enum constant is refused, because only its wire value is valid.
     *
     * @param name argument name, as in the schema
     * @param graphqlType GraphQL type of the argument
     * @param value the value, or {@code null} to omit the argument
     * @return the argument
     * @throws IllegalArgumentException when a collection has a {@code null} element, or the value, or an element of a
     *     collection, is an enum constant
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
     * @throws NullPointerException when {@code wire} gives {@code null}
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
                            .map(item -> wired(name, wire, (T) item))
                            .toList());
        }
        return new Argument(name, graphqlType, value == null ? null : wired(name, wire, (T) value));
    }

    private static <T> Object wired(final String name, final Function<T, ?> wire, final T value) {
        return requireNonNull(wire.apply(value), name + " value");
    }

    private static @Nullable Object wire(final String name, final @Nullable Object value) {
        if (value instanceof Collection<?> items) {
            return requireNoNullElements(items, name).stream()
                    .map(item -> single(name, item))
                    .toList();
        }
        return value == null ? null : single(name, value);
    }

    private static Object single(final String name, final Object value) {
        if (value instanceof Enum<?>) {
            throw new IllegalArgumentException(name + " is an enum constant, which has no wire form of its own: pass a "
                    + "wire function that gives its wire value");
        }
        return isSentAsText(value) ? value.toString() : value;
    }

    private static boolean isSentAsText(final Object value) {
        return value instanceof Instant
                || value instanceof LocalDate
                || value instanceof OffsetDateTime
                || value instanceof BigInteger;
    }
}
