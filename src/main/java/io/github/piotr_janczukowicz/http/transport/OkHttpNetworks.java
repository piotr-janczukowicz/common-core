package io.github.piotr_janczukowicz.http.transport;

import static io.github.piotr_janczukowicz.http.HttpHeaderNames.PROXY_AUTHORIZATION;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.util.List;
import okhttp3.CertificatePinner;
import okhttp3.Credentials;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.jspecify.annotations.Nullable;

final class OkHttpNetworks {

    private OkHttpNetworks() {
        throw new UnsupportedOperationException("Utility class");
    }

    // Only what the configuration sets is applied; whatever is left unset keeps the OkHttp default for the proxy, TLS,
    // pins and DNS.
    static void apply(final OkHttpClient.Builder builder, final HttpNetworkConfiguration network) {
        final HttpProxy proxy = network.proxy();
        if (proxy != null) {
            applyProxy(builder, proxy);
        }
        final HttpTls tls = network.tls();
        if (tls != null) {
            builder.sslSocketFactory(tls.socketFactory(), tls.trustManager());
        }
        if (!network.certificatePins().isEmpty()) {
            final CertificatePinner.Builder pins = new CertificatePinner.Builder();
            network.certificatePins().forEach((pattern, hashes) -> pins.add(pattern, hashes.toArray(String[]::new)));
            builder.certificatePinner(pins.build());
        }
        final HostResolver resolver = network.hostResolver();
        if (resolver != null) {
            builder.dns(hostname -> {
                final List<InetAddress> addresses = resolver.resolve(hostname);
                if (addresses == null || addresses.isEmpty()) {
                    throw new UnknownHostException("host resolver returned no addresses for " + hostname);
                }
                return addresses;
            });
        }
    }

    // Answers only the proxy's own challenge: the response to a CONNECT, or to a request sent in the clear through the
    // proxy. A 407 inside an established tunnel comes from the origin server and never gets the proxy credentials.
    // A second 407 means the credentials were rejected; answering again would loop.
    static @Nullable Request proxyAnswer(final Response response, final String credential) {
        final Request request = response.request();
        final boolean isProxyChallenge = "CONNECT".equals(request.method()) || !request.isHttps();
        if (!isProxyChallenge || request.header(PROXY_AUTHORIZATION) != null) {
            return null;
        }
        return request.newBuilder().header(PROXY_AUTHORIZATION, credential).build();
    }

    @SuppressWarnings("java:S2637") // hasCredentials() guarantees both are set; requireNonNull never returns null.
    private static void applyProxy(final OkHttpClient.Builder builder, final HttpProxy proxy) {
        final Proxy.Type type =
                switch (proxy.type()) {
                    case SOCKS -> Proxy.Type.SOCKS;
                    case HTTP -> Proxy.Type.HTTP;
                };
        builder.proxy(new Proxy(type, InetSocketAddress.createUnresolved(proxy.host(), proxy.port())));
        if (proxy.hasCredentials()) {
            final String credential = Credentials.basic(
                    requireNonNull(proxy.username(), "username"), requireNonNull(proxy.password(), "password"));
            builder.proxyAuthenticator((route, response) -> proxyAnswer(response, credential));
        }
    }
}
