package io.github.piotr_janczukowicz.test.architecture.sample.client.exception;

public class SampleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SampleException(final String message) {
        super(message);
    }
}
