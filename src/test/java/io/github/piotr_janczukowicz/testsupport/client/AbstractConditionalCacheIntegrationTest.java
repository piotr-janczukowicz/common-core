package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ETAG;
import static io.github.piotr_janczukowicz.http.HttpHeaderNames.IF_NONE_MATCH;
import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpResult;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;

/**
 * What every client does with a repeated read: it sends the entity tag of an earlier answer back, serves the earlier
 * body when the server answers that nothing changed, replaces the entry when the entity changed, keeps an entry for
 * each set of credentials, records the quota of a not-modified answer, and never caches a request that changes state.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractConditionalCacheIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    private static final String ITEM = "/items/1";
    private static final String FIRST = "\"v1\"";
    private static final String SECOND = "\"v2\"";

    @Test
    protected final void fetch_shouldSendTheEntityTag_whenTheSameGetRepeats() throws Exception {
        stub(
                GET,
                ITEM,
                json("{\"name\":\"a\"}").header(ETAG, FIRST),
                status(304).header(ETAG, FIRST));
        final C client = client();

        caller(client).fetch(get(ITEM), JsonNode.class);
        caller(client).fetch(get(ITEM), JsonNode.class);

        final List<RecordedRequest> sent = requests();
        assertSoftly(softly -> {
            softly.assertThat(sent).hasSize(2);
            softly.assertThat(sent.getFirst().header(IF_NONE_MATCH)).isEmpty();
            softly.assertThat(sent.get(1).header(IF_NONE_MATCH)).contains(FIRST);
        });
    }

    @Test
    protected final void fetch_shouldServeTheCachedBody_whenTheServerAnswersNotModified() throws Exception {
        stub(
                GET,
                ITEM,
                json("{\"name\":\"a\"}").header(ETAG, FIRST),
                status(304).header(ETAG, FIRST));
        final C client = client();

        final JsonNode first = caller(client).fetch(get(ITEM), JsonNode.class);
        final JsonNode second = caller(client).fetch(get(ITEM), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(second).isEqualTo(first);
            softly.assertThat(second.get("name").asText()).isEqualTo("a");
        });
    }

    @Test
    protected final void fetch_shouldReturnTheNewBody_whenTheEntityChanged() throws Exception {
        stub(
                GET,
                ITEM,
                json("{\"name\":\"a\"}").header(ETAG, FIRST),
                json("{\"name\":\"b\"}").header(ETAG, SECOND),
                status(304).header(ETAG, SECOND));
        final C client = client();

        caller(client).fetch(get(ITEM), JsonNode.class);
        final JsonNode changed = caller(client).fetch(get(ITEM), JsonNode.class);
        final JsonNode repeated = caller(client).fetch(get(ITEM), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(changed.get("name").asText()).isEqualTo("b");
            softly.assertThat(repeated.get("name").asText()).isEqualTo("b");
            softly.assertThat(requests().get(2).header(IF_NONE_MATCH)).contains(SECOND);
        });
    }

    @Test
    protected final void fetch_shouldRecordTheQuota_whenTheNotModifiedAnswerReportsOne() throws Exception {
        stub(
                GET,
                ITEM,
                json("{\"name\":\"a\"}").header(ETAG, FIRST),
                vendor().quota(11, Instant.now().plus(Duration.ofHours(1)))
                        .status(304)
                        .header(ETAG, FIRST));
        final C client = client();
        caller(client).fetch(get(ITEM), JsonNode.class);

        caller(client).fetch(get(ITEM), JsonNode.class);

        assertThat(vendor().lastRemaining(client)).hasValue(11);
    }

    @ParameterizedTest(name = "{0} varying {1}")
    @MethodSource("credentialHeaders")
    protected final void fetch_shouldKeepAnEntryPerCredential_whenOnlyOneCredentialHeaderDiffers(
            final CredentialCase<C> credentials, final String header) throws Exception {
        stub(
                GET,
                ITEM,
                json("{\"name\":\"a\"}").header(ETAG, FIRST),
                json("{\"name\":\"b\"}").header(ETAG, SECOND),
                status(304).header(ETAG, FIRST));
        final C client = client(credentials);
        final HttpCall otherIdentity =
                get(ITEM).withHeader(header, credentials.sentHeaders().get(header) + "-other");

        caller(client).fetch(get(ITEM), JsonNode.class);
        final JsonNode other = caller(client).fetch(otherIdentity, JsonNode.class);
        final JsonNode own = caller(client).fetch(get(ITEM), JsonNode.class);

        final List<RecordedRequest> sent = requests();
        assertSoftly(softly -> {
            softly.assertThat(sent).hasSize(3);
            softly.assertThat(sent.get(1).header(IF_NONE_MATCH)).isEmpty();
            softly.assertThat(sent.get(2).header(IF_NONE_MATCH)).contains(FIRST);
            softly.assertThat(other.get("name").asText()).isEqualTo("b");
            softly.assertThat(own.get("name").asText()).isEqualTo("a");
        });
    }

    final Stream<Arguments> credentialHeaders() {
        return credentialCases()
                .flatMap(credentials ->
                        credentials.sentHeaders().keySet().stream().map(header -> Arguments.of(credentials, header)));
    }

    @Test
    protected final void send_shouldNotSendTheEntityTag_whenARequestChangesState() throws Exception {
        stub(POST, "/items", json("{}").header(ETAG, FIRST));
        final C client = client();

        caller(client).send(HttpCall.post("/items"));
        caller(client).send(HttpCall.post("/items"));

        assertSoftly(softly -> {
            softly.assertThat(requests()).hasSize(2);
            softly.assertThat(requests().get(1).header(IF_NONE_MATCH)).isEmpty();
        });
    }

    @Test
    protected final void fetchWithResponse_shouldReportNotModified_whenTheCallSendsItsOwnEntityTag() throws Exception {
        stub(GET, ITEM, status(304).header(ETAG, FIRST));
        final C client = client();

        final HttpResult<JsonNode> result =
                caller(client).fetchWithResponse(get(ITEM).withHeader(IF_NONE_MATCH, FIRST), JsonNode.class);

        assertSoftly(softly -> {
            softly.assertThat(result.isNotModified()).isTrue();
            softly.assertThat(result.value()).isEmpty();
            softly.assertThat(requests().getFirst().header(IF_NONE_MATCH)).contains(FIRST);
        });
    }
}
