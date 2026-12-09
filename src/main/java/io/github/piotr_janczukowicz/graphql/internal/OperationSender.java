package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.graphql.GraphQLException;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Sends planned operations to one GraphQL endpoint and maps their responses. A document that carries an upload is sent
 * as a multipart request, every other one as JSON. The call of a query is marked {@linkplain HttpCall#readOnly()
 * read-only}, the call of a mutation is not.
 */
public final class OperationSender {

    private static final HttpCall ENCODING_CALL = HttpCall.post("/");

    private final AbstractHttpCaller caller;
    private final Supplier<HttpCall> endpoint;
    private final BiFunction<List<GraphQLError>, HttpResponse, ? extends GraphQLException> failure;

    private OperationSender(
            final AbstractHttpCaller caller,
            final Supplier<HttpCall> endpoint,
            final BiFunction<List<GraphQLError>, HttpResponse, ? extends GraphQLException> failure) {
        this.caller = caller;
        this.endpoint = endpoint;
        this.failure = failure;
    }

    /**
     * Creates a sender.
     *
     * @param caller the caller that sends the requests
     * @param endpoint gives the call to the GraphQL endpoint, without a body
     * @param failure gives the exception of a response with errors, of which there is at least one, from the errors and
     *     the response that carried them
     * @return the sender
     */
    public static OperationSender of(
            final AbstractHttpCaller caller,
            final Supplier<HttpCall> endpoint,
            final BiFunction<List<GraphQLError>, HttpResponse, ? extends GraphQLException> failure) {
        return new OperationSender(
                requireNonNull(caller, "caller"),
                requireNonNull(endpoint, "endpoint"),
                requireNonNull(failure, "failure"));
    }

    /**
     * Sends an operation and maps its response. A response with errors fails with the exception of the sender, even
     * when part of the data came back.
     *
     * @param planned the operation
     * @param <R> the result type
     * @return the mapped response
     * @throws IOException when the request fails
     * @throws JsonDecodeException when the response body is not valid JSON, or the response has no data
     */
    public <R extends @Nullable Object> R send(final Planned<R> planned) throws IOException {
        final HttpResponse httpResponse = caller.send(call(planned));
        final GraphQLResponse response = GraphQLResponse.read(httpResponse.requireBodyBytes());
        final List<GraphQLError> errors = response.errors();
        if (!errors.isEmpty()) {
            throw failure.apply(errors, httpResponse);
        }
        return planned.map(response.requireData());
    }

    /**
     * Streams the items of all pages of one connection, sending an operation per page on demand (see {@link PageWalk}).
     *
     * @param first the paging of the first page
     * @param maxPages the most pages to read, or {@code null} for no limit
     * @param plan plans the operation that reads one page
     * @param <R> the item type
     * @return the lazy stream; a failed request surfaces as {@link java.io.UncheckedIOException}
     */
    public <R extends @Nullable Object> Stream<R> pages(
            final Paging first, final @Nullable Integer maxPages, final Function<Paging, Planned<Connection<R>>> plan) {
        return PageWalk.stream(first, maxPages, paging -> send(plan.apply(paging)));
    }

    /**
     * Passes the items of all pages of one connection to {@code consumer}, sending an operation per page on demand (see
     * {@link PageWalk}).
     *
     * @param first the paging of the first page
     * @param maxPages the most pages to read, or {@code null} for no limit
     * @param plan plans the operation that reads one page
     * @param consumer receives each item; a failure it throws is left alone
     * @param <R> the item type
     * @throws IOException when a request fails
     */
    public <R extends @Nullable Object> void forEach(
            final Paging first,
            final @Nullable Integer maxPages,
            final Function<Paging, Planned<Connection<R>>> plan,
            final Consumer<? super R> consumer)
            throws IOException {
        PageWalk.forEach(first, maxPages, paging -> send(plan.apply(paging)), consumer);
    }

    private String toJson(final Object value) {
        return caller.json(ENCODING_CALL, value)
                .body()
                .mapBytes(bytes -> new String(bytes, StandardCharsets.UTF_8), String::new);
    }

    private HttpCall call(final Planned<?> planned) {
        final QueryDocument document = planned.document();
        final HttpCall call = MultipartRequest.hasUploads(document)
                ? caller.multipart(endpoint.get(), MultipartRequest.toForm(document, this::toJson))
                : caller.json(endpoint.get(), document.requestBody());
        return planned.isQuery()
                ? new HttpCall(call.method(), call.target(), call.query(), call.headers(), call.body(), true)
                : call;
    }
}
