package io.github.piotr_janczukowicz.webhook.internal;

import org.jspecify.annotations.Nullable;

/** Builds a vendor's decode exception. */
@FunctionalInterface
public interface DecodeFailure {

    /**
     * The exception of a body that cannot be decoded.
     *
     * @param eventName the value of the event header, or {@code null}
     * @param selectorValue the selector value, or {@code null} when it was not read
     * @param reason what is wrong with the body, without the body
     * @param cause the underlying failure, or {@code null}
     * @return the exception to throw
     */
    RuntimeException of(
            @Nullable String eventName, @Nullable String selectorValue, String reason, @Nullable Throwable cause);
}
