package io.github.piotr_janczukowicz.testsupport.graphql;

import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * What every exception of a GraphQL client does: it describes the errors of the response by the message of the first
 * one and keeps them in the order the server sent them.
 *
 * @param <E> the exception type
 */
@UnitTest
public abstract class AbstractGraphQLExceptionTest<E extends RuntimeException> {

    private static final GraphQLError FIRST = new GraphQLError("first problem", List.of("repository"), null, Map.of());
    private static final GraphQLError SECOND = new GraphQLError("second problem", List.of(), "NOT_FOUND", Map.of());

    /**
     * Creates the exception.
     *
     * @param errors the errors of the response, at least one
     * @return the exception
     */
    protected abstract E exception(List<GraphQLError> errors);

    /**
     * Returns the errors of an exception.
     *
     * @param exception what {@link #exception} gave
     * @return the errors
     */
    protected abstract List<GraphQLError> errors(E exception);

    @Test
    protected final void constructor_shouldUseTheMessageOfTheError_whenThereIsOneError() {
        final E exception = exception(List.of(FIRST));

        assertSoftly(softly -> {
            softly.assertThat(exception).hasMessage("first problem");
            softly.assertThat(errors(exception)).containsExactly(FIRST);
        });
    }

    @Test
    protected final void constructor_shouldCountTheOtherErrors_whenThereAreSeveralErrors() {
        final E exception = exception(List.of(FIRST, SECOND));

        assertSoftly(softly -> {
            softly.assertThat(exception).hasMessage("first problem (and 1 more)");
            softly.assertThat(errors(exception)).containsExactly(FIRST, SECOND);
        });
    }
}
