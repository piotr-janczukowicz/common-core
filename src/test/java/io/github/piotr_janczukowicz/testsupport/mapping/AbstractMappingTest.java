package io.github.piotr_janczukowicz.testsupport.mapping;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonType;
import io.github.piotr_janczukowicz.testsupport.MappingTest;
import io.github.piotr_janczukowicz.util.FileUtils;
import java.nio.charset.StandardCharsets;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@MappingTest
public abstract class AbstractMappingTest {

    private static final JsonMapper TREE = JsonMapper.builder().build();

    protected abstract JsonCodec codec();

    protected final <T> T decode(final String resource, final Class<T> type) {
        requireNonNull(resource, "resource");
        requireNonNull(type, "type");
        return codec().decode(read(resource), type);
    }

    protected final <T> T decode(final String resource, final JsonType<T> type) {
        requireNonNull(resource, "resource");
        requireNonNull(type, "type");
        return codec().decode(read(resource), type);
    }

    protected final <T> T decodeText(final String json, final Class<T> type) {
        requireNonNull(json, "json");
        requireNonNull(type, "type");
        return codec().decode(json.getBytes(StandardCharsets.UTF_8), type);
    }

    protected final <T> void assertDecodes(final String resource, final Class<T> type, final T expected) {
        requireNonNull(expected, "expected");

        assertThat(decode(resource, type)).as(resource).isEqualTo(expected);
    }

    protected final void assertEncodes(final Object value, final String resource) {
        assertThat(treeOf(value)).as(resource).isEqualTo(tree(resource));
    }

    protected final void assertRoundTrips(final String resource, final Class<?> type) {
        final Object decoded = decode(resource, type);

        assertThat(treeOf(decoded)).as(resource).isEqualTo(tree(resource));
    }

    protected final String encode(final Object value) {
        requireNonNull(value, "value");
        return new String(codec().encode(value), StandardCharsets.UTF_8);
    }

    protected final <T> T roundTrip(final T value, final Class<T> type) {
        requireNonNull(value, "value");
        requireNonNull(type, "type");
        return codec().decode(codec().encode(value), type);
    }

    protected final JsonNode tree(final String resource) {
        requireNonNull(resource, "resource");
        return TREE.readTree(read(resource));
    }

    protected final JsonNode treeOf(final Object value) {
        requireNonNull(value, "value");
        return TREE.readTree(codec().encode(value));
    }

    private byte[] read(final String resource) {
        return FileUtils.readBytes(getClass(), resource);
    }
}
