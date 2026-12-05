package io.github.piotr_janczukowicz.testsupport.client;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.net.URI;
import java.util.Map;
import java.util.function.Function;

/**
 * One way a vendor client authenticates: a client that sends it and the credential headers it puts on a request. Suites
 * run the checks that depend on credentials once for each case.
 *
 * @param name the label of the case in a test report
 * @param client creates a client for the given server root without a path; the suite closes it
 * @param sentHeaders the credential headers the client sends and a redirect to another origin must drop, with their
 *     values
 * @param <C> the vendor client
 */
public record CredentialCase<C extends AutoCloseable>(
        String name, Function<URI, C> client, Map<String, String> sentHeaders) {

    public CredentialCase {
        requireNonNull(name, "name");
        requireNonNull(client, "client");
        sentHeaders = Map.copyOf(requireNonNull(sentHeaders, "sentHeaders"));
    }

    @Override
    public String toString() {
        return name;
    }
}
