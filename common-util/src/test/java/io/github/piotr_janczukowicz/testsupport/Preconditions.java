package io.github.piotr_janczukowicz.testsupport;

import java.util.Objects;

final class Preconditions {

    private Preconditions() {
        throw new UnsupportedOperationException("Utility class");
    }

    static <T> T requireNonNull(final T value, final String fieldName) {
        return Objects.requireNonNull(value, () -> fieldName + " must not be null");
    }
}
