package io.github.piotr_janczukowicz.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

@UnitTest
class GraphQLExceptionTest {

    private static final GraphQLError FIRST = new GraphQLError("first problem", List.of("repository"), null, Map.of());
    private static final GraphQLError SECOND = new GraphQLError("second problem", List.of(), "NOT_FOUND", Map.of());

    private static final class Refused extends GraphQLException {

        @Serial
        private static final long serialVersionUID = 1L;

        Refused(final List<GraphQLError> errors) {
            super(errors);
        }

        Refused(final String message, final List<GraphQLError> errors) {
            super(message, errors);
        }
    }

    @Test
    void errors_shouldBeKept_whenTheExceptionIsDeserialized() throws Exception {
        final Map<String, Object> extensions = new LinkedHashMap<>();
        extensions.put("code", "RATE_LIMITED");
        extensions.put("nested", Map.of("list", List.of(1, "two")));
        extensions.put("absent", null);
        final GraphQLError detailed = new GraphQLError("slow down", List.of("a", "0"), "RATE_LIMITED", extensions);
        final Refused original = new Refused(List.of(detailed, SECOND));
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(original);
        }

        final Refused copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            copy = (Refused) in.readObject();
        }

        assertSoftly(softly -> {
            softly.assertThat(copy.errors()).isEqualTo(original.errors());
            softly.assertThat(copy).hasMessage(original.getMessage());
        });
    }

    @Test
    void constructor_shouldKeepTheMessageAndTheErrors_whenTheMessageIsGiven() {
        final Refused exception = new Refused("custom message", List.of(FIRST, SECOND));

        assertSoftly(softly -> {
            softly.assertThat(exception).hasMessage("custom message");
            softly.assertThat(exception.errors()).containsExactly(FIRST, SECOND);
        });
    }

    @Test
    void constructor_shouldRefuse_whenTheMessageIsGivenWithNoErrors() {
        final Throwable empty = catchThrowable(() -> new Refused("custom message", List.of()));
        final Throwable absent = catchThrowable(() -> new Refused("custom message", null));

        assertSoftly(softly -> {
            softly.assertThat(empty).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(absent).isInstanceOf(NullPointerException.class);
        });
    }

    @Test
    void constructor_shouldRefuse_whenTheMessageIsNull() {
        final Throwable thrown = catchThrowable(() -> new Refused(null, List.of(FIRST)));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("message");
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

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("errors must not be null");
    }
}
