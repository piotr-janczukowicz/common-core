package io.github.piotr_janczukowicz.test.architecture.sample.client.internal;

import io.github.piotr_janczukowicz.test.architecture.sample.client.exception.SampleException;
import io.github.piotr_janczukowicz.test.architecture.sample.client.pagination.SamplePager;

public final class SampleStack {

    public String describe() {
        return new SamplePager().name();
    }

    public SampleException refusal() {
        return new SampleException("refused");
    }
}
