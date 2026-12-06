package io.github.piotr_janczukowicz.graphql;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonEmpty;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.io.Serial;
import java.util.List;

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

    private final List<GraphQLError> errors;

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
     * Creates the exception with a message of the subclass, for a vendor that adds to the description of the errors.
     *
     * @param message the message of the exception
     * @param errors the errors of the response, in the order the server sent them
     * @throws NullPointerException if {@code message} or {@code errors} is {@code null}
     * @throws IllegalArgumentException if {@code errors} is empty
     */
    protected GraphQLException(final String message, final List<GraphQLError> errors) {
        super(requireNonNull(message, "message"));
        describe(errors);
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

    private static String describe(final List<GraphQLError> errors) {
        requireNonEmpty(errors, "errors");
        final String first = errors.getFirst().message();
        return errors.size() == 1 ? first : first + " (and " + (errors.size() - 1) + " more)";
    }
}
