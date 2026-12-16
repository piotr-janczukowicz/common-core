package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.JSON;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.executor;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.page;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.shape;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.internal.NextPage.Next;
import io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.ItemPage;
import io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.Kind;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import io.github.piotr_janczukowicz.testsupport.model.TestItem;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@UnitTest
class ListWalksBindingTest {

    private static final PagelenBinding BINDING = new PagelenBinding();
    private static final NextPage<PageBody<TestItem, Void>> END = read -> Next.end("done");

    @Test
    void pageQuery_shouldCollectTheBindingFacts_whenARequestNamesAPage() {
        final TestRequest request = new TestRequest.Page(3, 25);

        final PageQuery query = ListWalks.pageQuery(request, BINDING);

        assertSoftly(softly -> {
            softly.assertThat(query.parameters()).containsExactly(Map.entry("page", "3"));
            softly.assertThat(query.perPage()).hasValue(25);
            softly.assertThat(query.isNone()).isFalse();
            softly.assertThat(query.firstPage()).isEqualTo(3);
            softly.assertThat(query.pageSizeParameter()).isEqualTo("pagelen");
        });
    }

    @Test
    void pageQuery_shouldMarkNone_whenTheRequestKindIsNone() {
        final TestRequest request = new TestRequest.None();

        final PageQuery query = ListWalks.pageQuery(request, BINDING);

        assertSoftly(softly -> {
            softly.assertThat(query.isNone()).isTrue();
            softly.assertThat(query.parameters()).isEmpty();
            softly.assertThat(query.firstPage()).isEqualTo(1);
        });
    }

    @Test
    void start_shouldSendThePageSizeUnderTheBindingName_whenTheFirstPageIsRequested() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[{\"id\":1}]"));

        try (HttpClient client = executor(scripted)) {
            start(client, new TestRequest.Page(1, null), shape(), END);
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).method()).isEqualTo(HttpMethod.GET);
            softly.assertThat(scripted.request(0).uri().getRawPath()).isEqualTo("/v1/items");
            softly.assertThat(scripted.request(0).uri().getRawQuery())
                    .isEqualTo("page=1&pagelen=100")
                    .doesNotContain("per_page");
        });
    }

    @Test
    void start_shouldSendThePageSizeUnderTheBindingName_whenAFollowUpPageIsBuiltFromParameters() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[{\"id\":1}]"), page("[{\"id\":2}]"));
        final NextPage<PageBody<TestItem, Void>> second =
                read -> read.pageCount() == 1 ? Next.at(read.uriWith(Map.of("page", "2"))) : Next.end("done");

        final List<TestItem> items;
        try (HttpClient client = executor(scripted)) {
            items = start(client, new TestRequest.Page(1, null), shape(), second)
                    .all();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).extracting(TestItem::id).containsExactly(1L, 2L);
            softly.assertThat(scripted.request(1).uri().getRawQuery()).isEqualTo("page=2&pagelen=100");
        });
    }

    @Test
    void pageParameters_shouldAddThePageSizeUnderTheBindingName_whenACallIsSentOnce() {
        final HttpCall call = HttpCall.get("/items");
        final TestRequest request = new TestRequest.Page(1, null);
        final PaginationConfiguration pagination = PaginationConfiguration.defaults();

        final HttpCall result = ListWalks.pageParameters(call, request, BINDING, Set.of(Kind.PAGE), pagination);

        assertThat(result.query())
                .containsExactly(Map.entry("page", List.of("1")), Map.entry("pagelen", List.of("100")));
    }

    @Test
    void start_shouldRefuseTheKind_whenTheShapeDoesNotAcceptIt() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));
        final TestRequest request = new TestRequest.Page(1, null);
        final ListShape<Kind, TestItem, Void> shape = noneOnly();

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(client, request, shape, END));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not accept a PAGE page request");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void start_shouldRefuseTheCallFirst_whenCallAndKindAreBothWrong() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));
        final PaginationConfiguration pagination = PaginationConfiguration.defaults();
        final HttpCall call = HttpCall.post("/items");
        final TestRequest request = new TestRequest.Page(1, null);
        final ListShape<Kind, TestItem, Void> shape = noneOnly();

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(
                    () -> ListWalks.start(client, JSON, pagination, call, request, BINDING, shape, END, ItemPage::new));
        }

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("a list call must be a GET, not POST");
    }

    private static ItemPage start(
            final HttpClient client,
            final TestRequest request,
            final ListShape<Kind, TestItem, Void> shape,
            final NextPage<PageBody<TestItem, Void>> next)
            throws IOException {
        return ListWalks.start(
                client,
                JSON,
                PaginationConfiguration.defaults(),
                HttpCall.get("/items"),
                request,
                BINDING,
                shape,
                next,
                ItemPage::new);
    }

    private static ListShape<Kind, TestItem, Void> noneOnly() {
        return ListShape.of(
                Kind.NONE,
                Set.of(),
                PageDecoders.array(JsonTypes.listOf(TestItem.class)),
                PaginationConfiguration.MAX_PER_PAGE);
    }

    sealed interface TestRequest {

        record Page(int page, @Nullable Integer size) implements TestRequest {}

        record None() implements TestRequest {}
    }

    private static final class PagelenBinding implements PageRequestBinding<TestRequest, Kind> {

        @Override
        public Kind none() {
            return Kind.NONE;
        }

        @Override
        public Kind kindOf(final TestRequest request) {
            return request instanceof TestRequest.Page ? Kind.PAGE : Kind.NONE;
        }

        @Override
        public OptionalInt pageSize(final TestRequest request) {
            return request instanceof TestRequest.Page page && page.size() != null
                    ? OptionalInt.of(page.size())
                    : OptionalInt.empty();
        }

        @Override
        public void addQuery(final TestRequest request, final Map<String, String> query) {
            if (request instanceof TestRequest.Page page) {
                query.put("page", String.valueOf(page.page()));
            }
        }

        @Override
        public int firstPage(final TestRequest request) {
            return request instanceof TestRequest.Page page ? page.page() : 1;
        }

        @Override
        public String pageSizeParameter() {
            return "pagelen";
        }
    }
}
