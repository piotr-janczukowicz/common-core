package io.github.piotr_janczukowicz.http.client;

import java.io.Serial;

/** Thrown when a call or a redirect would send a request to an origin that the client does not allow. */
public final class HttpOriginViolationException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Creates the exception. */
    public HttpOriginViolationException(final String message) {
        super(message);
    }
}
