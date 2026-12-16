package io.github.piotr_janczukowicz.util;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNoNullElements;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Copies of lists. */
public final class ListUtils {

    private ListUtils() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Copies a required list into an unmodifiable list.
     *
     * @param values the list to copy
     * @param name name of {@code values}, used in the exception message
     * @param <T> element type
     * @return an unmodifiable copy of {@code values}
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws IllegalArgumentException if {@code values} has a {@code null} element
     */
    public static <T> List<T> copyOf(final List<T> values, final String name) {
        return List.copyOf(requireNoNullElements(values, name));
    }

    /**
     * Copies {@code values} into an unmodifiable list, and keeps an absent list absent.
     *
     * <p>Use it where {@code null} means "not given" and an empty list means "given, and empty", such as an optional
     * argument of a request.
     *
     * @param values the list to copy, or {@code null}
     * @param <T> element type
     * @return an unmodifiable copy of {@code values}, or {@code null} if {@code values} is {@code null}
     * @throws NullPointerException if {@code values} has a {@code null} element
     */
    @SuppressWarnings("PMD.ReturnEmptyCollectionRatherThanNull")
    public static <T> @Nullable List<T> copy(@Nullable final List<T> values) {
        if (values == null) {
            return null;
        }
        return List.copyOf(values);
    }

    /**
     * Copies {@code values} into an unmodifiable list at every depth, as a free-form JSON array is held.
     *
     * <p>The copy keeps the order and {@code null} elements. Every element that is a {@link java.util.Map} or a
     * {@link List} is replaced, at any depth, by an unmodifiable copy made the same way: maps keep their order and
     * {@code null} keys and values, lists keep their order and {@code null} elements. Other elements are kept as they
     * are. The copy shares no map or list with {@code values}, so later changes to {@code values} or to the maps and
     * lists nested in it do not reach the copy.
     *
     * <p>Because nested maps and lists come back as plain {@link java.util.Map} and {@link List} copies, declare
     * {@code T} as {@code Object}, {@code Map} or {@code List}, never as a concrete class such as {@code ArrayList}.
     *
     * @param values the list to copy, or {@code null}
     * @param <T> element type, which may be nullable
     * @return an unmodifiable deep copy of {@code values}, or {@code null} if {@code values} is {@code null}
     */
    @SuppressWarnings("PMD.ReturnEmptyCollectionRatherThanNull")
    public static <T extends @Nullable Object> @Nullable List<T> deepCopy(@Nullable final List<T> values) {
        if (values == null) {
            return null;
        }
        return deepCopyOf(values);
    }

    /**
     * Copies {@code values} into an unmodifiable list, and turns an absent list into an empty one.
     *
     * @param values the list to copy, or {@code null}
     * @param <T> element type
     * @return an unmodifiable copy of {@code values}, or an empty list if {@code values} is {@code null}
     * @throws NullPointerException if {@code values} has a {@code null} element
     */
    public static <T> List<T> copyOrEmpty(@Nullable final List<T> values) {
        if (values == null) {
            return List.of();
        }
        return List.copyOf(values);
    }

    /**
     * Turns an absent list into an empty one, without copying a present one.
     *
     * @param values the list, or {@code null}
     * @param <T> element type
     * @return {@code values} itself, or an empty list if {@code values} is {@code null}
     */
    public static <T> List<T> orEmpty(@Nullable final List<T> values) {
        if (values == null) {
            return List.of();
        }
        return values;
    }

    /** Returns an unmodifiable deep copy of {@code values}, as {@link #deepCopy} describes. */
    static <T extends @Nullable Object> List<T> deepCopyOf(final List<T> values) {
        final List<T> copy = new ArrayList<>(values.size());
        for (final T value : values) {
            copy.add(MapUtils.deepCopyValue(value));
        }
        return Collections.unmodifiableList(copy);
    }
}
