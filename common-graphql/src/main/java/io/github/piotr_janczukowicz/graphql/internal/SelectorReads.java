package io.github.piotr_janczukowicz.graphql.internal;

import io.github.piotr_janczukowicz.json.JsonDecodeException;
import java.util.function.Consumer;
import java.util.function.Function;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads a response through a generated selector without planning a whole operation. */
public final class SelectorReads {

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
     * @throws JsonDecodeException when the response is not valid JSON; the cause is the parse failure
     */
    public static <S> S readMapped(final String response, final Function<Cursor, S> selector, final Consumer<S> reads) {
        final FieldSelection root = FieldSelection.root("query");
        reads.accept(selector.apply(new RecordingCursor(root)));
        final JsonNode tree;
        try {
            tree = JsonMapper.shared().readTree(response);
        } catch (final JacksonException failure) {
            throw new JsonDecodeException("the response is not valid JSON", failure);
        }
        return selector.apply(new MappingCursor(tree, root));
    }
}
