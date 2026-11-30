package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class SecretTokenTest {

    private final SecretToken token = SecretToken.of("s3cret-token");

    @Test
    void verify_shouldAccept_whenTheHeaderIsTheToken() {
        assertThat(token.verify("s3cret-token")).isEqualTo(Verdict.VALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "s3cret-tokeN", "s3cret-token ", "s3cret", "s3cret-token-and-more"})
    void verify_shouldRefuse_whenTheHeaderIsAnotherText(final String header) {
        assertThat(token.verify(header)).isEqualTo(Verdict.NO_MATCH);
    }

    @Test
    void verify_shouldRefuse_whenTheHeaderIsMissing() {
        assertThat(token.verify(null)).isEqualTo(Verdict.MISSING_HEADER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t\n"})
    void of_shouldRefuse_whenTheTokenIsBlank(final String blank) {
        final Throwable thrown = catchThrowable(() -> SecretToken.of(blank));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("token must not be blank");
    }

    @Test
    void of_shouldRefuseNull_whenTheTokenIsNull() {
        final Throwable thrown = catchThrowable(() -> SecretToken.of(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("token");
    }
}
