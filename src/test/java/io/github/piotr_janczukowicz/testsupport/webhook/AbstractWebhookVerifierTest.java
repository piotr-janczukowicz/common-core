package io.github.piotr_janczukowicz.testsupport.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * What every webhook verifier does: it accepts a delivery of its secret, and refuses one without its headers, one of
 * another secret and {@code null} arguments. A subclass gives the verifier and an accepted delivery.
 *
 * @param <V> the verifier type
 */
@UnitTest
public abstract class AbstractWebhookVerifierTest<V> {

    /**
     * Returns a verifier that accepts the delivery of {@link #headers()} and {@link #body()}.
     *
     * @return the verifier
     */
    protected abstract V verifier();

    /**
     * Returns a verifier of another secret, which refuses that delivery.
     *
     * @return the verifier
     */
    protected abstract V otherVerifier();

    /**
     * Returns the headers of an accepted delivery.
     *
     * @return the headers the verifier reads and no others, at least one; the delivery is refused without any of them
     */
    protected abstract Map<String, String> headers();

    /**
     * Returns the body of an accepted delivery.
     *
     * @return the body
     */
    protected abstract byte[] body();

    /**
     * Calls the verifier with the arguments as they are.
     *
     * @param verifier the verifier
     * @param header the header lookup, or {@code null} for a call the verifier refuses
     * @param body the body, or {@code null} for a call the verifier refuses
     * @return what the verifier answers
     */
    protected abstract boolean isValid(
            V verifier, @Nullable Function<String, @Nullable String> header, byte @Nullable [] body);

    /** Creates a verifier of a {@code null} secret, which is refused. */
    protected abstract void ofNullSecret();

    /**
     * Returns the name of the secret argument.
     *
     * @return the name that a refused secret is reported with
     */
    protected abstract String secretName();

    @Test
    protected final void isValid_shouldAccept_whenTheDeliveryIsOfTheSecret() {
        final Map<String, String> headers = headers();

        final boolean valid = isValid(verifier(), headers::get, body());

        assertThat(valid).isTrue();
    }

    @Test
    protected final void isValid_shouldRefuse_whenAHeaderIsMissing() {
        final Map<String, String> headers = headers();
        final V verifier = verifier();

        assertThat(headers).isNotEmpty();
        assertSoftly(softly -> headers.keySet().forEach(name -> {
            final Map<String, String> without = new HashMap<>(headers);
            without.remove(name);

            softly.assertThat(isValid(verifier, without::get, body()))
                    .as("without %s", name)
                    .isFalse();
        }));
    }

    @Test
    protected final void isValid_shouldRefuse_whenTheSecretIsAnother() {
        final Map<String, String> headers = headers();

        final boolean valid = isValid(otherVerifier(), headers::get, body());

        assertThat(valid).isFalse();
    }

    @Test
    protected final void isValid_shouldRefuseNull_whenTheHeaderLookupIsNull() {
        final V verifier = verifier();

        final Throwable thrown = catchThrowable(() -> isValid(verifier, null, body()));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("header must not be null");
    }

    @Test
    protected final void isValid_shouldRefuseNull_whenTheBodyIsNull() {
        final V verifier = verifier();
        final Map<String, String> headers = headers();

        final Throwable thrown = catchThrowable(() -> isValid(verifier, headers::get, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("body must not be null");
    }

    @Test
    protected final void of_shouldRefuseNull_whenTheSecretIsNull() {
        final Throwable thrown = catchThrowable(this::ofNullSecret);

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage(secretName() + " must not be null");
    }
}
