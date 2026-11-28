package io.github.piotr_janczukowicz.http.client.authentication;

import static io.github.piotr_janczukowicz.util.ValidationUtils.requireNonNull;

import java.util.Optional;
import java.util.function.Supplier;

final class BearerSupplierAuthenticationProvider implements AuthenticationProvider {

    private final Supplier<String> tokens;
    private final BearerAuthenticationCache cache = new BearerAuthenticationCache();

    BearerSupplierAuthenticationProvider(final Supplier<String> tokens) {
        this.tokens = requireNonNull(tokens, "tokens");
    }

    @Override
    public Optional<Authentication> authentication() {
        return Optional.of(cache.forToken(tokens.get()));
    }

    @Override
    public String toString() {
        return "AuthenticationProviders.bearer(supplier)";
    }
}
