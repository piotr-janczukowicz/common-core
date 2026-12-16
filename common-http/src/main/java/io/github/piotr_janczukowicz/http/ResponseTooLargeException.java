package io.github.piotr_janczukowicz.http;

import io.github.piotr_janczukowicz.util.BoundedReadLimitException;
import java.io.Serial;

/** Thrown when a response body is larger than the configured limit. */
public final class ResponseTooLargeException extends BoundedReadLimitException {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Failure for a body larger than {@code limit}.
     *
     * @param limit configured limit in bytes
     */
    public ResponseTooLargeException(final long limit) {
        super(limit, "Response body exceeds the limit of " + limit + " bytes");
    }

    /**
     * Failure for the body behind {@code cause}, carrying its limit and keeping it as the cause.
     *
     * @param cause failure of the bounded read
     */
    public ResponseTooLargeException(final BoundedReadLimitException cause) {
        this(cause.limit());
        initCause(cause);
    }
}
