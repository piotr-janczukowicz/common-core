package io.github.piotr_janczukowicz.http.client;

import java.io.Serial;

public final class HttpOriginViolationException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    public HttpOriginViolationException(final String message) {
        super(message);
    }
}
