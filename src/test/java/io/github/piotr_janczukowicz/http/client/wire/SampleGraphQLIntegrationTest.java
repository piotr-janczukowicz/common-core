package io.github.piotr_janczukowicz.http.client.wire;

import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.http.HttpStatus.OK;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.Connection;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.graphql.internal.Argument;
import io.github.piotr_janczukowicz.graphql.internal.Cursor;
import io.github.piotr_janczukowicz.graphql.internal.LeafType;
import io.github.piotr_janczukowicz.graphql.internal.OperationPlanner;
import io.github.piotr_janczukowicz.http.client.HttpClientCaller;
import io.github.piotr_janczukowicz.http.client.wire.PlainWireVendor.PlainClient;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.test.http.StubHttpServer;
import io.github.piotr_janczukowicz.testsupport.IntegrationTest;
import io.github.piotr_janczukowicz.testsupport.client.WireOptions;
import io.github.piotr_janczukowicz.testsupport.graphql.AbstractGraphQLClientTest;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@IntegrationTest
class SampleGraphQLIntegrationTest extends AbstractGraphQLClientTest<PlainClient, SampleGraphQL> {

    private static final String PATH = "/api/v1/graphql";

    @Override
    protected PlainClient client(final URI server, final String token, final PaginationConfiguration pagination) {
        return PlainWireVendor.INSTANCE.client(server, options(token, pagination));
    }

    @Override
    protected PlainClient client(final URI server, final WireOptions options) {
        return PlainWireVendor.INSTANCE.client(server, options);
    }

    @Override
    protected SampleGraphQL of(final PlainClient client) {
        return SampleGraphQL.of(client);
    }

    @Override
    protected SampleGraphQL ofCaller(final PlainClient client) {
        return SampleGraphQL.of(client.caller());
    }

    @Override
    protected SampleGraphQL ofCaller(final PlainClient client, final @Nullable PaginationConfiguration pagination) {
        return SampleGraphQL.of(client.caller(), pagination);
    }

    @Override
    protected PlainClient clientWithoutRateLimitWaits(final URI server, final String token) {
        return client(server, token, PaginationConfiguration.defaults());
    }

    @Override
    protected StubHttpServer.StubResponse rateLimitedResponse() {
        return PlainWireVendor.INSTANCE.rateLimited(Duration.ZERO, Instant.now(), 0);
    }

    @Override
    protected void ofNullClient() {
        final PlainClient client = null;
        SampleGraphQL.of(client);
    }

    @Override
    protected void ofNullCaller() {
        final HttpClientCaller caller = null;
        SampleGraphQL.of(caller);
    }

    @Override
    protected void ofNullCallerWithPagination() {
        final HttpClientCaller caller = null;
        SampleGraphQL.of(caller, PaginationConfiguration.defaults());
    }

    @Override
    protected String path() {
        return PATH;
    }

    @Override
    protected Object query(final SampleGraphQL graphql) throws IOException {
        return graphql.query(SampleGraphQLIntegrationTest::login);
    }

    @Override
    protected String queryRequest() {
        return "{\"query\":\"query{viewer{login}}\",\"variables\":{}}";
    }

    @Override
    protected String queryData() {
        return "{\"viewer\":{\"login\":\"octocat\"}}";
    }

    @Override
    protected Object queryResult() {
        return "octocat";
    }

    @Override
    protected @Nullable Object queryNullResult(final SampleGraphQL graphql) throws IOException {
        return graphql.query(root -> root.requiredObject(
                "viewer", viewer -> viewer.branch("User", user -> user.requiredScalar("name", LeafType.STRING))));
    }

    @Override
    protected String nullResultData() {
        return "{\"viewer\":{\"__typename\":\"Organization\"}}";
    }

    @Override
    protected String nullRootData() {
        return "{\"viewer\":null}";
    }

    @Override
    protected Connection<String> page(final SampleGraphQL graphql, final Paging paging) throws IOException {
        return graphql.query(root -> titles(root, paging));
    }

    @Override
    protected Stream<String> paginate(final SampleGraphQL graphql) {
        return graphql.paginate(SampleGraphQLIntegrationTest::titles);
    }

    @Override
    protected Stream<String> paginate(final SampleGraphQL graphql, final @Nullable Paging paging) {
        return graphql.paginate(paging, SampleGraphQLIntegrationTest::titles);
    }

    @Override
    protected Stream<String> paginateFiltered(final SampleGraphQL graphql, final Paging paging) {
        return graphql.paginate(paging, SampleGraphQLIntegrationTest::filteredTitles);
    }

    @Override
    protected String filteredFirstPageRequest(final int first) {
        return "{\"query\":\"query($first:Int!,$labels:[String!]){items(first:$first,labels:$labels)"
                + "{nodes{title} pageInfo{hasNextPage endCursor}}}\","
                + "\"variables\":{\"first\":" + first + ",\"labels\":[\"bug\"]}}";
    }

    @Override
    protected String filteredNextPageRequest(final int first, final String after) {
        return "{\"query\":\"query($first:Int!,$after:String,$labels:[String!]){items(first:$first,after:$after,"
                + "labels:$labels){nodes{title} pageInfo{hasNextPage endCursor}}}\","
                + "\"variables\":{\"first\":" + first + ",\"after\":\"" + after + "\",\"labels\":[\"bug\"]}}";
    }

    @Override
    protected String firstPageRequest(final int first) {
        return "{\"query\":\"query($first:Int!){items(first:$first){nodes{title} pageInfo{hasNextPage endCursor}}}\","
                + "\"variables\":{\"first\":" + first + "}}";
    }

    @Override
    protected String nextPageRequest(final int first, final String after) {
        return "{\"query\":\"query($first:Int!,$after:String){items(first:$first,after:$after)"
                + "{nodes{title} pageInfo{hasNextPage endCursor}}}\","
                + "\"variables\":{\"first\":" + first + ",\"after\":\"" + after + "\"}}";
    }

    @Override
    protected String pageData(final String connection) {
        return "{\"items\":" + connection + "}";
    }

    @Override
    protected String itemField() {
        return "title";
    }

    @Override
    protected @Nullable Object mutate(final SampleGraphQL graphql) throws IOException {
        return graphql.mutate(root -> root.object(
                "close", payload -> payload.requiredScalar("id", LeafType.STRING), Argument.of("id", "ID!", "I_1")));
    }

    @Override
    protected String mutationRequest() {
        return "{\"query\":\"mutation($id:ID!){close(id:$id){id}}\",\"variables\":{\"id\":\"I_1\"}}";
    }

    @Override
    protected String mutationData() {
        return "{\"close\":{\"id\":\"I_1\"}}";
    }

    @Override
    protected String nullPayloadData() {
        return "{\"close\":null}";
    }

    @Override
    protected Object mutationResult() {
        return "I_1";
    }

    private static @Nullable String login(final Cursor root) {
        return root.object("viewer", viewer -> viewer.requiredScalar("login", LeafType.STRING));
    }

    private static Connection<String> titles(final Cursor root, final Paging paging) {
        return root.requiredPage(
                "items",
                item -> item.requiredScalar("title", LeafType.STRING),
                Argument.of("first", "Int!", paging.count()),
                Argument.of("after", "String", paging.cursor()));
    }

    private static Connection<String> filteredTitles(final Cursor root, final Paging paging) {
        return root.requiredPage(
                "items",
                item -> item.requiredScalar("title", LeafType.STRING),
                Argument.of("first", "Int!", paging.count()),
                Argument.of("after", "String", paging.cursor()),
                Argument.of("labels", "[String!]", List.of("bug")));
    }

    private static WireOptions options(final String token, final PaginationConfiguration pagination) {
        final WireOptions defaults = WireOptions.defaults();
        return new WireOptions(
                token,
                pagination,
                defaults.maxResponseBytes(),
                defaults.connectTimeout(),
                defaults.responseTimeout(),
                defaults.maxConcurrentRequests(),
                defaults.maxSlotWait(),
                defaults.mutationInterval(),
                defaults.retry());
    }

    private static StubHttpServer.StubResponse jsonOk(final String json) {
        return status(OK).header("Content-Type", "application/json").body(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void constructor_shouldRefuseNull_whenThePlannerIsNull() throws Exception {
        final OperationPlanner<Cursor, Cursor> planner = null;
        try (PlainClient client = client(HTTP.baseUri(), WireOptions.defaults())) {
            final Throwable thrown = catchThrowable(
                    () -> new SampleGraphQL(client.caller(), planner, PaginationConfiguration.defaults()));

            assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("planner must not be null");
        }
    }

    @Test
    void query_shouldThrowTheExceptionOfTheSubclass_whenTheResponseHasErrors() throws Exception {
        HTTP.stub(POST, PATH, jsonOk("{\"errors\":[{\"message\":\"not found\"}]}"));

        final Throwable thrown;
        try (PlainClient client = client(HTTP.baseUri(), WireOptions.defaults())) {
            final SampleGraphQL graphql = of(client);

            thrown = catchThrowable(() -> query(graphql));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(SampleGraphQL.SampleException.class);
            softly.assertThat(thrown).hasMessage("not found");
        });
    }
}
