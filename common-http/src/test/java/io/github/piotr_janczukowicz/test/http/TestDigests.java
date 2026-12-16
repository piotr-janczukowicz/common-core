package io.github.piotr_janczukowicz.test.http;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.AUTHORIZATION;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpMethod;
import io.github.piotr_janczukowicz.http.HttpRequest;
import java.net.URI;

/** The keyed digest of a credential, as the library computes it, for the expected values of tests. */
public final class TestDigests {

    private static final String KEY_PREFIX = "auth:";

    private TestDigests() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Returns the digest that the library keys a credential by, read from the credential key of a request that sends
     * the value in its {@code Authorization} header.
     *
     * @param value the text that is digested
     * @return the digest, in lowercase hexadecimal
     */
    public static String of(final String value) {
        final String key = new HttpRequest(
                        HttpMethod.GET,
                        URI.create("https://api.example.test/"),
                        HttpHeaders.of(AUTHORIZATION, value),
                        null)
                .credentialKey();
        return key.substring(KEY_PREFIX.length());
    }
}
