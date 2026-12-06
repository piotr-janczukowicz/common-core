package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.List;
import org.junit.jupiter.api.Test;

@UnitTest
class FieldSelectionTest {

    @Test
    void select_shouldReturnTheSameSelection_whenTheFieldIsSelectedAgainWithTheSameArguments() {
        final FieldSelection root = FieldSelection.root("query");
        final List<Argument> arguments = List.of(Argument.of("id", "ID!", "1"));
        final FieldSelection first = root.select("node", arguments);

        final FieldSelection second = root.select("node", arguments);

        assertThat(second).isSameAs(first);
    }

    @Test
    void select_shouldNameThePathOfTheField_whenItIsNested() {
        final FieldSelection root = FieldSelection.root("query");
        final FieldSelection repository = root.select("repository", List.of());

        final FieldSelection name = repository.select("name", List.of());

        assertThat(name.path()).isEqualTo("query.repository.name");
    }

    @Test
    void select_shouldReturnTheSameSelection_whenTheArgumentsAreEqualButNotTheSameInstances() {
        final FieldSelection root = FieldSelection.root("query");

        final FieldSelection first = root.select("items", List.of(Argument.of("labels", "[String!]", List.of("bug"))));
        final FieldSelection second = root.select("items", List.of(Argument.of("labels", "[String!]", List.of("bug"))));

        assertThat(second).isSameAs(first);
    }

    @Test
    void select_shouldFail_whenTheFieldIsSelectedAgainWithDifferentArguments() {
        final FieldSelection root = FieldSelection.root("query");
        root.select("items", List.of(Argument.of("labels", "[String!]", List.of("bug"))));

        final Throwable thrown =
                catchThrowable(() -> root.select("items", List.of(Argument.of("labels", "[String!]", List.of("ui")))));

        assertThat(thrown)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("query.items")
                .hasMessageContaining("different arguments");
    }
}
