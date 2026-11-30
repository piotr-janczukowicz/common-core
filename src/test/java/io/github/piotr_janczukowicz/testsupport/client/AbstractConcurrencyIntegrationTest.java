package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.http.HttpMethod.GET;
import static io.github.piotr_janczukowicz.http.HttpMethod.POST;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.connectionReset;
import static io.github.piotr_janczukowicz.test.http.StubHttpServer.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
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
import tools.jackson.databind.JsonNode;

/**
 * What every client does with several requests at once and with requests in quick succession: one client serves many
 * threads, each call retries on its own, the number of requests in flight stays within the configured limit, and
 * requests that change state keep the configured distance from each other while reads do not wait.
 *
 * @param <C> the vendor client
 */
public abstract class AbstractConcurrencyIntegrationTest<C extends AutoCloseable> extends AbstractWireTest<C> {

    private static final int THREADS = 8;
    private static final int PATHS = 10;
    private static final int ROUNDS = 5;
    private static final Duration LONG_WAIT = Duration.ofSeconds(30);

    @Test
    protected final void fetch_shouldReturnEachCallersOwnResponse_whenOneClientIsShared() throws Exception {
        for (int path = 0; path < PATHS; path++) {
            stub(GET, "/thing/" + path, json("{\"name\":\"n" + path + "\"}"));
        }
        stub(GET, "/missing", status(404));
        final C client = client();

        final List<List<String>> problems = inParallel(THREADS, thread -> {
            final List<String> found = new ArrayList<>();
            for (int round = 0; round < ROUNDS; round++) {
                for (int offset = 0; offset < PATHS; offset++) {
                    final int path = (offset + thread) % PATHS;
                    final String name = caller(client)
                            .fetch(get("/thing/" + path), JsonNode.class)
                            .get("name")
                            .asText();
                    if (!name.equals("n" + path)) {
                        found.add("thread " + thread + " asked /thing/" + path + " and got " + name);
                    }
                }
                final Throwable thrown = catchThrowable(() -> caller(client).send(get("/missing")));
                if (!vendor().notFoundException().isInstance(thrown)) {
                    found.add("thread " + thread + " expected not found for /missing but got " + thrown);
                }
            }
            return found;
        });

        assertThat(problems.stream().flatMap(List::stream)).isEmpty();
    }

    @Test
    protected final void fetch_shouldRetryEachCallApart_whenRateLimitedConcurrently() throws Exception {
        for (int thread = 0; thread < THREADS; thread++) {
            stub(
                    GET,
                    "/flaky/" + thread,
                    vendor().rateLimited(Duration.ZERO, Instant.now(), 0),
                    json("{\"name\":\"t" + thread + "\"}"));
        }
        final C client = client();

        final List<String> names = inParallel(
                THREADS,
                thread -> caller(client)
                        .fetch(get("/flaky/" + thread), JsonNode.class)
                        .get("name")
                        .asText());

        assertSoftly(softly -> {
            for (int thread = 0; thread < THREADS; thread++) {
                softly.assertThat(names.get(thread)).isEqualTo("t" + thread);
                softly.assertThat(requestCount(GET, "/flaky/" + thread)).isEqualTo(2);
            }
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

        final List<Integer> codes =
                inParallel(6, index -> caller(client).send(get("/slow")).statusCode());

        assertSoftly(softly -> {
            softly.assertThat(codes).hasSize(6).containsOnly(200);
            softly.assertThat(HTTP.maxConcurrentRequests()).isEqualTo(2);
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
    protected final void send_shouldNotPaceReadOnlyPosts_whenAnIntervalIsSet() throws Exception {
        stub(POST, "/items", json("{}"));
        final Duration interval = Duration.ofSeconds(5);
        final C client = client(WireOptions.defaults().withMutationInterval(interval));
        final HttpCall plain = HttpCall.post("/items");
        final HttpCall readOnly =
                new HttpCall(plain.method(), plain.target(), plain.query(), plain.headers(), plain.body(), true);

        for (int index = 0; index < 4; index++) {
            caller(client).send(readOnly);
        }

        final List<RecordedRequest> posts = requests();
        assertSoftly(softly -> {
            softly.assertThat(posts).hasSize(4);
            for (int index = 1; index < posts.size(); index++) {
                softly.assertThat(Duration.between(
                                posts.get(index - 1).receivedAt(),
                                posts.get(index).receivedAt()))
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
