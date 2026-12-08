package io.github.piotr_janczukowicz.util;

import java.io.IOException;
import java.io.Serial;

/**
 * A stream held more bytes than the limit passed to {@link IoUtils#readAllBounded}. {@link #limit()} gives the byte
 * limit that was exceeded. Not final, so callers can subclass it.
 */
public class BoundedReadLimitException extends IOException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final long limit;

    /**
     * Failure for a stream longer than {@code limit}.
     *
     * @param limit the byte limit that was exceeded
     */
    public BoundedReadLimitException(final long limit) {
        super("Stream exceeds the limit of %d bytes".formatted(limit));
        this.limit = limit;
    }

    /**
     * Failure for a stream longer than {@code limit}, reported with {@code message}.
     *
     * @param limit the byte limit that was exceeded
     * @param message detail message
     */
    protected BoundedReadLimitException(final long limit, final String message) {
        super(message);
        this.limit = limit;
    }

    /**
     * Byte limit that was exceeded.
     *
     * @return limit in bytes
     */
    public long limit() {
        return limit;
    }
}
