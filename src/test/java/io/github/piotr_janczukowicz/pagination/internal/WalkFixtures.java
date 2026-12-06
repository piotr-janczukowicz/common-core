package io.github.piotr_janczukowicz.pagination.internal;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpClientConfiguration;
import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.pagination.AbstractPage;
import io.github.piotr_janczukowicz.pagination.PageWalk;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.testsupport.model.TestItem;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

final class WalkFixtures {

    static final URI BASE = URI.create("https://api.example.test/v1/");
    static final String API = "https://api.example.test/v1";
    static final JsonCodec JSON = PlainJsonCodec.create();

    enum Kind {
        NONE,
        PAGE,
        CURSOR
    }

    static final class ItemPage extends AbstractPage<TestItem, ItemPage> {

        ItemPage(final PageBody<TestItem, Void> body, final PageWalk<ItemPage> walk, final int pageCount) {
            super(body.items(), body.totalCount(), walk, pageCount);
        }

        @Override
        protected ItemPage self() {
            return this;
        }
    }

    private WalkFixtures() {
        throw new UnsupportedOperationException("Utility class");
    }

    static HttpClient executor(final ScriptedTransport scripted) {
        return HttpClient.builder(scripted.transport(), new HttpClientConfiguration(BASE, HttpHeaders.empty()))
                .build();
    }

    static HttpResponse page(final String json, final String... headers) {
        return HttpResponses.response(200, json, headers);
    }

    static ListShape<Kind, TestItem, Void> shape() {
        return ListShape.of(
                Kind.NONE,
                Set.of(Kind.PAGE),
                PageDecoders.array(JsonTypes.listOf(TestItem.class)),
                PaginationConfiguration.MAX_PER_PAGE);
    }

    static PageQuery pageQuery(final int page) {
        return new PageQuery(Map.of("page", String.valueOf(page)), OptionalInt.empty(), false, 1);
    }

    static ItemPage start(
            final HttpClient executor,
            final PaginationConfiguration pagination,
            final PageTarget target,
            final PageQuery query,
            final ListShape<?, TestItem, Void> shape,
            final NextPage<PageBody<TestItem, Void>> next)
            throws IOException {
        return ListWalks.startAt(executor, JSON, pagination, target, query, shape, next, ItemPage::new);
    }

    static ItemPage start(final HttpClient executor, final String path, final NextPage<PageBody<TestItem, Void>> next)
            throws IOException {
        return start(
                executor,
                PaginationConfiguration.defaults(),
                new PageTarget(path, Map.of(), HttpHeaders.empty()),
                pageQuery(1),
                shape(),
                next);
    }
}
