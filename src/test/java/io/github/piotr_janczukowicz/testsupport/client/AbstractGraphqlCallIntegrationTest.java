package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.CONTENT_TYPE;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assumptions.assumeThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.MultipartFormData;
import io.github.piotr_janczukowicz.http.client.AbstractHttpCaller;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpOriginViolationException;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The GraphQL call of a vendor client, as every vendor must behave: a JSON document and a multipart document are posted
 * to the endpoint with the credentials of the client, the endpoint keeps the path of an instance under a relative URL
 * root, and a call to another host is refused before it is sent. A subclass gives the vendor, which names the endpoint
 * and builds the call.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractGraphqlCallIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    private static final String ANSWER = "{\"data\":{\"viewer\":{\"login\":\"octocat\"}}}";
    private static final String DOCUMENT = "{\"query\":\"{ viewer { login } }\"}";

    @Test
    protected final void graphql_shouldPostTheJsonDocumentToTheGraphqlEndpoint_whenBodyIsAdded() throws Exception {
        HTTP.stub(POST, vendor().graphqlPath(), json(ANSWER));
        final CredentialCase<C> credentials = vendor().credentialCases().getFirst();
        final C client = client(credentials);
        final AbstractHttpCaller caller = caller(client);

        final HttpCall call = caller.json(vendor().graphqlCall(client), Map.of("query", "{ viewer { login } }"));
        final String answer =
                caller.send(call).body().mapBytes(bytes -> new String(bytes, StandardCharsets.UTF_8), () -> "");

        final RecordedRequest sent = requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(answer).isEqualTo(ANSWER);
            softly.assertThat(requests()).hasSize(1);
            softly.assertThat(sent.path()).isEqualTo(vendor().graphqlPath());
            softly.assertThat(sent.bodyText()).isEqualTo(DOCUMENT);
            softly.assertThat(sent.header(CONTENT_TYPE)).contains("application/json");
            credentials
                    .sentHeaders()
                    .forEach((name, value) ->
                            softly.assertThat(sent.header(name)).as(name).contains(value));
        });
    }

    @Test
    protected final void graphql_shouldPostTheMultipartDocument_whenFormIsAdded() throws Exception {
        HTTP.stub(POST, vendor().graphqlPath(), json(ANSWER));
        final MultipartFormData form = MultipartFormData.builder()
                .text("operations", DOCUMENT)
                .file("0", "a.txt", "text/plain", "content".getBytes(StandardCharsets.UTF_8))
                .build("test-boundary");
        final byte[] expectedBody = form.body().mapBytes(bytes -> bytes, () -> new byte[0]);
        final C client = client();

        caller(client).send(caller(client).multipart(vendor().graphqlCall(client), form));

        final RecordedRequest sent = requests().getFirst();
        assertSoftly(softly -> {
            softly.assertThat(sent.path()).isEqualTo(vendor().graphqlPath());
            softly.assertThat(sent.body()).isEqualTo(expectedBody);
            softly.assertThat(sent.header(CONTENT_TYPE)).contains(form.contentType());
        });
    }

    @Test
    protected final void graphql_shouldKeepTheSubPathOfTheInstance_whenInstanceRunsUnderARelativeUrlRoot()
            throws Exception {
        assumeThat(vendor().graphqlKeepsServerPath()).isTrue();
        HTTP.stub(POST, "/sub" + vendor().graphqlPath(), json(ANSWER));
        final C client = client(HTTP.uri("/sub"), WireOptions.defaults());

        caller(client).send(caller(client).json(vendor().graphqlCall(client), Map.of("query", "{ viewer { login } }")));

        assertThat(requests())
                .singleElement()
                .satisfies(request -> assertThat(request.path()).isEqualTo("/sub" + vendor().graphqlPath()));
    }

    @Test
    protected final void send_shouldRefuseTheCall_whenGraphqlTargetIsAnotherHost() {
        HTTP.stub(POST, vendor().graphqlPath(), json(ANSWER));
        final URI foreignUri = URI.create("http://127.0.0.2:" + HTTP.baseUri().getPort() + vendor().graphqlPath());
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(HttpCall.of(POST, foreignUri)));

        assertThat(thrown).isInstanceOf(HttpOriginViolationException.class);
        assertThat(requests()).isEmpty();
    }
}
