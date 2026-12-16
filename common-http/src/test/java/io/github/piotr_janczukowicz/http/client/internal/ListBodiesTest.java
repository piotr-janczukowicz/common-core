package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.json.jackson.JacksonJsonCodec;
import io.github.piotr_janczukowicz.json.jackson.JsonMappers;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class ListBodiesTest {

    private static final JsonCodec CODEC =
            new JacksonJsonCodec(JsonMappers.snakeCase().build());

    private static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "{}", "", " "})
    void decode_shouldRefuse_whenTheTypeIsAListAndTheBodyIsNoArray(final String body) {
        final Throwable thrown =
                catchThrowable(() -> ListBodies.decode(CODEC, bytes(body), JsonTypes.listOf(Integer.class)));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessage("the body of a list response must be a JSON array, but it is not")
                .hasNoCause();
    }

    @Test
    void decode_shouldReadTheItems_whenTheBodyIsAnArray() {
        final List<Integer> items = ListBodies.decode(CODEC, bytes("\r\n\t [1,2]"), JsonTypes.listOf(Integer.class));

        assertThat(items).containsExactly(1, 2);
    }

    @Test
    void decode_shouldReadAnObject_whenTheTypeIsNoList() {
        final Map<String, Integer> map = ListBodies.decode(CODEC, bytes("{\"a\":1}"), JsonTypes.mapOf(Integer.class));

        assertThat(map).containsEntry("a", 1);
    }

    @Test
    void decode_shouldReadAValue_whenTheTypeIsAClass() {
        final Integer value = ListBodies.decode(CODEC, bytes("1"), JsonTypes.of(Integer.class));

        assertThat(value).isEqualTo(1);
    }

    @Test
    void constructor_shouldThrow_whenCalledReflectively() throws NoSuchMethodException {
        final Constructor<ListBodies> constructor = ListBodies.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }
}
