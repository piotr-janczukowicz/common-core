package io.github.piotr_janczukowicz.http.client.authentication;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;
import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNotBlank;

import java.util.Optional;
import java.util.function.Supplier;

final class IdentifiedBearerAuthenticationProvider implements AuthenticationProvider {

    private final String identity;
    private final Supplier<String> tokens;

    IdentifiedBearerAuthenticationProvider(final String identity, final Supplier<String> tokens) {
        this.identity = requireNotBlank(identity, "identity");
        this.tokens = requireNonNull(tokens, "tokens");
    }

    @Override
    public Optional<Authentication> authentication() {
        return Optional.of(Authentication.ofBearer(tokens.get()).withIdentity(identity));
    }

    @Override
    public String toString() {
        return "AuthenticationProviders.bearer(" + identity + ")";
    }
}
