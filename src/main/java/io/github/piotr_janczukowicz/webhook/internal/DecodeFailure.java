package io.github.piotr_janczukowicz.webhook.internal;

import org.jspecify.annotations.Nullable;

/** Builds a vendor's decode exception. */
@FunctionalInterface
public interface DecodeFailure {

    /**
     * The exception of a body that cannot be decoded.
     *
     * @param eventName the value of the event header, or {@code null}
     * @param reason what is wrong with the body, without the body; a body that is not JSON gains the byte offset of the
     *     failure, as in {@code the body is not JSON (at byte 12)}
     * @param cause the underlying failure, or {@code null}; the decoding passes none, because a parser failure quotes a
     *     fragment of the body
     * @return the exception to throw
     */
    RuntimeException of(@Nullable String eventName, String reason, @Nullable Throwable cause);
}
