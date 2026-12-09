package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.internal.WireValues;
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
     * Creates an argument and converts its value to the wire form, as
     * {@link io.github.piotr_janczukowicz.graphql.Variables} stores a value: the scalars are those that
     * {@link io.github.piotr_janczukowicz.http.uri.QueryParameters} lists, dates, times and big integers become text, a
     * collection is converted item by item, and any other value (a JSON value, a value union, an upload) is sent as it
     * is. An enum constant is refused, because only its wire value is valid.
     *
     * @param name argument name, as in the schema
     * @param graphqlType GraphQL type of the argument
     * @param value the value, or {@code null} to omit the argument
     * @return the argument
     * @throws IllegalArgumentException when a collection has a {@code null} item, or the value, or an item of a
     *     collection, is an enum constant, which needs a {@code toValue} function that gives its wire value
     */
    public static Argument of(final String name, final String graphqlType, final @Nullable Object value) {
        return new Argument(name, graphqlType, value == null ? null : WireValues.json(label(name), value));
    }

    /**
     * Creates an argument whose value, or each item of a collection value, is sent as {@code toValue} gives it, such as
     * an enum constant by its wire value.
     *
     * @param name argument name, as in the schema
     * @param graphqlType GraphQL type of the argument
     * @param value the value or a collection of values, or {@code null} to omit the argument
     * @param toValue gives the wire form of one value
     * @param <T> type of one value
     * @return the argument
     * @throws IllegalArgumentException when a collection has a {@code null} item, or {@code toValue} refuses a value
     * @throws NullPointerException when {@code toValue} is {@code null} or gives {@code null}
     */
    @SuppressWarnings("unchecked")
    public static <T> Argument of(
            final String name, final String graphqlType, final @Nullable Object value, final Function<T, ?> toValue) {
        requireNonNull(toValue, "toValue");
        if (value instanceof Collection<?> items) {
            return new Argument(name, graphqlType, WireValues.mappedItems(label(name), (Collection<T>) items, toValue));
        }
        return new Argument(
                name, graphqlType, value == null ? null : WireValues.mapped(label(name), (T) value, toValue));
    }

    private static String label(final String name) {
        return "argument " + name;
    }
}
