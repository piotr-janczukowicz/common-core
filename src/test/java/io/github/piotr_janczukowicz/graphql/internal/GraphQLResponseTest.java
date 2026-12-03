package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.nio.charset.StandardCharsets;
import java.util.List;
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

        assertThat(errors).containsExactly(new GraphQLError("not found", List.of("repository", "issues", "0")));
    }

    @Test
    void errors_shouldUseADefaultMessageAndAnEmptyPath_whenTheEntryHasNeither() {
        final GraphQLResponse response = read("{\"errors\":[{}]}");

        final List<GraphQLError> errors = response.errors();

        assertThat(errors).containsExactly(new GraphQLError("GraphQL error", List.of()));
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

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("the response has no data");
    }

    @Test
    void requireData_shouldFail_whenTheDataIsMissing() {
        final GraphQLResponse response = read("{}");

        final Throwable thrown = catchThrowable(response::requireData);

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("the response has no data");
    }

    @Test
    void read_shouldFail_whenTheBodyIsNotJson() {
        final Throwable thrown = catchThrowable(() -> read("not json"));

        assertThat(thrown).isInstanceOf(JacksonException.class);
    }
}
