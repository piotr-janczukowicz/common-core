package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.connectionReset;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.emptyResponse;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.http.client.HttpException;
import io.github.piotr_janczukowicz.http.transport.RateLimitEvent;
import io.github.piotr_janczukowicz.http.transport.RateLimitEvent.Type;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What every client does when a request fails or the server limits its rate: it retries a GET after a reset, an empty
 * answer or a server error and a request after a rate limit, never retries a POST, gives up with the exception of the
 * vendor, does not wait for a reset that is too far away, holds back requests once the quota is spent, and reports the
 * quota of the latest response.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractRateLimitIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    private static final String ITEM = "/items/1";
    private static final Duration HOUR = Duration.ofHours(1);

    @Test
    protected final void send_shouldRetry_whenAGetIsResetOnce() throws Exception {
        stub(GET, ITEM, connectionReset(), json("{}"));
        final C client = client();

        final int code = caller(client).send(get(ITEM)).statusCode();

        assertSoftly(softly -> {
            softly.assertThat(code).isEqualTo(200);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(2);
        });
    }

    @Test
    protected final void send_shouldRetry_whenAGetGetsAnEmptyResponseOnce() throws Exception {
        stub(GET, ITEM, emptyResponse(), json("{}"));
        final C client = client();

        final int code = caller(client).send(get(ITEM)).statusCode();

        assertSoftly(softly -> {
            softly.assertThat(code).isEqualTo(200);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(2);
        });
    }

    @Test
    protected final void send_shouldFailAfterTheAttempts_whenEveryAttemptOfAGetIsReset() {
        stub(GET, ITEM, connectionReset());
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(ITEM)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IOException.class);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(3);
        });
    }

    @Test
    protected final void send_shouldNotRetry_whenAPostIsReset() {
        stub(POST, "/items", connectionReset());
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(HttpCall.post("/items")));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IOException.class);
            softly.assertThat(requestCount(POST, "/items")).isEqualTo(1);
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {502, 503, 504})
    protected final void send_shouldRetry_whenAGetGetsAServerErrorOnce(final int code) throws Exception {
        stub(GET, ITEM, status(code).header("Retry-After", "0"), json("{}"));
        final C client = client();

        final int answered = caller(client).send(get(ITEM)).statusCode();

        assertSoftly(softly -> {
            softly.assertThat(answered).isEqualTo(200);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(2);
        });
    }

    @Test
    protected final void send_shouldNotRetry_whenAPostGetsAServerError() {
        stub(POST, "/items", status(503));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(HttpCall.post("/items")));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(503);
            softly.assertThat(requestCount(POST, "/items")).isEqualTo(1);
        });
    }

    @Test
    protected final void send_shouldThrowTheMappedException_whenEveryAttemptOfAGetGetsAServerError() {
        stub(GET, ITEM, status(503));
        final C client = client();

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(ITEM)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(HttpException.class);
            softly.assertThat(((HttpException) thrown).statusCode()).isEqualTo(503);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(3);
        });
    }

    @Test
    protected final void send_shouldRetryAndSucceed_whenTheServerRateLimitsOnce() throws Exception {
        final List<RateLimitEvent> events = new CopyOnWriteArrayList<>();
        stub(
                GET,
                ITEM,
                vendor().rateLimited(Duration.ZERO, Instant.now(), 0),
                vendor().quota(59, Instant.now().plus(HOUR)));
        final C client = client(listening(events));

        final int code = caller(client).send(get(ITEM)).statusCode();

        assertSoftly(softly -> {
            softly.assertThat(code).isEqualTo(200);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(2);
            softly.assertThat(events).extracting(RateLimitEvent::type).contains(Type.WAIT);
            softly.assertThat(vendor().lastRateLimit(client)).isPresent();
        });
    }

    @Test
    protected final void send_shouldThrowTheRateLimitException_whenEveryAttemptIsRateLimited() {
        final List<RateLimitEvent> events = new CopyOnWriteArrayList<>();
        stub(GET, ITEM, vendor().rateLimited(Duration.ZERO, Instant.now(), 0));
        final C client = client(listening(events));

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(ITEM)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().rateLimitException());
            softly.assertThat(((HttpException) thrown).statusCode()).isIn(403, 429);
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(2);
            softly.assertThat(events).extracting(RateLimitEvent::type).contains(Type.GIVE_UP_ATTEMPTS_EXHAUSTED);
        });
    }

    @Test
    protected final void send_shouldFailFast_whenTheResetIsBeyondTheLongestWait() {
        final List<RateLimitEvent> events = new CopyOnWriteArrayList<>();
        stub(GET, ITEM, vendor().rateLimited(HOUR, Instant.now().plus(HOUR), 0));
        final C client = client(listening(events));

        final Throwable thrown = catchThrowable(() -> caller(client).send(get(ITEM)));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(vendor().rateLimitException());
            softly.assertThat(requestCount(GET, ITEM)).isEqualTo(1);
            softly.assertThat(events).extracting(RateLimitEvent::type).contains(Type.GIVE_UP_WAIT_TOO_LONG);
        });
    }

    @Test
    protected final void send_shouldHoldTheNextRequest_whenTheQuotaIsSpentUntilTheReset() throws Exception {
        final List<RateLimitEvent> events = new CopyOnWriteArrayList<>();
        final Instant reset = Instant.now().plusMillis(1500);
        stub(GET, "/first", vendor().quota(0, reset));
        stub(GET, "/second", json("{}"));
        final C client = client(listening(events));

        caller(client).send(get("/first"));
        caller(client).send(get("/second"));

        final RecordedRequest second = requests().get(1);
        assertSoftly(softly -> {
            softly.assertThat(second.path()).isEqualTo(onServer("/second"));
            softly.assertThat(second.receivedAt()).isAfterOrEqualTo(reset.truncatedTo(ChronoUnit.SECONDS));
            softly.assertThat(events).extracting(RateLimitEvent::type).contains(Type.GATE_WAIT);
        });
    }

    @Test
    protected final void send_shouldNotSendTheNextRequest_whenTheQuotaIsSpentForLongerThanTheLongestWait()
            throws Exception {
        final List<RateLimitEvent> events = new CopyOnWriteArrayList<>();
        stub(GET, "/first", vendor().quota(0, Instant.now().plus(HOUR)));
        stub(GET, "/second", json("{}"));
        final C client = client(listening(events));
        caller(client).send(get("/first"));

        catchThrowable(() -> caller(client).send(get("/second")));

        assertSoftly(softly -> {
            softly.assertThat(requestCount(GET, "/second")).isZero();
            softly.assertThat(events).extracting(RateLimitEvent::type).contains(Type.GATE_FAIL_FAST);
        });
    }

    @Test
    protected final void lastRateLimit_shouldBeEmpty_whenNoResponseReportedAQuota() throws Exception {
        stub(GET, ITEM, json("{}"));
        final C client = client();

        caller(client).send(get(ITEM));

        assertThat(vendor().lastRateLimit(client)).isEmpty();
    }

    @Test
    protected final void lastRateLimit_shouldReadTheQuota_whenASuccessReportsOne() throws Exception {
        stub(GET, ITEM, vendor().quota(7, Instant.now().plus(HOUR)));
        final C client = client();

        caller(client).send(get(ITEM));

        assertThat(vendor().lastRateLimit(client)).isPresent();
    }

    @Test
    protected final void lastRateLimit_shouldReadTheQuota_whenAnErrorReportsOne() {
        stub(GET, ITEM, vendor().quota(7, Instant.now().plus(HOUR)).status(404));
        final C client = client();

        catchThrowable(() -> caller(client).send(get(ITEM)));

        assertThat(vendor().lastRateLimit(client)).isPresent();
    }

    @Test
    protected final void lastRateLimit_shouldReadTheQuota_whenTheBodyIsStreamed() throws Exception {
        stub(GET, ITEM, vendor().quota(7, Instant.now().plus(HOUR)));
        final C client = client();

        caller(client).stream(get(ITEM), response -> response.body().readAllBytes());

        assertThat(vendor().lastRateLimit(client)).isPresent();
    }

    @Test
    protected final void send_shouldReturnTheResponse_whenTheQuotaIsNotSpent() throws Exception {
        stub(GET, ITEM, vendor().quota(3, Instant.now().plus(HOUR)));
        final C client = client();

        final HttpResponse response = caller(client).send(get(ITEM));

        assertThat(response.statusCode()).isEqualTo(200);
    }

    private static WireOptions listening(final List<RateLimitEvent> events) {
        return WireOptions.defaults()
                .withRetry(WireOptions.fastRetry()
                        .rateLimitEventListener(events::add)
                        .build());
    }
}
