package io.github.piotr_janczukowicz.util.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNoNullElements;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * The rules for the values that query parameters, path segments, and GraphQL variables and arguments send:
 *
 * <ul>
 *   <li>the scalars sent as they are are {@link CharSequence}, {@link Number}, {@link Boolean}, {@link Instant},
 *       {@link LocalDate} and {@link OffsetDateTime};
 *   <li>an enum constant is refused, because only its wire value, as a {@code toValue} function gives it, is valid;
 *   <li>a collection that holds {@code null} is refused;
 *   <li>a {@code toValue} function must not return {@code null}.
 * </ul>
 *
 * <p>Every message names the value by the label the caller gives, such as {@code query parameter state}.
 */
public final class WireValues {

    private static final String WIRE_VALUE_SUFFIX = " wire value";

    private WireValues() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * The text form of a scalar, for a query parameter or a path segment: its {@code toString()}.
     *
     * @param label names the value in a message
     * @param value the value
     * @return the text
     * @throws IllegalArgumentException if {@code value} is an enum constant or not one of the scalars
     */
    public static String text(final String label, final Object value) {
        if (!isScalar(requireNotEnum(label, value))) {
            throw new IllegalArgumentException(
                    label + " has unsupported type " + value.getClass().getName());
        }
        return value.toString();
    }

    /**
     * The JSON form of a GraphQL value: {@link Instant}, {@link LocalDate}, {@link OffsetDateTime} and
     * {@link BigInteger} become their text, a collection becomes an unmodifiable list of the forms of its items, and
     * any other value, such as text, a number, a value union, an upload or an input object, is kept as it is.
     *
     * @param label names the value in a message
     * @param value the value
     * @return the JSON form
     * @throws IllegalArgumentException if {@code value}, or an item of a collection, is an enum constant, or a
     *     collection holds {@code null}
     */
    public static Object json(final String label, final Object value) {
        if (value instanceof Collection<?> items) {
            return requireNoNullElements(items, label).stream()
                    .map(item -> jsonItem(label, item))
                    .toList();
        }
        return jsonItem(label, value);
    }

    /**
     * The wire value that {@code toValue} gives for {@code value}.
     *
     * @param label names the value in a message
     * @param value the value
     * @param toValue gives the wire value
     * @param <T> the value type
     * @return the wire value
     * @throws NullPointerException if {@code toValue} returns {@code null}
     */
    public static <T> Object mapped(final String label, final T value, final Function<? super T, ?> toValue) {
        return requireNonNull(toValue.apply(value), label + WIRE_VALUE_SUFFIX);
    }

    /**
     * The wire values that {@code toValue} gives for the items of {@code values}, in their order.
     *
     * @param label names the value in a message
     * @param values the items
     * @param toValue gives the wire value of an item
     * @param <T> the item type
     * @return an unmodifiable list of the wire values
     * @throws IllegalArgumentException if {@code values} holds {@code null}
     * @throws NullPointerException if {@code toValue} returns {@code null} for an item
     */
    public static <T> List<Object> mappedItems(
            final String label, final Collection<? extends T> values, final Function<? super T, ?> toValue) {
        return requireNoNullElements(values, label).stream()
                .<Object>map(item -> mapped(label, item, toValue))
                .toList();
    }

    private static Object jsonItem(final String label, final Object value) {
        return isSentAsText(requireNotEnum(label, value)) ? value.toString() : value;
    }

    private static Object requireNotEnum(final String label, final Object value) {
        if (value instanceof Enum<?>) {
            throw new IllegalArgumentException(label + " is an enum constant, which has no wire form of its own: pass "
                    + "its wire value, or a toValue function that gives it");
        }
        return value;
    }

    private static boolean isScalar(final Object value) {
        return value instanceof CharSequence
                || value instanceof Number
                || value instanceof Boolean
                || isDateOrTime(value);
    }

    private static boolean isSentAsText(final Object value) {
        return isDateOrTime(value) || value instanceof BigInteger;
    }

    private static boolean isDateOrTime(final Object value) {
        return value instanceof Instant || value instanceof LocalDate || value instanceof OffsetDateTime;
    }
}
