package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.connectionReset;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.client.HttpCall;
import io.github.piotr_janczukowicz.test.http.StubHttpServer.RecordedRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * What every client does with several requests at once and with requests in quick succession: one client serves many
 * threads, each call retries on its own, the number of requests in flight stays within the configured limit, and
 * requests that change state keep the configured distance from each other while reads do not wait.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractConcurrencyIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    private static final int THREADS = 8;
    private static final Duration LONG_WAIT = Duration.ofSeconds(30);

    @Test
    protected final void send_shouldAnswerEveryThread_whenOneClientIsShared() throws Exception {
        stub(GET, "/items", json("{}"));
        final C client = client();

        final List<Integer> codes = inParallel(
                THREADS * 5, index -> caller(client).send(get("/items")).statusCode());

        assertSoftly(softly -> {
            softly.assertThat(codes).hasSize(THREADS * 5).containsOnly(200);
            softly.assertThat(requestCount(GET, "/items")).isEqualTo(THREADS * 5);
        });
    }

    @Test
    protected final void send_shouldRetryEachCallApart_whenThreadsShareAClient() throws Exception {
        for (int index = 0; index < THREADS; index++) {
            stub(GET, "/items/" + index, connectionReset(), json("{}"));
        }
        final C client = client();

        final List<Integer> codes = inParallel(
                THREADS, index -> caller(client).send(get("/items/" + index)).statusCode());

        assertSoftly(softly -> {
            softly.assertThat(codes).hasSize(THREADS).containsOnly(200);
            for (int index = 0; index < THREADS; index++) {
                softly.assertThat(requestCount(GET, "/items/" + index)).isEqualTo(2);
            }
        });
    }

    @Test
    protected final void send_shouldQueueTheRequests_whenMoreThanTheLimitAreInFlight() throws Exception {
        stub(GET, "/slow", status(200).delay(Duration.ofMillis(250)));
        final C client = client(WireOptions.defaults().withMaxConcurrentRequests(2));
        final Instant started = Instant.now();

        final List<Integer> codes =
                inParallel(6, index -> caller(client).send(get("/slow")).statusCode());

        final Duration elapsed = Duration.between(started, Instant.now());
        assertSoftly(softly -> {
            softly.assertThat(codes).containsOnly(200);
            softly.assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(700));
        });
    }

    @Test
    protected final void send_shouldKeepTheIntervalBetweenMutations_whenAnIntervalIsSet() throws Exception {
        stub(POST, "/items", status(201));
        final C client = client(WireOptions.defaults().withMutationInterval(Duration.ofMillis(150)));

        for (int index = 0; index < 3; index++) {
            caller(client).send(HttpCall.post("/items"));
        }

        final List<RecordedRequest> posts = requests();
        assertSoftly(softly -> {
            softly.assertThat(posts).hasSize(3);
            softly.assertThat(Duration.between(
                            posts.get(0).receivedAt(), posts.get(1).receivedAt()))
                    .isGreaterThanOrEqualTo(Duration.ofMillis(120));
            softly.assertThat(Duration.between(
                            posts.get(1).receivedAt(), posts.get(2).receivedAt()))
                    .isGreaterThanOrEqualTo(Duration.ofMillis(120));
        });
    }

    @Test
    protected final void send_shouldNotPaceReads_whenAnIntervalIsSet() throws Exception {
        stub(GET, "/items", json("{}"));
        final Duration interval = Duration.ofSeconds(5);
        final C client = client(WireOptions.defaults().withMutationInterval(interval));

        for (int index = 0; index < 4; index++) {
            caller(client).send(get("/items"));
        }

        final List<RecordedRequest> reads = requests();
        assertSoftly(softly -> {
            softly.assertThat(reads).hasSize(4);
            for (int index = 1; index < reads.size(); index++) {
                softly.assertThat(Duration.between(
                                reads.get(index - 1).receivedAt(),
                                reads.get(index).receivedAt()))
                        .isLessThan(interval);
            }
        });
    }

    @Test
    protected final void send_shouldPaceTheRetryOfAMutation_whenAnIntervalIsSet() throws Exception {
        stub(POST, "/items", vendor().rateLimited(Duration.ZERO, Instant.now(), 0), status(201));
        final C client = client(WireOptions.defaults().withMutationInterval(Duration.ofMillis(200)));

        final int code = caller(client).send(HttpCall.post("/items")).statusCode();

        final List<RecordedRequest> posts = requests();
        assertSoftly(softly -> {
            softly.assertThat(code).isEqualTo(201);
            softly.assertThat(posts).hasSize(2);
            softly.assertThat(Duration.between(
                            posts.get(0).receivedAt(), posts.get(1).receivedAt()))
                    .isGreaterThanOrEqualTo(Duration.ofMillis(150));
        });
    }

    private static <T> List<T> inParallel(final int count, final IndexedCall<T> call) throws Exception {
        final ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        try {
            final List<Future<T>> futures = new ArrayList<>();
            for (int index = 0; index < count; index++) {
                final int current = index;
                final Callable<T> task = () -> call.call(current);
                futures.add(executor.submit(task));
            }
            final List<T> results = new ArrayList<>();
            for (final Future<T> future : futures) {
                results.add(future.get(LONG_WAIT.toSeconds(), TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface IndexedCall<T> {

        T call(int index) throws Exception;
    }
}
