package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaderNames;
import io.github.piotr_janczukowicz.http.HttpHeaders;

/**
 * Checks of the settings that every service client makes. Exported only to the modules that build service clients; it
 * is not part of the API.
 */
public final class ClientSettings {

    private static final String DEFAULT_HEADERS = "defaultHeaders";

    private ClientSettings() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Refuses default headers that set {@code User-Agent}, which is an argument of the client.
     *
     * @param defaultHeaders the default headers of a client
     * @throws NullPointerException if {@code defaultHeaders} is {@code null}
     * @throws IllegalArgumentException if {@code defaultHeaders} holds {@code User-Agent}, in any case
     */
    public static void requireNoUserAgent(final HttpHeaders defaultHeaders) {
        requireNoHeader(defaultHeaders, HttpHeaderNames.USER_AGENT, "it is an argument of the client");
    }

    /**
     * Refuses default headers that set a header which the client sets itself.
     *
     * @param defaultHeaders the default headers of a client
     * @param name the header name, compared without regard to case
     * @param reason why the client refuses it, the end of the message
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code defaultHeaders} holds {@code name}; the message is
     *     {@code defaultHeaders must not set <name>: <reason>}
     */
    public static void requireNoHeader(final HttpHeaders defaultHeaders, final String name, final String reason) {
        requireNonNull(defaultHeaders, DEFAULT_HEADERS);
        requireNonNull(name, "name");
        requireNonNull(reason, "reason");
        if (defaultHeaders.get(name).isPresent()) {
            throw new IllegalArgumentException(DEFAULT_HEADERS + " must not set " + name + ": " + reason);
        }
    }
}
