package io.github.piotr_janczukowicz.http.client.internal;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.HttpCallObserver;
import io.github.piotr_janczukowicz.http.client.HttpClient;
import io.github.piotr_janczukowicz.http.client.HttpClientConfiguration;
import io.github.piotr_janczukowicz.http.client.HttpErrorMapper;
import io.github.piotr_janczukowicz.http.client.HttpOriginGuard;
import io.github.piotr_janczukowicz.http.client.authentication.AuthenticationProvider;
import io.github.piotr_janczukowicz.http.transport.HttpTransport;
import io.github.piotr_janczukowicz.http.uri.HttpUris;
import io.github.piotr_janczukowicz.util.IoUtils;
import java.net.URI;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The shared half of building a service client. Exported only to the modules that build service clients; it is not part
 * of the API.
 */
public final class ClientBuilds {

    private static final Logger LOG = LoggerFactory.getLogger(ClientBuilds.class);

    private ClientBuilds() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * The builder of the HTTP client of a service.
     *
     * @param transport the transport stack the client owns
     * @param baseUri the API base URI
     * @param headers the default headers of every request
     * @param guard decides which resolved request URIs may be sent
     * @param errorMapper turns an unsuccessful response into the exception of the service
     * @param auth source of the credentials
     * @param headersObserver observes the headers of every final response
     * @param callObserver reports every finished call, or {@code null} for none
     * @return the builder
     * @throws NullPointerException if an argument other than {@code callObserver} is {@code null}
     */
    public static HttpClient.Builder http(
            final HttpTransport transport,
            final URI baseUri,
            final HttpHeaders headers,
            final HttpOriginGuard guard,
            final HttpErrorMapper errorMapper,
            final AuthenticationProvider auth,
            final Consumer<HttpHeaders> headersObserver,
            final @Nullable HttpCallObserver callObserver) {
        final HttpClient.Builder builder = HttpClient.builder(transport, new HttpClientConfiguration(baseUri, headers))
                .originGuard(guard)
                .errorMapper(errorMapper)
                .auth(auth)
                .responseHeadersObserver(headersObserver);
        if (callObserver != null) {
            builder.callObserver(callObserver);
        }
        return builder;
    }

    /**
     * Builds a client and logs the build at debug level. If building fails, the failure is logged, {@code transport} is
     * closed and the failure is rethrown, so a failed build leaves nothing open for the caller to release.
     *
     * @param transport the transport the client owns
     * @param vendor name of the service, for the log
     * @param baseUri the API base URI, for the log
     * @param build builds the client
     * @param <C> the client type
     * @return the client
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <C> C build(
            final HttpTransport transport, final String vendor, final URI baseUri, final Supplier<C> build) {
        requireNonNull(transport, "transport");
        requireNonNull(vendor, "vendor");
        requireNonNull(baseUri, "baseUri");
        requireNonNull(build, "build");
        try {
            LOG.atDebug()
                    .setMessage("Building a {} client for {}")
                    .addArgument(vendor)
                    .addArgument(() -> HttpUris.describeSafe(baseUri))
                    .log();
            return build.get();
        } catch (final RuntimeException failed) {
            LOG.atDebug()
                    .setMessage("Building the {} client failed with {}: {}; the transport is closed")
                    .addArgument(vendor)
                    .addArgument(failed.getClass().getName())
                    .addArgument(failed.getMessage())
                    .log();
            IoUtils.closeSuppressing(transport, failed);
            throw failed;
        }
    }
}
