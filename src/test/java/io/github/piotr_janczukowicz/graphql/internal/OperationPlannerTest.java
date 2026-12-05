package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.Map;
import org.junit.jupiter.api.Test;

@UnitTest
class OperationPlannerTest {

    private record QueryRoot(Cursor cursor) {}

    private record MutationRoot(Cursor cursor) {}

    private static final OperationPlanner<QueryRoot, MutationRoot> ROOTS =
            OperationPlanner.of(QueryRoot::new, MutationRoot::new);

    @Test
    void planQuery_shouldBuildTheRootSelectorFromTheCursor_whenAQueryIsPlanned() {
        final Planned<String> planned = ROOTS.planQuery(root ->
                root.cursor().requiredObject("viewer", viewer -> viewer.requiredScalar("login", LeafType.STRING)));

        assertThat(planned.document().text()).isEqualTo("query{viewer{login}}");
    }

    @Test
    void planMutation_shouldBuildTheRootSelectorFromTheCursor_whenAMutationIsPlanned() {
        final Planned<String> planned = ROOTS.planMutation(root ->
                root.cursor().requiredObject("close", payload -> payload.requiredScalar("id", LeafType.STRING)));

        assertThat(planned.document().text()).isEqualTo("mutation{close{id}}");
    }

    @Test
    void planQuery_shouldBeAQuery_whenPlanned() {
        final Planned<String> planned = ROOTS.planQuery(root ->
                root.cursor().requiredObject("viewer", viewer -> viewer.requiredScalar("login", LeafType.STRING)));

        assertThat(planned.isQuery()).isTrue();
    }

    @Test
    void planMutation_shouldNotBeAQuery_whenPlanned() {
        final Planned<String> planned = ROOTS.planMutation(root ->
                root.cursor().requiredObject("close", payload -> payload.requiredScalar("id", LeafType.STRING)));

        assertThat(planned.isQuery()).isFalse();
    }

    @Test
    void of_shouldRefuseNull_whenAFactoryIsNull() {
        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> OperationPlanner.of(null, MutationRoot::new)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessage("query must not be null");
            softly.assertThat(catchThrowable(() -> OperationPlanner.of(QueryRoot::new, null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessage("mutation must not be null");
        });
    }

    @Test
    void planQuery_shouldWriteTheQuery_whenTheSelectionReadsAField() {
        final Planned<String> planned = CursorPlanner.PLANNER.planQuery(
                cursor -> cursor.requiredObject("viewer", viewer -> viewer.requiredScalar("login", LeafType.STRING)));

        assertSoftly(softly -> {
            softly.assertThat(planned.document().text()).isEqualTo("query{viewer{login}}");
            softly.assertThat(planned.document().variables()).isEmpty();
        });
    }

    @Test
    void planMutation_shouldWriteTheMutation_whenTheSelectionReadsAField() {
        final Planned<String> planned = CursorPlanner.PLANNER.planMutation(cursor -> cursor.requiredObject(
                "close", payload -> payload.requiredScalar("id", LeafType.STRING), Argument.of("id", "ID!", "1")));

        assertSoftly(softly -> {
            softly.assertThat(planned.document().text()).isEqualTo("mutation($id:ID!){close(id:$id){id}}");
            softly.assertThat(planned.document().variables()).containsExactlyEntriesOf(Map.of("id", "1"));
        });
    }

    @Test
    void planQuery_shouldFail_whenTheSelectionReadsNoField() {
        final Throwable thrown = catchThrowable(() -> CursorPlanner.PLANNER.planQuery(cursor -> "nothing"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("selection reads no field: query");
    }

    @Test
    void planMutation_shouldFail_whenTheSelectionReadsNoField() {
        final Throwable thrown = catchThrowable(() -> CursorPlanner.PLANNER.planMutation(cursor -> "nothing"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("selection reads no field: mutation");
    }

    @Test
    void planQuery_shouldFail_whenAFieldIsSelectedTwiceWithDifferentArguments() {
        final Throwable thrown = catchThrowable(() -> CursorPlanner.PLANNER.planQuery(cursor -> {
            cursor.scalar("user", LeafType.STRING, Argument.of("login", "String!", "a"));
            return cursor.scalar("user", LeafType.STRING, Argument.of("login", "String!", "b"));
        }));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("query.user");
    }
}
