package io.github.piotr_janczukowicz.graphql;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.json.OptionalNull;
import io.github.piotr_janczukowicz.util.MapUtils;
import io.github.piotr_janczukowicz.util.internal.WireValues;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * Builds the variables of a GraphQL request, or the fields of one input object, in the order they are added. Unlike
 * query parameters, the values keep their JSON types: numbers, booleans, lists and nested input objects stay what they
 * are, so the JSON mapper that sends them writes them as such. The rules:
 *
 * <ul>
 *   <li>a value that is {@code null} is left out;
 *   <li>JSON {@code null} is written only for {@link OptionalNull#ofNull()}, through {@code clearable};
 *   <li>the scalars are those that {@link io.github.piotr_janczukowicz.http.uri.QueryParameters} lists: an
 *       {@link java.time.Instant}, a {@link java.time.LocalDate}, an {@link java.time.OffsetDateTime} and a
 *       {@link java.math.BigInteger} are stored as their text, the others as they are;
 *   <li>an enum constant is refused unless a {@code toValue} function gives its wire value;
 *   <li>{@code value(name, value)} stores a collection as an unmodifiable list of its items, each stored as a value is,
 *       and {@code values} stores an unmodifiable list of the mapped items; an empty one is kept, and one that holds
 *       {@code null} is refused;
 *   <li>other values, such as a value union, an upload or a list of lists, and what a {@code toValue} function returns,
 *       are stored as they are;
 *   <li>a {@code toValue} function must not return {@code null};
 *   <li>a name that was already added is refused; a value left out does not count as added.
 * </ul>
 *
 * <p>An input object is added through {@code value} or {@code values} with a {@code toValue} function that gives its
 * fields, such as {@code value("input", input, CreateInput::toVariable)}.
 *
 * <p>The builder is not thread-safe. The built map is unmodifiable.
 */
public final class Variables {

    private static final String NAME = "name";
    private static final String TO_VALUE = "toValue";
    private static final String LABEL = "variable ";

    private final Map<String, @Nullable Object> entries = new LinkedHashMap<>();
    private final Set<String> names = new HashSet<>();

    private Variables() {}

    /**
     * Starts an empty set of variables.
     *
     * @return the builder
     */
    public static Variables builder() {
        return new Variables();
    }

    /**
     * Adds a value: a scalar, a value union, an upload, or a collection of them. A date or time and a big integer are
     * stored as their text, and a collection as an unmodifiable list.
     *
     * @param name the variable name
     * @param value the value, or {@code null} to leave it out
     * @return this builder
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws IllegalArgumentException if {@code name} was given before, even with a value left out, {@code value} is a
     *     collection that holds {@code null}, or {@code value}, or an item of a collection, is an enum constant, which
     *     needs a {@code toValue} function that gives its wire value
     */
    public Variables value(final String name, final @Nullable Object value) {
        claim(name);
        if (value != null) {
            put(name, WireValues.json(label(name), value));
        }
        return this;
    }

    /**
     * Adds a value in its wire form, such as an enum by its wire value or a date as text.
     *
     * @param name the variable name
     * @param value the value, or {@code null} to leave it out
     * @param toValue gives the wire form of the value
     * @param <T> the value type
     * @return this builder
     * @throws NullPointerException if {@code name} or {@code toValue} is {@code null}, or {@code toValue} returns
     *     {@code null}
     * @throws IllegalArgumentException if {@code name} was given before, even with a value left out
     */
    public <T> Variables value(final String name, final @Nullable T value, final Function<? super T, ?> toValue) {
        claim(name);
        requireNonNull(toValue, TO_VALUE);
        if (value != null) {
            put(name, WireValues.mapped(label(name), value, toValue));
        }
        return this;
    }

    /**
     * Adds a list, each item in its wire form, such as enums by their wire values.
     *
     * @param name the variable name
     * @param values the items, or {@code null} to leave the list out
     * @param toValue gives the wire form of an item
     * @param <T> the item type
     * @return this builder
     * @throws NullPointerException if {@code name} or {@code toValue} is {@code null}, or {@code toValue} returns
     *     {@code null}
     * @throws IllegalArgumentException if {@code name} was given before, even with a value left out, or {@code values}
     *     holds {@code null}
     */
    public <T> Variables values(
            final String name, final @Nullable List<T> values, final Function<? super T, ?> toValue) {
        claim(name);
        requireNonNull(toValue, TO_VALUE);
        if (values != null) {
            put(name, WireValues.mappedItems(label(name), values, toValue));
        }
        return this;
    }

    /**
     * Adds a value that can be cleared: JSON {@code null} for {@link OptionalNull#ofNull()}, else the wrapped value
     * stored as {@link #value(String, Object)} stores one.
     *
     * @param name the variable name
     * @param value the wrapper, or {@code null} to leave it out
     * @return this builder
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws IllegalArgumentException if {@code name} was given before, even with a value left out, the wrapped value
     *     is a collection that holds {@code null}, or the wrapped value, or an item of a collection, is an enum
     *     constant, which needs a {@code toValue} function that gives its wire value
     */
    public Variables clearable(final String name, final @Nullable OptionalNull<?> value) {
        claim(name);
        if (value != null) {
            final Object wrapped = value.value();
            put(name, wrapped == null ? null : WireValues.json(label(name), wrapped));
        }
        return this;
    }

    /**
     * Adds a value that can be cleared: JSON {@code null} for {@link OptionalNull#ofNull()}, else the wrapped value in
     * its wire form.
     *
     * @param name the variable name
     * @param value the wrapper, or {@code null} to leave it out
     * @param toValue gives the wire form of the wrapped value
     * @param <T> the value type
     * @return this builder
     * @throws NullPointerException if {@code name} or {@code toValue} is {@code null}, or {@code toValue} returns
     *     {@code null}
     * @throws IllegalArgumentException if {@code name} was given before, even with a value left out
     */
    public <T> Variables clearable(
            final String name, final @Nullable OptionalNull<T> value, final Function<? super T, ?> toValue) {
        claim(name);
        requireNonNull(toValue, TO_VALUE);
        if (value != null) {
            final T wrapped = value.value();
            put(name, wrapped == null ? null : WireValues.mapped(label(name), wrapped, toValue));
        }
        return this;
    }

    /**
     * The variables, in the order they were added.
     *
     * @return an unmodifiable map; a value is {@code null} only where {@code clearable} wrote JSON {@code null}
     */
    public Map<String, @Nullable Object> build() {
        return MapUtils.copyOfWithNullValues(entries, "entries");
    }

    private void claim(final String name) {
        requireNonNull(name, NAME);
        if (!names.add(name)) {
            throw new IllegalArgumentException("Variable '" + name + "' was already added");
        }
    }

    private void put(final String name, final @Nullable Object value) {
        entries.put(name, value);
    }

    private static String label(final String name) {
        return LABEL + name;
    }
}
