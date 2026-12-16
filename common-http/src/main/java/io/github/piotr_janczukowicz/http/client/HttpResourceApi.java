package io.github.piotr_janczukowicz.http.client;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.http.HttpStatus;
import io.github.piotr_janczukowicz.uri.PathTemplate;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.util.Optional;
import java.util.Set;

/**
 * Shared helpers for REST resource APIs: the {@link HttpCall} for each verb of a path template, and the answers that
 * are text. Sending and JSON decoding is done by an {@link AbstractHttpCaller}, and JSON encoding by
 * {@link AbstractHttpCaller#json(HttpCall, Object)}.
 */
public abstract class HttpResourceApi {

    private final AbstractHttpCaller caller;

    /**
     * Resource API that reads its text answers through {@code caller}.
     *
     * @param caller sends the calls of this resource
     * @throws NullPointerException if {@code caller} is {@code null}
     */
    protected HttpResourceApi(final AbstractHttpCaller caller) {
        this.caller = requireNonNull(caller, "caller");
    }

    /**
     * The caller that sends the calls of this resource.
     *
     * @return the caller given to the constructor
     */
    protected final AbstractHttpCaller httpCaller() {
        return caller;
    }

    /**
     * GET the expanded {@code path}.
     *
     * @param path API path template
     * @param values placeholder values in order; the accepted types are {@link String}, {@link Integer} and
     *     {@link Long}
     * @return call
     * @throws NullPointerException if {@code path} is {@code null} or a value is {@code null}
     * @throws IllegalArgumentException if expansion fails, because the count of values is wrong, a value has another
     *     type, or a segment is invalid
     */
    protected HttpCall get(final PathTemplate path, final Object... values) {
        return HttpCall.get(path.expand(values));
    }

    /**
     * POST the expanded {@code path}.
     *
     * @param path API path template
     * @param values placeholder values in order; the accepted types are {@link String}, {@link Integer} and
     *     {@link Long}
     * @return call
     * @throws NullPointerException if {@code path} is {@code null} or a value is {@code null}
     * @throws IllegalArgumentException if expansion fails, because the count of values is wrong, a value has another
     *     type, or a segment is invalid
     */
    protected HttpCall post(final PathTemplate path, final Object... values) {
        return HttpCall.post(path.expand(values));
    }

    /**
     * POST {@code uri}.
     *
     * @param uri absolute URI
     * @return call
     * @throws NullPointerException if {@code uri} is {@code null}
     */
    protected HttpCall post(final URI uri) {
        return HttpCall.of(HttpMethod.POST, requireNonNull(uri, "uri"));
    }

    /**
     * PUT the expanded {@code path}.
     *
     * @param path API path template
     * @param values placeholder values in order; the accepted types are {@link String}, {@link Integer} and
     *     {@link Long}
     * @return call
     * @throws NullPointerException if {@code path} is {@code null} or a value is {@code null}
     * @throws IllegalArgumentException if expansion fails, because the count of values is wrong, a value has another
     *     type, or a segment is invalid
     */
    protected HttpCall put(final PathTemplate path, final Object... values) {
        return HttpCall.put(path.expand(values));
    }

    /**
     * PATCH the expanded {@code path}.
     *
     * @param path API path template
     * @param values placeholder values in order; the accepted types are {@link String}, {@link Integer} and
     *     {@link Long}
     * @return call
     * @throws NullPointerException if {@code path} is {@code null} or a value is {@code null}
     * @throws IllegalArgumentException if expansion fails, because the count of values is wrong, a value has another
     *     type, or a segment is invalid
     */
    protected HttpCall patch(final PathTemplate path, final Object... values) {
        return HttpCall.patch(path.expand(values));
    }

    /**
     * DELETE the expanded {@code path}.
     *
     * @param path API path template
     * @param values placeholder values in order; the accepted types are {@link String}, {@link Integer} and
     *     {@link Long}
     * @return call
     * @throws NullPointerException if {@code path} is {@code null} or a value is {@code null}
     * @throws IllegalArgumentException if expansion fails, because the count of values is wrong, a value has another
     *     type, or a segment is invalid
     */
    protected HttpCall delete(final PathTemplate path, final Object... values) {
        return HttpCall.delete(path.expand(values));
    }

    /**
     * Sends {@code call} and returns the body of the answer as text, decoded with the charset of its content type
     * (UTF-8 when it names none). Bytes that are not valid in that charset become replacement characters. A successful
     * answer without a body is an empty string.
     *
     * @param call the call to send
     * @return the text of the body
     * @throws IOException if the transport fails
     * @throws NullPointerException if {@code call} is {@code null}
     */
    protected final String fetchText(final HttpCall call) throws IOException {
        return text(caller.send(requireNonNull(call, "call")));
    }

    /**
     * Sends {@code call}, which names its own {@code Accept}, and returns the body of the answer as text, decoded as
     * {@link #fetchText(HttpCall)} does.
     *
     * @param call the call to send
     * @return the text of the body, {@code ""} when a successful answer has no body, or an empty {@link Optional} on
     *     HTTP 404
     * @throws IOException if the transport fails
     * @throws NullPointerException if {@code call} is {@code null}
     */
    protected final Optional<String> findText(final HttpCall call) throws IOException {
        final HttpResponse response = caller.send(requireNonNull(call, "call"), Set.of(HttpStatus.NOT_FOUND.code()));
        return response.hasStatus(HttpStatus.NOT_FOUND) ? Optional.empty() : Optional.of(text(response));
    }

    private static String text(final HttpResponse response) {
        final Charset charset = response.charset();
        return response.body().mapBytes(bytes -> new String(bytes, charset), () -> "");
    }
}
