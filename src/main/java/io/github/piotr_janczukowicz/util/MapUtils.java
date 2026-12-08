package io.github.piotr_janczukowicz.util;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNoNullValues;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Copies of maps. */
public final class MapUtils {

    private MapUtils() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Copies a required map into an unmodifiable map.
     *
     * @param values the map to copy
     * @param name name of {@code values}, used in the exception message
     * @param <K> key type
     * @param <V> value type
     * @return an unmodifiable copy of {@code values}
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws IllegalArgumentException if {@code values} has a {@code null} key or value
     */
    public static <K, V> Map<K, V> copyOf(final Map<K, V> values, final String name) {
        for (final K key : requireNoNullValues(values, name).keySet()) {
            if (key == null) {
                throw new IllegalArgumentException(name + " must not contain null keys");
            }
        }
        return Map.copyOf(values);
    }

    /**
     * Copies a required map into an unmodifiable map that keeps the iteration order and accepts {@code null} keys and
     * values, as {@link #copyWithNullValues(Map)} does.
     *
     * @param values the map to copy
     * @param name name of {@code values}, used in the exception message
     * @param <K> key type, which may be nullable
     * @param <V> value type, which may be nullable
     * @return an unmodifiable copy of {@code values} in its iteration order
     * @throws NullPointerException if {@code values} is {@code null}
     */
    public static <K extends @Nullable Object, V extends @Nullable Object> Map<K, V> copyOfWithNullValues(
            final Map<K, V> values, final String name) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(requireNonNull(values, name)));
    }

    /**
     * Copies a required map into an unmodifiable map at every depth, as {@link #deepCopy(Map)} does.
     *
     * @param values the map to copy
     * @param name name of {@code values}, used in the exception message
     * @param <K> key type, which may be nullable
     * @param <V> value type, which may be nullable
     * @return an unmodifiable deep copy of {@code values} in its iteration order
     * @throws NullPointerException if {@code values} is {@code null}
     */
    public static <K extends @Nullable Object, V extends @Nullable Object> Map<K, V> deepCopyOf(
            final Map<K, V> values, final String name) {
        return deepCopyEntries(requireNonNull(values, name));
    }

    /**
     * Copies {@code values} into an unmodifiable map that keeps the iteration order and accepts {@code null} keys and
     * values, as a decoded JSON object does ({@link Map#copyOf} refuses both and loses the order). An absent map stays
     * absent.
     *
     * @param values the map to copy, or {@code null}
     * @param <K> key type, which may be nullable
     * @param <V> value type, which may be nullable
     * @return an unmodifiable copy of {@code values} in its iteration order, or {@code null} if {@code values} is
     *     {@code null}
     */
    @SuppressWarnings("PMD.ReturnEmptyCollectionRatherThanNull")
    public static <K extends @Nullable Object, V extends @Nullable Object> @Nullable Map<K, V> copyWithNullValues(
            @Nullable final Map<K, V> values) {
        if (values == null) {
            return null;
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    /**
     * Copies {@code values} into an unmodifiable map at every depth, as a free-form JSON object is held.
     *
     * <p>The copy keeps the iteration order and accepts {@code null} keys and values. Every value that is a {@link Map}
     * or a {@link List} is replaced, at any depth, by an unmodifiable copy made the same way: maps keep their order and
     * {@code null} keys and values, lists keep their order and {@code null} elements. Other values, and every key, are
     * kept as they are. The copy shares no map or list with {@code values}, so later changes to {@code values} or to
     * the maps and lists nested in it do not reach the copy.
     *
     * <p>Because nested maps and lists come back as plain {@link Map} and {@link List} copies, declare {@code V} as
     * {@code Object}, {@code Map} or {@code List}, never as a concrete class such as {@code ArrayList}.
     *
     * @param values the map to copy, or {@code null}
     * @param <K> key type, which may be nullable
     * @param <V> value type, which may be nullable
     * @return an unmodifiable deep copy of {@code values} in its iteration order, or {@code null} if {@code values} is
     *     {@code null}
     */
    @SuppressWarnings("PMD.ReturnEmptyCollectionRatherThanNull")
    public static <K extends @Nullable Object, V extends @Nullable Object> @Nullable Map<K, V> deepCopy(
            @Nullable final Map<K, V> values) {
        if (values == null) {
            return null;
        }
        return deepCopyEntries(values);
    }

    /**
     * Copies {@code values} into an unmodifiable map, and keeps an absent map absent.
     *
     * @param values the map to copy, or {@code null}
     * @param <K> key type
     * @param <V> value type
     * @return an unmodifiable copy of {@code values}, or {@code null} if {@code values} is {@code null}
     * @throws NullPointerException if {@code values} has a {@code null} key or value
     */
    @SuppressWarnings("PMD.ReturnEmptyCollectionRatherThanNull")
    public static <K, V> @Nullable Map<K, V> copy(@Nullable final Map<K, V> values) {
        if (values == null) {
            return null;
        }
        return Map.copyOf(values);
    }

    /**
     * Copies {@code values} into an unmodifiable map, and turns an absent map into an empty one.
     *
     * @param values the map to copy, or {@code null}
     * @param <K> key type
     * @param <V> value type
     * @return an unmodifiable copy of {@code values}, or an empty map if {@code values} is {@code null}
     * @throws NullPointerException if {@code values} has a {@code null} key or value
     */
    public static <K, V> Map<K, V> copyOrEmpty(@Nullable final Map<K, V> values) {
        if (values == null) {
            return Map.of();
        }
        return Map.copyOf(values);
    }

    /**
     * Turns an absent map into an empty one, without copying a present one.
     *
     * @param values the map, or {@code null}
     * @param <K> key type
     * @param <V> value type, which may be nullable
     * @return {@code values} itself, or an empty map if {@code values} is {@code null}
     */
    public static <K, V extends @Nullable Object> Map<K, V> orEmpty(@Nullable final Map<K, V> values) {
        if (values == null) {
            return Map.of();
        }
        return values;
    }

    /**
     * Returns an unmodifiable deep copy of {@code value} when it is a {@link Map} or a {@link List}, and {@code value}
     * itself otherwise.
     */
    @SuppressWarnings("unchecked")
    static <T extends @Nullable Object> T deepCopyValue(final T value) {
        return switch (value) {
            case Map<?, ?> map -> (T) deepCopyEntries(map);
            case List<?> list -> (T) ListUtils.deepCopyOf(list);
            case null, default -> value;
        };
    }

    /** Returns an unmodifiable deep copy of {@code values}, as {@link #deepCopy} describes. */
    private static <K extends @Nullable Object, V extends @Nullable Object> Map<K, V> deepCopyEntries(
            final Map<K, V> values) {
        final Map<K, V> copy = new LinkedHashMap<>();
        for (final Map.Entry<K, V> entry : values.entrySet()) {
            copy.put(entry.getKey(), deepCopyValue(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }
}
