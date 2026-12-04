package io.github.piotr_janczukowicz.http.client;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.uri.PathTemplate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A call that the typed APIs do not describe: any method, a path template below the API base, a query, headers and a
 * raw body. A service's request type implements it and adds what the service refuses or fixes, such as reserved
 * headers.
 *
 * <p>The path is relative to the API base and may contain placeholders in braces; each path variable fills one
 * placeholder in order and is percent-encoded as a single segment, so a value such as {@code a/b} or {@code ..} cannot
 * change the path.
 */
public interface HttpGenericRequest {

    /**
     * The HTTP method.
     *
     * @return the method
     */
    HttpMethod method();

    /**
     * The path template below the API base.
     *
     * @return the template, starting with {@code /}
     */
    String path();

    /**
     * The values for the placeholders of the path.
     *
     * @return the values, in order
     */
    List<String> pathVariables();

    /**
     * The query parameters.
     *
     * @return the parameters, name to values
     */
    Map<String, List<String>> query();

    /**
     * The extra request headers.
     *
     * @return the headers
     */
    HttpHeaders headers();

    /**
     * The raw request body.
     *
     * @return the body, or {@code null} for none
     */
    @Nullable HttpBody body();

    /**
     * The call this request describes, with the path expanded.
     *
     * @return the call to send
     * @throws IllegalArgumentException if the path cannot be expanded with the path variables
     */
    default HttpCall toCall() {
        final String expanded = PathTemplate.of(path()).expand(pathVariables().toArray());
        final HttpCall call =
                HttpCall.of(method(), expanded).withQueryValues(query()).withHeaders(headers());
        final HttpBody body = body();
        return body == null ? call : call.withBody(body);
    }
}
