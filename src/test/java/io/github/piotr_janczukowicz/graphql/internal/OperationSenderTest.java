package io.github.piotr_janczukowicz.graphql.internal;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.CONTENT_TYPE;
import static io.github.piotr_janczukowicz.test.http.HttpResponses.response;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.piotr_janczukowicz.graphql.GraphQLError;
import io.github.piotr_janczukowicz.graphql.GraphQLException;
import io.github.piotr_janczukowicz.graphql.Paging;
import io.github.piotr_janczukowicz.graphql.Upload;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStatus;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpClientCaller;
import io.github.piotr_janczukowicz.http.client.HttpClientConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.json.JsonCodec;
import io.github.piotr_janczukowicz.json.JsonDecodeException;
import io.github.piotr_janczukowicz.json.JsonType;
import io.github.piotr_janczukowicz.test.http.HttpTransportMocks;
import io.github.piotr_janczukowicz.test.http.PlainJsonCodec;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.io.IOException;
import java.io.Serial;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@UnitTest
class OperationSenderTest {

    private static final Supplier<HttpCall> ENDPOINT = () -> HttpCall.of(HttpMethod.POST, "/graphql");

    private HttpTransport transport;
    private HttpClient client;
    private OperationSender sender;

    private static final class Refused extends GraphQLException {

        @Serial
        private static final long serialVersionUID = 1L;

        Refused(final List<GraphQLError> errors) {
            super(errors);
        }
    }

    @BeforeEach
    void setUp() {
        transport = HttpTransportMocks.mock();
        client = HttpClient.builder(transport, HttpClientConfiguration.of(URI.create("https://api.example.test/")))
                .build();
        sender = OperationSender.of(
                new HttpClientCaller(client, PlainJsonCodec.create()),
                ENDPOINT,
                (errors, response) -> new Refused(errors));
    }

    @AfterEach
    void tearDown() {
        client.close();
    }

    private static Planned<String> planLogin(final Object... arguments) {
        return CursorPlanner.PLANNER.planQuery(cursor -> cursor.requiredScalar(
                "login",
                LeafType.STRING,
                Stream.of(arguments)
                        .map(value -> Argument.of("file", "Upload!", value))
                        .toArray(Argument[]::new)));
    }

    private static Planned<String> planMutation(final Object... arguments) {
        return CursorPlanner.PLANNER.planMutation(cursor -> cursor.requiredScalar(
                "login",
                LeafType.STRING,
                Stream.of(arguments)
                        .map(value -> Argument.of("file", "Upload!", value))
                        .toArray(Argument[]::new)));
    }

    private static HttpResponse ok(final String body) {
        return response(HttpStatus.OK.code(), body);
    }

    private HttpRequest sent() throws IOException {
        final ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(transport).execute(request.capture());
        return request.getValue();
    }

    private static String body(final HttpRequest request) {
        return request.body().mapBytes(bytes -> new String(bytes, StandardCharsets.UTF_8), () -> "");
    }

    @Test
    void send_shouldPostTheDocumentAsJsonAndMapTheData_whenItCarriesNoUpload() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":{\"login\":\"octo\"}}"));

        final String login = sender.send(planLogin());

        final HttpRequest request = sent();
        assertSoftly(softly -> {
            softly.assertThat(login).isEqualTo("octo");
            softly.assertThat(request.method()).isEqualTo(HttpMethod.POST);
            softly.assertThat(request.uri()).hasToString("https://api.example.test/graphql");
            softly.assertThat(request.headers().get(CONTENT_TYPE)).hasValue("application/json");
        });
    }

    @Test
    void send_shouldMarkTheCallReadOnly_whenTheOperationIsAQuery() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":{\"login\":\"octo\"}}"));

        sender.send(planLogin());

        assertThat(sent().readOnly()).isTrue();
    }

    @Test
    void send_shouldNotMarkTheCallReadOnly_whenTheOperationIsAMutation() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":{\"login\":\"octo\"}}"));

        sender.send(planMutation());

        assertThat(sent().readOnly()).isFalse();
    }

    @Test
    void send_shouldMarkTheMultipartCallReadOnly_whenAQueryCarriesAnUpload() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":{\"login\":\"octo\"}}"));

        sender.send(planLogin(Upload.of("a.txt", "text/plain", new byte[] {'A'})));

        assertThat(sent().readOnly()).isTrue();
    }

    @Test
    void send_shouldNotMarkTheMultipartCallReadOnly_whenAMutationCarriesAnUpload() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":{\"login\":\"octo\"}}"));

        sender.send(planMutation(Upload.of("a.txt", "text/plain", new byte[] {'A'})));

        assertThat(sent().readOnly()).isFalse();
    }

    @Test
    void send_shouldPostAMultipartRequest_whenTheDocumentCarriesAnUpload() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":{\"login\":\"octo\"}}"));

        sender.send(planLogin(Upload.of("a.txt", "text/plain", new byte[] {'A'})));

        final HttpRequest request = sent();
        assertSoftly(softly -> {
            softly.assertThat(request.headers().get(CONTENT_TYPE).orElseThrow()).startsWith("multipart/form-data");
            softly.assertThat(body(request)).contains("variables.file");
        });
    }

    @Test
    void send_shouldWriteTheMultipartJsonWithTheCodecOfTheCaller_whenTheDocumentCarriesAnUpload() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":{\"login\":\"octo\"}}"));
        final JsonCodec marking = new JsonCodec() {
            @Override
            public <T> T decode(final byte[] json, final Class<T> type) {
                return PlainJsonCodec.create().decode(json, type);
            }

            @Override
            public <T> T decode(final byte[] json, final JsonType<T> type) {
                return PlainJsonCodec.create().decode(json, type);
            }

            @Override
            public byte[] encode(final Object value) {
                return "{\"marked\":true}".getBytes(StandardCharsets.UTF_8);
            }
        };
        final OperationSender marked = OperationSender.of(
                new HttpClientCaller(client, marking), ENDPOINT, (errors, response) -> new Refused(errors));

        marked.send(planLogin(Upload.of("a.txt", "text/plain", new byte[] {'A'})));

        assertThat(body(sent())).contains("name=\"operations\"\r\n\r\n{\"marked\":true}\r\n");
    }

    @Test
    void send_shouldThrowTheExceptionOfTheErrors_whenTheResponseHasErrorsBesideData() throws IOException {
        when(transport.execute(any()))
                .thenReturn(ok("{\"data\":{\"login\":\"octo\"},\"errors\":[{\"message\":\"no\"}]}"));
        final Planned<String> planned = planLogin();

        final Throwable thrown = catchThrowable(() -> sender.send(planned));

        assertThat(thrown)
                .isInstanceOfSatisfying(
                        Refused.class,
                        refused -> assertThat(refused.errors())
                                .containsExactly(new GraphQLError("no", List.of(), null, Map.of())));
    }

    @Test
    void send_shouldGiveTheFailureTheResponseThatCarriedTheErrors_whenTheResponseHasErrors() throws IOException {
        when(transport.execute(any())).thenReturn(response(200, "{\"errors\":[{\"message\":\"no\"}]}", "X-Quota", "0"));
        final AtomicReference<HttpResponse> seen = new AtomicReference<>();
        final OperationSender capturing = OperationSender.of(
                new HttpClientCaller(client, PlainJsonCodec.create()), ENDPOINT, (errors, answered) -> {
                    seen.set(answered);
                    return new Refused(errors);
                });
        final Planned<String> planned = planLogin();

        final Throwable thrown = catchThrowable(() -> capturing.send(planned));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(Refused.class);
            softly.assertThat(seen.get().statusCode()).isEqualTo(200);
            softly.assertThat(seen.get().header("X-Quota")).contains("0");
        });
    }

    @Test
    void send_shouldFail_whenTheResponseHasNoData() throws IOException {
        when(transport.execute(any())).thenReturn(ok("{\"data\":null}"));
        final Planned<String> planned = planLogin();

        final Throwable thrown = catchThrowable(() -> sender.send(planned));

        assertThat(thrown).isInstanceOf(JsonDecodeException.class).hasMessageContaining("no data");
    }

    @Test
    void send_shouldFail_whenTheRequestFails() throws IOException {
        when(transport.execute(any())).thenThrow(new IOException("down"));
        final Planned<String> planned = planLogin();

        final Throwable thrown = catchThrowable(() -> sender.send(planned));

        assertThat(thrown).isInstanceOf(IOException.class);
    }

    private Stream<String> names(final Paging first, final Integer maxPages) {
        return sender.pages(
                first,
                maxPages,
                paging -> CursorPlanner.PLANNER.planQuery(cursor -> cursor.scalarPage(
                        "names",
                        LeafType.STRING,
                        Argument.of("first", "Int!", paging.count()),
                        Argument.of("after", "String", paging.cursor()))));
    }

    private static HttpResponse page(final String name, final boolean hasNext, final String cursor) {
        return ok("{\"data\":{\"names\":{\"nodes\":[\"" + name + "\"],\"pageInfo\":{\"hasNextPage\":" + hasNext
                + ",\"endCursor\":\"" + cursor + "\"}}}}");
    }

    @Test
    void pages_shouldSendAnOperationPerPage_whenThereIsANextPage() throws IOException {
        when(transport.execute(any())).thenReturn(page("a", true, "c1"), page("b", false, "c2"));

        final List<String> names = names(Paging.first(1), null).toList();

        assertThat(names).containsExactly("a", "b");
        verify(transport, times(2)).execute(any());
    }

    @Test
    void pages_shouldFailWithTheRequest_whenTheStreamIsConsumed() throws IOException {
        when(transport.execute(any())).thenThrow(new IOException("down"));
        final Stream<String> names = names(Paging.first(1), null);

        final Throwable thrown = catchThrowable(names::toList);

        assertThat(thrown).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void pages_shouldStop_whenThePageLimitIsReached() throws IOException {
        when(transport.execute(any())).thenReturn(page("a", true, "c1"));
        final Stream<String> names = names(Paging.first(1), 1);

        final Throwable thrown = catchThrowable(names::toList);

        assertThat(thrown).hasMessageContaining("1");
        verify(transport).execute(any());
    }

    @Test
    void of_shouldReject_whenAnArgumentIsNull() {
        final HttpClientCaller caller = new HttpClientCaller(client, PlainJsonCodec.create());

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(
                            () -> OperationSender.of(null, ENDPOINT, (errors, response) -> new Refused(errors))))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("caller");
            softly.assertThat(catchThrowable(
                            () -> OperationSender.of(caller, null, (errors, response) -> new Refused(errors))))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("endpoint");
            softly.assertThat(catchThrowable(() -> OperationSender.of(caller, ENDPOINT, null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("failure");
        });
    }
}
