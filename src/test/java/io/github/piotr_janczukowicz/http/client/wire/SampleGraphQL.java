package io.github.piotr_janczukowicz.http.client.wire;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.graphql.AbstractGraphQLClient;
import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.graphql.GraphQLException;
import io.github.piotr_janczukowicz.graphql.internal.Cursor;
import io.github.piotr_janczukowicz.graphql.internal.OperationPlanner;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClientCaller;
import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import java.util.List;

final class SampleGraphQL extends AbstractGraphQLClient<Cursor, Cursor> {

    static final class SampleException extends GraphQLException {

        private static final long serialVersionUID = 1L;

        SampleException(final List<GraphQLError> errors) {
            super(errors);
        }
    }

    private static final OperationPlanner<Cursor, Cursor> PLANNER =
            OperationPlanner.of(cursor -> cursor, cursor -> cursor);

    SampleGraphQL(
            final HttpClientCaller caller,
            final OperationPlanner<Cursor, Cursor> planner,
            final PaginationConfiguration pagination) {
        super(caller, () -> HttpCall.post("graphql"), planner, pagination, SampleException::new);
    }

    static SampleGraphQL of(final PlainClient client) {
        requireNonNull(client, "client");
        return new SampleGraphQL(client.caller(), PLANNER, client.options().pagination());
    }

    static SampleGraphQL of(final HttpClientCaller caller) {
        return of(caller, PaginationConfiguration.defaults());
    }

    static SampleGraphQL of(final HttpClientCaller caller, final PaginationConfiguration pagination) {
        return new SampleGraphQL(requireNonNull(caller, "caller"), PLANNER, requireNonNull(pagination, "pagination"));
    }
}
