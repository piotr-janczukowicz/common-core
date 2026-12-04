package io.github.piotr_janczukowicz.http.client;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.ACCEPT;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.json.JsonType;
import java.io.IOException;
import java.util.Optional;

/**
 * Sends the calls of a service that its typed APIs do not cover, through the client of that service. The call gets the
 * client's authentication, retry, error mapping and origin guard. A service API extends it with the request type of the
 * service and adds what is specific to the service, such as its lists.
 *
 * @param <R> the request type of the service
 */
public abstract class HttpGenericApi<R extends HttpGenericRequest> extends HttpResourceApi {

    private final AbstractHttpCaller caller;

    /**
     * Generic API that sends through {@code caller}.
     *
     * @param caller sends and decodes the calls
     * @throws NullPointerException if {@code caller} is {@code null}
     */
    protected HttpGenericApi(final AbstractHttpCaller caller) {
        super(caller);
        this.caller = caller;
    }

    /**
     * Sends {@code request} and decodes a successful response body.
     *
     * @param request the call to send, of any method
     * @param type type of the response body, including type arguments
     * @param <T> response body type
     * @return the decoded body
     * @throws IOException if the transport fails
     * @throws HttpEmptyResponseException if a successful response has no body, for example HTTP 204; use
     *     {@link #send(HttpGenericRequest)} for such calls
     * @throws NullPointerException if an argument is {@code null}
     */
    public final <T> T fetch(final R request, final JsonType<T> type) throws IOException {
        requireNonNull(type, "type");
        return caller.fetch(toCall(request), type);
    }

    /**
     * Sends {@code request} and returns the raw response, for the status, the headers or a body that is not JSON.
     *
     * @param request the call to send, of any method
     * @return the response of a successful call
     * @throws IOException if the transport fails
     * @throws NullPointerException if {@code request} is {@code null}
     */
    public final HttpResponse send(final R request) throws IOException {
        return caller.send(toCall(request));
    }

    /**
     * Sends {@code request} with {@code Accept: mediaType} and returns the body as text.
     *
     * @param request the call to send; it should be a GET
     * @param mediaType media type for the {@code Accept} header
     * @return the body text, {@code ""} when a successful response has no body, or an empty {@link Optional} on HTTP
     *     404
     * @throws IOException if the transport fails
     * @throws NullPointerException if an argument is {@code null}
     */
    public final Optional<String> fetchText(final R request, final String mediaType) throws IOException {
        requireNonNull(mediaType, "mediaType");
        return findText(toCall(request).withHeader(ACCEPT, mediaType));
    }

    private HttpCall toCall(final R request) {
        return requireNonNull(request, "request").toCall();
    }
}
