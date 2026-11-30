package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.LINK;
import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.connectionReset;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.ResponseTooLargeException;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationException;
import io.github.piotr_janczukowicz.pagination.PaginationLimitExceededException;
import io.github.piotr_janczukowicz.pagination.PaginationLoopException;
import io.github.piotr_janczukowicz.test.http.LinkHeaders;
import io.github.piotr_janczukowicz.test.http.StubHttpServer;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.StubResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * What every client does when it walks a list: it follows the {@code Link} header page by page in order, resolves a
 * relative link against the request, sends an encoded cursor as the server wrote it, sends the headers of the call on
 * every page, refuses a link to another origin, requests a failed page again, stops at a loop or at the page limit,
 * requests a page only when the caller needs it, keeps a failed walk usable, and frees its request slot when a stream
 * ends early.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractListWalkIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    /** The second origin that links can lead to; its stubs and journal are reset before each test. */
    @RegisterExtension
    protected static final StubHttpServer OTHER = HTTP.secondOrigin();

    private static final String ITEMS = "/items";

    @Test
    protected final void all_shouldReadEveryPageInOrder_whenEachPageNamesTheNext() throws Exception {
        stubPages(3);
        final C client = client();

        final List<Long> ids = vendor().list(client, get(ITEMS)).all();

        final List<RecordedRequest> sent = requests();
        assertSoftly(softly -> {
            softly.assertThat(ids).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
            softly.assertThat(sent).hasSize(3);
            softly.assertThat(sent.stream().map(RecordedRequest::path).distinct())
                    .containsExactly(onServer(ITEMS));
        });
    }

    @Test
    protected final void next_shouldNumberThePages_whenTheWalkAdvances() throws Exception {
        stubPages(2);
        final C client = client();

        final WireList first = vendor().list(client, get(ITEMS));
        final WireList second = first.next().orElseThrow();
        final Optional<WireList> end = second.next();

        assertSoftly(softly -> {
            softly.assertThat(first.pageCount()).isEqualTo(1);
            softly.assertThat(second.pageCount()).isEqualTo(2);
            softly.assertThat(second.ids()).containsExactly(3L, 4L);
            softly.assertThat(end).isEmpty();
        });
    }

    @Test
    protected final void next_shouldEnd_whenTheLinkHasNoNextRelation() throws Exception {
        stub(GET, ITEMS, page(1).addHeader(LINK, "<" + link("/items?page=0") + ">; rel=\"prev\""));
        final C client = client();

        final Optional<WireList> next = vendor().list(client, get(ITEMS)).next();

        assertThat(next).isEmpty();
    }

    @Test
    protected final void next_shouldFollowTheNextRelation_whenTheLinkHasSeveralRelations() throws Exception {
        stub(
                GET,
                ITEMS,
                page(1).header(
                                LINK,
                                "<" + link("/items?page=0") + ">; rel=\"prev\", <" + link("/items?page=2")
                                        + ">; rel=\"next\", <" + link("/items?page=9") + ">; rel=\"last\""));
        stub(GET, ITEMS, Map.of("page", "2"), page(3));
        final C client = client();

        final List<Long> ids = vendor().list(client, get(ITEMS)).all();

        assertThat(ids).containsExactly(1L, 2L, 5L, 6L);
    }

    @Test
    protected final void next_shouldFollowTheNextRelation_whenTheLinkIsSplitOverTwoHeaderLines() throws Exception {
        stub(
                GET,
                ITEMS,
                page(1).addHeader(LINK, "<" + link("/items?page=0") + ">; rel=\"prev\"")
                        .addHeader(LINK, "<" + link("/items?page=2") + ">; rel=\"next\""));
        stub(GET, ITEMS, Map.of("page", "2"), page(3));
        final C client = client();

        final List<Long> ids = vendor().list(client, get(ITEMS)).all();

        assertThat(ids).containsExactly(1L, 2L, 5L, 6L);
    }

    @Test
    protected final void next_shouldResolveTheLink_whenItIsRelativeToTheHost() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, "<" + onServer("/items?page=2") + ">; rel=\"next\""));
        stub(GET, ITEMS, Map.of("page", "2"), page(2));
        final C client = client();

        final List<Long> ids = vendor().list(client, get(ITEMS)).all();

        assertThat(ids).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    protected final void next_shouldResolveTheLink_whenItIsRelativeToTheRequest() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, "<items?page=2>; rel=\"next\""));
        stub(GET, ITEMS, Map.of("page", "2"), page(2));
        final C client = client();

        final List<Long> ids = vendor().list(client, get(ITEMS)).all();

        assertThat(ids).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    protected final void next_shouldKeepTheEncodedPath_whenTheLinkNamesAnEncodedSegment() throws Exception {
        final String path = "/projects/a%2Fb/items";
        stub(GET, path, page(1).header(LINK, "<" + onServer(path + "?page=2") + ">; rel=\"next\""));
        stub(GET, path, Map.of("page", "2"), page(2));
        final C client = client();

        final List<Long> ids = vendor().list(client, get(path)).all();

        assertSoftly(softly -> {
            softly.assertThat(ids).containsExactly(1L, 2L, 3L, 4L);
            softly.assertThat(requests()).extracting(RecordedRequest::path).containsOnly(onServer(path));
        });
    }

    @Test
    protected final void next_shouldSendTheCursorAsTheServerEncodedIt_whenTheLinkCarriesEncodedCharacters()
            throws Exception {
        final String cursor = "a%2Bb%3D%2Fc%7Cd%20e";
        stub(GET, ITEMS, page(1).header(LINK, "<" + link("/items?cursor=" + cursor) + ">; rel=\"next\""));
        stub(GET, ITEMS, Map.of("cursor", "a+b=/c|d e"), page(2));
        final C client = client();

        final List<Long> ids = vendor().list(client, get(ITEMS)).all();

        assertSoftly(softly -> {
            softly.assertThat(ids).containsExactly(1L, 2L, 3L, 4L);
            softly.assertThat(requests().get(1).rawQuery()).isEqualTo("cursor=" + cursor);
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("credentialCases")
    protected final void next_shouldSendTheHeadersOfTheCallOnEveryPage_whenTheWalkFollowsALink(
            final CredentialCase<C> credentials) throws Exception {
        stubPages(3);
        final C client = client(credentials);

        vendor().list(client, get(ITEMS).withHeader("X-Call", "kept")).all();

        final List<RecordedRequest> sent = requests();
        assertSoftly(softly -> {
            softly.assertThat(sent).hasSize(3);
            for (final RecordedRequest request : sent) {
                softly.assertThat(request.header("X-Call"))
                        .as(request.rawQuery())
                        .contains("kept");
                credentials
                        .sentHeaders()
                        .forEach((name, value) ->
                                softly.assertThat(request.header(name)).as(name).contains(value));
            }
        });
    }

    @Test
    protected final void next_shouldRefuseTheLink_whenItNamesAnotherOriginUnderTheSamePath() throws Exception {
        final String foreign = OTHER.uri(onServer("/items?page=2&token=secret")).toString();
        stub(GET, ITEMS, page(1).header(LINK, LinkHeaders.next(foreign)));
        OTHER.stub(GET, onServer(ITEMS), page(2));
        final C client = client();
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable thrown = catchThrowable(first::next);

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationException.class);
            softly.assertThat(thrown.getMessage()).doesNotContain("secret");
            softly.assertThat(OTHER.requests()).isEmpty();
            softly.assertThat(requests()).hasSize(1);
        });
    }

    @Test
    protected final void next_shouldRefuseTheLink_whenItNamesAnotherHost() throws Exception {
        stub(
                GET,
                ITEMS,
                page(1).header(LINK, LinkHeaders.next("http://elsewhere.example.test/api?page=2&token=secret")));
        final C client = client();
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable thrown = catchThrowable(first::next);

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationException.class);
            softly.assertThat(thrown.getMessage()).doesNotContain("secret");
            softly.assertThat(requests()).hasSize(1);
        });
    }

    @Test
    protected final void next_shouldRefuseTheLink_whenItLeavesTheApiRoot() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, LinkHeaders.next(HTTP.uri("/outside?page=2"))));
        final C client = client();
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable thrown = catchThrowable(first::next);

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationException.class);
            softly.assertThat(requests()).hasSize(1);
        });
    }

    @Test
    protected final void next_shouldRequestThePageAgain_whenThePageFailedWithAServerError() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, LinkHeaders.next(link("/items?page=2"))));
        stub(GET, ITEMS, Map.of("page", "2"), status(500), page(2));
        final C client = client();
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable failure = catchThrowable(first::next);
        final Optional<WireList> second = first.next();

        assertSoftly(softly -> {
            softly.assertThat(failure).isInstanceOf(HttpException.class);
            softly.assertThat(second.orElseThrow().ids()).containsExactly(3L, 4L);
            softly.assertThat(requests()).hasSize(3);
        });
    }

    @Test
    protected final void next_shouldRequestThePageAgain_whenThePageFailedOnTheWire() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, LinkHeaders.next(link("/items?page=2"))));
        stub(GET, ITEMS, Map.of("page", "2"), connectionReset());
        final C client = client();
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable failure = catchThrowable(first::next);
        stub(GET, ITEMS, Map.of("page", "2"), page(2));
        final Optional<WireList> second = first.next();

        assertSoftly(softly -> {
            softly.assertThat(failure).isInstanceOf(IOException.class);
            softly.assertThat(second.orElseThrow().ids()).containsExactly(3L, 4L);
        });
    }

    @Test
    protected final void all_shouldThrowALoopException_whenALinkLeadsBackToAnEarlierPage() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, LinkHeaders.next(link("/items?page=2"))));
        stub(GET, ITEMS, Map.of("page", "2"), page(2).header(LINK, LinkHeaders.next(link("/items?page=3"))));
        stub(GET, ITEMS, Map.of("page", "3"), page(3).header(LINK, LinkHeaders.next(link("/items?page=2"))));
        final C client = client();
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable thrown = catchThrowable(first::all);

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationLoopException.class);
            softly.assertThat(requests()).hasSize(3);
        });
    }

    @Test
    protected final void all_shouldThrowALoopException_whenAPageLinksToItself() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, LinkHeaders.next(link("/items?page=2"))));
        stub(GET, ITEMS, Map.of("page", "2"), page(2).header(LINK, LinkHeaders.next(link("/items?page=2"))));
        final C client = client();
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable thrown = catchThrowable(first::all);

        assertThat(thrown).isInstanceOf(PaginationLoopException.class);
    }

    @Test
    protected final void all_shouldThrowTheLimitException_whenMorePagesExistThanTheMaximum() throws Exception {
        stubPages(3);
        final C client = client(WireOptions.defaults()
                .withPagination(PaginationConfiguration.builder().maxPages(2).build()));
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable thrown = catchThrowable(first::all);

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(PaginationLimitExceededException.class);
            softly.assertThat(requests()).hasSize(2);
        });
    }

    @Test
    protected final void all_shouldReadEveryPage_whenTheLastPageIsTheMaximum() throws Exception {
        stubPages(2);
        final C client = client(WireOptions.defaults()
                .withPagination(PaginationConfiguration.builder().maxPages(2).build()));

        final List<Long> ids = vendor().list(client, get(ITEMS)).all();

        assertThat(ids).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    protected final void stream_shouldRequestOnlyTheFirstPage_whenTheCallerTakesTheFirstItem() throws Exception {
        stubPages(3);
        final C client = client(slotOptions());

        final Optional<Long> first = vendor().list(client, get(ITEMS)).stream().findFirst();

        final int followUp = caller(client).send(get(ITEMS)).statusCode();
        assertSoftly(softly -> {
            softly.assertThat(first).contains(1L);
            softly.assertThat(followUp).isEqualTo(200);
            softly.assertThat(requests()).hasSize(2);
        });
    }

    @Test
    protected final void stream_shouldNotRequestAPageItDoesNotNeed_whenTheCallerStopsEarly() throws Exception {
        stubPages(3);
        final C client = client(slotOptions());

        final List<Long> ids =
                vendor().list(client, get(ITEMS)).stream().limit(3).collect(Collectors.toList());

        final int followUp = caller(client).send(get(ITEMS)).statusCode();
        assertSoftly(softly -> {
            softly.assertThat(ids).containsExactly(1L, 2L, 3L);
            softly.assertThat(followUp).isEqualTo(200);
            softly.assertThat(requests()).hasSize(3);
        });
    }

    @Test
    protected final void next_shouldThrowTooLarge_whenThePageExceedsTheBodyLimit() throws Exception {
        stub(GET, ITEMS, page(1).header(LINK, LinkHeaders.next(link("/items?page=2"))));
        stub(GET, ITEMS, Map.of("page", "2"), json("[{\"id\":3,\"text\":\"" + "x".repeat(600) + "\"}]"), page(2));
        final C client = client(WireOptions.defaults().withMaxResponseBytes(256));
        final WireList first = vendor().list(client, get(ITEMS));

        final Throwable failure = catchThrowable(first::next);
        final Optional<WireList> second = first.next();

        assertSoftly(softly -> {
            softly.assertThat(failure).isInstanceOf(ResponseTooLargeException.class);
            softly.assertThat(second.orElseThrow().ids()).containsExactly(3L, 4L);
        });
    }

    private static WireOptions slotOptions() {
        return WireOptions.defaults().withMaxConcurrentRequests(1).withMaxSlotWait(Duration.ofSeconds(2));
    }

    private void stubPages(final int pages) {
        for (int number = 1; number <= pages; number++) {
            final StubResponse response = page(number);
            if (number < pages) {
                response.header(LINK, LinkHeaders.next(link("/items?page=" + (number + 1))));
            }
            if (number == 1) {
                stub(GET, ITEMS, response);
            } else {
                stub(GET, ITEMS, Map.of("page", String.valueOf(number)), response);
            }
        }
    }

    private static StubResponse page(final int number) {
        final long first = 2L * number - 1;
        return json("[{\"id\":" + first + "},{\"id\":" + (first + 1) + "}]");
    }

    private String link(final String pathAndQuery) {
        return HTTP.uri(onServer(pathAndQuery)).toString();
    }
}
