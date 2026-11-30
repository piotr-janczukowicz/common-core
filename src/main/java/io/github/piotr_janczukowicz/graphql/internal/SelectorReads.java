package io.github.piotr_janczukowicz.graphql.internal;

import java.util.function.Consumer;
import java.util.function.Function;
import tools.jackson.databind.json.JsonMapper;

/** Reads a response through a generated selector without planning a whole operation, for tests of generated code. */
public final class SelectorReads {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private SelectorReads() {}

    /**
     * Records the fields that {@code reads} selects and gives a selector over the response for exactly those fields.
     * The reads run once, over the recording selector.
     *
     * @param response the JSON of the object the selector reads
     * @param selector builds the selector over a cursor
     * @param reads reads the fields of the selector
     * @param <S> the selector type
     * @return the selector over the response
     * @throws tools.jackson.core.JacksonException when the response is not JSON
     */
    public static <S> S readMapped(final String response, final Function<Cursor, S> selector, final Consumer<S> reads) {
        final FieldSelection root = FieldSelection.root("query");
        reads.accept(selector.apply(new RecordingCursor(root)));
        return selector.apply(new MappingCursor(MAPPER.readTree(response), root));
    }
}
