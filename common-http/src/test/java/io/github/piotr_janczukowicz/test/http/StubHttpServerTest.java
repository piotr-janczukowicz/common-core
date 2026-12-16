package io.github.piotr_janczukowicz.test.http;

import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.emptyResponse;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.malformedChunk;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import io.github.piotr_janczukowicz.testsupport.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

@IntegrationTest
class StubHttpServerTest {

    @RegisterExtension
    static final StubHttpServer HTTP = new StubHttpServer();

    @RegisterExtension
    static final StubHttpServer OTHER = HTTP.secondOrigin();

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void stub_shouldAnswerOnlyTheMatchingQuery_whenAQueryIsGiven() throws Exception {
        HTTP.stub(GET, "/items", Map.of("page", "2"), status(200).body(bytes("two")));
        HTTP.stub(GET, "/items", Map.of("page", "3"), status(200).body(bytes("three")));

        final HttpResponse<String> two = get(HTTP.uri("/items?page=2"));
        final HttpResponse<String> three = get(HTTP.uri("/items?page=3&x=1"));
        final HttpResponse<String> none = get(HTTP.uri("/items"));

        assertSoftly(softly -> {
            softly.assertThat(two.body()).isEqualTo("two");
            softly.assertThat(three.body()).isEqualTo("three");
            softly.assertThat(none.statusCode()).isEqualTo(404);
        });
    }

    @Test
    void stub_shouldLetTheLaterStubWin_whenTheEarlierOneHasNoQuery() {
        HTTP.stub(GET, "/items", status(200).body(bytes("first")));
        HTTP.stub(GET, "/items", Map.of("page", "2"), status(200).body(bytes("second")));

        assertSoftly(softly -> {
            softly.assertThat(getUnchecked(HTTP.uri("/items")).body()).isEqualTo("first");
            softly.assertThat(getUnchecked(HTTP.uri("/items?page=2")).body()).isEqualTo("second");
        });
    }

    @Test
    void stub_shouldAnswerInSequence_whenSeveralResponsesAreGivenWithAQuery() throws Exception {
        HTTP.stub(GET, "/items", Map.of("page", "2"), status(500), status(200).body(bytes("ok")));

        final int first = get(HTTP.uri("/items?page=2")).statusCode();
        final HttpResponse<String> second = get(HTTP.uri("/items?page=2"));

        assertSoftly(softly -> {
            softly.assertThat(first).isEqualTo(500);
            softly.assertThat(second.body()).isEqualTo("ok");
        });
    }

    @Test
    void stub_shouldAnswerInSequence_whenSeveralResponsesAreGivenWithoutAQuery() throws Exception {
        HTTP.stub(GET, "/seq", status(429), status(200));

        final int first = get(HTTP.uri("/seq")).statusCode();
        final int second = get(HTTP.uri("/seq")).statusCode();

        assertThat(List.of(first, second)).containsExactly(429, 200);
    }

    @Test
    void header_shouldReplaceTheEarlierValue_whenCalledTwiceWithOneName() throws Exception {
        HTTP.stub(GET, "/h", status(200).header("X-Test", "one").header("X-Test", "two"));

        final HttpResponse<String> response = get(HTTP.uri("/h"));

        assertThat(response.headers().allValues("X-Test")).containsExactly("two");
    }

    @Test
    void header_shouldReplaceTheEarlierValue_whenTheNamesDifferInCase() throws Exception {
        HTTP.stub(GET, "/h", status(200).header("X-RateLimit-Remaining", "5").header("x-ratelimit-remaining", "4"));

        final HttpResponse<String> response = get(HTTP.uri("/h"));

        assertThat(response.headers().allValues("X-RateLimit-Remaining")).containsExactly("4");
    }

    @Test
    void header_shouldReplaceEveryValue_whenTheHeaderWasAddedBefore() throws Exception {
        HTTP.stub(
                GET,
                "/h",
                status(200)
                        .addHeader("Vary", "Accept")
                        .addHeader("vary", "Origin")
                        .header("Vary", "Host"));

        final HttpResponse<String> response = get(HTTP.uri("/h"));

        assertThat(response.headers().allValues("Vary")).containsExactly("Host");
    }

    @Test
    void addHeader_shouldAppendToTheHeaderValue_whenTheNamesDifferInCase() throws Exception {
        HTTP.stub(GET, "/h", status(200).addHeader("Link", "<a>; rel=\"prev\"").addHeader("link", "<b>; rel=\"next\""));

        final HttpResponse<String> response = get(HTTP.uri("/h"));

        assertThat(response.headers().allValues("Link")).containsExactly("<a>; rel=\"prev\"", "<b>; rel=\"next\"");
    }

    @Test
    void addHeader_shouldSendEveryValue_whenCalledSeveralTimes() throws Exception {
        HTTP.stub(
                GET,
                "/h",
                status(200)
                        .addHeader("Link", "<a>; rel=\"prev\"")
                        .addHeader("Link", "<b>; rel=\"next\"")
                        .addHeader("X-Other", "x"));

        final HttpResponse<String> response = get(HTTP.uri("/h"));

        assertSoftly(softly -> {
            softly.assertThat(response.headers().allValues("Link"))
                    .containsExactly("<a>; rel=\"prev\"", "<b>; rel=\"next\"");
            softly.assertThat(response.headers().allValues("X-Other")).containsExactly("x");
        });
    }

    @Test
    void addHeader_shouldAppendToTheHeaderValue_whenHeaderWasSetFirst() throws Exception {
        HTTP.stub(GET, "/h", status(200).header("Vary", "Accept").addHeader("Vary", "Origin"));

        final HttpResponse<String> response = get(HTTP.uri("/h"));

        assertThat(response.headers().allValues("Vary")).containsExactly("Accept", "Origin");
    }

    @Test
    void emptyResponse_shouldCloseWithoutAStatusLine_whenTheStubFaults() {
        HTTP.stub(GET, "/fault", emptyResponse());

        final Throwable thrown = catchThrowable(() -> get(HTTP.uri("/fault")));

        assertThat(thrown).isInstanceOf(IOException.class);
    }

    @Test
    void malformedChunk_shouldFailTheBodyRead_whenTheStubFaults() {
        HTTP.stub(GET, "/fault", malformedChunk());

        final Throwable thrown = catchThrowable(() -> {
            final HttpResponse<String> response = get(HTTP.uri("/fault"));
            assertThat(response.statusCode()).isEqualTo(200);
        });

        assertThat(thrown).isInstanceOf(IOException.class);
    }

    @Test
    void connectionReset_shouldFailTheExchange_whenTheStubResets() {
        HTTP.stub(GET, "/fault", StubHttpServer.connectionReset());

        final Throwable thrown = catchThrowable(() -> get(HTTP.uri("/fault")));

        assertThat(thrown).isInstanceOf(IOException.class);
    }

    @Test
    void gzipBody_shouldSendCompressedBytesWithTheEncodingHeader_whenGiven() throws Exception {
        final byte[] plain = "hello hello hello".repeat(20).getBytes(StandardCharsets.UTF_8);
        HTTP.stub(GET, "/zip", status(200).gzipBody(plain));
        final HttpRequest request = HttpRequest.newBuilder(HTTP.uri("/zip"))
                .header("Accept-Encoding", "gzip")
                .build();

        final HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());

        final byte[] inflated = gunzip(response.body());

        assertSoftly(softly -> {
            softly.assertThat(response.headers().firstValue("Content-Encoding")).contains("gzip");
            softly.assertThat(inflated).isEqualTo(plain);
        });
    }

    @Test
    void requests_shouldListTheRequestsOldestFirst_whenSeveralWereMade() throws Exception {
        HTTP.stub(GET, "/a", 200);
        HTTP.stub(POST, "/b", 200);
        get(HTTP.uri("/a?x=1&y=%2F"));
        final HttpRequest post = HttpRequest.newBuilder(HTTP.uri("/b"))
                .header("X-Token", "t")
                .POST(HttpRequest.BodyPublishers.ofString("payload"))
                .build();
        client.send(post, HttpResponse.BodyHandlers.discarding());

        final List<RecordedRequest> requests = HTTP.requests();

        assertSoftly(softly -> {
            softly.assertThat(requests).hasSize(2);
            softly.assertThat(requests.getFirst().method()).isEqualTo(GET);
            softly.assertThat(requests.getFirst().path()).isEqualTo("/a");
            softly.assertThat(requests.getFirst().rawQuery()).isEqualTo("x=1&y=%2F");
            softly.assertThat(requests.get(1).method()).isEqualTo(POST);
            softly.assertThat(requests.get(1).header("x-token")).contains("t");
            softly.assertThat(requests.get(1).bodyText()).isEqualTo("payload");
            softly.assertThat(requests.get(1).receivedAt())
                    .isAfterOrEqualTo(requests.getFirst().receivedAt());
        });
    }

    @Test
    void requests_shouldBeEmpty_whenTheServerWasReset() throws Exception {
        HTTP.stub(GET, "/a", 200);
        get(HTTP.uri("/a"));
        final int before = HTTP.requests().size();

        HTTP.beforeEach(null);

        assertSoftly(softly -> {
            softly.assertThat(before).isEqualTo(1);
            softly.assertThat(HTTP.requests()).isEmpty();
        });
    }

    @Test
    void requests_shouldListTheRequest_whenTheResponseIsStillDelayed() throws Exception {
        HTTP.stub(POST, "/slow", status(200).delay(Duration.ofSeconds(10)));
        final HttpRequest post = HttpRequest.newBuilder(HTTP.uri("/slow"))
                .POST(HttpRequest.BodyPublishers.ofString("payload"))
                .build();

        final CompletableFuture<HttpResponse<Void>> pending =
                client.sendAsync(post, HttpResponse.BodyHandlers.discarding());
        HTTP.awaitRequested(POST, "/slow", Duration.ofSeconds(8));
        final List<RecordedRequest> listed = HTTP.requests();
        final boolean isDone = pending.isDone();
        pending.cancel(true);

        assertSoftly(softly -> {
            softly.assertThat(listed).hasSize(1);
            softly.assertThat(isDone).isFalse();
        });
    }

    @Test
    void maxConcurrentRequests_shouldCountOverlappingRequests_whenResponsesAreDelayed() throws Exception {
        HTTP.stub(GET, "/slow", status(200).delay(Duration.ofMillis(400)));
        final HttpRequest get = HttpRequest.newBuilder(HTTP.uri("/slow")).GET().build();

        final List<CompletableFuture<HttpResponse<Void>>> pending = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            pending.add(client.sendAsync(get, HttpResponse.BodyHandlers.discarding()));
        }
        for (final CompletableFuture<HttpResponse<Void>> response : pending) {
            response.get(10, TimeUnit.SECONDS);
        }

        assertThat(HTTP.maxConcurrentRequests()).isEqualTo(3);
    }

    @Test
    void maxConcurrentRequests_shouldBeOne_whenRequestsFollowEachOther() throws Exception {
        HTTP.stub(GET, "/slow", status(200).delay(Duration.ofMillis(50)));
        final HttpRequest get = HttpRequest.newBuilder(HTTP.uri("/slow")).GET().build();

        for (int index = 0; index < 3; index++) {
            client.send(get, HttpResponse.BodyHandlers.discarding());
        }

        assertThat(HTTP.maxConcurrentRequests()).isEqualTo(1);
    }

    @Test
    void secondOrigin_shouldServeFromAnotherHostWithItsOwnStubs_whenTheFirstHasNone() throws Exception {
        OTHER.stub(GET, "/o", status(200).body(bytes("other")));

        final HttpResponse<String> here = get(HTTP.uri("/o"));
        final HttpResponse<String> there = get(OTHER.uri("/o"));

        assertSoftly(softly -> {
            softly.assertThat(OTHER.baseUri().getHost()).isEqualTo("localhost");
            softly.assertThat(here.statusCode()).isEqualTo(404);
            softly.assertThat(there.body()).isEqualTo("other");
        });
    }

    private HttpResponse<String> get(final URI uri) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getUnchecked(final URI uri) {
        try {
            return get(uri);
        } catch (final IOException failure) {
            throw new IllegalStateException(failure);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    private static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] gunzip(final byte[] compressed) throws IOException {
        try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            return in.readAllBytes();
        }
    }
}
