package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpRequest;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStreamResponse;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import java.io.IOException;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * {@link HttpTransport} decorator that rewrites each request just before the transport below it sends it. It sits
 * directly over the base transport of a client stack, so it sees every retry attempt, every redirect hop (cross-origin
 * ones included) and every cache revalidation as sent.
 *
 * <p>The rule must be thread-safe and side-effect free, and must not add credentials, because the per-credential state
 * of the layers above is keyed by the request as the client built it. A rule that returns {@code null} fails the
 * request with a {@link NullPointerException}, and a rule that throws fails it with that exception; in both cases
 * nothing is sent. This transport never throws {@link java.net.ConnectException} or
 * {@link java.net.NoRouteToHostException} itself.
 *
 * <p>The class is public only because a sealed {@code permits} clause can name only an accessible type; the constructor
 * is package-private, so only {@link ClientStack} builds one.
 */
public final class RequestRulesHttpTransport implements HttpTransport {

    private final HttpTransport delegate;
    private final UnaryOperator<HttpRequest> rule;

    /**
     * Applies {@code rule} to every request before {@code delegate} sends it.
     *
     * @param delegate transport that sends the rewritten requests; closed when this one is closed
     * @param rule rewrites a request; must not return {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    RequestRulesHttpTransport(final HttpTransport delegate, final UnaryOperator<HttpRequest> rule) {
        this.delegate = requireNonNull(delegate, "delegate");
        this.rule = requireNonNull(rule, "rule");
    }

    @Override
    public HttpResponse execute(final HttpRequest request) throws IOException {
        return delegate.execute(rewrite(request));
    }

    @Override
    public HttpStreamResponse stream(final HttpRequest request) throws IOException {
        return delegate.stream(rewrite(request));
    }

    @Override
    public void close() {
        delegate.close();
    }

    private HttpRequest rewrite(final HttpRequest request) {
        return Objects.requireNonNull(rule.apply(request), "the request rule returned null");
    }
}
