package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requirePositive;

import io.github.piotr_janczukowicz.util.StringUtils;

/**
 * Text from a delivery that is safe to put in a log line or an exception message. A header of a delivery is not
 * authenticated when the decoder reads it, so a line break in it must not start a forged log entry.
 */
final class PrintableText {

    private PrintableText() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Replaces every ISO control character, such as a line break or a C1 control, with a space.
     *
     * @param text the text to print
     * @return {@code text} without control characters
     * @throws NullPointerException if {@code text} is {@code null}
     */
    static String of(final String text) {
        return StringUtils.replaceControlCharacters(text, ' ');
    }

    /**
     * Cuts the text to at most {@code maxLength} characters, never inside a surrogate pair.
     *
     * @param text the text to cut
     * @param maxLength the most characters to keep, positive
     * @return {@code text}, or its first characters when it is longer
     * @throws IllegalArgumentException if {@code maxLength} is not positive
     */
    static String limited(final String text, final int maxLength) {
        return StringUtils.limited(text, requirePositive(maxLength, "maxLength"));
    }
}
