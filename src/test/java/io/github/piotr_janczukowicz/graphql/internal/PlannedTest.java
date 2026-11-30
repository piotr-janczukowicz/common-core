package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class PlannedTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static Planned<String> planLogin() {
        return OperationPlanner.planQuery(
                cursor -> cursor.requiredObject("viewer", viewer -> viewer.requiredScalar("login", LeafType.STRING)));
    }

    @Test
    void map_shouldBuildTheResult_whenTheResponseHasTheFields() {
        final Planned<String> planned = planLogin();

        final String login = planned.map(MAPPER.readTree("{\"viewer\":{\"login\":\"octocat\"}}"));

        assertThat(login).isEqualTo("octocat");
    }

    @Test
    void map_shouldFail_whenARequiredFieldIsNull() {
        final Planned<String> planned = planLogin();

        final Throwable thrown = catchThrowable(() -> planned.map(MAPPER.readTree("{\"viewer\":null}")));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("query.viewer");
    }
}
