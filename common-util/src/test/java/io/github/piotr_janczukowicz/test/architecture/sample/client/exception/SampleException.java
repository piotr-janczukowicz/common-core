package io.github.piotr_janczukowicz.test.architecture.sample.client.exception;

import java.io.Serial;

public class SampleException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public SampleException(final String message) {
        super(message);
    }
}
