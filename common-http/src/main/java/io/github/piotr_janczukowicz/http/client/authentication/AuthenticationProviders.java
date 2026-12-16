package io.github.piotr_janczukowicz.http.client.authentication;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Factory for {@link AuthenticationProvider}, covering the usual schemes: {@link #bearer(String)} and
 * {@link #bearer(Supplier)} for tokens, {@link #basic(String, String)} for a user and password or a client ID and
 * secret, and {@link #none()} for no credentials.
 */
public final class AuthenticationProviders {

    private AuthenticationProviders() {
        throw new UnsupportedOperationException("Utility class");
    }

    /**
     * Fixed bearer token.
     *
     * @param token bearer token, not including the {@code Bearer } prefix
     * @return provider that always sends {@code Bearer <token>}; its {@code toString} does not show the token
     * @throws NullPointerException if {@code token} is {@code null}
     * @throws IllegalArgumentException if {@code token} is blank
     */
    public static AuthenticationProvider bearer(final String token) {
        return new BearerAuthenticationProvider(token);
    }

    /**
     * Bearer token from {@code tokens} on each request. Use it for a token that changes over time, such as an OAuth
     * user token that the caller refreshes. A 401 is not retried, because the provider cannot tell whether the supplier
     * would now return another token.
     *
     * @param tokens token supplier, called on each request
     * @return provider that sends {@code Bearer} with the value {@code tokens} returns
     * @throws NullPointerException if {@code tokens} is {@code null}
     * @throws IllegalArgumentException at request time if {@code tokens} returns a blank value
     */
    public static AuthenticationProvider bearer(final Supplier<String> tokens) {
        return new BearerSupplierAuthenticationProvider(tokens);
    }

    /**
     * Bearer token from {@code tokens} on each request, of the principal {@code identity}. The identity stays the same
     * when the token changes, so the rate-limit state and the response cache survive each replacement; it must be
     * unique per principal. A 401 is not retried.
     *
     * @param identity name of the principal, such as a service account; it appears in logs, so it must not be the token
     * @param tokens token supplier, called on each request; an exception it throws reaches the caller of that request
     *     unchanged
     * @return provider that sends {@code Bearer} with the value {@code tokens} returns; its {@code toString} shows the
     *     identity only
     * @throws NullPointerException if an argument is {@code null}, or at request time if {@code tokens} returns
     *     {@code null}
     * @throws IllegalArgumentException if {@code identity} is blank, or at request time if {@code tokens} returns a
     *     blank value
     */
    public static AuthenticationProvider bearer(final String identity, final Supplier<String> tokens) {
        return new IdentifiedBearerAuthenticationProvider(identity, tokens);
    }

    /**
     * Bearer token from {@code tokens} on each request, which is renewed after a 401 when {@code canRenew} accepts the
     * rejected token. Use it for a token that the caller refreshes after it expires, such as an OAuth user token: the
     * predicate receives the token value that the server rejected and returns {@code true} once a different token is
     * available from {@code tokens}. The client then sends the request once more; a second 401 is the result. A
     * predicate that returns {@code false} behaves like {@link #bearer(Supplier)}.
     *
     * @param tokens token supplier, called on each request
     * @param canRenew receives the rejected token value; {@code true} to send the request again with the token
     *     {@code tokens} returns now
     * @return provider that sends {@code Bearer} with the value {@code tokens} returns, and renews it after a 401 as
     *     {@code canRenew} decides; its {@code toString} does not show the token
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException at request time if {@code tokens} returns a blank value
     */
    public static AuthenticationProvider bearer(final Supplier<String> tokens, final Predicate<String> canRenew) {
        return new RenewableBearerAuthenticationProvider(tokens, canRenew);
    }

    /**
     * Basic authentication with a fixed user and password, or client ID and client secret. The identity is
     * {@code basic:{user}}, which stays the same when the password rotates. A 401 is not retried.
     *
     * @param user username or client ID; it must not be blank or contain {@code :}
     * @param password password or client secret; it must not be blank
     * @return provider that sends {@code Basic} and the Base64 of {@code user:password}; its {@code toString} shows the
     *     user only
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code user} is blank or contains {@code :}, or {@code password} is blank;
     *     the message never contains the password
     */
    public static AuthenticationProvider basic(final String user, final String password) {
        return new BasicAuthenticationProvider(user, password);
    }

    /**
     * No authentication: requests carry no {@code Authorization} header, and they are keyed as anonymous by the
     * rate-limit gate and the response cache.
     *
     * @return provider that never authenticates
     */
    public static AuthenticationProvider none() {
        return NoneAuthenticationProvider.INSTANCE;
    }

    /**
     * Fixed token sent as the raw value of a header of its own, for an API whose credential is not an
     * {@code Authorization} scheme, such as GitLab's {@code JOB-TOKEN} and {@code PRIVATE-TOKEN}.
     *
     * @param headerName name of the header; a valid header name that is not another credential channel
     *     ({@code Authorization}, {@code Proxy-Authorization}, {@code Cookie}, {@code Set-Cookie})
     * @param token the header value, a secret
     * @return provider that always sends {@code headerName: token}, whose
     *     {@link AuthenticationProvider#credentialHeaderName()} is {@code headerName}; its {@code toString} does not
     *     show the token
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code headerName} is not allowed or {@code token} is blank
     */
    public static AuthenticationProvider header(final String headerName, final String token) {
        return new HeaderAuthenticationProvider(headerName, token);
    }
}
