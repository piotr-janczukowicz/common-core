package io.github.piotr_janczukowicz.graphql;

import java.io.Serial;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A GraphQL server answered a request with a non-empty {@code errors} list. The request fails as a whole, even when the
 * server also returned partial data. A mutation that the server refused in the {@code errors} field of its own payload
 * is no such error: that field is read like any other.
 *
 * <p>A GraphQL client throws the subclass of its vendor.
 */
public abstract class GraphQLException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient List<GraphQLError> errors;

    /**
     * Creates the exception. Its message is the message of the first error, followed by the number of the others.
     *
     * @param errors the errors of the response, in the order the server sent them
     * @throws NullPointerException if {@code errors} is {@code null}
     * @throws IllegalArgumentException if {@code errors} is empty
     */
    protected GraphQLException(final List<GraphQLError> errors) {
        super(describe(errors));
        this.errors = List.copyOf(errors);
    }

    /**
     * Returns the errors of the response.
     *
     * @return the errors, in the order the server sent them; never empty
     */
    public final List<GraphQLError> errors() {
        return errors;
    }

    private static String describe(final @Nullable List<GraphQLError> errors) {
        Objects.requireNonNull(errors, "errors must not be null");
        if (errors.isEmpty()) {
            throw new IllegalArgumentException("errors must not be empty");
        }
        final String first = errors.getFirst().message();
        return errors.size() == 1 ? first : first + " (and " + (errors.size() - 1) + " more)";
    }
}
