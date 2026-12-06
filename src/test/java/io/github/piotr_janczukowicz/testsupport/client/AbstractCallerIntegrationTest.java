package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.CONTENT_TYPE;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ETAG;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.IF_MODIFIED_SINCE;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.IF_NONE_MATCH;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.LOCATION;
import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.http.HttpMethod.PUT;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.malformedChunk;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpUpsertOutcome;
import io.github.piotr_janczukowicz.http.MultipartFormData;
import io.github.piotr_janczukowicz.http.NonRetryableIOException;
import io.github.piotr_janczukowicz.http.ResponseTooLargeException;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpAcceptedPolling;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpComputed;
import io.github.piotr_janczukowicz.http.client.HttpEmptyResponseException;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.client.HttpResourceApi;
import io.github.piotr_janczukowicz.http.client.HttpResult;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.json.JsonTypes;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import io.github.piotr_janczukowicz.testsupport.LoopbackHttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

/**
 * What every client does with one call: it sends the request and decodes the answer, maps an empty, malformed or
 * oversized answer to a failure, reads conditional and accepted answers, streams and downloads a body, encodes the path
 * and query, refuses a request outside its API root, retries nothing it must not retry and stops sending once it is
 * closed.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractCallerIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    private static final String ITEM = "/items/1";
    private static final String ITEM_JSON = "{\"id\":1,\"name\":\"first\"}";
    private static final String ETAG_VALUE = "\"abc123\"";

    @Test
    protected final void fetch_shouldDecodeTheBody_whenTheServerAnswersJson() throws Exception {
        stub(GET, ITEM, json(ITEM_JSON));
        final C client = client();

        final JsonNode item = caller(client).fetch(get(ITEM), JsonNode.class);

        assertThat(item.get("id").asLong()).isEqualTo(1);
    }

    @Test
    protected final void fetch_shouldThrowEmptyResponseException_whenNoContent() {
        stub(GET, ITEM, status(204));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(HttpEmptyResponseException.class);
    }

    @Test
    protected final void fetch_shouldThrowEmptyResponseException_whenAccepted() {
        stub(GET, ITEM, status(202));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(HttpEmptyResponseException.class);
    }

    @Test
    protected final void fetch_shouldThrowEmptyResponseException_whenOkResponseHasNoBody() {
        stub(GET, ITEM, status(200));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(HttpEmptyResponseException.class);
    }

    @Test
    protected final void fetchOptional_shouldBeEmpty_whenOkResponseHasNoBody() throws Exception {
        stub(GET, ITEM, status(200));
        final C client = client();

        final Optional<JsonNode> item = caller(client).fetchOptional(get(ITEM), JsonNode.class);

        assertThat(item).isEmpty();
    }

    @Test
    protected final void fetch_shouldThrowJsonDecodeException_whenBodyIsMalformed() {
        stub(GET, ITEM, json("{\"id\":"));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class);
    }

    @Test
    protected final void fetch_shouldThrowIllegalState_whenBodyIsJsonNull() {
        stub(GET, ITEM, json("null"));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), Map.class));

        assertThat(thrown).isInstanceOf(IllegalStateException.class);
    }

    @Test
    protected final void fetch_shouldThrowResponseTooLarge_whenTheBodyExceedsTheLimit() {
        stub(GET, ITEM, json("{\"text\":\"" + "x".repeat(500) + "\"}"));
        final C client = client(WireOptions.defaults().withMaxResponseBytes(64));

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(ResponseTooLargeException.class);
    }

    @Test
    protected final void fetch_shouldDecodeTheBody_whenTheResponseIsGzip() throws Exception {
        stub(GET, ITEM, json(ITEM_JSON).gzipBody(ITEM_JSON.getBytes(StandardCharsets.UTF_8)));
        final C client = client();

        final JsonNode item = caller(client).fetch(get(ITEM), JsonNode.class);

        assertThat(item.get("name").asText()).isEqualTo("first");
    }

    @Test
    protected final void fetch_shouldDecodeTheCachedBody_whenAGzipResponseIsServedFromTheCache() throws Exception {
        stub(
                GET,
                ITEM,
                json(ITEM_JSON).header(ETAG, ETAG_VALUE).gzipBody(ITEM_JSON.getBytes(StandardCharsets.UTF_8)),
                status(304).header(ETAG, ETAG_VALUE));
        final C client = client();

        final JsonNode first = caller(client).fetch(get(ITEM), JsonNode.class);
        final JsonNode second = caller(client).fetch(get(ITEM), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(first).isEqualTo(second);
            softly.assertThat(second.get("name").asText()).isEqualTo("first");
            softly.assertThat(requests().get(1).header(IF_NONE_MATCH)).contains(ETAG_VALUE);
        });
    }

    @Test
    protected final void find_shouldBeEmpty_whenTheServerAnswersNotFound() throws Exception {
        stub(GET, ITEM, status(404));
        final C client = client();

        final Optional<JsonNode> item = caller(client).find(get(ITEM), JsonNode.class);

        assertThat(item).isEmpty();
    }

    @Test
    protected final void find_shouldThrow_whenTheServerAnswersForbidden() {
        stub(GET, ITEM, status(403));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).find(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(HttpException.class);
        assertThat(((HttpException) thrown).statusCode()).isEqualTo(403);
    }

    @Test
    protected final void findOptional_shouldBeEmpty_whenTheServerAnswersNotFound() throws Exception {
        stub(GET, ITEM, status(404));
        final C client = client();

        final Optional<JsonNode> item = caller(client).findOptional(get(ITEM), JsonNode.class);

        assertThat(item).isEmpty();
    }

    @Test
    protected final void exists_shouldBeTrue_whenTheServerAnswersOk() throws Exception {
        stub(GET, ITEM, status(200));
        final C client = client();

        assertThat(caller(client).exists(get(ITEM))).isTrue();
    }

    @Test
    protected final void exists_shouldBeFalse_whenTheServerAnswersNotFound() throws Exception {
        stub(GET, ITEM, status(404));
        final C client = client();

        assertThat(caller(client).exists(get(ITEM))).isFalse();
    }

    @Test
    protected final void exists_shouldNotFollowTheRedirect_whenTheServerAnswersFound() {
        stub(
                GET,
                ITEM,
                status(302).header(LOCATION, HTTP.uri(onServer("/elsewhere")).toString()));
        stub(GET, "/elsewhere", status(200));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).exists(get(ITEM)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(302);
            softly.assertThat(requestCount(GET, "/elsewhere")).isZero();
        });
    }

    @Test
    protected final void send_shouldThrow_whenNotModifiedAnswersARequestWithoutAConditionalHeader() {
        stub(GET, ITEM, status(304));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(ITEM)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().apiException());
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(304);
        });
    }

    @Test
    protected final void fetchOptional_shouldBeEmpty_whenTheServerAnswersAcceptedOrNoContent() throws Exception {
        stub(GET, "/accepted", status(202));
        stub(GET, "/no-content", status(204));
        final C client = client();

        final Optional<JsonNode> accepted = caller(client).fetchOptional(get("/accepted"), JsonNode.class);
        final Optional<JsonNode> noContent = caller(client).fetchOptional(get("/no-content"), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(accepted).isEmpty();
            softly.assertThat(noContent).isEmpty();
        });
    }

    @Test
    protected final void fetchOptional_shouldThrowTheMappedException_whenTheServerAnswersNotFound() {
        stub(GET, ITEM, status(404));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetchOptional(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().notFoundException());
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(404);
        });
    }

    @Test
    protected final void fetchOptional_shouldSendTheEntityTagAndBeEmpty_whenTheServerAnswersNotModified()
            throws Exception {
        stub(GET, ITEM, status(304));
        final C client = client();

        final Optional<JsonNode> item =
                caller(client).fetchOptional(get(ITEM).withHeader(IF_NONE_MATCH, ETAG_VALUE), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(item).isEmpty();
            softly.assertThat(requests().getFirst().header(IF_NONE_MATCH)).contains(ETAG_VALUE);
        });
    }

    @Test
    protected final void fetchOptional_shouldSendIfModifiedSinceVerbatim_whenTheHeaderIsSet() throws Exception {
        stub(GET, ITEM, status(304));
        final String since = "Wed, 21 Oct 2015 07:28:00 GMT";
        final C client = client();

        final Optional<JsonNode> item =
                caller(client).fetchOptional(get(ITEM).withHeader(IF_MODIFIED_SINCE, since), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(item).isEmpty();
            softly.assertThat(requests().getFirst().header(IF_MODIFIED_SINCE)).contains(since);
        });
    }

    @Test
    protected final void fetchOptional_shouldDecodeTheTypedList_whenTheBodyIsPresent() throws Exception {
        stub(GET, "/items", json("[{\"id\":1},{\"id\":2}]"));
        final C client = client();

        final Optional<List<JsonNode>> items =
                caller(client).fetchOptional(get("/items"), JsonTypes.listOf(JsonNode.class));

        assertThat(items)
                .hasValueSatisfying(list -> assertThat(list)
                        .extracting(node -> node.get("id").asInt())
                        .containsExactly(1, 2));
    }

    @Test
    protected final void fetchWithResponse_shouldDecodeTheTypedList_whenTheConditionalMissesAndHits() throws Exception {
        stub(GET, "/items", json("[{\"id\":1}]"), status(304));
        final C client = client();

        final HttpResult<List<JsonNode>> fresh =
                caller(client).fetchWithResponse(get("/items"), JsonTypes.listOf(JsonNode.class));
        final HttpResult<List<JsonNode>> notModified = caller(client)
                .fetchWithResponse(
                        get("/items").withHeader(IF_NONE_MATCH, ETAG_VALUE), JsonTypes.listOf(JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(fresh.value())
                    .hasValueSatisfying(list -> assertThat(list)
                            .extracting(node -> node.get("id").asInt())
                            .containsExactly(1));
            softly.assertThat(fresh.isNotModified()).isFalse();
            softly.assertThat(notModified.isNotModified()).isTrue();
            softly.assertThat(notModified.value()).isEmpty();
        });
    }

    @Test
    protected final void fetchWithResponse_shouldExposeEtagAndNotModified_whenConditionalHits() throws Exception {
        stub(GET, ITEM, status(304).header(ETAG, ETAG_VALUE));
        final C client = client();

        final HttpResult<JsonNode> result =
                caller(client).fetchWithResponse(get(ITEM).withHeader(IF_NONE_MATCH, ETAG_VALUE), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(result.value()).isEmpty();
            softly.assertThat(result.etag()).contains(ETAG_VALUE);
            softly.assertThat(result.isNotModified()).isTrue();
        });
    }

    @Test
    protected final void fetch_shouldThrowApiException_whenNotModifiedIsNotExpected() {
        stub(GET, ITEM, status(304));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().apiException());
            softly.assertThat(thrown).isNotInstanceOf(HttpEmptyResponseException.class);
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(304);
        });
    }

    @Test
    protected final void awaitFetch_shouldBeReady_whenAcceptedAnswersEndInOk() throws Exception {
        stub(GET, ITEM, status(202), status(202), json(ITEM_JSON));
        final C client = client();

        final HttpComputed<JsonNode> computed =
                caller(client).awaitFetch(get(ITEM), JsonNode.class, new HttpAcceptedPolling(5, Duration.ofMillis(1)));

        assertSoftly(softly -> {
            softly.assertThat(computed.isReady()).isTrue();
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(3);
        });
    }

    @Test
    protected final void awaitFetch_shouldBeNotReady_whenTheAnswerIsStillAcceptedAfterTheLastTry() throws Exception {
        stub(GET, ITEM, status(202));
        final C client = client();

        final HttpComputed<JsonNode> computed =
                caller(client).awaitFetch(get(ITEM), JsonNode.class, new HttpAcceptedPolling(3, Duration.ofMillis(1)));

        assertSoftly(softly -> {
            softly.assertThat(computed).isInstanceOf(HttpComputed.NotReady.class);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(3);
        });
    }

    @Test
    protected final void awaitFetch_shouldHaveNoData_whenTheServerAnswersNoContent() throws Exception {
        stub(GET, ITEM, status(204));
        final C client = client();

        final HttpComputed<JsonNode> computed =
                caller(client).awaitFetch(get(ITEM), JsonNode.class, new HttpAcceptedPolling(3, Duration.ofMillis(1)));

        assertThat(computed).isInstanceOf(HttpComputed.NoData.class);
    }

    @Test
    protected final void upsert_shouldReportTheOutcome_whenTheServerAnswersCreatedOrNoContent() throws Exception {
        stub(PUT, "/created", status(201));
        stub(PUT, "/updated", status(204));
        final C client = client();

        final HttpUpsertOutcome created = caller(client).upsert(HttpCall.put("/created"));
        final HttpUpsertOutcome updated = caller(client).upsert(HttpCall.put("/updated"));

        assertThat(List.of(created, updated)).containsExactly(HttpUpsertOutcome.CREATED, HttpUpsertOutcome.UPDATED);
    }

    @Test
    protected final void location_shouldReturnTheTarget_whenTheServerAnswersWithARedirect() throws Exception {
        final URI target = HTTP.uri(onServer("/created/7"));
        stub(POST, "/items", status(302).header(LOCATION, target.toString()));
        final C client = client();

        final URI location = caller(client).location(HttpCall.post("/items"));

        assertThat(location).isEqualTo(target);
    }

    @Test
    protected final void findLocation_shouldBeEmpty_whenTheServerAnswersWithoutARedirect() throws Exception {
        stub(POST, "/items", status(204));
        final C client = client();

        final Optional<URI> location = caller(client).findLocation(HttpCall.post("/items"));

        assertThat(location).isEmpty();
    }

    @Test
    protected final void location_shouldThrow_whenTheRedirectHasNoLocation() {
        stub(POST, "/items", status(302));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).location(HttpCall.post("/items")));

        assertThat(thrown).isInstanceOf(HttpException.class).hasMessageContaining("Location");
    }

    @Test
    protected final void stream_shouldThrowIOException_whenTheChunkedBodyIsTruncated() {
        stub(GET, ITEM, malformedChunk());
        final C client = client(WireOptions.defaults().withMaxConcurrentRequests(1));

        final Throwable thrown = catchThrowable(() -> caller(client).stream(get(ITEM), response -> {
            final ByteArrayOutputStream sink = new ByteArrayOutputStream();
            response.body().transferTo(sink);
            return sink.size();
        }));

        assertThat(thrown).isInstanceOf(IOException.class).isNotInstanceOf(SocketTimeoutException.class);
        assertThat(requestCount(GET, ITEM)).isEqualTo(1);
    }

    @Test
    protected final void stream_shouldReleaseTheRequestSlot_whenTheChunkedBodyIsTruncated() throws Exception {
        stub(GET, "/broken", malformedChunk());
        stub(GET, ITEM, json(ITEM_JSON));
        final C client =
                client(WireOptions.defaults().withMaxConcurrentRequests(1).withMaxSlotWait(Duration.ofSeconds(2)));
        catchThrowable(() -> caller(client).stream(
                get("/broken"), response -> response.body().readAllBytes()));

        final JsonNode item = caller(client).fetch(get(ITEM), JsonNode.class);

        assertThat(item.get("id").asLong()).isEqualTo(1);
    }

    @Test
    protected final void stream_shouldPassTheBodyToTheHandler_whenTheServerAnswersOk() throws Exception {
        stub(GET, ITEM, json(ITEM_JSON));
        final C client = client();

        final String text = caller(client).stream(
                get(ITEM), response -> new String(response.body().readAllBytes(), StandardCharsets.UTF_8));

        assertThat(text).isEqualTo(ITEM_JSON);
    }

    @Test
    protected final void stream_shouldMapTheError_whenTheStatusIsNotSuccessful() {
        stub(GET, ITEM, json(404, "{\"message\":\"gone\"}"));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).stream(get(ITEM), response -> "unused"));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().notFoundException());
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(404);
            softly.assertThat(thrown.getMessage()).contains("gone");
        });
    }

    @Test
    protected final void download_shouldWriteTheFile_whenTheServerAnswersOk(@TempDir final Path directory)
            throws Exception {
        stub(GET, "/file", status(200).body(new byte[] {1, 2, 3, 4}));
        final C client = client();
        final Path target = directory.resolve("file.bin");

        final Path written = caller(client).download(get("/file"), target);

        assertSoftly(softly -> {
            softly.assertThat(written).isEqualTo(target);
            softly.assertThat(target).hasBinaryContent(new byte[] {1, 2, 3, 4});
        });
    }

    @Test
    protected final void download_shouldReplaceTheFileAndLeaveNoTemporaryFile_whenTheTargetExists(
            @TempDir final Path directory) throws Exception {
        stub(GET, "/file", status(200).body(new byte[] {1, 2, 3, 4}));
        final C client = client();
        final Path target = directory.resolve("file.bin");
        Files.write(target, new byte[] {9});

        caller(client).download(get("/file"), target);

        assertThat(target).hasBinaryContent(new byte[] {1, 2, 3, 4});
        try (Stream<Path> files = Files.list(directory)) {
            assertThat(files).containsExactly(target);
        }
    }

    @Test
    protected final void download_shouldRemoveTheTemporaryFile_whenTheTargetCannotBeReplaced(
            @TempDir final Path directory) throws Exception {
        stub(GET, "/file", status(200).body(new byte[] {1, 2, 3, 4}));
        final C client = client();
        final Path target = directory.resolve("occupied");
        Files.createDirectory(target);
        Files.write(target.resolve("child"), new byte[] {1});

        final Throwable thrown = catchThrowable(() -> caller(client).download(get("/file"), target));

        assertThat(thrown).isInstanceOf(IOException.class);
        try (Stream<Path> files = Files.list(directory)) {
            assertThat(files).containsExactly(target);
        }
    }

    @Test
    protected final void download_shouldCopyTheBody_whenAStreamIsGiven() throws Exception {
        stub(GET, "/file", status(200).body(new byte[] {5, 6, 7}));
        final C client = client();
        final ByteArrayOutputStream out = new ByteArrayOutputStream();

        final long copied = caller(client).download(get("/file"), out);

        assertSoftly(softly -> {
            softly.assertThat(copied).isEqualTo(3);
            softly.assertThat(out.toByteArray()).containsExactly(5, 6, 7);
        });
    }

    @Test
    protected final void download_shouldCreateNoFile_whenTheServerAnswersNotFound(@TempDir final Path directory)
            throws Exception {
        stub(GET, "/file", status(404));
        final C client = client();
        final Path target = directory.resolve("file.bin");

        final Throwable thrown = catchThrowable(() -> caller(client).download(get("/file"), target));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().notFoundException());
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(404);
        });
        try (Stream<Path> files = Files.list(directory)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    protected final void download_shouldLeaveNoFile_whenTheBodyIsTruncated(@TempDir final Path directory)
            throws Exception {
        stub(GET, "/file", malformedChunk());
        final C client = client();
        final Path target = directory.resolve("file.bin");

        final Throwable thrown = catchThrowable(() -> caller(client).download(get("/file"), target));

        assertThat(thrown).isInstanceOf(IOException.class);
        try (Stream<Path> files = Files.list(directory)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    protected final void download_shouldFail_whenTheConditionalCallGetsNotModified(@TempDir final Path directory)
            throws Exception {
        stub(GET, "/file", status(304));
        final C client = client();
        final Path target = directory.resolve("file.bin");

        final Throwable thrown = catchThrowable(
                () -> caller(client).download(get("/file").withHeader(IF_NONE_MATCH, ETAG_VALUE), target));

        assertThat(thrown).isInstanceOf(vendor().apiException());
        try (Stream<Path> files = Files.list(directory)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    protected final void download_shouldRefuseAndLeaveNoFile_whenTheBodyExceedsTheGivenLimit(
            @TempDir final Path directory) throws Exception {
        stub(GET, "/file", status(200).body(new byte[100]));
        final C client = client();
        final Path target = directory.resolve("file.bin");

        final Throwable thrown = catchThrowable(() -> caller(client).download(get("/file"), target, 10));

        assertThat(thrown).isInstanceOf(ResponseTooLargeException.class);
        try (Stream<Path> files = Files.list(directory)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    protected final void json_shouldSendTheEncodedValueWithTheContentType_whenAValueIsGiven() throws Exception {
        stub(POST, "/items", status(201));
        final C client = client();
        final var caller = caller(client);

        caller.send(caller.json(HttpCall.post("/items"), Map.of("name", "first")));

        final RecordedRequest sent = requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(sent.bodyText()).isEqualTo("{\"name\":\"first\"}");
            softly.assertThat(sent.header(CONTENT_TYPE))
                    .hasValueSatisfying(type -> assertThat(type).startsWith("application/json"));
        });
    }

    @Test
    protected final void text_shouldSendTheTextWithTheMediaType_whenATextIsGiven() throws Exception {
        stub(POST, "/items", status(201));
        final C client = client();
        final var caller = caller(client);

        caller.send(caller.text(HttpCall.post("/items"), "plain text", "text/plain"));

        final RecordedRequest sent = requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(sent.bodyText()).isEqualTo("plain text");
            softly.assertThat(sent.header(CONTENT_TYPE))
                    .hasValueSatisfying(type -> assertThat(type).startsWith("text/plain"));
        });
    }

    @Test
    protected final void binary_shouldSendTheBytesWithTheMediaType_whenABodyIsGiven() throws Exception {
        stub(PUT, "/blob", status(201));
        final C client = client();
        final var caller = caller(client);
        final byte[] bytes = {0, 1, 2, (byte) 255};

        caller.send(caller.binary(HttpCall.put("/blob"), HttpBody.of(bytes), "application/octet-stream"));

        final RecordedRequest sent = requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(sent.body()).isEqualTo(bytes);
            softly.assertThat(sent.header(CONTENT_TYPE)).contains("application/octet-stream");
        });
    }

    @Test
    protected final void multipart_shouldSendTheFormWithItsBoundary_whenAFormIsGiven() throws Exception {
        stub(POST, "/upload", status(201));
        final C client = client();
        final var caller = caller(client);
        final MultipartFormData form = MultipartFormData.builder()
                .text("title", "report")
                .file("file", "a.txt", "text/plain", "content".getBytes(StandardCharsets.UTF_8))
                .build();

        caller.send(caller.multipart(HttpCall.post("/upload"), form));

        final RecordedRequest sent = requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(sent.header(CONTENT_TYPE))
                    .hasValueSatisfying(type -> assertThat(type).startsWith("multipart/form-data; boundary="));
            softly.assertThat(sent.bodyText()).contains("name=\"title\"", "report", "filename=\"a.txt\"", "content");
        });
    }

    @Test
    protected final void send_shouldSendNoBody_whenAPostIsEmpty() throws Exception {
        stub(POST, "/items", status(204));
        final C client = client();

        final HttpResponse response = caller(client).send(HttpCall.post("/items"));

        assertSoftly(softly -> {
            softly.assertThat(response.statusCode()).isEqualTo(204);
            softly.assertThat(requests().getFirst().body()).isEmpty();
        });
    }

    @Test
    protected final void send_shouldKeepTheEncodingOfThePath_whenTheSegmentsAreReservedOrNotAscii() throws Exception {
        stub(GET, "/items/a%2Fb%20c/caf%C3%A9", status(200));
        final C client = client();

        caller(client).send(get("/items/a%2Fb%20c/caf%C3%A9"));

        assertThat(requests().getFirst().path()).isEqualTo(onServer("/items/a%2Fb%20c/caf%C3%A9"));
    }

    @Test
    protected final void send_shouldEncodeThePath_whenTheSegmentsAreRawAndNotAscii() throws Exception {
        stub(GET, "/items/caf%C3%A9%20x", status(200));
        final C client = client();

        final int statusCode = caller(client).send(get("/items/café x")).statusCode();

        assertSoftly(softly -> {
            softly.assertThat(statusCode).isEqualTo(200);
            softly.assertThat(requests().getFirst().path()).isEqualTo(onServer("/items/caf%C3%A9%20x"));
        });
    }

    @Test
    protected final void send_shouldEncodeTheQueryValues_whenTheyHoldReservedCharacters() throws Exception {
        stub(GET, "/search", Map.of("q", "a b+c&d=e/f"), status(200));
        final C client = client();

        final int statusCode = caller(client)
                .send(get("/search").withQuery(Map.of("q", "a b+c&d=e/f")))
                .statusCode();

        assertSoftly(softly -> {
            softly.assertThat(statusCode).isEqualTo(200);
            softly.assertThat(requests().getFirst().rawQuery()).isEqualTo("q=a%20b%2Bc%26d%3De%2Ff");
        });
    }

    @Test
    protected final void send_shouldSendEveryValue_whenAQueryParameterIsMultiValued() throws Exception {
        stub(GET, "/search", status(200));
        final C client = client();

        caller(client).send(get("/search").withQueryValues(Map.of("label[]", List.of("1", "2"))));

        final String decoded = URLDecoder.decode(requests().getFirst().rawQuery(), StandardCharsets.UTF_8);
        assertThat(decoded).isEqualTo("label[]=1&label[]=2");
    }

    @Test
    protected final void send_shouldRefuseAndSendNothing_whenTheUriIsOffTheApiRoot() {
        final C client = client();

        final Throwable thrown = catchThrowable(
                () -> caller(client).send(HttpCall.get(URI.create("http://elsewhere.example.test/items"))));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(requests()).isEmpty();
        });
    }

    @Test
    protected final void send_shouldNotQuoteTheQueryOrUserInfo_whenTheUriIsOffTheApiRoot() {
        final C client = client();
        final URI outside = URI.create("https://user:pw@elsewhere.example.test/x?token=secret#frag");

        final Throwable thrown = catchThrowable(() -> caller(client).send(HttpCall.get(outside)));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .message()
                .startsWith("request URI is not under the API base URI")
                .contains("https://elsewhere.example.test/x")
                .doesNotContain("secret", "pw", "frag");
    }

    @Test
    protected final void send_shouldRefuseAndSendNothing_whenTheUriLeavesTheApiRootOnTheSameHost() {
        final C client = client();
        final URI outside = HTTP.uri("/outside");

        final Throwable thrown = catchThrowable(() -> caller(client).send(HttpCall.get(outside)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(requests()).isEmpty();
        });
    }

    @Test
    protected final void send_shouldRefuseAndSendNothing_whenThePathHasDotSegments() {
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get("/items/../../secret")));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(requests()).isEmpty();
        });
    }

    @Test
    protected final void fetch_shouldThrowSocketTimeout_whenTheHeadersAreSlow() {
        stub(GET, ITEM, json(ITEM_JSON).delay(Duration.ofSeconds(2)));
        final C client = client(WireOptions.defaults()
                .withTimeouts(Duration.ofMillis(200), Duration.ofMillis(200))
                .withRetry(WireOptions.fastRetry().maxIoAttempts(1).build()));

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertThat(thrown).isInstanceOf(SocketTimeoutException.class);
    }

    @Test
    protected final void fetch_shouldThrowSocketTimeout_whenTheBodyStalls() {
        stub(GET, ITEM, json(ITEM_JSON).chunkedDribbleDelay(4, Duration.ofSeconds(3)));
        final C client = client(WireOptions.defaults()
                .withTimeouts(Duration.ofMillis(200), Duration.ofMillis(200))
                .withRetry(WireOptions.fastRetry().maxIoAttempts(1).build()));

        final Throwable thrown = catchThrowable(() -> caller(client).fetch(get(ITEM), JsonNode.class));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(SocketTimeoutException.class);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(1);
        });
    }

    @Test
    protected final void send_shouldNotRetry_whenAPostTimesOut() {
        stub(POST, "/items", status(201).delay(Duration.ofSeconds(2)));
        final C client = client(WireOptions.defaults().withTimeouts(Duration.ofMillis(200), Duration.ofMillis(200)));

        final Throwable thrown = catchThrowable(() -> caller(client).send(HttpCall.post("/items")));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(SocketTimeoutException.class);
            softly.assertThat(requestCount(POST, "/items")).isEqualTo(1);
        });
    }

    @Test
    protected final void send_shouldFailWithoutSending_whenTheClientIsClosed() throws Exception {
        stub(GET, ITEM, status(200));
        final C client = client();
        client.close();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(ITEM)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(NonRetryableIOException.class);
            softly.assertThat(requests()).isEmpty();
        });
    }

    @Test
    protected final void close_shouldDoNothing_whenTheClientIsClosedTwice() throws Exception {
        final C client = client();
        client.close();

        final Throwable thrown = catchThrowable(client::close);

        assertThat(thrown).isNull();
    }

    @Test
    protected final void close_shouldFailTheRead_whenAStreamedBodyIsStillOpen() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        try (LoopbackHttpServer server = LoopbackHttpServer.start("/", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            final OutputStream body = exchange.getResponseBody();
            body.write(1);
            body.flush();
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (final InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        })) {
            final C client = vendor().client(
                            server.uri(""),
                            WireOptions.defaults().withTimeouts(Duration.ofSeconds(5), Duration.ofSeconds(5)));

            final Throwable thrown = catchThrowable(() -> caller(client).stream(get(ITEM), response -> {
                response.body().read();
                closeUnchecked(client);
                return response.body().readAllBytes();
            }));

            release.countDown();
            assertThat(thrown).isInstanceOf(IOException.class).isNotInstanceOf(SocketTimeoutException.class);
        }
    }

    @Test
    protected final void fetchText_shouldReturnTheBodyAsText_whenTheServerAnswersPlainText() throws Exception {
        stub(
                GET,
                "/script.sh",
                status(200)
                        .header(CONTENT_TYPE, "text/plain; charset=UTF-8")
                        .body("echo café".getBytes(StandardCharsets.UTF_8)));
        final C client = client();

        final String text = new TextApi(caller(client)).text(get("/script.sh"));

        assertThat(text).isEqualTo("echo café");
    }

    @Test
    protected final void fetchText_shouldDecodeWithTheCharsetOfTheAnswer_whenItIsNotUtf8() throws Exception {
        stub(
                GET,
                "/legacy.txt",
                status(200)
                        .header(CONTENT_TYPE, "text/plain; charset=ISO-8859-1")
                        .body("café".getBytes(StandardCharsets.ISO_8859_1)));
        final C client = client();

        final String text = new TextApi(caller(client)).text(get("/legacy.txt"));

        assertThat(text).isEqualTo("café");
    }

    @Test
    protected final void fetchText_shouldBeEmpty_whenTheAnswerHasNoBody() throws Exception {
        stub(GET, "/empty.txt", status(200));
        final C client = client();

        final String text = new TextApi(caller(client)).text(get("/empty.txt"));

        assertThat(text).isEmpty();
    }

    @Test
    protected final void fetchText_shouldRejectNull_whenTheCallIsMissing() {
        final C client = client();
        final TextApi api = new TextApi(caller(client));

        final Throwable thrown = catchThrowable(() -> api.text(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    private static final class TextApi extends HttpResourceApi {

        TextApi(final AbstractHttpCaller caller) {
            super(caller);
        }

        String text(final HttpCall call) throws IOException {
            return fetchText(call);
        }
    }

    private static void closeUnchecked(final AutoCloseable closeable) {
        try {
            closeable.close();
        } catch (final Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
