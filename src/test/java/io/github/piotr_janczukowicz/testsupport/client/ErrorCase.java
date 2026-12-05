package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.Map;

/**
 * One unsuccessful response of a vendor and the exception the client maps it to.
 *
 * @param name the label of the case in a test report
 * @param status the HTTP status of the response
 * @param headers the response headers
 * @param body the response body as text
 * @param type the exception type the client throws
 * @param messageFragment text that the message of the exception contains; empty for none
 */
public record ErrorCase(
        String name,
        int status,
        Map<String, String> headers,
        String body,
        Class<? extends RuntimeException> type,
        String messageFragment) {

    public ErrorCase {
        requireNonNull(name, "name");
        headers = Map.copyOf(requireNonNull(headers, "headers"));
        requireNonNull(body, "body");
        requireNonNull(type, "type");
        requireNonNull(messageFragment, "messageFragment");
    }

    @Override
    public String toString() {
        return name;
    }
}
