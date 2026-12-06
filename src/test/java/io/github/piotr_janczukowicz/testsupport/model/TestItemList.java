package io.github.piotr_janczukowicz.testsupport.model;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record TestItemList(
        @Nullable List<TestItem> items, @Nullable Integer total) {}
