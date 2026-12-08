package io.github.piotr_janczukowicz.graphql;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.graphql.internal.OperationPlanner;
import io.github.piotr_janczukowicz.graphql.internal.OperationSender;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import java.io.IOException;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Sends typed GraphQL queries and mutations to one endpoint. The selections are lambdas over the root selectors of the
 * schema, and the response is mapped by the same lambda.
 *
 * <p>A selection runs twice: once to learn which fields it reads and once over the response, so it must have no side
 * effects and must not branch on a value it reads. Items of a list that are {@code null} in the response are left out
 * of it. A response with errors fails with the exception of the vendor, even when part of the data came back.
 *
 * <p>A subclass is the client of one schema, for the generated GraphQL client modules; its class documentation names
 * the endpoint, the server's limits, how it reports a refused mutation, and an example of a paged selection.
 *
 * @param <Q> the root selector of queries
 * @param <M> the root selector of mutations
 */
public abstract class AbstractGraphQLClient<Q, M> {

    private static final String PARAM_SELECTION = "selection";

    private final OperationSender sender;
    private final OperationPlanner<Q, M> planner;
    private final PaginationConfiguration pagination;

    /**
     * Creates a client.
     *
     * @param caller the caller that sends the requests
     * @param endpoint gives the call to the GraphQL endpoint, without a body
     * @param planner plans a selection over the root selectors of the schema
     * @param pagination the page size and page limit of {@link #paginate(BiFunction)}
     * @param failure gives the exception of a response with errors, of which there is at least one
     * @throws NullPointerException if an argument is {@code null}
     */
    protected AbstractGraphQLClient(
            final AbstractHttpCaller caller,
            final Supplier<HttpCall> endpoint,
            final OperationPlanner<Q, M> planner,
            final PaginationConfiguration pagination,
            final Function<List<GraphQLError>, ? extends GraphQLException> failure) {
        this(caller, endpoint, planner, pagination, withoutResponse(failure));
    }

    /**
     * Creates a client whose failure depends on the response that carried the errors, for a vendor that reads headers
     * of that response.
     *
     * @param caller the caller that sends the requests
     * @param endpoint gives the call to the GraphQL endpoint, without a body
     * @param planner plans a selection over the root selectors of the schema
     * @param pagination the page size and page limit of {@link #paginate(BiFunction)}
     * @param failure gives the exception of a response with errors, of which there is at least one, from the errors and
     *     the response that carried them
     * @throws NullPointerException if an argument is {@code null}
     */
    protected AbstractGraphQLClient(
            final AbstractHttpCaller caller,
            final Supplier<HttpCall> endpoint,
            final OperationPlanner<Q, M> planner,
            final PaginationConfiguration pagination,
            final BiFunction<List<GraphQLError>, HttpResponse, ? extends GraphQLException> failure) {
        sender = OperationSender.of(caller, endpoint, failure);
        this.planner = requireNonNull(planner, "planner");
        this.pagination = requireNonNull(pagination, "pagination");
    }

    /**
     * Runs a query. A query changes nothing, so the client sends it again after a read failure or a retried server
     * status (502, 503 and 504 by default), under its retry settings for GET requests, and does not pace it as a
     * mutation.
     *
     * @param selection reads the fields it needs from the selector and builds the result
     * @param <R> the result type
     * @return what the lambda builds from the response
     * @throws NullPointerException if {@code selection} is {@code null}
     * @throws IOException when the request fails
     * @throws IllegalArgumentException when the selection reads no field
     * @throws io.github.piotr_janczukowicz.json.JsonDecodeException when the response body is not valid JSON, or the
     *     response has no data, or a field is missing or has the wrong shape
     * @throws IllegalStateException when the selection selects one field twice with different arguments
     * @throws GraphQLException when the response has errors, even with partial data
     * @throws io.github.piotr_janczukowicz.http.client.HttpException when the endpoint answers with a status that is
     *     not successful
     */
    public final <R extends @Nullable Object> R query(final Function<Q, R> selection) throws IOException {
        return sender.send(planner.planQuery(requireNonNull(selection, PARAM_SELECTION)));
    }

    /**
     * Runs a mutation. The mutation itself is sent once: a mutation is a POST that the caller does not repeat after a
     * read error or a server error, because it could have taken effect; only a failure to open the connection and a
     * rate-limit response are retried. A response with GraphQL errors fails with {@link GraphQLException}, even when
     * the mutation changed something and part of the data came back.
     *
     * @param selection reads the fields it needs from the selector and builds the result
     * @param <R> the result type
     * @return what the lambda builds from the response
     * @throws NullPointerException if {@code selection} is {@code null}
     * @throws IOException when the request fails
     * @throws IllegalArgumentException when the selection reads no field
     * @throws io.github.piotr_janczukowicz.json.JsonDecodeException when the response body is not valid JSON, or the
     *     response has no data, or a field is missing or has the wrong shape
     * @throws IllegalStateException when the selection selects one field twice with different arguments
     * @throws GraphQLException when the response has errors, even with partial data
     * @throws io.github.piotr_janczukowicz.http.client.HttpException when the endpoint answers with a status that is
     *     not successful
     */
    public final <R extends @Nullable Object> R mutate(final Function<M, R> selection) throws IOException {
        return sender.send(planner.planMutation(requireNonNull(selection, PARAM_SELECTION)));
    }

    /**
     * Reads every page of one connection as a lazy stream of items, with the page size of the pagination settings of
     * the client.
     *
     * <p>Every page is a query, so a page that fails to read or answers with a retried server status is sent again like
     * in {@link #query(Function)}; the stream goes on when a later try succeeds.
     *
     * <p>The selection must return the page itself; pass the given {@code paging} to the connection. The runtime sets
     * the cursor for every page. A page is fetched only when the stream needs its first item, so {@code limit(n)} stops
     * early. The whole query is sent again for each page and runs twice per page, like in {@link #query(Function)}, so
     * it must have no side effects. One query pages one connection; a connection inside a paged item is not followed.
     *
     * <p>Reading more pages than the client's {@code maxPages} fails with
     * {@link io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException}; a repeating cursor fails with
     * {@link io.github.piotr_janczukowicz.pagination.PaginationLoopException}; a page that says more follows but has no
     * end cursor fails with {@link io.github.piotr_janczukowicz.json.JsonDecodeException}. These checks run when the
     * next page is requested, so they never hide the items already read. A failed request surfaces as
     * {@link java.io.UncheckedIOException}, and a response with errors as {@link GraphQLException}; a response body
     * that is not valid JSON, has no data or has a field of the wrong shape fails with
     * {@link io.github.piotr_janczukowicz.json.JsonDecodeException}. A non-successful status of the endpoint fails as
     * {@link io.github.piotr_janczukowicz.http.client.HttpException}. A selection that reads no field fails with
     * {@link IllegalArgumentException}, and one that selects a field twice with different arguments with
     * {@link IllegalStateException}. All of these happen while the stream is consumed. The stream is sequential, also
     * after {@code parallel()}.
     *
     * @param selection builds the page from the selector and the paging to use
     * @param <R> the item type
     * @return the lazy stream of the items of all pages
     * @throws NullPointerException if {@code selection} is {@code null}
     */
    public final <R extends @Nullable Object> Stream<R> paginate(final BiFunction<Q, Paging, Connection<R>> selection) {
        return paginate(Paging.first(pagination.perPage()), selection);
    }

    /**
     * Reads every page of one connection as a lazy stream of items, starting with the given paging.
     *
     * <p>See {@link #paginate(BiFunction)} for how the selection, the limits and failures work.
     *
     * @param paging the page size, and the cursor to start after
     * @param selection builds the page from the selector and the paging to use
     * @param <R> the item type
     * @return the lazy stream of the items of all pages
     * @throws NullPointerException if an argument is {@code null}
     */
    public final <R extends @Nullable Object> Stream<R> paginate(
            final Paging paging, final BiFunction<Q, Paging, Connection<R>> selection) {
        requireNonNull(paging, "paging");
        requireNonNull(selection, PARAM_SELECTION);
        return sender.pages(
                paging, pagination.maxPages(), current -> planner.planQuery(query -> selection.apply(query, current)));
    }

    /**
     * Reads every page of one connection and passes each item to {@code consumer}, in order.
     *
     * <p>Pages, limits and failures work as for {@link #paginate(BiFunction)}, except that a failed request throws
     * {@link IOException} instead of {@link java.io.UncheckedIOException}.
     *
     * @param selection builds the page from the selector and the paging to use
     * @param consumer receives each item; a failure it throws is not an I/O failure of the walk and is left alone
     * @param <R> the item type
     * @throws NullPointerException if an argument is {@code null}; no page is read
     * @throws IOException when a request fails
     */
    public final <R extends @Nullable Object> void forEach(
            final BiFunction<Q, Paging, Connection<R>> selection, final Consumer<? super R> consumer)
            throws IOException {
        forEach(Paging.first(pagination.perPage()), selection, consumer);
    }

    /**
     * Reads every page of one connection, starting with the given paging, and passes each item to {@code consumer}, in
     * order.
     *
     * <p>See {@link #forEach(BiFunction, Consumer)} for how the selection, the limits and failures work.
     *
     * @param paging the page size, and the cursor to start after
     * @param selection builds the page from the selector and the paging to use
     * @param consumer receives each item; a failure it throws is not an I/O failure of the walk and is left alone
     * @param <R> the item type
     * @throws NullPointerException if an argument is {@code null}; no page is read
     * @throws IOException when a request fails
     */
    public final <R extends @Nullable Object> void forEach(
            final Paging paging,
            final BiFunction<Q, Paging, Connection<R>> selection,
            final Consumer<? super R> consumer)
            throws IOException {
        requireNonNull(paging, "paging");
        requireNonNull(selection, PARAM_SELECTION);
        requireNonNull(consumer, "consumer");
        sender.forEach(
                paging,
                pagination.maxPages(),
                current -> planner.planQuery(query -> selection.apply(query, current)),
                consumer);
    }

    private static BiFunction<List<GraphQLError>, HttpResponse, ? extends GraphQLException> withoutResponse(
            final Function<List<GraphQLError>, ? extends GraphQLException> failure) {
        requireNonNull(failure, "failure");
        return (errors, response) -> failure.apply(errors);
    }
}
