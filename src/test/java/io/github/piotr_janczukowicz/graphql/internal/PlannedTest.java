package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class PlannedTest {

    private static final JsonMapper MAPPER = JsonMapper.shared();

    private static Planned<String> planLogin() {
        return CursorPlanner.PLANNER.planQuery(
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

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("query.viewer");
    }

    @Test
    void map_shouldFail_whenTheSelectionReadsAFieldTheRecordingPassDidNotSee() {
        final Planned<String> planned =
                CursorPlanner.PLANNER.planQuery(cursor -> cursor.requiredObject("viewer", viewer -> {
                    final String login = viewer.requiredScalar("login", LeafType.STRING);
                    return login.isEmpty() ? "none" : viewer.requiredScalar("name", LeafType.STRING);
                }));

        final Throwable thrown = catchThrowable(
                () -> planned.map(MAPPER.readTree("{\"viewer\":{\"login\":\"octocat\",\"name\":\"Octo\"}}")));

        assertThat(thrown)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("query.viewer.name")
                .hasMessageContaining("branch");
    }

    @Test
    void map_shouldRunTheSelectionOnceMore_whenTheOperationWasPlanned() {
        final AtomicInteger runs = new AtomicInteger();
        final Planned<String> planned = CursorPlanner.PLANNER.planQuery(cursor -> {
            runs.incrementAndGet();
            return cursor.requiredScalar("login", LeafType.STRING);
        });
        final int afterPlanning = runs.get();

        planned.map(MAPPER.readTree("{\"login\":\"octocat\"}"));

        assertThat(new int[] {afterPlanning, runs.get()}).containsExactly(1, 2);
    }
}
