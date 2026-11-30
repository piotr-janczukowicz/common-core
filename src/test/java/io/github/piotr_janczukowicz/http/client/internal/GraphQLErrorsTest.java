package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

@UnitTest
class GraphQLErrorsTest {

    private static final int LIMIT = 1024;

    @Test
    void read_shouldReturnTheErrors_whenTheBodyHasAnErrorsList() {
        final byte[] body = bytes("{\"errors\":[{\"message\":\"slow\",\"type\":\"RATE_LIMITED\",\"path\":[\"a\",1]},"
                + "{\"message\":\"m\",\"extensions\":{\"code\":\"X\"}}],\"data\":null}");

        final List<GraphQLError> errors = GraphQLErrors.read(body, LIMIT);

        assertThat(errors)
                .containsExactly(
                        new GraphQLError("slow", List.of("a", "1"), "RATE_LIMITED", Map.of()),
                        new GraphQLError("m", List.of(), "X", Map.of("code", "X")));
    }

    @Test
    void read_shouldReturnNoErrors_whenTheBodyIsLargerThanTheLimit() {
        final byte[] body = bytes("{\"errors\":[{\"message\":\"" + "x".repeat(LIMIT) + "\"}]}");

        assertThat(GraphQLErrors.read(body, LIMIT)).isEmpty();
    }

    @Test
    void read_shouldReturnNoErrors_whenTheBodyIsNotJson() {
        assertThat(GraphQLErrors.read(bytes("<html>"), LIMIT)).isEmpty();
    }

    @Test
    void read_shouldReturnNoErrors_whenTheErrorsAreNotAList() {
        assertThat(GraphQLErrors.read(bytes("{\"errors\":\"none\"}"), LIMIT)).isEmpty();
    }

    @Test
    void read_shouldReturnNoErrors_whenTheBodyHasNone() {
        assertThat(GraphQLErrors.read(bytes("{\"data\":{}}"), LIMIT)).isEmpty();
    }

    @Test
    void constructor_shouldThrowUnsupportedOperationException_whenInvoked() throws NoSuchMethodException {
        final Constructor<GraphQLErrors> constructor = GraphQLErrors.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown)
                .isInstanceOf(InvocationTargetException.class)
                .hasRootCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void read_shouldKeepEveryExtensionValueKind_whenTheErrorHasExtensions() {
        final byte[] body = bytes("{\"errors\":[{\"message\":\"m\",\"extensions\":{\"s\":\"t\",\"n\":2,"
                + "\"b\":true,\"z\":null,\"o\":{\"k\":\"v\"},\"a\":[1,\"x\"]}}]}");

        final List<GraphQLError> errors = GraphQLErrors.read(body, LIMIT);

        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst().extensions())
                .containsEntry("s", "t")
                .containsEntry("n", 2)
                .containsEntry("b", true)
                .containsEntry("z", null)
                .containsEntry("o", Map.of("k", "v"))
                .containsEntry("a", List.of(1, "x"));
    }

    @Test
    void read_shouldKeepObjectPathStepsAsJson_whenAStepIsNotAValue() {
        final byte[] body = bytes("{\"errors\":[{\"path\":[{\"a\":1}]}]}");

        assertThat(GraphQLErrors.read(body, LIMIT))
                .containsExactly(new GraphQLError("GraphQL error", List.of("{\"a\":1}"), null, Map.of()));
    }

    private static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
