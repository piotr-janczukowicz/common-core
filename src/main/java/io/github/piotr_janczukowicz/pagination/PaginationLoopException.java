package io.github.piotr_janczukowicz.pagination;

import java.io.Serial;

public final class PaginationLoopException extends PaginationException {

    @Serial
    private static final long serialVersionUID = 1L;

    public PaginationLoopException(final String message) {
        super(message);
    }
}
