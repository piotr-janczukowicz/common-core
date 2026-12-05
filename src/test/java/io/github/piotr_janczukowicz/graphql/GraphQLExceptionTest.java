package io.github.piotr_janczukowicz.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

@UnitTest
class GraphQLExceptionTest {

    private static final GraphQLError FIRST = new GraphQLError("first problem", List.of("repository"), null, Map.of());
    private static final GraphQLError SECOND = new GraphQLError("second problem", List.of(), "NOT_FOUND", Map.of());

    private static final class Refused extends GraphQLException {

        private static final long serialVersionUID = 1L;

        Refused(final List<GraphQLError> errors) {
            super(errors);
        }
    }

    @Test
    void constructor_shouldUseTheMessageOfTheError_whenThereIsOneError() {
        final Refused exception = new Refused(List.of(FIRST));

        assertSoftly(softly -> {
            softly.assertThat(exception).hasMessage("first problem");
            softly.assertThat(exception.errors()).containsExactly(FIRST);
        });
    }

    @Test
    void constructor_shouldCountTheOtherErrors_whenThereAreSeveralErrors() {
        final Refused exception = new Refused(List.of(FIRST, SECOND));

        assertSoftly(softly -> {
            softly.assertThat(exception).hasMessage("first problem (and 1 more)");
            softly.assertThat(exception.errors()).containsExactly(FIRST, SECOND);
        });
    }

    @Test
    void errors_shouldNotChange_whenTheGivenListChangesAfterwards() {
        final ArrayList<GraphQLError> given = new ArrayList<>(List.of(FIRST));
        final Refused exception = new Refused(given);

        given.add(SECOND);

        assertThat(exception.errors()).containsExactly(FIRST);
    }

    @Test
    void constructor_shouldRefuse_whenTheErrorListIsEmpty() {
        final Throwable thrown = catchThrowable(() -> new Refused(List.of()));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("errors must not be empty");
    }

    @Test
    void constructor_shouldRefuse_whenTheErrorListIsNull() {
        final List<GraphQLError> errors = null;

        final Throwable thrown = catchThrowable(() -> new Refused(errors));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("errors must not be null");
    }
}
