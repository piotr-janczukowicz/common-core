package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

@UnitTest
class GraphQLResponseTest {

    private static GraphQLResponse read(final String body) {
        return GraphQLResponse.read(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void errors_shouldReadTheMessageAndThePath_whenTheEntryHasBoth() {
        final GraphQLResponse response =
                read("{\"errors\":[{\"message\":\"not found\",\"path\":[\"repository\",\"issues\",0]}],\"data\":null}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors)
                .containsExactly(new GraphQLError("not found", List.of("repository", "issues", "0"), null, Map.of()));
    }

    @Test
    void errors_shouldUseADefaultMessageAndAnEmptyPath_whenTheEntryHasNeither() {
        final GraphQLResponse response = read("{\"errors\":[{}]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors).containsExactly(new GraphQLError("GraphQL error", List.of(), null, Map.of()));
    }

    @Test
    void errors_shouldKeepTheEntry_whenAPathStepIsNotAScalar() {
        final GraphQLResponse response = read("{\"errors\":[{\"message\":\"bad\",\"path\":[\"a\",{\"x\":1},[2]]}]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors).containsExactly(new GraphQLError("bad", List.of("a", "{\"x\":1}", "[2]"), null, Map.of()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void errors_shouldReadTheTypeAndTheExtensions_whenTheEntryHasATopLevelType() {
        final GraphQLResponse response = read("""
                {"errors":[{"type":"RATE_LIMITED","message":"limit","extensions":{"cost":3,"flags":["a",null],"nested":{"on":true,"none":null}}}]}
                """);

        final List<GraphQLError> errors = response.errors();

        assertSoftly(softly -> {
            softly.assertThat(errors).hasSize(1);
            softly.assertThat(errors.getFirst().type()).isEqualTo("RATE_LIMITED");
            softly.assertThat(errors.getFirst().extensions().get("cost")).isEqualTo(3);
            softly.assertThat(errors.getFirst().extensions().get("flags")).isEqualTo(Arrays.asList("a", null));
            softly.assertThat(
                            (Map<String, Object>) errors.getFirst().extensions().get("nested"))
                    .containsEntry("on", true)
                    .containsEntry("none", null);
        });
    }

    @Test
    void errors_shouldUseTheExtensionsCode_whenTheEntryHasNoTopLevelType() {
        final GraphQLResponse response =
                read("{\"errors\":[{\"message\":\"m\",\"extensions\":{\"code\":\"NOT_FOUND\"}}]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors.getFirst().type()).isEqualTo("NOT_FOUND");
    }

    @Test
    void errors_shouldPreferTheTopLevelType_whenTheExtensionsAlsoHaveACode() {
        final GraphQLResponse response =
                read("{\"errors\":[{\"type\":\"A\",\"message\":\"m\",\"extensions\":{\"code\":\"B\"}}]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors.getFirst().type()).isEqualTo("A");
    }

    @Test
    void errors_shouldHaveNoType_whenTheTypeAndTheCodeAreNotText() {
        final GraphQLResponse response =
                read("{\"errors\":[{\"type\":5,\"message\":\"m\",\"extensions\":{\"code\":{\"x\":1}}}]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors.getFirst().type()).isNull();
    }

    @Test
    void errors_shouldHaveNoExtensions_whenTheExtensionsAreNotAnObject() {
        final GraphQLResponse response = read("{\"errors\":[{\"message\":\"m\",\"extensions\":[1]}]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors.getFirst().extensions()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void errors_shouldHoldUnmodifiableExtensions_whenTheEntryHasNestedObjects() {
        final GraphQLResponse response =
                read("{\"errors\":[{\"message\":\"m\",\"extensions\":{\"nested\":{\"a\":1}}}]}");
        final Map<String, Object> extensions = response.errors().getFirst().extensions();
        final Map<String, Object> inner = (Map<String, Object>) extensions.get("nested");

        final Throwable top = catchThrowable(() -> extensions.put("x", 1));
        final Throwable nested = catchThrowable(inner::clear);

        assertSoftly(softly -> {
            softly.assertThat(top).isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(nested).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void errors_shouldBeEmpty_whenTheResponseHasNoErrors() {
        final GraphQLResponse response = read("{\"data\":{\"viewer\":{\"login\":\"octocat\"}}}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors).isEmpty();
    }

    @Test
    void errors_shouldBeEmpty_whenTheErrorListIsEmpty() {
        final GraphQLResponse response = read("{\"data\":{\"viewer\":{\"login\":\"octocat\"}},\"errors\":[]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors).isEmpty();
    }

    @Test
    void requireData_shouldReturnTheData_whenPresent() {
        final GraphQLResponse response = read("{\"data\":{\"viewer\":{\"login\":\"octocat\"}}}");

        final JsonNode data = response.requireData();

        assertThat(data.path("viewer").path("login").asString()).isEqualTo("octocat");
    }

    @Test
    void requireData_shouldFail_whenTheDataIsNull() {
        final GraphQLResponse response = read("{\"data\":null}");

        final Throwable thrown = catchThrowable(response::requireData);

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessage("the response has no data");
    }

    @Test
    void requireData_shouldFail_whenTheDataIsMissing() {
        final GraphQLResponse response = read("{}");

        final Throwable thrown = catchThrowable(response::requireData);

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessage("the response has no data");
    }

    @Test
    void read_shouldFail_whenTheBodyIsNotJson() {
        final Throwable thrown = catchThrowable(() -> read("not json"));

        assertThat(thrown)
                .isInstanceOf(JsonDecodeException.class)
                .hasMessage("the response body is not valid JSON")
                .hasCauseInstanceOf(JacksonException.class);
    }
}
