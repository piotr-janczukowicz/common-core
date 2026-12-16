package io.github.piotr_janczukowicz.testsupport;

import java.io.IOException;

@FunctionalInterface
public interface IoFunction<A, R> {

    R apply(A argument) throws IOException;
}
