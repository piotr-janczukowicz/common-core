package io.github.piotr_janczukowicz.pagination;

import java.io.Serial;

/** Thrown when a walk is sent to a page that it has already read. */
public final class PaginationLoopException extends PaginationException {

    @Serial
    private static final long serialVersionUID = 1L;

    public PaginationLoopException(final String message) {
        super(message);
    }
}
