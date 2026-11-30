package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.Map;
import org.junit.jupiter.api.Test;

@UnitTest
class OperationPlannerTest {

    @Test
    void planQuery_shouldWriteTheQuery_whenTheSelectionReadsAField() {
        final Planned<String> planned = OperationPlanner.planQuery(
                cursor -> cursor.requiredObject("viewer", viewer -> viewer.requiredScalar("login", LeafType.STRING)));

        assertSoftly(softly -> {
            softly.assertThat(planned.document().text()).isEqualTo("query{viewer{login}}");
            softly.assertThat(planned.document().variables()).isEmpty();
        });
    }

    @Test
    void planMutation_shouldWriteTheMutation_whenTheSelectionReadsAField() {
        final Planned<String> planned = OperationPlanner.planMutation(cursor -> cursor.requiredObject(
                "close", payload -> payload.requiredScalar("id", LeafType.STRING), Argument.of("id", "ID!", "1")));

        assertSoftly(softly -> {
            softly.assertThat(planned.document().text()).isEqualTo("mutation($id:ID!){close(id:$id){id}}");
            softly.assertThat(planned.document().variables()).containsExactlyEntriesOf(Map.of("id", "1"));
        });
    }

    @Test
    void planQuery_shouldFail_whenTheSelectionReadsNoField() {
        final Throwable thrown = catchThrowable(() -> OperationPlanner.planQuery(cursor -> "nothing"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("selection reads no field: query");
    }

    @Test
    void planMutation_shouldFail_whenTheSelectionReadsNoField() {
        final Throwable thrown = catchThrowable(() -> OperationPlanner.planMutation(cursor -> "nothing"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("selection reads no field: mutation");
    }

    @Test
    void planQuery_shouldFail_whenAFieldIsSelectedTwiceWithDifferentArguments() {
        final Throwable thrown = catchThrowable(() -> OperationPlanner.planQuery(cursor -> {
            cursor.scalar("user", LeafType.STRING, Argument.of("login", "String!", "a"));
            return cursor.scalar("user", LeafType.STRING, Argument.of("login", "String!", "b"));
        }));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("query.user");
    }
}
