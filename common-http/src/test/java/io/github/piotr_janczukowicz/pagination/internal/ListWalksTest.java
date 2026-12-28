package io.github.piotr_janczukowicz.pagination.internal;

import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.API;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.JSON;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.envelopeOf;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.executor;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.page;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.pageQuery;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.shape;
import static io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.start;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationException;
import io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException;
import io.github.piotr_janczukowicz.pagination.PaginationLoopException;
import io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.Envelope;
import io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.ItemPage;
import io.github.piotr_janczukowicz.pagination.internal.WalkFixtures.Kind;
import io.github.piotr_janczukowicz.test.http.HttpResponses;
import io.github.piotr_janczukowicz.test.http.LinkHeaders;
import io.github.piotr_janczukowicz.test.http.ScriptedTransport;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import io.github.piotr_janczukowicz.testsupport.model.TestItem;
import io.github.piotr_janczukowicz.testsupport.model.TestItemList;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class ListWalksTest {

    private static final NextPage<PageBody<TestItem, Void>> LINK = NextPages.link();
    private static final NextPage<PageBody<TestItem, Envelope>> BODY_LINK =
            NextPages.bodyLink(body -> envelopeOf(body).next());

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<ListWalks> constructor = ListWalks.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void start_shouldRequestTheFirstPageWithThePageParametersAndSize_whenAPageQueryIsGiven() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[{\"id\":1}]"));

        final ItemPage first;
        try (HttpClient client = executor(scripted)) {
            first = start(
                    client,
                    PaginationConfiguration.builder().perPage(50).build(),
                    new PageTarget("/items", Map.of("state", List.of("open")), HttpHeaders.empty()),
                    pageQuery(1),
                    shape(),
                    LINK);
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).uri().getRawPath()).isEqualTo("/v1/items");
            softly.assertThat(scripted.request(0).uri().getRawQuery()).isEqualTo("state=open&page=1&per_page=50");
            softly.assertThat(first.items()).containsExactly(new TestItem(1));
            softly.assertThat(first.pageCount()).isEqualTo(1);
        });
    }

    @Test
    void start_shouldSendOnlyTheBaseQuery_whenTheQueryAsksForNoPaging() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        try (HttpClient client = executor(scripted)) {
            start(
                    client,
                    PaginationConfiguration.defaults(),
                    new PageTarget("/items", Map.of("owned", List.of("true")), HttpHeaders.empty()),
                    new PageQuery(Map.of(), OptionalInt.empty(), true, 1),
                    shape(),
                    LINK);
        }

        assertThat(scripted.request(0).uri().getRawQuery()).isEqualTo("owned=true");
    }

    @Test
    void start_shouldUseTheExplicitPageSize_whenTheQueryNamesOne() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        try (HttpClient client = executor(scripted)) {
            start(
                    client,
                    PaginationConfiguration.builder().perPage(50).build(),
                    new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    new PageQuery(Map.of("page", "1"), OptionalInt.of(10), false, 1),
                    shape(),
                    LINK);
        }

        assertThat(scripted.request(0).uri().getRawQuery()).isEqualTo("page=1&per_page=10");
    }

    @Test
    void start_shouldBoundTheConfiguredPageSize_whenItIsAboveTheMaximumOfTheShape() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        try (HttpClient client = executor(scripted)) {
            start(
                    client,
                    PaginationConfiguration.builder().perPage(100).build(),
                    new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    pageQuery(1),
                    shape().withMaxPerPage(30),
                    LINK);
        }

        assertThat(scripted.request(0).uri().getRawQuery()).isEqualTo("page=1&per_page=30");
    }

    @Test
    void start_shouldRefuseTheQuery_whenItsPageSizeIsAboveTheMaximumOfTheShape() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(
                    client,
                    PaginationConfiguration.defaults(),
                    new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    new PageQuery(Map.of(), OptionalInt.of(31), false, 1),
                    shape().withMaxPerPage(30),
                    LINK));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("perPage must be at most 30");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void start_shouldSendNoPageSize_whenTheShapeSendsNone() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        try (HttpClient client = executor(scripted)) {
            start(
                    client,
                    PaginationConfiguration.defaults(),
                    new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    pageQuery(1),
                    shape().withoutPerPage(),
                    LINK);
        }

        assertThat(scripted.request(0).uri().getRawQuery()).isEqualTo("page=1");
    }

    @Test
    void start_shouldRefuseTheQuery_whenTheTargetQueryAlreadyHoldsAPageParameter() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(
                    client,
                    PaginationConfiguration.defaults(),
                    new PageTarget("/items", Map.of("page", List.of("4")), HttpHeaders.empty()),
                    pageQuery(1),
                    shape(),
                    LINK));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("page");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void next_shouldFollowTheLinkThroughEveryPage_whenEachPageNamesTheNextOne() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1},{\"id\":2}]", "Link", LinkHeaders.next(API + "/items?page=2&per_page=2")),
                page("[{\"id\":3},{\"id\":4}]", "Link", LinkHeaders.next(API + "/items?page=3&per_page=2")),
                page("[{\"id\":5}]", "Link", "<" + API + "/items?page=1&per_page=2>; rel=\"first\""));

        final List<ItemPage> pages;
        try (HttpClient client = executor(scripted)) {
            pages = start(client, "/items", LINK).pages().toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(pages).extracting(ItemPage::pageCount).containsExactly(1, 2, 3);
            softly.assertThat(pages.stream().flatMap(item -> item.items().stream()))
                    .extracting(TestItem::id)
                    .containsExactly(1L, 2L, 3L, 4L, 5L);
            softly.assertThat(scripted.calls()).isEqualTo(3);
        });
    }

    @Test
    void next_shouldResolveARelativeLinkAndKeepTheEncodedPath_whenTheLinkIsNotAbsolute() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next("/v1/groups/a%2Fb/items?page=2&per_page=100")),
                page("[]"));

        try (HttpClient client = executor(scripted)) {
            start(client, "/groups/a%2Fb/items", LINK).next();
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(1).uri().getRawPath()).isEqualTo("/v1/groups/a%2Fb/items");
            softly.assertThat(scripted.request(1).uri().getRawQuery()).isEqualTo("page=2&per_page=100");
        });
    }

    @Test
    void next_shouldSendTheHeadersOfTheTargetOnEveryPage_whenTheTargetCarriesOverlayHeaders() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2")), page("[{\"id\":2}]"));

        try (HttpClient client = executor(scripted)) {
            start(
                            client,
                            PaginationConfiguration.defaults(),
                            new PageTarget("/items", Map.of(), HttpHeaders.of("X-On-Behalf", "alice")),
                            pageQuery(1),
                            shape(),
                            LINK)
                    .all();
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).headers().get("X-On-Behalf")).hasValue("alice");
            softly.assertThat(scripted.request(1).headers().get("X-On-Behalf")).hasValue("alice");
        });
    }

    @Test
    void start_shouldRefuseABodyLink_whenItLeavesTheBaseOrigin() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("{\"values\":[{\"id\":1}],\"next\":\"https://other.test/v1/items\"}"), page("{\"values\":[]}"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(client, pageQuery(1), BODY_LINK);
            thrown = catchThrowable(first::next);
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(PaginationException.class)
                    .hasMessage("The next page is outside the API base URI: https://other.test/v1/items; its scheme,"
                            + " host or port differs from the base URI: configure the client with the host name the"
                            + " server answers with, which a proxy may change");
            softly.assertThat(scripted.calls()).isEqualTo(1);
        });
    }

    @Test
    void start_shouldRefuseABodyLink_whenItWasAlreadyFollowed() {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("{\"values\":[{\"id\":1}],\"next\":\"" + API + "/items?page=2\"}"),
                page("{\"values\":[{\"id\":2}],\"next\":\"" + API + "/items?page=2\"}"),
                page("{\"values\":[]}"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(client, pageQuery(1), BODY_LINK).all());
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationLoopException.class);
            softly.assertThat(scripted.calls()).isEqualTo(2);
        });
    }

    @Test
    void start_shouldWalkByOffset_whenTheBodyNamesNextOffsets() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("{\"values\":[{\"id\":1},{\"id\":2}],\"isLastPage\":false,\"nextPageStart\":2}"),
                page("{\"values\":[{\"id\":3},{\"id\":4}],\"isLastPage\":false,\"nextPageStart\":4}"),
                page("{\"values\":[{\"id\":5}],\"isLastPage\":true,\"nextPageStart\":6}"),
                page("{\"values\":[]}"));
        final NextPage<PageBody<TestItem, Envelope>> byOffset =
                NextPages.bodyOffset(body -> envelopeOf(body).isLastPage(), ListWalksTest::nextPageStart, "start");

        final List<TestItem> items;
        try (HttpClient client = executor(scripted)) {
            items = start(client, new PageQuery(Map.of("start", "0"), OptionalInt.empty(), false, 1), byOffset)
                    .all();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).extracting(TestItem::id).containsExactly(1L, 2L, 3L, 4L, 5L);
            softly.assertThat(scripted.requests())
                    .extracting(request -> request.uri().getRawQuery())
                    .containsExactly("start=0&per_page=100", "per_page=100&start=2", "per_page=100&start=4");
        });
    }

    @Test
    void next_shouldRefuseALinkWithAnotherSchemeAndExplainWhy_whenTheHostIsTheSame() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next("http://api.example.test/v1/items?page=2")), page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(client, "/items", LINK);
            thrown = catchThrowable(first::next);
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(PaginationException.class)
                    .hasMessageContaining("outside the API base URI")
                    .hasMessageContaining("configure the client with the host name the server answers with");
            softly.assertThat(scripted.calls()).isEqualTo(1);
        });
    }

    @Test
    void next_shouldRefuseALinkToAnotherHostWithoutQuotingItsQuery_whenTheLinkLeavesTheApi() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page(
                        "[{\"id\":1}]",
                        "Link",
                        LinkHeaders.next("https://other.example.test/v1/items?page=2&access=secret")),
                page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(client, "/items", LINK);
            thrown = catchThrowable(first::next);
        }

        assertThat(thrown)
                .isInstanceOf(PaginationException.class)
                .hasMessageContaining("outside the API base URI")
                .hasMessageNotContaining("secret");
    }

    @Test
    void next_shouldRefuseALinkOutsideTheApiPathWithoutAHint_whenTheOriginIsTheSame() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next("https://api.example.test/other/items?page=2")),
                page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(client, "/items", LINK);
            thrown = catchThrowable(first::next);
        }

        assertThat(thrown)
                .isInstanceOf(PaginationException.class)
                .hasMessageContaining("outside the API base URI")
                .hasMessageNotContaining("host name the server answers with");
    }

    @Test
    void next_shouldFail_whenARelativeLinkCannotBeResolved() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next("//host:99999/v1/items?page=2")), page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(client, "/items", LINK);
            thrown = catchThrowable(first::next);
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(PaginationException.class)
                    .hasMessageContaining("cannot be resolved");
            softly.assertThat(scripted.calls()).isEqualTo(1);
        });
    }

    @Test
    void next_shouldThrowALoopException_whenALinkPointsBackAtTheFirstRequest() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?per_page=100&page=1")), page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(client, "/items", LINK);
            thrown = catchThrowable(first::next);
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationLoopException.class);
            softly.assertThat(scripted.calls()).isEqualTo(1);
        });
    }

    @Test
    void next_shouldThrowALoopException_whenTwoPagesNameEachOther() {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2")),
                page("[{\"id\":2}]", "Link", LinkHeaders.next(API + "/items?per_page=100&page=1")),
                page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(client, "/items", LINK).all());
        }

        assertThat(thrown).isInstanceOf(PaginationLoopException.class);
    }

    @Test
    void next_shouldThrowALimitException_whenTheMaxPagesWereRead() {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2")),
                page("[{\"id\":2}]", "Link", LinkHeaders.next(API + "/items?page=3")),
                page("[{\"id\":3}]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(
                            client,
                            PaginationConfiguration.builder().maxPages(2).build(),
                            new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                            pageQuery(1),
                            shape(),
                            LINK)
                    .all());
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationLimitExceededException.class);
            softly.assertThat(scripted.calls()).isEqualTo(2);
        });
    }

    @Test
    void next_shouldReplaceThePageOfTheQuery_whenTheRuleFallsBackToTheHeaderAndTheQueryHoldsOne() throws IOException {
        final ScriptedTransport scripted =
                ScriptedTransport.replying(page("[{\"id\":1}]", "X-Next", "4"), page("[{\"id\":2}]"));

        final List<TestItem> items;
        try (HttpClient client = executor(scripted)) {
            items = start(
                            client,
                            PaginationConfiguration.defaults(),
                            new PageTarget("/items", Map.of("page", List.of("3")), HttpHeaders.empty()),
                            new PageQuery(Map.of(), OptionalInt.empty(), true, 1),
                            shape(),
                            NextPages.linkThenHeader("X-Next", "page"))
                    .all();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).extracting(TestItem::id).containsExactly(1L, 2L);
            softly.assertThat(scripted.request(0).uri().getRawQuery()).isEqualTo("page=3");
            softly.assertThat(scripted.request(1).uri().getRawQuery()).isEqualTo("page=4");
        });
    }

    @Test
    void next_shouldKeepTheParametersOfTheLinkedPage_whenTheRuleFallsBackToTheHeaderAfterALink() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2&per_page=100&cursor=ab%2Bc")),
                page("[{\"id\":2}]", "X-Next", "3"),
                page("[{\"id\":3}]"));

        try (HttpClient client = executor(scripted)) {
            start(client, "/items", NextPages.linkThenHeader("X-Next", "page")).all();
        }

        assertThat(scripted.request(2).uri().getRawQuery()).isEqualTo("per_page=100&cursor=ab%2Bc&page=3");
    }

    @Test
    void next_shouldResolveARelativeLinkAgainstTheFollowedLink_whenTheWalkContinues() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/more/list?page=2")),
                page("[{\"id\":2}]", "Link", LinkHeaders.next("next?page=3")),
                page("[{\"id\":3}]"));

        try (HttpClient client = executor(scripted)) {
            start(client, "/items", LINK).all();
        }

        assertThat(scripted.request(2).uri()).hasToString(API + "/more/next?page=3");
    }

    @Test
    void next_shouldRemainRetryable_whenTheDecoderFailsOnALaterPage() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2")),
                page("{\"id\":2}"),
                page("[{\"id\":2}]"));

        final Throwable thrown;
        final Optional<ItemPage> second;
        final ItemPage first;
        try (HttpClient client = executor(scripted)) {
            first = start(client, "/items", LINK);
            thrown = catchThrowable(first::next);
            second = first.next();
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(JsonDecodeException.class);
            softly.assertThat(second).isPresent();
            softly.assertThat(scripted.request(2).uri())
                    .isEqualTo(scripted.request(1).uri());
        });
    }

    @Test
    void next_shouldReturnEmpty_whenTheMaxPagesAreReadAndThereIsNoNextLink() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2")), page("[{\"id\":2}]"));

        final List<TestItem> items;
        final Optional<ItemPage> after;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(
                    client,
                    PaginationConfiguration.builder().maxPages(2).build(),
                    new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    pageQuery(1),
                    shape(),
                    LINK);
            final ItemPage second = first.next().orElseThrow();
            items = second.items();
            after = second.next();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).containsExactly(new TestItem(2));
            softly.assertThat(after).isEmpty();
        });
    }

    @Test
    void stream_shouldNotRequestAPageItDoesNotNeed_whenTheCallerStopsEarly() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1},{\"id\":2}]", "Link", LinkHeaders.next(API + "/items?page=2")), page("[{\"id\":3}]"));

        final List<TestItem> items;
        try (HttpClient client = executor(scripted)) {
            items = start(client, "/items", LINK).stream().limit(2).toList();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).hasSize(2);
            softly.assertThat(scripted.calls()).isEqualTo(1);
        });
    }

    @Test
    void next_shouldRefuseAPageTheWalkHasMovedPast_whenAnEarlierPageIsAdvancedAgain() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2")), page("[{\"id\":2}]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            final ItemPage first = start(client, "/items", LINK);
            first.next();
            thrown = catchThrowable(first::next);
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("not the latest of its walk")
                    .hasMessageContaining("advance from the page that next() returned last");
            softly.assertThat(scripted.calls()).isEqualTo(2);
        });
    }

    @Test
    void start_shouldReadAnEmptyPage_whenTheAnswerIsNoContent() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(204, null));

        final ItemPage first;
        try (HttpClient client = executor(scripted)) {
            first = start(client, "/items", LINK);
        }

        assertSoftly(softly -> {
            softly.assertThat(first.items()).isEmpty();
            softly.assertThat(first.totalCount()).isNull();
        });
    }

    @Test
    void next_shouldFollowTheLinkOfANoContentPage_whenTheAnswerCarriesOne() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                HttpResponses.response(204, null, "Link", LinkHeaders.next(API + "/items?page=2")),
                page("[{\"id\":9}]"));

        final List<TestItem> items;
        try (HttpClient client = executor(scripted)) {
            items = start(client, "/items", LINK).all();
        }

        assertThat(items).containsExactly(new TestItem(9));
    }

    @Test
    void start_shouldReadTheTotalOfANoContentPage_whenTheDecoderReadsItFromAHeader() throws IOException {
        final ScriptedTransport scripted =
                ScriptedTransport.replying(HttpResponses.response(204, null, "X-Total", "0"));
        final ListShape<Kind, TestItem, Void> counted = ListShape.of(
                Kind.NONE,
                Set.of(Kind.PAGE),
                PageDecoders.array(JsonTypes.listOf(TestItem.class), "X-Total"),
                PaginationConfiguration.MAX_PER_PAGE);

        final ItemPage first;
        try (HttpClient client = executor(scripted)) {
            first = start(
                    client,
                    PaginationConfiguration.defaults(),
                    new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    pageQuery(1),
                    counted,
                    LINK);
        }

        assertThat(first.totalCount()).isZero();
    }

    @Test
    void start_shouldFail_whenASuccessfulAnswerHasNoBody() {
        final ScriptedTransport scripted = ScriptedTransport.replying(HttpResponses.response(200, null));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(client, "/items", LINK));
        }

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("no body");
    }

    @Test
    void start_shouldFail_whenTheBodyIsNotAnArray() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("{\"id\":1}"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> start(client, "/items", LINK));
        }

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("must be a JSON array");
    }

    @Test
    void next_shouldHandTheRuleWhatWasRead_whenAPageWasRead() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1},{\"id\":2}]", "X-Total", "3"), page("[{\"id\":3}]", "X-Total", "3"));
        final List<PageRead<PageBody<TestItem, Void>>> reads = new ArrayList<>();
        final NextPage<PageBody<TestItem, Void>> recording = read -> {
            reads.add(read);
            return reads.size() == 1 ? NextPage.Next.at(read.uriWith(Map.of("page", "2"))) : NextPage.Next.end("done");
        };

        try (HttpClient client = executor(scripted)) {
            start(
                            client,
                            PaginationConfiguration.builder().perPage(20).build(),
                            new PageTarget("/items", Map.of("q", List.of("1")), HttpHeaders.empty()),
                            new PageQuery(Map.of("page", "5"), OptionalInt.empty(), false, 5),
                            shape(),
                            recording)
                    .all();
        }

        assertSoftly(softly -> {
            softly.assertThat(reads).hasSize(2);
            softly.assertThat(reads.getFirst().pageCount()).isEqualTo(1);
            softly.assertThat(reads.getFirst().itemsSeen()).isEqualTo(2);
            softly.assertThat(reads.getFirst().firstPage()).isEqualTo(5);
            softly.assertThat(reads.getFirst().perPage()).isEqualTo(20);
            softly.assertThat(reads.getFirst().uri().toString()).isEqualTo(API + "/items?q=1&page=5&per_page=20");
            softly.assertThat(reads.getFirst().response().statusCode()).isEqualTo(200);
            softly.assertThat(reads.getFirst().body().items()).hasSize(2);
            softly.assertThat(reads.get(1).pageCount()).isEqualTo(2);
            softly.assertThat(reads.get(1).itemsSeen()).isEqualTo(3);
            softly.assertThat(reads.get(1).uri().toString()).isEqualTo(API + "/items?q=1&page=2&per_page=20");
            softly.assertThat(scripted.request(1).uri().toString()).isEqualTo(API + "/items?q=1&page=2&per_page=20");
        });
    }

    @Test
    void next_shouldWalkAnOffsetListFromTheBody_whenTheRuleCountsTheItemsSeen() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("{\"items\":[{\"id\":1},{\"id\":2}],\"total\":5}"),
                page("{\"items\":[{\"id\":3},{\"id\":4}],\"total\":5}"),
                page("{\"items\":[{\"id\":5}],\"total\":5}"));
        final ListShape<Kind, TestItem, Void> offsetShape = ListShape.of(
                        Kind.NONE,
                        Set.of(Kind.CURSOR),
                        PageDecoders.wrapped(
                                JsonTypes.of(TestItemList.class), TestItemList::items, TestItemList::total),
                        PaginationConfiguration.MAX_PER_PAGE)
                .withoutPerPage();
        final NextPage<PageBody<TestItem, Void>> byOffset = read -> {
            final int following = read.firstPage() + read.itemsSeen();
            final Integer total = read.body().totalCount();
            return total == null || following > total
                    ? NextPage.Next.end("the body shows no results beyond this page")
                    : NextPage.Next.at(read.uriWith(Map.of("offset", String.valueOf(following))));
        };

        final List<TestItem> items;
        try (HttpClient client = executor(scripted)) {
            items = start(
                            client,
                            PaginationConfiguration.defaults(),
                            new PageTarget("/people", Map.of(), HttpHeaders.empty()),
                            new PageQuery(Map.of("offset", "1"), OptionalInt.empty(), false, 1),
                            offsetShape,
                            byOffset)
                    .all();
        }

        assertSoftly(softly -> {
            softly.assertThat(items).extracting(TestItem::id).containsExactly(1L, 2L, 3L, 4L, 5L);
            softly.assertThat(scripted.requests())
                    .extracting(request -> request.uri().getRawQuery())
                    .containsExactly("offset=1", "offset=3", "offset=5");
        });
    }

    @Test
    void next_shouldLogTheLoadedPageAndTheEnd_whenDebugIsOn() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(
                page("[{\"id\":1}]", "Link", LinkHeaders.next(API + "/items?page=2&token=secret")),
                page("[{\"id\":2}]"));

        final List<String> logs;
        try (LogCaptor captor = LogCaptor.forClass(ListWalks.class);
                HttpClient client = executor(scripted)) {
            captor.setLogLevelToDebug();
            start(client, "/items", LINK).all();
            logs = captor.getDebugLogs();
        }

        assertThat(logs)
                .anySatisfy(
                        line -> assertThat(line).contains("Loading page 2 of").doesNotContain("secret"))
                .anySatisfy(line -> assertThat(line)
                        .contains("No page after page 2 of")
                        .contains("there is no Link header")
                        .doesNotContain("secret"));
    }

    @Test
    void withPageParameters_shouldAddThePageParametersAndTheConfiguredSize_whenTheQueryAsksForAPage() {
        final HttpCall call = HttpCall.get("/items").withQuery(Map.of("state", "open"));

        final HttpCall result = ListWalks.withPageParameters(
                call,
                pageQuery(2),
                PaginationConfiguration.builder().perPage(25).build());

        assertThat(result.query())
                .containsExactly(
                        Map.entry("state", List.of("open")),
                        Map.entry("page", List.of("2")),
                        Map.entry("per_page", List.of("25")));
    }

    @Test
    void pageQuery_shouldCollectTheParametersThatTheConsumerAdds_whenBuildingTheQuery() {
        final PageQuery query = ListWalks.pageQuery(
                parameters -> {
                    parameters.put("page", "4");
                    parameters.put("sort", "name");
                },
                OptionalInt.of(20),
                false,
                4);

        assertSoftly(softly -> {
            softly.assertThat(query.parameters()).containsExactly(Map.entry("page", "4"), Map.entry("sort", "name"));
            softly.assertThat(query.perPage()).hasValue(20);
            softly.assertThat(query.isNone()).isFalse();
            softly.assertThat(query.firstPage()).isEqualTo(4);
        });
    }

    @Test
    void pageQuery_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> ListWalks.pageQuery(null, OptionalInt.empty(), false, 1)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("addQuery");
            softly.assertThat(catchThrowable(() -> ListWalks.pageQuery(parameters -> {}, null, false, 1)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("perPage");
        });
    }

    @Test
    void pageParameters_shouldAddThePageParameters_whenTheKindIsAccepted() {
        final HttpCall call = HttpCall.get("/items").withQuery(Map.of("state", "open"));

        final HttpCall result = ListWalks.pageParameters(
                call, Kind.PAGE, Kind.NONE, Set.of(Kind.PAGE), pageQuery(2), PaginationConfiguration.defaults());

        assertThat(result.query())
                .containsExactly(
                        Map.entry("state", List.of("open")),
                        Map.entry("page", List.of("2")),
                        Map.entry("per_page", List.of("100")));
    }

    @Test
    void pageParameters_shouldAcceptTheKindWithoutPaging_whenItIsNotListedAmongTheKinds() {
        final HttpCall call = HttpCall.get("/items");

        final HttpCall result = ListWalks.pageParameters(
                call,
                Kind.NONE,
                Kind.NONE,
                Set.of(),
                new PageQuery(Map.of(), OptionalInt.empty(), true, 1),
                PaginationConfiguration.defaults());

        assertThat(result.query()).isEmpty();
    }

    @Test
    void pageParameters_shouldRefuse_whenTheKindIsNotAccepted() {
        final HttpCall call = HttpCall.get("/items");

        final Throwable thrown = catchThrowable(() -> ListWalks.pageParameters(
                call, Kind.CURSOR, Kind.NONE, Set.of(Kind.PAGE), pageQuery(1), PaginationConfiguration.defaults()));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not accept a CURSOR page request");
    }

    @Test
    void pageParameters_shouldThrowNullPointerException_whenTheCallIsNull() {
        final Throwable thrown = catchThrowable(() -> ListWalks.pageParameters(
                null, Kind.PAGE, Kind.NONE, Set.of(Kind.PAGE), pageQuery(1), PaginationConfiguration.defaults()));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("call");
    }

    @Test
    void start_shouldRequestTheFirstPageOfTheCall_whenTheCallIsAPlainGetAndTheKindIsSupported() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[{\"id\":1}]"));
        final HttpCall call =
                HttpCall.get("/items").withQuery(Map.of("state", "open")).withHeaders(HttpHeaders.of("X-Scope", "a"));

        final ItemPage first;
        try (HttpClient client = executor(scripted)) {
            first = ListWalks.start(
                    client,
                    JSON,
                    PaginationConfiguration.defaults(),
                    call,
                    Kind.PAGE,
                    false,
                    pageQuery(1),
                    shape(),
                    LINK,
                    ItemPage::new);
        }

        assertSoftly(softly -> {
            softly.assertThat(scripted.request(0).uri().getRawQuery()).isEqualTo("state=open&page=1&per_page=100");
            softly.assertThat(scripted.request(0).headers().get("X-Scope")).hasValue("a");
            softly.assertThat(first.items()).containsExactly(new TestItem(1));
        });
    }

    @Test
    void start_shouldRefuseTheCallBeforeTheKind_whenBothAreWrong() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));
        final HttpCall call = HttpCall.post("/items");

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> ListWalks.start(
                    client,
                    JSON,
                    PaginationConfiguration.defaults(),
                    call,
                    Kind.CURSOR,
                    false,
                    pageQuery(1),
                    shape(),
                    LINK,
                    ItemPage::new));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("must be a GET");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void start_shouldRefuseTheKind_whenTheShapeDoesNotAcceptIt() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));
        final HttpCall call = HttpCall.get("/items");

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> ListWalks.start(
                    client,
                    JSON,
                    PaginationConfiguration.defaults(),
                    call,
                    Kind.CURSOR,
                    false,
                    pageQuery(1),
                    shape(),
                    LINK,
                    ItemPage::new));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not accept a CURSOR page request");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void start_shouldRefuseAPageSize_whenTheShapeTakesNone() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));
        final HttpCall call = HttpCall.get("/items");

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> ListWalks.start(
                    client,
                    JSON,
                    PaginationConfiguration.defaults(),
                    call,
                    Kind.PAGE,
                    true,
                    pageQuery(1),
                    shape().withoutPerPage(),
                    LINK,
                    ItemPage::new));
        }

        assertSoftly(softly -> {
            softly.assertThat(thrown)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not accept a page size");
            softly.assertThat(scripted.calls()).isZero();
        });
    }

    @Test
    void start_shouldThrowNullPointerException_whenTheCallIsNull() {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> ListWalks.start(
                    client,
                    JSON,
                    PaginationConfiguration.defaults(),
                    null,
                    Kind.PAGE,
                    false,
                    pageQuery(1),
                    shape(),
                    LINK,
                    ItemPage::new));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("call");
    }

    @Test
    void withPageParameters_shouldAddNothing_whenTheQueryAsksForNoPaging() {
        final HttpCall call = HttpCall.get("/items").withQuery(Map.of("state", "open"));

        final HttpCall result = ListWalks.withPageParameters(
                call, new PageQuery(Map.of(), OptionalInt.empty(), true, 1), PaginationConfiguration.defaults());

        assertThat(result.query()).containsExactly(Map.entry("state", List.of("open")));
    }

    @Test
    void withPageParameters_shouldRefuse_whenThePageSizeIsAboveTheMaximum() {
        final HttpCall call = HttpCall.get("/items");
        final PageQuery query = new PageQuery(Map.of(), OptionalInt.of(101), false, 1);

        final Throwable thrown =
                catchThrowable(() -> ListWalks.withPageParameters(call, query, PaginationConfiguration.defaults()));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("perPage");
    }

    @Test
    void withPageParameters_shouldRefuse_whenTheCallQueryAlreadyHoldsAPageParameter() {
        final HttpCall call = HttpCall.get("/items").withQuery(Map.of("page", "3"));

        final Throwable thrown = catchThrowable(
                () -> ListWalks.withPageParameters(call, pageQuery(1), PaginationConfiguration.defaults()));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("page");
    }

    @Test
    void withPageParameters_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final HttpCall call = HttpCall.get("/items");

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(
                            () -> ListWalks.withPageParameters(null, pageQuery(1), PaginationConfiguration.defaults())))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("call");
            softly.assertThat(catchThrowable(
                            () -> ListWalks.withPageParameters(call, null, PaginationConfiguration.defaults())))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("query");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"executor", "codec", "pagination", "target", "query", "shape", "next", "factory"})
    void start_shouldThrowNullPointerException_whenAnArgumentIsNull(final String missing) {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("[]"));

        final Throwable thrown;
        try (HttpClient client = executor(scripted)) {
            thrown = catchThrowable(() -> ListWalks.startAt(
                    "executor".equals(missing) ? null : client,
                    "codec".equals(missing) ? null : JSON,
                    "pagination".equals(missing) ? null : PaginationConfiguration.defaults(),
                    "target".equals(missing) ? null : new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    "query".equals(missing) ? null : pageQuery(1),
                    "shape".equals(missing) ? null : shape(),
                    "next".equals(missing) ? null : LINK,
                    "factory".equals(missing) ? null : ItemPage::new));
        }

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining(missing);
    }

    @Test
    void start_shouldDecodeThroughTheCodecOfTheCaller_whenTheShapeUsesAWrappedBody() throws IOException {
        final ScriptedTransport scripted = ScriptedTransport.replying(page("{\"items\":[{\"id\":7}],\"total\":1}"));
        final ListShape<Kind, TestItem, Void> wrapped = ListShape.of(
                Kind.NONE,
                Set.of(Kind.PAGE),
                PageDecoders.wrapped(JsonTypes.of(TestItemList.class), TestItemList::items, TestItemList::total),
                PaginationConfiguration.MAX_PER_PAGE);

        final ItemPage first;
        try (HttpClient client = executor(scripted)) {
            first = start(
                    client,
                    PaginationConfiguration.defaults(),
                    new PageTarget("/items", Map.of(), HttpHeaders.empty()),
                    pageQuery(1),
                    wrapped,
                    LINK);
        }

        assertSoftly(softly -> {
            softly.assertThat(first.items()).containsExactly(new TestItem(7));
            softly.assertThat(first.totalCount()).isEqualTo(1);
        });
    }

    private static OptionalInt nextPageStart(final PageBody<TestItem, Envelope> body) {
        final Integer start = envelopeOf(body).nextPageStart();
        return start == null ? OptionalInt.empty() : OptionalInt.of(start);
    }
}
