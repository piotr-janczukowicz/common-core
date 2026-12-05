package io.github.piotr_janczukowicz.testsupport.graphql;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.AUTHORIZATION;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.CONTENT_TYPE;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.http.HttpStatus.BAD_GATEWAY;
import static io.github.piotr_janczukowicz.http.HttpStatus.OK;
import static io.github.piotr_janczukowicz.http.HttpStatus.SERVICE_UNAVAILABLE;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.connectionReset;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.AbstractGraphQLClient;
import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.graphql.GraphQLException;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.http.ResponseTooLargeException;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException;
import io.github.piotr_janczukowicz.pagination.PaginationLoopException;
import io.github.piotr_janczukowicz.test.http.StubHttpServer;
import io.github.piotr_janczukowicz.testsupport.IntegrationTest;
import io.github.piotr_janczukowicz.testsupport.client.WireOptions;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * What every GraphQL client does: it posts the document of a query, a page or a mutation to the endpoint of the vendor
 * client, maps the response, follows the pages of a connection lazily, fails on a response with errors, retries a
 * rate-limited request and a query after a server failure, and does not retry a mutation after one. A query is not
 * paced as a mutation is. It also pins the failures of the wire: a response that is empty, truncated, not JSON or
 * without data, an error status of the endpoint, a connection reset, a body over the limit, and a page walk that meets
 * a failed page, a repeated cursor, a missing cursor or a cursor that is not text. A subclass gives the client and one
 * query, one connection (also with filter arguments) and one mutation, each with its request and the {@code data} of
 * its response.
 *
 * <p>All subclasses in one JVM share {@link #HTTP} and run one after another.
 *
 * @param <C> the vendor client
 * @param <G> the GraphQL client
 */
@IntegrationTest
@ResourceLock("io.github.piotr_janczukowicz.testsupport.graphql.AbstractGraphQLClientTest")
public abstract class AbstractGraphQLClientTest<C extends AutoCloseable, G extends AbstractGraphQLClient<?, ?>> {

    /** The server the clients of the tests send to; its stubs are reset before each test. */
    @RegisterExtension
    protected static final StubHttpServer HTTP = new StubHttpServer();

    private static final String TOKEN = "test-token";
    private static final Duration MUTATION_INTERVAL = Duration.ofSeconds(2);
    private static final Duration UNREACHABLE_INTERVAL = Duration.ofMinutes(10);
    private static final long HANG_TIMEOUT_SECONDS = 60;
    private static final String ERROR = "{\"message\":\"not found\",\"path\":[\"items\",0]}";
    private static final String TRICKY_TEXT = "a\"b\\c\nd\u2028\uD83D\uDE00\u00e9";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final GraphQLError ERROR_VALUE =
            new GraphQLError("not found", List.of("items", "0"), null, Map.of());

    /**
     * Creates a vendor client from the settings of a wire test. The client must honour every setting, the retry
     * settings and the mutation interval included, which the retry and pacing tests rely on.
     *
     * @param server the root of the server, without a path
     * @param options the settings of the client
     * @return the client, which the test closes
     */
    protected abstract C client(URI server, WireOptions options);

    /**
     * Creates a vendor client with the default wire settings except for a token and a pagination.
     *
     * @param server the root of the server, without a path
     * @param token the bearer token the client sends
     * @param pagination the pagination of the client
     * @return the client, which the test closes
     */
    protected final C client(final URI server, final String token, final PaginationConfiguration pagination) {
        return client(server, WireOptions.defaults().withToken(token).withPagination(pagination));
    }

    /**
     * Creates a GraphQL client of a vendor client.
     *
     * @param client the vendor client
     * @return the GraphQL client, with the pagination of the vendor client
     */
    protected abstract G of(C client);

    /**
     * Creates a GraphQL client of a caller.
     *
     * @param client the vendor client to make the caller of
     * @return the GraphQL client, with the default pagination
     */
    protected abstract G ofCaller(C client);

    /**
     * Creates a GraphQL client of a caller and a pagination.
     *
     * @param client the vendor client to make the caller of
     * @param pagination the pagination, or {@code null} for a call that is refused
     * @return the GraphQL client
     */
    protected abstract G ofCaller(C client, @Nullable PaginationConfiguration pagination);

    /**
     * Returns the answer of the vendor to a request that exceeds a rate limit, with the headers that make the client
     * retry the request without delay.
     *
     * @return the stub response
     */
    protected abstract StubHttpServer.StubResponse rateLimitedResponse();

    /** Creates a GraphQL client of a {@code null} vendor client. */
    protected abstract void ofNullClient();

    /** Creates a GraphQL client of a {@code null} caller. */
    protected abstract void ofNullCaller();

    /** Creates a GraphQL client of a {@code null} caller and a pagination. */
    protected abstract void ofNullCallerWithPagination();

    /**
     * Returns the path of the GraphQL endpoint.
     *
     * @return the path on the server
     */
    protected abstract String path();

    /**
     * Sends the query.
     *
     * @param graphql the GraphQL client
     * @return the mapped result
     * @throws IOException if the request fails
     */
    protected abstract Object query(G graphql) throws IOException;

    /**
     * Returns the request of {@link #query}.
     *
     * @return the whole JSON body
     */
    protected abstract String queryRequest();

    /**
     * Returns a response of {@link #query}.
     *
     * @return the JSON of the {@code data} object
     */
    protected abstract String queryData();

    /**
     * Returns what {@link #query} maps {@link #queryData()} to.
     *
     * @return the result
     */
    protected abstract Object queryResult();

    /**
     * Sends a query whose selection of a required object returns {@code null} for {@link #nullResultData()}.
     *
     * @param graphql the GraphQL client
     * @return the mapped result
     * @throws IOException if the request fails
     */
    protected abstract @Nullable Object queryNullResult(G graphql) throws IOException;

    /**
     * Returns a response of {@link #queryNullResult} that holds the required object.
     *
     * @return the JSON of the {@code data} object
     */
    protected abstract String nullResultData();

    /**
     * Returns a response of {@link #query} whose root object is {@code null}.
     *
     * @return the JSON of the {@code data} object
     */
    protected abstract String nullRootData();

    /**
     * Reads a page of the connection.
     *
     * @param graphql the GraphQL client
     * @param paging which page
     * @return the {@link #itemField()} of every item
     * @throws IOException if the request fails
     */
    protected abstract Connection<String> page(G graphql, Paging paging) throws IOException;

    /**
     * Reads the pages of the connection of {@link #page}, with the pagination of the client.
     *
     * @param graphql the GraphQL client
     * @return the {@link #itemField()} of every item
     */
    protected abstract Stream<String> paginate(G graphql);

    /**
     * Reads the pages of the connection of {@link #page}.
     *
     * @param graphql the GraphQL client
     * @param paging the first page, or {@code null} for a call that is refused
     * @return the {@link #itemField()} of every item
     */
    protected abstract Stream<String> paginate(G graphql, @Nullable Paging paging);

    /**
     * Reads the pages of the connection of {@link #page} with arguments that filter its items, sent with every page.
     *
     * @param graphql the GraphQL client
     * @param paging the first page
     * @return the {@link #itemField()} of every item
     */
    protected abstract Stream<String> paginateFiltered(G graphql, Paging paging);

    /**
     * Returns the request of a first page of {@link #paginateFiltered}.
     *
     * @param first how many items
     * @return the whole JSON body
     */
    protected abstract String filteredFirstPageRequest(int first);

    /**
     * Returns the request of a page of {@link #paginateFiltered} after a cursor.
     *
     * @param first how many items
     * @param after the cursor
     * @return the whole JSON body
     */
    protected abstract String filteredNextPageRequest(int first, String after);

    /**
     * Returns the request of a first page.
     *
     * @param first how many items
     * @return the whole JSON body
     */
    protected abstract String firstPageRequest(int first);

    /**
     * Returns the request of a page after a cursor.
     *
     * @param first how many items
     * @param after the cursor
     * @return the whole JSON body
     */
    protected abstract String nextPageRequest(int first, String after);

    /**
     * Returns a response of {@link #page}.
     *
     * @param connection the JSON of the connection
     * @return the JSON of the {@code data} object
     */
    protected abstract String pageData(String connection);

    /**
     * Returns the text field of the items that {@link #page} selects.
     *
     * @return the name of the field
     */
    protected abstract String itemField();

    /**
     * Sends the mutation.
     *
     * @param graphql the GraphQL client
     * @return the mapped result
     * @throws IOException if the request fails
     */
    protected abstract @Nullable Object mutate(G graphql) throws IOException;

    /**
     * Returns the request of {@link #mutate}.
     *
     * @return the whole JSON body
     */
    protected abstract String mutationRequest();

    /**
     * Returns a response of {@link #mutate}.
     *
     * @return the JSON of the {@code data} object
     */
    protected abstract String mutationData();

    /**
     * Returns a response of {@link #mutate} whose payload is {@code null}.
     *
     * @return the JSON of the {@code data} object
     */
    protected abstract String nullPayloadData();

    /**
     * Returns what {@link #mutate} maps {@link #mutationData()} to.
     *
     * @return the result
     */
    protected abstract Object mutationResult();

    @Test
    protected final void query_shouldPostTheDocumentAndReturnTheMappedResult_whenTheResponseHasData() throws Exception {
        stub(data(queryData()));

        final Object result;
        try (C client = client()) {
            result = query(of(client));
        }

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo(queryResult());
            HTTP.verifyBody(POST, path(), queryRequest());
            HTTP.verifyHeader(POST, path(), AUTHORIZATION, "Bearer " + TOKEN);
            HTTP.verifyHeader(POST, path(), CONTENT_TYPE, "application/json");
        });
    }

    @Test
    protected final void query_shouldReturnNull_whenTheSelectionOfARequiredObjectReturnsNull() throws Exception {
        stub(data(nullResultData()));

        final Object result;
        try (C client = client()) {
            result = queryNullResult(of(client));
        }

        assertThat(result).isNull();
    }

    @Test
    protected final void query_shouldReturnNull_whenTheRootObjectIsNull() throws Exception {
        stub(data(nullRootData()));

        final Object result;
        try (C client = client()) {
            result = query(of(client));
        }

        assertThat(result).isNull();
    }

    @Test
    protected final void query_shouldUseTheGivenCaller_whenTheCallerIsPassedToOf() throws Exception {
        stub(data(queryData()));

        final Object result;
        try (C client = client()) {
            result = query(ofCaller(client));
        }

        assertThat(result).isEqualTo(queryResult());
    }

    @Test
    protected final void query_shouldReturnAPageAndTheCursor_whenAConnectionIsSelected() throws Exception {
        stub(pageOf(true, "c2", "a", null, "b"));

        final Connection<String> page;
        try (C client = client()) {
            page = page(of(client), Paging.first(3));
        }

        assertSoftly(softly -> {
            softly.assertThat(page).isEqualTo(new Connection<>(List.of("a", "b"), true, "c2"));
            HTTP.verifyBody(POST, path(), firstPageRequest(3));
        });
    }

    @Test
    protected final void query_shouldReadTheSecondPage_whenThePagingCarriesTheEndCursor() throws Exception {
        stub(pageOf(false, null, "c"));

        final Connection<String> page;
        try (C client = client()) {
            page = page(of(client), Paging.first(2).after("c2"));
        }

        assertSoftly(softly -> {
            softly.assertThat(page).isEqualTo(new Connection<>(List.of("c"), false, null));
            HTTP.verifyBody(POST, path(), nextPageRequest(2, "c2"));
        });
    }

    @Test
    protected final void query_shouldThrowWithTheErrorList_whenTheResponseHasErrorsAndNoData() throws Exception {
        stub("{\"errors\":[" + ERROR + "]}");

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown).hasMessageContaining("not found");
        assertThat(errors(thrown)).containsExactly(ERROR_VALUE);
    }

    @Test
    protected final void query_shouldThrow_whenPartialDataComesWithErrors() throws Exception {
        stub("{\"data\":" + queryData() + ",\"errors\":[" + ERROR + "]}");

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown).hasMessageContaining("not found");
        assertThat(errors(thrown)).containsExactly(ERROR_VALUE);
    }

    @Test
    protected final void query_shouldCarryTheTypeAndTheExtensionsOfTheErrors_whenTheServerNamesThem() throws Exception {
        stub("{\"errors\":[{\"type\":\"RATE_LIMITED\",\"message\":\"limit\","
                + "\"extensions\":{\"cost\":3}},{\"message\":\"other\",\"extensions\":{\"code\":\"NOT_FOUND\"}}]}");

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        final List<GraphQLError> errors = errors(thrown);
        assertSoftly(softly -> {
            softly.assertThat(errors).extracting(GraphQLError::type).containsExactly("RATE_LIMITED", "NOT_FOUND");
            softly.assertThat(errors.get(0).extensions()).containsEntry("cost", 3);
            softly.assertThat(errors.get(1).extensions()).containsEntry("code", "NOT_FOUND");
        });
    }

    @Test
    protected final void query_shouldRetry_whenTheFirstAnswerIsRateLimited() throws Exception {
        stubResponses(rateLimitedResponse(), jsonResponse(data(queryData())));

        final Object result;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            result = query(of(client));
        }

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo(queryResult());
            HTTP.verifyRequested(POST, path(), 2);
        });
    }

    @Test
    protected final void mutate_shouldRetry_whenTheFirstAnswerIsRateLimited() throws Exception {
        stubResponses(rateLimitedResponse(), jsonResponse(data(mutationData())));

        final Object result;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            result = mutate(of(client));
        }

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo(mutationResult());
            HTTP.verifyRequested(POST, path(), 2);
        });
    }

    @Test
    protected final void query_shouldRetry_whenTheServerFailsOnce() throws Exception {
        stubResponses(status(BAD_GATEWAY), jsonResponse(data(queryData())));

        final Object result;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            result = query(of(client));
        }

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo(queryResult());
            HTTP.verifyRequested(POST, path(), 2);
        });
    }

    @Test
    protected final void mutate_shouldNotRetry_whenTheServerFails() throws Exception {
        stubResponses(status(BAD_GATEWAY), jsonResponse(data(mutationData())));

        final Throwable thrown;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> mutate(graphql));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isNotNull();
            HTTP.verifyRequested(POST, path(), 1);
        });
    }

    @Test
    protected final void paginate_shouldContinue_whenAPageFailsOnceWithAServerError() throws Exception {
        stubResponses(
                jsonResponse(pageOf(true, "c2", "a", "b")),
                status(SERVICE_UNAVAILABLE),
                jsonResponse(pageOf(false, null, "c")));

        final List<String> items;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            items = paginate(of(client), Paging.first(2)).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a", "b", "c");
            HTTP.verifyRequested(POST, path(), 3);
        });
    }

    @Test
    @Timeout(value = HANG_TIMEOUT_SECONDS, unit = TimeUnit.SECONDS)
    protected final void query_shouldNotBePaced_whenTheClientPacesMutations() throws Exception {
        stub(data(queryData()));

        try (C client = client(HTTP.baseUri(), pacing(UNREACHABLE_INTERVAL))) {
            final G graphql = of(client);
            query(graphql);
            query(graphql);
        }

        assertThat(HTTP.requests()).hasSize(2);
    }

    @Test
    protected final void mutate_shouldBePaced_whenTheClientPacesMutations() throws Exception {
        stub(data(mutationData()));

        try (C client = client(HTTP.baseUri(), pacing(MUTATION_INTERVAL))) {
            final G graphql = of(client);
            mutate(graphql);
            mutate(graphql);
        }

        final List<StubHttpServer.RecordedRequest> requests = HTTP.requests();
        assertSoftly(softly -> {
            softly.assertThat(requests).hasSize(2);
            softly.assertThat(Duration.between(
                            requests.get(0).receivedAt(), requests.get(1).receivedAt()))
                    .isGreaterThanOrEqualTo(MUTATION_INTERVAL.minusMillis(100));
        });
    }

    @Test
    protected final void query_shouldReturnTheResult_whenTheErrorListIsEmpty() throws Exception {
        stub("{\"data\":" + queryData() + ",\"errors\":[]}");

        final Object result;
        try (C client = client()) {
            result = query(of(client));
        }

        assertThat(result).isEqualTo(queryResult());
    }

    @Test
    protected final void query_shouldRefuseNull_whenTheSelectionIsNull() throws Exception {
        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> graphql.query(null));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("selection must not be null");
    }

    @Test
    protected final void paginate_shouldReadAllPages_whenThePagingIsGiven() throws Exception {
        stub(pageOf(true, "c2", "a", "b"), pageOf(false, null, "c"));

        final List<String> items;
        try (C client = client()) {
            items = paginate(of(client), Paging.first(2)).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a", "b", "c");
            HTTP.verifyBody(POST, path(), firstPageRequest(2));
            HTTP.verifyBody(POST, path(), nextPageRequest(2, "c2"));
            HTTP.verifyRequested(POST, path(), 2);
        });
    }

    @Test
    protected final void paginate_shouldCarryTheFilterToEveryPage_whenListArgumentsAreGiven() throws Exception {
        stub(pageOf(true, "c2", "a"), pageOf(false, null, "b"));

        final List<String> items;
        try (C client = client()) {
            items = paginateFiltered(of(client), Paging.first(1)).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a", "b");
            HTTP.verifyBody(POST, path(), filteredFirstPageRequest(1));
            HTTP.verifyBody(POST, path(), filteredNextPageRequest(1, "c2"));
        });
    }

    @Test
    protected final void paginate_shouldUseThePageSizeOfTheClient_whenNoPagingIsGiven() throws Exception {
        stub(pageOf(false, null, "a"));

        final List<String> items;
        try (C client = client(perPage(7))) {
            items = paginate(of(client)).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a");
            HTTP.verifyBody(POST, path(), firstPageRequest(7));
        });
    }

    @Test
    protected final void paginate_shouldStopFetching_whenOnlyTheFirstItemIsConsumed() throws Exception {
        stub(pageOf(true, "c2", "a", "b"), pageOf(false, null, "c"));

        final List<String> items;
        try (C client = client()) {
            items = paginate(of(client), Paging.first(2)).limit(1).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a");
            HTTP.verifyRequested(POST, path(), 1);
        });
    }

    @Test
    protected final void paginate_shouldFail_whenMorePagesFollowThanTheLimitOfTheClientAllows() throws Exception {
        stub(pageOf(true, "c2", "a"), pageOf(false, null, "b"));

        final Throwable thrown;
        try (C client = client(maxPages(1))) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> paginate(graphql, Paging.first(1)).toList());
        }

        assertThat(thrown).isInstanceOf(PaginationLimitExceededException.class);
    }

    @Test
    protected final void paginate_shouldUseThePageSizeOfTheGivenPagination_whenTheCallerAndAPaginationArePassedToOf()
            throws Exception {
        stub(pageOf(false, null, "a"));

        final List<String> items;
        try (C client = client(perPage(7))) {
            items = paginate(ofCaller(client, perPage(5))).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a");
            HTTP.verifyBody(POST, path(), firstPageRequest(5));
        });
    }

    @Test
    protected final void paginate_shouldUseTheDefaultPageSize_whenOnlyTheCallerIsPassedToOf() throws Exception {
        stub(pageOf(false, null, "a"));

        final List<String> items;
        try (C client = client(perPage(7))) {
            items = paginate(ofCaller(client)).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a");
            HTTP.verifyBody(
                    POST,
                    path(),
                    firstPageRequest(PaginationConfiguration.defaults().perPage()));
        });
    }

    @Test
    protected final void paginate_shouldFail_whenMorePagesFollowThanTheLimitOfTheGivenPaginationAllows()
            throws Exception {
        stub(pageOf(true, "c2", "a"), pageOf(false, null, "b"));

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = ofCaller(client, maxPages(1));

            thrown = catchThrowable(() -> paginate(graphql, Paging.first(1)).toList());
        }

        assertThat(thrown).isInstanceOf(PaginationLimitExceededException.class);
    }

    @Test
    protected final void of_shouldRefuseNull_whenThePaginationIsNull() throws Exception {
        final Throwable thrown;
        try (C client = client()) {
            thrown = catchThrowable(() -> ofCaller(client, null));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("pagination must not be null");
    }

    @Test
    protected final void of_shouldRefuseNull_whenTheClientIsNull() {
        final Throwable thrown = catchThrowable(this::ofNullClient);

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("client must not be null");
    }

    @Test
    protected final void of_shouldRefuseNull_whenTheCallerIsNull() {
        final Throwable thrown = catchThrowable(this::ofNullCaller);

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("caller must not be null");
    }

    @Test
    protected final void of_shouldRefuseNull_whenTheCallerIsNullAndAPaginationIsGiven() {
        final Throwable thrown = catchThrowable(this::ofNullCallerWithPagination);

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("caller must not be null");
    }

    @Test
    protected final void paginate_shouldRefuseNull_whenThePagingIsNull() throws Exception {
        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> paginate(graphql, null));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("paging must not be null");
    }

    @Test
    protected final void paginate_shouldRefuseNull_whenTheSelectionIsNull() throws Exception {
        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> graphql.paginate(null));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("selection must not be null");
    }

    @Test
    protected final void mutate_shouldPostTheMutationAndReturnTheMappedResult_whenTheResponseHasData()
            throws Exception {
        stub(data(mutationData()));

        final Object result;
        try (C client = client()) {
            result = mutate(of(client));
        }

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo(mutationResult());
            HTTP.verifyBody(POST, path(), mutationRequest());
            HTTP.verifyRequested(POST, path(), 1);
        });
    }

    @Test
    protected final void mutate_shouldThrowWithTheErrorList_whenTheResponseHasErrors() throws Exception {
        stub("{\"data\":" + nullPayloadData() + ",\"errors\":[" + ERROR + "]}");

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> mutate(graphql));
        }

        assertThat(errors(thrown)).containsExactly(ERROR_VALUE);
    }

    @Test
    protected final void mutate_shouldReturnNull_whenThePayloadIsNull() throws Exception {
        stub(data(nullPayloadData()));

        final Object result;
        try (C client = client()) {
            result = mutate(of(client));
        }

        assertThat(result).isNull();
    }

    @Test
    protected final void query_shouldFail_whenTheResponseBodyIsEmpty() throws Exception {
        stubResponses(status(OK));

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("HTTP 200 response has no body");
    }

    @Test
    protected final void query_shouldFail_whenTheResponseBodyIsNotJson() throws Exception {
        stubResponses(status(OK).header(CONTENT_TYPE, "text/html").body(bytes("<html>maintenance</html>")));

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("the response body is not valid JSON")
                .hasCauseInstanceOf(JacksonException.class);
    }

    @Test
    protected final void query_shouldFail_whenTheResponseBodyIsTruncatedJson() throws Exception {
        stub("{\"data\":{\"viewer\":");

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("the response body is not valid JSON")
                .hasCauseInstanceOf(JacksonException.class);
    }

    @Test
    protected final void query_shouldThrowIllegalState_whenTheDataIsNullAndThereAreNoErrors() throws Exception {
        stub("{\"data\":null}");

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("the response has no data");
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404, 502})
    protected final void query_shouldThrowTheHttpException_whenTheEndpointAnswersWithAnErrorStatus(final int code)
            throws Exception {
        stubResponses(status(code).header(CONTENT_TYPE, "application/json").body(bytes("{\"message\":\"refused\"}")));

        final Throwable thrown;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown).isInstanceOf(HttpException.class).isNotInstanceOf(GraphQLException.class);
        assertThat(((HttpException) thrown).statusCode()).isEqualTo(code);
    }

    @Test
    protected final void query_shouldRetry_whenTheConnectionIsResetOnce() throws Exception {
        stubResponses(connectionReset(), jsonResponse(data(queryData())));

        final Object result;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            result = query(of(client));
        }

        assertSoftly(softly -> {
            softly.assertThat(result).isEqualTo(queryResult());
            HTTP.verifyRequested(POST, path(), 2);
        });
    }

    @Test
    protected final void mutate_shouldNotRetry_whenTheConnectionIsReset() throws Exception {
        stubResponses(connectionReset(), jsonResponse(data(mutationData())));

        final Throwable thrown;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> mutate(graphql));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IOException.class);
            HTTP.verifyRequested(POST, path(), 1);
        });
    }

    @Test
    protected final void query_shouldReadAnErrorWithoutDetails_whenTheEntryIsEmpty() throws Exception {
        stub("{\"errors\":[{}]}");

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(errors(thrown)).containsExactly(new GraphQLError("GraphQL error", List.of(), null, Map.of()));
    }

    @Test
    protected final void query_shouldRoundTripTheCursor_whenItHoldsQuotesBackslashesAndUnicode() throws Exception {
        stub(data(pageData("{\"nodes\":[],\"pageInfo\":{\"hasNextPage\":false,\"endCursor\":"
                + JSON.writeValueAsString(TRICKY_TEXT) + "}}")));

        final Connection<String> page;
        try (C client = client()) {
            page = page(of(client), Paging.first(2).after(TRICKY_TEXT));
        }

        final JsonNode sent = JSON.readTree(HTTP.requests().get(0).bodyText());
        assertSoftly(softly -> {
            softly.assertThat(sent.path("variables").path("after").asString()).isEqualTo(TRICKY_TEXT);
            softly.assertThat(page.endCursor()).isEqualTo(TRICKY_TEXT);
        });
    }

    @Test
    protected final void paginate_shouldFailCleanlyAndResume_whenAPageFailsOnEveryAttempt() throws Exception {
        final int attempts = WireOptions.defaults().retry().attempts().maxServerErrorAttempts();
        final List<StubHttpServer.StubResponse> responses = new ArrayList<>();
        responses.add(jsonResponse(pageOf(true, "c2", "a")));
        for (int i = 0; i < attempts; i++) {
            responses.add(status(BAD_GATEWAY));
        }
        responses.add(jsonResponse(pageOf(false, null, "b")));
        stubResponses(responses.toArray(StubHttpServer.StubResponse[]::new));

        final List<String> items = new ArrayList<>();
        final Throwable failure;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults())) {
            final Iterator<String> iterator =
                    paginate(of(client), Paging.first(1)).iterator();
            items.add(iterator.next());

            failure = catchThrowable(iterator::hasNext);
            while (iterator.hasNext()) {
                items.add(iterator.next());
            }
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly("a", "b");
            softly.assertThat(failure).isInstanceOf(HttpException.class);
            HTTP.verifyRequested(POST, path(), attempts + 2);
        });
    }

    @Test
    protected final void paginate_shouldFailAfterTheItemsRead_whenTheEndCursorRepeats() throws Exception {
        stub(pageOf(true, "c2", "a"), pageOf(true, "c2", "b"));

        final List<String> items = new ArrayList<>();
        final Throwable thrown;
        try (C client = client()) {
            final Iterator<String> iterator =
                    paginate(of(client), Paging.first(1)).iterator();
            items.add(iterator.next());
            items.add(iterator.next());

            thrown = catchThrowable(iterator::hasNext);
        }

        assertThat(items).containsExactly("a", "b");
        assertThat(thrown).isInstanceOf(PaginationLoopException.class);
    }

    @Test
    protected final void paginate_shouldFailAfterTheItemsRead_whenMorePagesFollowButThereIsNoEndCursor()
            throws Exception {
        stub(pageOf(true, null, "a"));

        final List<String> items = new ArrayList<>();
        final Throwable thrown;
        try (C client = client()) {
            final Iterator<String> iterator =
                    paginate(of(client), Paging.first(1)).iterator();
            items.add(iterator.next());

            thrown = catchThrowable(iterator::hasNext);
        }

        assertThat(items).containsExactly("a");
        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("no end cursor");
    }

    @Test
    protected final void paginate_shouldFail_whenTheEndCursorIsNotAString() throws Exception {
        stub(data(pageData("{\"nodes\":[],\"pageInfo\":{\"hasNextPage\":false,\"endCursor\":42}}")));

        final Throwable thrown;
        try (C client = client()) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> paginate(graphql, Paging.first(1)).toList());
        }

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("is not a string");
    }

    @Test
    protected final void query_shouldThrowResponseTooLarge_whenTheBodyExceedsTheLimit() throws Exception {
        stub("{\"data\":" + queryData() + ",\"padding\":\"" + "x".repeat(500) + "\"}");

        final Throwable thrown;
        try (C client = client(HTTP.baseUri(), WireOptions.defaults().withMaxResponseBytes(64))) {
            final G graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertThat(thrown).isInstanceOf(ResponseTooLargeException.class);
    }

    private static List<GraphQLError> errors(final Throwable thrown) {
        return ((GraphQLException) thrown).errors();
    }

    private C client() {
        return client(PaginationConfiguration.defaults());
    }

    private C client(final PaginationConfiguration pagination) {
        return client(HTTP.baseUri(), TOKEN, pagination);
    }

    private void stub(final String... bodies) {
        stubResponses(Arrays.stream(bodies)
                .map(AbstractGraphQLClientTest::jsonResponse)
                .toArray(StubHttpServer.StubResponse[]::new));
    }

    private void stubResponses(final StubHttpServer.StubResponse... responses) {
        HTTP.stub(POST, path(), responses);
    }

    private static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static StubHttpServer.StubResponse jsonResponse(final String body) {
        return status(OK).header(CONTENT_TYPE, "application/json").body(body.getBytes(StandardCharsets.UTF_8));
    }

    private String pageOf(final boolean hasNext, final @Nullable String cursor, final @Nullable String... items) {
        final String nodes = Arrays.stream(items)
                .map(item -> item == null ? "null" : "{\"" + itemField() + "\":\"" + item + "\"}")
                .collect(Collectors.joining(","));
        final String endCursor = cursor == null ? "null" : "\"" + cursor + "\"";
        return data(pageData("{\"nodes\":[" + nodes + "],\"pageInfo\":{\"hasNextPage\":" + hasNext + ",\"endCursor\":"
                + endCursor + "}}"));
    }

    private static String data(final String data) {
        return "{\"data\":" + data + "}";
    }

    private static WireOptions pacing(final Duration interval) {
        return WireOptions.defaults().withMutationInterval(interval);
    }

    private static PaginationConfiguration perPage(final int perPage) {
        return PaginationConfiguration.builder().perPage(perPage).build();
    }

    private static PaginationConfiguration maxPages(final int maxPages) {
        return PaginationConfiguration.builder().maxPages(maxPages).build();
    }
}
