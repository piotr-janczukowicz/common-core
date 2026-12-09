package io.github.piotr_janczukowicz.util;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requirePositive;

import org.jspecify.annotations.Nullable;

/**
 * JDK-only string helpers with the same semantics as the blank checks of Apache Commons Lang 3.
 *
 * <p>Whitespace means {@link Character#isWhitespace(int)}: tab, line feed, carriage return, vertical tab, form feed and
 * Unicode space separators such as U+2003 are whitespace. No-break spaces (U+00A0, U+2007, U+202F) are not, so they are
 * neither blank nor stripped. {@link String#trim()} is deliberately not used because it only removes characters up to
 * U+0020.
 */
public final class StringUtils {

    private static final String TRUNCATION_MARKER = "... [truncated]";

    private StringUtils() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Tells whether {@code value} is {@code null}, empty, or made only of whitespace.
     *
     * <p>A {@link String} is checked with {@link String#isBlank()}; any other {@link CharSequence} is checked code
     * point by code point with {@link Character#isWhitespace(int)}.
     *
     * @param value text to check, may be {@code null}
     * @return {@code true} if {@code value} is {@code null} or contains only whitespace
     */
    public static boolean isBlank(@Nullable final CharSequence value) {
        final boolean blank;
        if (value == null) {
            blank = true;
        } else if (value instanceof final String string) {
            blank = string.isBlank();
        } else {
            blank = value.codePoints().allMatch(Character::isWhitespace);
        }
        return blank;
    }

    /**
     * Tells whether {@code value} contains at least one non-whitespace character.
     *
     * @param value text to check, may be {@code null}
     * @return {@code true} if {@code value} is not {@code null} and not blank
     * @see #isBlank(CharSequence)
     */
    public static boolean isNotBlank(@Nullable final CharSequence value) {
        return !isBlank(value);
    }

    /**
     * Removes leading and trailing whitespace and maps the result to {@code null} when nothing remains.
     *
     * <p>Whitespace is defined by {@link String#strip()}, not by {@link String#trim()}.
     *
     * @param value text to strip, may be {@code null}
     * @return the stripped text, or {@code null} if {@code value} is {@code null} or empty after stripping
     */
    public static @Nullable String stripToNull(@Nullable final String value) {
        final String stripped = value == null ? "" : value.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    /**
     * Replaces every ISO control character of {@code text} with {@code replacement}, so that text from a server cannot
     * forge a log line or inject an escape sequence when it reaches a log or an exception message.
     *
     * <p>An ISO control character is one for which {@link Character#isISOControl(char)} is {@code true}: the C0
     * controls (such as line feed, carriage return and escape), the delete character and the C1 controls. Every other
     * character, including other whitespace, is kept. Each {@code char} is checked on its own, so a surrogate pair
     * passes through unchanged.
     *
     * @param text text to clean
     * @param replacement character that takes the place of each control character
     * @return {@code text} itself if it holds no control character, otherwise a copy with each one replaced
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public static String replaceControlCharacters(final String text, final char replacement) {
        requireNonNull(text, "text");
        final int length = text.length();
        int index = 0;
        while (index < length && !Character.isISOControl(text.charAt(index))) {
            index++;
        }
        if (index == length) {
            return text;
        }
        final char[] cleaned = text.toCharArray();
        for (; index < length; index++) {
            if (Character.isISOControl(cleaned[index])) {
                cleaned[index] = replacement;
            }
        }
        return new String(cleaned);
    }

    /**
     * Cuts {@code text} to at most {@code maxChars} characters, never inside a surrogate pair: when the cut would fall
     * between the two halves of a pair, the whole pair is dropped.
     *
     * @param text text to cut
     * @param maxChars the most characters to keep, positive
     * @return {@code text} itself if it fits, otherwise its first characters, which may be one fewer than
     *     {@code maxChars}
     * @throws NullPointerException if {@code text} is {@code null}
     * @throws IllegalArgumentException if {@code maxChars} is not positive
     */
    public static String limited(final String text, final int maxChars) {
        requireNonNull(text, "text");
        requirePositive(maxChars, "maxChars");
        if (text.length() <= maxChars) {
            return text;
        }
        final int end = Character.isHighSurrogate(text.charAt(maxChars - 1)) ? maxChars - 1 : maxChars;
        return text.substring(0, end);
    }

    /**
     * {@code text} made safe for an exception message or a log line: every character that could forge a log line,
     * inject an escape sequence or reorder the display is replaced by a space, and text longer than {@code maxChars} is
     * cut and ends with {@code "... [truncated]"}.
     *
     * <p>The replaced characters are the ISO control characters (see {@link Character#isISOControl(char)}), the zero
     * width and bidirectional marks U+200B to U+200F, the line and paragraph separators and bidirectional embeddings
     * U+2028 to U+202E, the invisible operators and bidirectional isolates U+2060 to U+2069 and the byte order mark
     * U+FEFF. Each {@code char} is checked on its own, so a surrogate pair passes through unchanged.
     *
     * <p>The cut keeps at most {@code maxChars} characters of {@code text}, never inside a surrogate pair, so the
     * marker comes on top of the limit and the result can be longer than {@code maxChars}.
     *
     * @param text untrusted text
     * @param maxChars the most characters of {@code text} to keep, positive
     * @return {@code text} itself if it holds nothing to replace and fits, otherwise the cleaned and cut copy
     * @throws NullPointerException if {@code text} is {@code null}
     * @throws IllegalArgumentException if {@code maxChars} is not positive
     */
    public static String printable(final String text, final int maxChars) {
        requireNonNull(text, "text");
        requirePositive(maxChars, "maxChars");
        final int length = text.length();
        int index = 0;
        while (index < length && !isUnprintable(text.charAt(index))) {
            index++;
        }
        final String cleaned;
        if (index == length) {
            cleaned = text;
        } else {
            final char[] characters = text.toCharArray();
            for (; index < length; index++) {
                if (isUnprintable(characters[index])) {
                    characters[index] = ' ';
                }
            }
            cleaned = new String(characters);
        }
        return length <= maxChars ? cleaned : limited(cleaned, maxChars) + TRUNCATION_MARKER;
    }

    private static boolean isUnprintable(final char character) {
        return Character.isISOControl(character)
                || (character >= '\u200B' && character <= '\u200F')
                || (character >= '\u2028' && character <= '\u202E')
                || (character >= '\u2060' && character <= '\u2069')
                || character == '\uFEFF';
    }
}
