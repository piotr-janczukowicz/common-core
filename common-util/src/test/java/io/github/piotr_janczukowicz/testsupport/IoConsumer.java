package io.github.piotr_janczukowicz.testsupport;

import java.io.IOException;

@FunctionalInterface
public interface IoConsumer<A> {

    void accept(A argument) throws IOException;
}
