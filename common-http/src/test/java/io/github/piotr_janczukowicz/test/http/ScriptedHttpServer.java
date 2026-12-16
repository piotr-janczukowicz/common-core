package io.github.piotr_janczukowicz.test.http;

import com.sun.net.httpserver.HttpExchange;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.testsupport.LoopbackHttpServer;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class ScriptedHttpServer implements AutoCloseable {

    private final LoopbackHttpServer server;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger disconnects = new AtomicInteger();
    private final Semaphore disconnectSignal = new Semaphore(0);
    private final AtomicReference<Throwable> scriptFailure = new AtomicReference<>();

    @FunctionalInterface
    public interface Script {

        void run(int call, HttpExchange exchange) throws Exception;
    }

    public ScriptedHttpServer(final Script script) throws IOException {
        this.server = LoopbackHttpServer.start("/", exchange -> {
            final int call = calls.incrementAndGet();
            try (exchange) {
                try {
                    script.run(call, exchange);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (final IOException clientGone) {
                    disconnects.incrementAndGet();
                    disconnectSignal.release();
                } catch (final Exception | AssertionError failure) {
                    scriptFailure.compareAndSet(null, failure);
                }
            }
        });
    }

    public URI uri() {
        return server.uri();
    }

    public HttpRequest request() {
        return new HttpRequest(HttpMethod.GET, uri(), HttpHeaders.empty(), null);
    }

    public int calls() {
        return calls.get();
    }

    public boolean awaitDisconnects(final int expected, final Duration timeout) throws InterruptedException {
        if (!disconnectSignal.tryAcquire(expected, timeout.toNanos(), TimeUnit.NANOSECONDS)) {
            return false;
        }
        disconnectSignal.release(expected);
        return true;
    }

    public int disconnects() {
        return disconnects.get();
    }

    @Override
    public void close() {
        server.close();
        final Throwable failure = scriptFailure.get();
        if (failure instanceof final AssertionError assertion) {
            throw assertion;
        }
        if (failure != null) {
            throw new IllegalStateException("A script of the server failed", failure);
        }
    }
}
