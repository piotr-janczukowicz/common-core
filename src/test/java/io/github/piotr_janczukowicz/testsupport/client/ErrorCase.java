package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.client.HttpException;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One unsuccessful response of a vendor and the exception the client maps it to.
 *
 * @param name the label of the case in a test report
 * @param status the HTTP status of the response
 * @param headers the response headers
 * @param body the response body as text
 * @param type the exception type the client throws
 * @param messageFragment text that the message of the exception contains; empty for none
 * @param check assertions on the exception beyond its type, status and message, such as vendor fields; they throw an
 *     assertion error to fail
 */
public record ErrorCase(
        String name,
        int status,
        Map<String, String> headers,
        String body,
        Class<? extends HttpException> type,
        String messageFragment,
        Consumer<? super HttpException> check) {

    public ErrorCase {
        requireNonNull(name, "name");
        headers = Map.copyOf(requireNonNull(headers, "headers"));
        requireNonNull(body, "body");
        requireNonNull(type, "type");
        requireNonNull(messageFragment, "messageFragment");
        requireNonNull(check, "check");
    }

    /**
     * Creates a case without further assertions.
     *
     * @param name the label of the case in a test report
     * @param status the HTTP status of the response
     * @param headers the response headers
     * @param body the response body as text
     * @param type the exception type the client throws
     * @param messageFragment text that the message of the exception contains; empty for none
     */
    public ErrorCase(
            final String name,
            final int status,
            final Map<String, String> headers,
            final String body,
            final Class<? extends HttpException> type,
            final String messageFragment) {
        this(name, status, headers, body, type, messageFragment, failure -> {});
    }

    @Override
    public String toString() {
        return name;
    }
}
