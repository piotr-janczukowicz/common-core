package io.github.piotr_janczukowicz.webhook.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.util.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * The text of the exception a vendor throws for a delivery it cannot decode. The event header is not authenticated when
 * it is read, so the name is made printable and cut to a fixed length: a hostile header cannot forge a log line or fill
 * one.
 */
public final class DecodeMessage {

    private static final int MAX_EVENT_NAME_CHARACTERS = 100;

    private DecodeMessage() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * The message of a body that cannot be decoded.
     *
     * @param eventName the value of the event header, or {@code null} when there was none
     * @param reason what is wrong with the body, without the body
     * @return {@code Cannot decode webhook event '<name>': <reason>}, where the name is printable and at most 100
     *     characters long, followed by a truncation marker when it was cut
     * @throws NullPointerException if {@code reason} is {@code null}
     */
    public static String of(final @Nullable String eventName, final String reason) {
        requireNonNull(reason, "reason");
        return "Cannot decode webhook event '" + eventName(eventName) + "': " + reason;
    }

    static String eventName(final @Nullable String eventName) {
        if (eventName == null) {
            return "null";
        }
        return StringUtils.printable(eventName, MAX_EVENT_NAME_CHARACTERS);
    }
}
