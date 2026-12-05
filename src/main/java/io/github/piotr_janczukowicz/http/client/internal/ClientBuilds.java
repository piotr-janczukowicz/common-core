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
import java.util.function.Function;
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
        return run(transport, vendor, baseUri, null, build);
    }

    /**
     * Builds a client after the checks that every service client makes, and logs the build at debug level. The checks
     * and the build run in the same way as in {@link #build(HttpTransport, String, URI, Supplier)}: a failure of any of
     * them is logged, {@code transport} is closed with a close failure suppressed under it, and the failure is
     * rethrown.
     *
     * @param transport the transport the client owns
     * @param vendor name of the service, for the log and the refusal of plain {@code http}
     * @param baseUri the API base URI; plain {@code http} to a host that is not loopback is refused unless
     *     {@code allowInsecureHttp}
     * @param allowInsecureHttp whether plain {@code http} to a remote host is allowed
     * @param userAgent the {@code User-Agent} of the client; {@code null} is refused, after the transport is closed
     * @param details what the log adds to the build line, such as the flavor of the service, or {@code null} for
     *     nothing; read only when debug logging is on
     * @param build builds the client from the user agent
     * @param <C> the client type
     * @return the client
     * @throws NullPointerException if {@code transport}, {@code vendor}, {@code baseUri} or {@code build} is
     *     {@code null}, or if {@code userAgent} is {@code null}
     * @throws IllegalStateException if the base URI is plain {@code http} to a remote host that is not allowed
     */
    public static <C> C build(
            final HttpTransport transport,
            final String vendor,
            final URI baseUri,
            final boolean allowInsecureHttp,
            final @Nullable String userAgent,
            final @Nullable Supplier<String> details,
            final Function<String, C> build) {
        requireNonNull(transport, "transport");
        requireNonNull(vendor, "vendor");
        requireNonNull(baseUri, "baseUri");
        requireNonNull(build, "build");
        return run(transport, vendor, baseUri, details, () -> {
            final String agent = requireNonNull(userAgent, "userAgent");
            HttpUris.requireSecureOrAllowed(baseUri, vendor, allowInsecureHttp);
            return build.apply(agent);
        });
    }

    private static <C> C run(
            final HttpTransport transport,
            final String vendor,
            final URI baseUri,
            final @Nullable Supplier<String> details,
            final Supplier<C> build) {
        try {
            if (details == null) {
                LOG.atDebug()
                        .setMessage("Building a {} client for {}")
                        .addArgument(vendor)
                        .addArgument(() -> HttpUris.describeSafe(baseUri))
                        .log();
            } else {
                LOG.atDebug()
                        .setMessage("Building a {} client for {}: {}")
                        .addArgument(vendor)
                        .addArgument(() -> HttpUris.describeSafe(baseUri))
                        .addArgument(details)
                        .log();
            }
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
