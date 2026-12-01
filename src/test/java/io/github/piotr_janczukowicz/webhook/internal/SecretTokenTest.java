package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class SecretTokenTest {

    private final SecretToken token = SecretToken.of("s3cret-token");

    @Test
    void matches_shouldAccept_whenTheHeaderIsTheToken() {
        assertThat(token.matches("s3cret-token")).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "s3cret-tokeN", "s3cret-token ", "s3cret", "s3cret-token-and-more"})
    void matches_shouldRefuse_whenTheHeaderIsMissingOrAnotherText(final String header) {
        assertThat(token.matches(header)).isFalse();
    }

    @Test
    void of_shouldRefuse_whenTheTokenIsEmpty() {
        final Throwable thrown = catchThrowable(() -> SecretToken.of(""));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("token");
    }

    @Test
    void of_shouldRefuseNull_whenTheTokenIsNull() {
        final Throwable thrown = catchThrowable(() -> SecretToken.of(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("token");
    }
}
