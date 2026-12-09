package io.github.piotr_janczukowicz.util;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Argument validation helpers.
 *
 * <p>Fail-fast checks for method arguments and configuration. Each {@code require*} method either returns the checked
 * value (so the result can be assigned) or throws; the exceptions are the {@code requireExactlyOne},
 * {@code requireAtMostOne}, {@code requireAtLeastOne} and {@code requireBothOrNeither} group checks, which return
 * nothing. {@code fieldName} names the checked value; the exception text is built from it, for example {@code "timeout
 * must be positive"}. {@code null} is rejected with {@link NullPointerException}, except by the limit checks (length,
 * pattern, size, numeric bounds, uniqueness, whole seconds and milliseconds) and {@code rejectBlank} and
 * {@code rejectEmpty}, which let {@code null} pass and return it; other violations use
 * {@link IllegalArgumentException}. Numeric bounds are inclusive unless a method says otherwise.
 */
@SuppressWarnings({"PMD.ExcessivePublicCount", "PMD.CyclomaticComplexity"})
public final class ValidationUtils {

    private static final int ONE_PRESENT = 1;
    private static final String MINIMUM = "minimum";
    private static final String MAXIMUM = "maximum";
    private static final String ELEMENTS = " elements";
    private static final String ENTRIES = " entries";
    private static final int NANOS_PER_MILLI = 1_000_000;
    private static final String MUST_BE_WHOLE = "must be a whole number of ";
    private static final String MUST_BE_AT_LEAST = "must be at least ";
    private static final String MUST_BE_AT_MOST = "must be at most ";
    private static final String MUST_BE_POSITIVE = "must be positive";
    private static final String MUST_NOT_BE_EMPTY = "must not be empty";
    private static final String CURRENT_SEGMENT = ".";
    private static final String PARENT_SEGMENT = "..";

    private ValidationUtils() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Requires {@code value} to be non-null.
     *
     * @param value value to check
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> value type
     * @return {@code value}
     * @throws NullPointerException if {@code value} is {@code null}
     */
    public static <T> T requireNonNull(@Nullable final T value, final String fieldName) {
        return Objects.requireNonNull(value, () -> fieldName + " must not be null");
    }

    /**
     * Requires {@code value} to be non-null and not blank.
     *
     * <p>Blank follows {@link String#isBlank()}: empty or only Unicode whitespace. Surrounding whitespace is not
     * stripped; a value that contains non-whitespace still passes even if it also has spaces.
     *
     * @param value value to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws NullPointerException if {@code value} is {@code null}
     * @throws IllegalArgumentException if {@code value} is blank
     */
    public static String requireNotBlank(@Nullable final String value, final String fieldName) {
        final String nonNull = requireNonNull(value, fieldName);
        if (nonNull.isBlank()) {
            throw invalid(fieldName, "must not be blank");
        }
        return nonNull;
    }

    /**
     * Requires {@code value} not to be blank.
     *
     * <p>{@code null} passes and is returned unchanged; only a blank value (see {@link String#isBlank()}) throws. Use
     * {@link #requireNotBlank(String, String)} to refuse {@code null} as well.
     *
     * @param value value to check, or {@code null}
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is blank
     */
    public static @Nullable String rejectBlank(@Nullable final String value, final String fieldName) {
        if (value != null) {
            requireNotBlank(value, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code duration} to be strictly positive.
     *
     * @param duration duration to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code duration}
     * @throws NullPointerException if {@code duration} is {@code null}
     * @throws IllegalArgumentException if {@code duration} is negative or zero
     */
    public static Duration requirePositive(final Duration duration, final String fieldName) {
        requireNonNull(duration, fieldName);

        if (!duration.isPositive()) {
            throw invalid(fieldName, MUST_BE_POSITIVE);
        }
        return duration;
    }

    /**
     * Requires {@code value} to be strictly positive.
     *
     * @param value value to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is zero or negative
     */
    public static int requirePositive(final int value, final String fieldName) {
        if (value <= 0) {
            throw invalid(fieldName, MUST_BE_POSITIVE);
        }
        return value;
    }

    /**
     * Requires {@code value} to be strictly positive.
     *
     * @param value value to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is zero or negative
     */
    public static long requirePositive(final long value, final String fieldName) {
        if (value <= 0) {
            throw invalid(fieldName, MUST_BE_POSITIVE);
        }
        return value;
    }

    /**
     * Requires {@code duration} to be zero or positive.
     *
     * @param duration duration to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code duration}
     * @throws NullPointerException if {@code duration} is {@code null}
     * @throws IllegalArgumentException if {@code duration} is negative
     */
    public static Duration requireNonNegative(final Duration duration, final String fieldName) {
        requireNonNull(duration, fieldName);

        if (duration.isNegative()) {
            throw invalid(fieldName, "must not be negative");
        }
        return duration;
    }

    /**
     * Requires {@code value} to be at least {@code minimum}.
     *
     * @param value value to check
     * @param minimum inclusive lower bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is below {@code minimum}
     */
    public static int requireAtLeast(final int value, final int minimum, final String fieldName) {
        if (value < minimum) {
            throw invalid(fieldName, MUST_BE_AT_LEAST + minimum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at least {@code minimum}.
     *
     * @param value value to check
     * @param minimum inclusive lower bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is below {@code minimum}
     */
    public static long requireAtLeast(final long value, final long minimum, final String fieldName) {
        if (value < minimum) {
            throw invalid(fieldName, MUST_BE_AT_LEAST + minimum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be finite and at least {@code minimum}.
     *
     * <p>The lower bound is inclusive. {@link Double#NaN}, infinities, and values below {@code minimum} fail. Finite is
     * checked before the bound so a NaN does not compare as in-range.
     *
     * @param value value to check
     * @param minimum inclusive lower bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code minimum} is NaN, or {@code value} is non-finite or below
     *     {@code minimum}
     */
    public static double requireAtLeast(final double value, final double minimum, final String fieldName) {
        requireNotNaN(minimum, MINIMUM, fieldName);

        if (!Double.isFinite(value) || value < minimum) {
            throw invalid(fieldName, "must be finite and at least " + minimum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at least {@code minimum}.
     *
     * @param value duration to check
     * @param minimum inclusive lower bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws NullPointerException if {@code value} or {@code minimum} is {@code null}
     * @throws IllegalArgumentException if {@code value} is below {@code minimum}
     */
    public static Duration requireAtLeast(final Duration value, final Duration minimum, final String fieldName) {
        requireNonNull(value, fieldName);
        requireNonNull(minimum, MINIMUM);

        if (value.compareTo(minimum) < 0) {
            throw invalid(fieldName, MUST_BE_AT_LEAST + minimum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at least {@code minimum} when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param minimum inclusive lower bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is below {@code minimum}
     */
    public static @Nullable Integer requireAtLeast(
            @Nullable final Integer value, final int minimum, final String fieldName) {
        if (value != null) {
            requireAtLeast(value.intValue(), minimum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at least {@code minimum} when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param minimum inclusive lower bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is below {@code minimum}
     */
    public static @Nullable Long requireAtLeast(
            @Nullable final Long value, final long minimum, final String fieldName) {
        if (value != null) {
            requireAtLeast(value.longValue(), minimum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be finite and at least {@code minimum} when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param minimum inclusive lower bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is non-finite or below {@code minimum}
     */
    public static @Nullable Double requireAtLeast(
            @Nullable final Double value, final double minimum, final String fieldName) {
        if (value != null) {
            requireAtLeast(value.doubleValue(), minimum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at most {@code maximum}.
     *
     * @param value value to check
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is above {@code maximum}
     */
    public static int requireAtMost(final int value, final int maximum, final String fieldName) {
        if (value > maximum) {
            throw invalid(fieldName, MUST_BE_AT_MOST + maximum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at most {@code maximum}.
     *
     * @param value value to check
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is above {@code maximum}
     */
    public static long requireAtMost(final long value, final long maximum, final String fieldName) {
        if (value > maximum) {
            throw invalid(fieldName, MUST_BE_AT_MOST + maximum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be finite and at most {@code maximum}.
     *
     * @param value value to check
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code maximum} is NaN, or {@code value} is non-finite or above
     *     {@code maximum}
     */
    public static double requireAtMost(final double value, final double maximum, final String fieldName) {
        requireNotNaN(maximum, MAXIMUM, fieldName);

        if (!Double.isFinite(value) || value > maximum) {
            throw invalid(fieldName, "must be finite and at most " + maximum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at most {@code maximum}.
     *
     * @param value duration to check
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws NullPointerException if {@code value} or {@code maximum} is {@code null}
     * @throws IllegalArgumentException if {@code value} is above {@code maximum}
     */
    public static Duration requireAtMost(final Duration value, final Duration maximum, final String fieldName) {
        requireNonNull(value, fieldName);
        requireNonNull(maximum, MAXIMUM);

        if (value.compareTo(maximum) > 0) {
            throw invalid(fieldName, MUST_BE_AT_MOST + maximum);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at most {@code maximum} when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is above {@code maximum}
     */
    public static @Nullable Integer requireAtMost(
            @Nullable final Integer value, final int maximum, final String fieldName) {
        if (value != null) {
            requireAtMost(value.intValue(), maximum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be at most {@code maximum} when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is above {@code maximum}
     */
    public static @Nullable Long requireAtMost(@Nullable final Long value, final long maximum, final String fieldName) {
        if (value != null) {
            requireAtMost(value.longValue(), maximum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be finite and at most {@code maximum} when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is non-finite or above {@code maximum}
     */
    public static @Nullable Double requireAtMost(
            @Nullable final Double value, final double maximum, final String fieldName) {
        if (value != null) {
            requireAtMost(value.doubleValue(), maximum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be within {@code minimum} and {@code maximum}, inclusive.
     *
     * @param value value to check
     * @param minimum inclusive lower bound
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code minimum} is above {@code maximum}, or {@code value} is outside the
     *     range
     */
    public static int requireBetween(final int value, final int minimum, final int maximum, final String fieldName) {
        if (minimum > maximum) {
            throw invertedBounds(fieldName, minimum, maximum);
        }

        if (value < minimum || value > maximum) {
            throw invalid(fieldName, "must be " + between(minimum, maximum));
        }
        return value;
    }

    /**
     * Requires {@code value} to be within {@code minimum} and {@code maximum}, inclusive.
     *
     * @param value value to check
     * @param minimum inclusive lower bound
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code minimum} is above {@code maximum}, or {@code value} is outside the
     *     range
     */
    public static long requireBetween(
            final long value, final long minimum, final long maximum, final String fieldName) {
        if (minimum > maximum) {
            throw invertedBounds(fieldName, minimum, maximum);
        }

        if (value < minimum || value > maximum) {
            throw invalid(fieldName, "must be " + between(minimum, maximum));
        }
        return value;
    }

    /**
     * Requires {@code value} to be finite and within {@code minimum} and {@code maximum}, inclusive.
     *
     * @param value value to check
     * @param minimum inclusive lower bound
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if a bound is NaN, {@code minimum} is above {@code maximum}, or {@code value} is
     *     non-finite or outside the range
     */
    public static double requireBetween(
            final double value, final double minimum, final double maximum, final String fieldName) {
        requireNotNaN(minimum, MINIMUM, fieldName);
        requireNotNaN(maximum, MAXIMUM, fieldName);
        if (minimum > maximum) {
            throw invertedBounds(fieldName, minimum, maximum);
        }

        if (!Double.isFinite(value) || value < minimum || value > maximum) {
            throw invalid(fieldName, "must be finite and " + between(minimum, maximum));
        }
        return value;
    }

    /**
     * Requires {@code value} to be within {@code minimum} and {@code maximum}, inclusive, when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param minimum inclusive lower bound
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is outside the range
     */
    public static @Nullable Integer requireBetween(
            @Nullable final Integer value, final int minimum, final int maximum, final String fieldName) {
        if (value != null) {
            requireBetween(value.intValue(), minimum, maximum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be within {@code minimum} and {@code maximum}, inclusive, when it is non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param minimum inclusive lower bound
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is outside the range
     */
    public static @Nullable Long requireBetween(
            @Nullable final Long value, final long minimum, final long maximum, final String fieldName) {
        if (value != null) {
            requireBetween(value.longValue(), minimum, maximum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code value} to be finite and within {@code minimum} and {@code maximum}, inclusive, when it is
     * non-null.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value value to check, or {@code null}
     * @param minimum inclusive lower bound
     * @param maximum inclusive upper bound
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is non-finite or outside the range
     */
    public static @Nullable Double requireBetween(
            @Nullable final Double value, final double minimum, final double maximum, final String fieldName) {
        if (value != null) {
            requireBetween(value.doubleValue(), minimum, maximum, fieldName);
        }
        return value;
    }

    /**
     * Requires {@code values} to be non-null and non-empty.
     *
     * @param values collection to check
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws IllegalArgumentException if {@code values} is empty
     */
    public static <T extends Collection<?>> T requireNonEmpty(final T values, final String fieldName) {
        requireNonNull(values, fieldName);

        if (values.isEmpty()) {
            throw invalid(fieldName, MUST_NOT_BE_EMPTY);
        }
        return values;
    }

    /**
     * Requires {@code map} to be non-null and non-empty.
     *
     * @param map map to check
     * @param fieldName name of the checked value, used in the exception message
     * @param <K> key type
     * @param <V> value type
     * @return {@code map}
     * @throws NullPointerException if {@code map} is {@code null}
     * @throws IllegalArgumentException if {@code map} is empty
     */
    public static <K, V> Map<K, V> requireNonEmpty(final Map<K, V> map, final String fieldName) {
        requireNonNull(map, fieldName);

        if (map.isEmpty()) {
            throw invalid(fieldName, MUST_NOT_BE_EMPTY);
        }
        return map;
    }

    /**
     * Requires {@code values} to be non-null and non-empty.
     *
     * @param values array to check
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> element type
     * @return {@code values}
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws IllegalArgumentException if {@code values} has length zero
     */
    public static <T> T[] requireNonEmpty(final T[] values, final String fieldName) {
        requireNonNull(values, fieldName);

        if (values.length == 0) {
            throw invalid(fieldName, MUST_NOT_BE_EMPTY);
        }
        return values;
    }

    /**
     * Requires {@code values} to be non-null and non-empty.
     *
     * @param values bytes to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code values}, not copied
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws IllegalArgumentException if {@code values} has length zero
     */
    public static byte[] requireNonEmpty(final byte[] values, final String fieldName) {
        requireNonNull(values, fieldName);

        if (values.length == 0) {
            throw invalid(fieldName, MUST_NOT_BE_EMPTY);
        }
        return values;
    }

    /**
     * Requires {@code values} to contain at most {@code max} elements.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param values collection to check, or {@code null}
     * @param max inclusive maximum size
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}
     * @throws IllegalArgumentException if {@code values} has more than {@code max} elements
     */
    public static <T extends @Nullable Collection<?>> T requireSizeAtMost(
            final T values, final int max, final String fieldName) {
        if (values != null && values.size() > max) {
            throw invalid(fieldName, "must have at most " + max + ELEMENTS);
        }
        return values;
    }

    /**
     * Requires {@code map} to contain at most {@code max} entries.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param map map to check, or {@code null}
     * @param max inclusive maximum size
     * @param fieldName name of the checked value, used in the exception message
     * @param <M> map type
     * @return {@code map}
     * @throws IllegalArgumentException if {@code map} has more than {@code max} entries
     */
    public static <M extends @Nullable Map<?, ?>> M requireSizeAtMost(
            final M map, final int max, final String fieldName) {
        if (map != null && map.size() > max) {
            throw invalid(fieldName, "must have at most " + max + ENTRIES);
        }
        return map;
    }

    /**
     * Requires {@code values} to contain at least {@code min} elements.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param values collection to check, or {@code null}
     * @param min inclusive minimum size
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}
     * @throws IllegalArgumentException if {@code values} has fewer than {@code min} elements
     */
    public static <T extends @Nullable Collection<?>> T requireSizeAtLeast(
            final T values, final int min, final String fieldName) {
        if (values != null && values.size() < min) {
            throw invalid(fieldName, "must have at least " + min + ELEMENTS);
        }
        return values;
    }

    /**
     * Requires {@code map} to contain at least {@code min} entries.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param map map to check, or {@code null}
     * @param min inclusive minimum size
     * @param fieldName name of the checked value, used in the exception message
     * @param <M> map type
     * @return {@code map}
     * @throws IllegalArgumentException if {@code map} has fewer than {@code min} entries
     */
    public static <M extends @Nullable Map<?, ?>> M requireSizeAtLeast(
            final M map, final int min, final String fieldName) {
        if (map != null && map.size() < min) {
            throw invalid(fieldName, "must have at least " + min + ENTRIES);
        }
        return map;
    }

    /**
     * Requires {@code values} to contain exactly {@code size} elements.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param values collection to check, or {@code null}
     * @param size required size
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}
     * @throws IllegalArgumentException if {@code values} does not have {@code size} elements
     */
    public static <T extends @Nullable Collection<?>> T requireSizeExactly(
            final T values, final int size, final String fieldName) {
        if (values != null && values.size() != size) {
            throw invalid(fieldName, "must have exactly " + size + ELEMENTS);
        }
        return values;
    }

    /**
     * Requires {@code map} to contain exactly {@code size} entries.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param map map to check, or {@code null}
     * @param size required size
     * @param fieldName name of the checked value, used in the exception message
     * @param <M> map type
     * @return {@code map}
     * @throws IllegalArgumentException if {@code map} does not have {@code size} entries
     */
    public static <M extends @Nullable Map<?, ?>> M requireSizeExactly(
            final M map, final int size, final String fieldName) {
        if (map != null && map.size() != size) {
            throw invalid(fieldName, "must have exactly " + size + ENTRIES);
        }
        return map;
    }

    /**
     * Requires {@code values} to contain between {@code min} and {@code max} elements, inclusive.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param values collection to check, or {@code null}
     * @param min inclusive minimum size
     * @param max inclusive maximum size
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}
     * @throws IllegalArgumentException if {@code min} is above {@code max}, or size is outside {@code min}..{@code max}
     */
    public static <T extends @Nullable Collection<?>> T requireSizeBetween(
            final T values, final int min, final int max, final String fieldName) {
        if (values != null) {
            if (min > max) {
                throw invertedBounds(fieldName, min, max);
            }

            if (values.size() < min || values.size() > max) {
                throw invalid(fieldName, "must have " + between(min, max) + ELEMENTS);
            }
        }
        return values;
    }

    /**
     * Requires {@code map} to contain between {@code min} and {@code max} entries, inclusive.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param map map to check, or {@code null}
     * @param min inclusive minimum size
     * @param max inclusive maximum size
     * @param fieldName name of the checked value, used in the exception message
     * @param <M> map type
     * @return {@code map}
     * @throws IllegalArgumentException if {@code min} is above {@code max}, or size is outside {@code min}..{@code max}
     */
    public static <M extends @Nullable Map<?, ?>> M requireSizeBetween(
            final M map, final int min, final int max, final String fieldName) {
        if (map != null) {
            if (min > max) {
                throw invertedBounds(fieldName, min, max);
            }

            if (map.size() < min || map.size() > max) {
                throw invalid(fieldName, "must have " + between(min, max) + ENTRIES);
            }
        }
        return map;
    }

    /**
     * Requires {@code values} to contain no duplicate elements.
     *
     * <p>Uniqueness follows {@link Object#equals(Object)} and {@link Object#hashCode()} via a {@link HashSet}. Element
     * order is not changed. Two {@code null} elements count as duplicates.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param values collection to check, or {@code null}
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}
     * @throws IllegalArgumentException if {@code values} contains duplicates
     */
    public static <T extends @Nullable Collection<?>> T requireUniqueItems(final T values, final String fieldName) {
        if (values != null && values.size() > 1 && values.size() != new HashSet<>(values).size()) {
            throw invalid(fieldName, "must not contain duplicates");
        }
        return values;
    }

    /**
     * Requires {@code values} not to be empty.
     *
     * <p>{@code null} passes and is returned unchanged; only an empty collection throws. Use
     * {@link #requireNonEmpty(Collection, String)} to refuse {@code null} as well.
     *
     * @param values collection to check, or {@code null}
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}, or {@code null} if {@code values} is {@code null}
     * @throws IllegalArgumentException if {@code values} is empty
     */
    public static <T extends Collection<?>> @Nullable T rejectEmpty(@Nullable final T values, final String fieldName) {
        if (values != null) {
            requireNonEmpty(values, fieldName);
        }
        return values;
    }

    /**
     * Requires {@code map} not to be empty.
     *
     * <p>{@code null} passes and is returned unchanged; only an empty map throws. Use {@link #requireNonEmpty(Map,
     * String)} to refuse {@code null} as well.
     *
     * @param map map to check, or {@code null}
     * @param fieldName name of the checked value, used in the exception message
     * @param <K> key type
     * @param <V> value type
     * @return {@code map}, or {@code null} if {@code map} is {@code null}
     * @throws IllegalArgumentException if {@code map} is empty
     */
    public static <K, V> @Nullable Map<K, V> rejectEmpty(@Nullable final Map<K, V> map, final String fieldName) {
        if (map != null) {
            requireNonEmpty(map, fieldName);
        }
        return map;
    }

    /**
     * Requires {@code values} to contain no {@code null} element.
     *
     * <p>The elements are visited one by one, so a collection that rejects {@code contains(null)}, such as one made by
     * {@link java.util.List#of()}, is checked too.
     *
     * @param values collection to check
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> collection type
     * @return {@code values}
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws IllegalArgumentException if {@code values} contains a {@code null} element
     */
    public static <T extends Collection<?>> T requireNoNullElements(final T values, final String fieldName) {
        requireNonNull(values, fieldName);

        for (final Object value : values) {
            if (value == null) {
                throw invalid(fieldName, "must not contain null elements");
            }
        }
        return values;
    }

    /**
     * Requires {@code map} to contain no {@code null} value.
     *
     * <p>The values are visited one by one, so a map that rejects {@code containsValue(null)}, such as one made by
     * {@link Map#of()}, is checked too.
     *
     * @param map map to check
     * @param fieldName name of the checked value, used in the exception message
     * @param <T> map type
     * @return {@code map}
     * @throws NullPointerException if {@code map} is {@code null}
     * @throws IllegalArgumentException if {@code map} contains a {@code null} value
     */
    public static <T extends Map<?, ?>> T requireNoNullValues(final T map, final String fieldName) {
        requireNonNull(map, fieldName);

        for (final Object value : map.values()) {
            if (value == null) {
                throw invalid(fieldName, "must not contain null values");
            }
        }
        return map;
    }

    /**
     * Requires {@code value} to have length at most {@code max}.
     *
     * <p>Length is {@link String#length()} (UTF-16 code units), not Unicode code points. The maximum is inclusive.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value string to check, or {@code null}
     * @param max inclusive maximum length
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is longer than {@code max}
     */
    public static @Nullable String requireMaxLength(
            @Nullable final String value, final int max, final String fieldName) {
        if (value != null && value.length() > max) {
            throw invalid(fieldName, "must have length at most " + max);
        }
        return value;
    }

    /**
     * Requires {@code value} to have length at least {@code min}.
     *
     * <p>Length is {@link String#length()} (UTF-16 code units), not Unicode code points. The minimum is inclusive.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value string to check, or {@code null}
     * @param min inclusive minimum length
     * @param fieldName name of the checked value, used in the exception message
     * @param <S> string type
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} is shorter than {@code min}
     */
    public static <S extends @Nullable String> S requireMinLength(
            final S value, final int min, final String fieldName) {
        if (value != null && value.length() < min) {
            throw invalid(fieldName, "must have length at least " + min);
        }
        return value;
    }

    /**
     * Requires {@code value} to match {@code pattern}.
     *
     * <p>Matching uses {@link java.util.regex.Matcher#find()}, so a substring match succeeds; the pattern does not have
     * to cover the entire string unless it is anchored. Use {@code ^} and {@code $} when the whole value must match.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value string to check, or {@code null}
     * @param pattern regex applied with {@link java.util.regex.Matcher#find()}
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws NullPointerException if {@code value} is present and {@code pattern} is {@code null}
     * @throws IllegalArgumentException if {@code value} does not match {@code pattern}
     */
    public static @Nullable String requireMatches(
            @Nullable final String value, final Pattern pattern, final String fieldName) {
        if (value != null) {
            requireNonNull(pattern, "pattern");

            if (!pattern.matcher(value).find()) {
                throw invalid(fieldName, "must match the required pattern");
            }
        }
        return value;
    }

    /**
     * Requires the whole of {@code value} to match {@code pattern}.
     *
     * <p>Matching uses {@link java.util.regex.Matcher#matches()}, so the pattern must cover the entire string.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value string to check, or {@code null}
     * @param pattern regex applied with {@link java.util.regex.Matcher#matches()}
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws NullPointerException if {@code value} is present and {@code pattern} is {@code null}
     * @throws IllegalArgumentException if {@code value} does not match {@code pattern} as a whole
     */
    public static @Nullable String requireFullMatch(
            @Nullable final String value, final Pattern pattern, final String fieldName) {
        if (value != null) {
            requireNonNull(pattern, "pattern");

            if (!pattern.matcher(value).matches()) {
                throw invalid(fieldName, "must match the required pattern");
            }
        }
        return value;
    }

    /**
     * Requires {@code values} to be non-null with no blank element, and copies it.
     *
     * <p>An empty collection passes. Each element is checked with {@link #requireNotBlank(String, String)} under
     * {@code fieldName}, so a {@code null} element fails with {@link NullPointerException} and a blank one with
     * {@link IllegalArgumentException}. The input is not changed.
     *
     * @param values strings to check
     * @param fieldName name of the checked value, used in the exception message
     * @return an unmodifiable copy of {@code values}, in iteration order
     * @throws NullPointerException if {@code values} or one of its elements is {@code null}
     * @throws IllegalArgumentException if an element is blank
     */
    public static List<String> requireNotBlankElements(final Collection<String> values, final String fieldName) {
        requireNonNull(values, fieldName);

        final List<String> checked = new ArrayList<>(values.size());
        for (final String value : values) {
            checked.add(requireNotBlank(value, fieldName));
        }
        return List.copyOf(checked);
    }

    /**
     * Requires {@code values} to be non-null with no blank element, and copies it.
     *
     * <p>An empty array passes. Behaves like {@link #requireNotBlankElements(Collection, String)} on the array's
     * elements. The input is not changed.
     *
     * @param values strings to check
     * @param fieldName name of the checked value, used in the exception message
     * @return an unmodifiable copy of {@code values}, in array order
     * @throws NullPointerException if {@code values} or one of its elements is {@code null}
     * @throws IllegalArgumentException if an element is blank
     */
    public static List<String> requireNotBlankElements(final String[] values, final String fieldName) {
        return requireNotBlankElements(Arrays.asList(requireNonNull(values, fieldName)), fieldName);
    }

    /**
     * Requires {@code value} to hold no ISO control character: no character for which
     * {@link Character#isISOControl(char)} is {@code true}, such as a line feed, a tab or an escape.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value text to check, or {@code null}
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} holds a control character
     */
    public static @Nullable String requireNoControlCharacters(@Nullable final String value, final String fieldName) {
        if (value != null && value.chars().anyMatch(Character::isISOControl)) {
            throw invalid(fieldName, "must not contain a control character");
        }
        return value;
    }

    /**
     * Requires {@code value} to be a non-blank path with no control character and no {@code .} or {@code ..} segment.
     *
     * <p>A control character is one that {@link #requireNoControlCharacters(String, String)} refuses. Segments are the
     * parts between slashes; empty segments are allowed here, see {@link #requireFilePath(String, String)}.
     *
     * <p>This is not a complete URL-path check. It does not look at percent-encoded dot segments such as
     * {@code %2e%2e}, a backslash, {@code ?} or {@code #}. A caller that puts the value into a URL still encodes it.
     *
     * @param value path to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws NullPointerException if {@code value} is {@code null}
     * @throws IllegalArgumentException if {@code value} is blank, has a control character, or has a {@code .} or
     *     {@code ..} segment
     */
    public static String requireSafePath(@Nullable final String value, final String fieldName) {
        final String checked = requireNotBlank(value, fieldName);
        requireNoControlCharacters(checked, fieldName);
        for (final String segment : checked.split("/", -1)) {
            if (CURRENT_SEGMENT.equals(segment) || PARENT_SEGMENT.equals(segment)) {
                throw invalid(fieldName, "must not have a . or .. segment: " + checked);
            }
        }
        return checked;
    }

    /**
     * Requires {@code value} to be a file path inside a repository or tree.
     *
     * <p>It is a {@linkplain #requireSafePath(String, String) safe path} that also does not start or end with {@code /}
     * and has no {@code //}.
     *
     * @param value path to check
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws NullPointerException if {@code value} is {@code null}
     * @throws IllegalArgumentException if {@code value} is not a safe path, or has an empty segment
     */
    public static String requireFilePath(@Nullable final String value, final String fieldName) {
        final String checked = requireSafePath(value, fieldName);
        if (checked.startsWith("/") || checked.endsWith("/") || checked.contains("//")) {
            throw invalid(fieldName, "must not have an empty segment: " + checked);
        }
        return checked;
    }

    /**
     * Requires exactly one of two values to be present.
     *
     * <p>A value is present when it is non-null.
     *
     * @param first first value, or {@code null}
     * @param second second value, or {@code null}
     * @param fieldName name of the checked group, used in the exception message
     * @throws IllegalArgumentException if none or both values are present
     */
    public static void requireExactlyOne(
            @Nullable final Object first, @Nullable final Object second, final String fieldName) {
        if (countPresent(first, second) != ONE_PRESENT) {
            throw invalid(fieldName, "must have exactly one value present");
        }
    }

    /**
     * Requires exactly one of three values to be present.
     *
     * <p>A value is present when it is non-null.
     *
     * @param first first value, or {@code null}
     * @param second second value, or {@code null}
     * @param third third value, or {@code null}
     * @param fieldName name of the checked group, used in the exception message
     * @throws IllegalArgumentException if none or more than one value is present
     */
    public static void requireExactlyOne(
            @Nullable final Object first,
            @Nullable final Object second,
            @Nullable final Object third,
            final String fieldName) {
        if (countPresent(first, second, third) != ONE_PRESENT) {
            throw invalid(fieldName, "must have exactly one value present");
        }
    }

    /**
     * Requires at most one of two values to be present.
     *
     * <p>A value is present when it is non-null.
     *
     * @param first first value, or {@code null}
     * @param second second value, or {@code null}
     * @param fieldName name of the checked group, used in the exception message
     * @throws IllegalArgumentException if both values are present
     */
    public static void requireAtMostOne(
            @Nullable final Object first, @Nullable final Object second, final String fieldName) {
        if (countPresent(first, second) > ONE_PRESENT) {
            throw invalid(fieldName, "must have at most one value present");
        }
    }

    /**
     * Requires at most one of three values to be present.
     *
     * <p>A value is present when it is non-null.
     *
     * @param first first value, or {@code null}
     * @param second second value, or {@code null}
     * @param third third value, or {@code null}
     * @param fieldName name of the checked group, used in the exception message
     * @throws IllegalArgumentException if more than one value is present
     */
    public static void requireAtMostOne(
            @Nullable final Object first,
            @Nullable final Object second,
            @Nullable final Object third,
            final String fieldName) {
        if (countPresent(first, second, third) > ONE_PRESENT) {
            throw invalid(fieldName, "must have at most one value present");
        }
    }

    /**
     * Requires at least one of two values to be present.
     *
     * <p>A value is present when it is non-null.
     *
     * @param first first value, or {@code null}
     * @param second second value, or {@code null}
     * @param fieldName name of the checked group, used in the exception message
     * @throws IllegalArgumentException if neither value is present
     */
    public static void requireAtLeastOne(
            @Nullable final Object first, @Nullable final Object second, final String fieldName) {
        if (countPresent(first, second) == 0) {
            throw invalid(fieldName, "must have at least one value present");
        }
    }

    /**
     * Requires at least one of three values to be present.
     *
     * <p>A value is present when it is non-null.
     *
     * @param first first value, or {@code null}
     * @param second second value, or {@code null}
     * @param third third value, or {@code null}
     * @param fieldName name of the checked group, used in the exception message
     * @throws IllegalArgumentException if no value is present
     */
    public static void requireAtLeastOne(
            @Nullable final Object first,
            @Nullable final Object second,
            @Nullable final Object third,
            final String fieldName) {
        if (countPresent(first, second, third) == 0) {
            throw invalid(fieldName, "must have at least one value present");
        }
    }

    /**
     * Requires two values to be either both present or both absent.
     *
     * <p>A value is present when it is non-null.
     *
     * @param first first value, or {@code null}
     * @param second second value, or {@code null}
     * @param fieldName name of the checked group, used in the exception message
     * @throws IllegalArgumentException if exactly one value is present
     */
    public static void requireBothOrNeither(
            @Nullable final Object first, @Nullable final Object second, final String fieldName) {
        if (countPresent(first, second) == ONE_PRESENT) {
            throw invalid(fieldName, "must have both values present or both absent");
        }
    }

    /**
     * Returns {@code true} if {@code duration} is {@code null}, negative, or zero.
     *
     * @param duration duration to inspect, or {@code null}
     * @return {@code true} if {@code duration} is missing or not positive
     */
    public static boolean isNonPositive(@Nullable final Duration duration) {
        return !isPositive(duration);
    }

    /**
     * Returns {@code true} if {@code duration} is non-null and strictly positive.
     *
     * @param duration duration to inspect, or {@code null}
     * @return {@code true} if {@code duration} is positive
     */
    public static boolean isPositive(@Nullable final Duration duration) {
        return duration != null && duration.isPositive();
    }

    /**
     * Requires {@code value} to be a whole number of seconds, with no nanoseconds.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value instant to check, or {@code null}
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} has a non-zero nanosecond part
     */
    public static @Nullable Instant requireWholeSeconds(@Nullable final Instant value, final String fieldName) {
        if (value != null && value.getNano() != 0) {
            throw invalid(fieldName, MUST_BE_WHOLE + "seconds");
        }
        return value;
    }

    /**
     * Requires {@code value} to be a whole number of milliseconds, with no finer precision.
     *
     * <p>{@code null} passes and is returned unchanged.
     *
     * @param value instant to check, or {@code null}
     * @param fieldName name of the checked value, used in the exception message
     * @return {@code value}
     * @throws IllegalArgumentException if {@code value} has nanoseconds that are not a multiple of one million
     */
    public static @Nullable Instant requireWholeMillis(@Nullable final Instant value, final String fieldName) {
        if (value != null && value.getNano() % NANOS_PER_MILLI != 0) {
            throw invalid(fieldName, MUST_BE_WHOLE + "milliseconds");
        }
        return value;
    }

    private static String between(final Object minimum, final Object maximum) {
        return "between " + minimum + " and " + maximum;
    }

    private static void requireNotNaN(final double bound, final String name, final String fieldName) {
        if (Double.isNaN(bound)) {
            throw invalid(fieldName, "has a NaN " + name);
        }
    }

    private static IllegalArgumentException invertedBounds(
            final String fieldName, final Object minimum, final Object maximum) {
        return invalid(
                fieldName, "has bounds in the wrong order: minimum " + minimum + " is greater than maximum " + maximum);
    }

    private static IllegalArgumentException invalid(final String fieldName, final String rule) {
        return new IllegalArgumentException(fieldName + " " + rule);
    }

    private static int countPresent(@Nullable final Object... values) {
        int present = 0;
        for (final Object value : values) {
            if (value != null) {
                present++;
            }
        }
        return present;
    }
}
