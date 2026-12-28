package io.github.piotr_janczukowicz.test.http;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.net.URI;

public final class LinkHeaders {

    private LinkHeaders() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static String next(final URI uri) {
        return next(requireNonNull(uri, "uri").toString());
    }

    public static String next(final String uri) {
        return "<" + requireNonNull(uri, "uri") + ">; rel=\"next\"";
    }
}
