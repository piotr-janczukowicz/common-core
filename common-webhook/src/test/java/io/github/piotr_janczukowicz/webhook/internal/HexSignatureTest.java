package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class HexSignatureTest {

    private static final String PREFIX = "sha256=";
    private static final byte[] SECRET = "It's a Secret to Everybody".getBytes(StandardCharsets.UTF_8);
    private static final byte[] BODY = "Hello, World!".getBytes(StandardCharsets.UTF_8);
    private static final String DIGEST = "757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17";

    private final HexSignature signature = HexSignature.of(PREFIX, SECRET);

    @Test
    void verify_shouldAccept_whenTheHeaderIsTheSignatureInEitherCase() {
        assertThat(signature.verify(PREFIX + DIGEST, BODY)).isEqualTo(Verdict.VALID);
        assertThat(signature.verify(PREFIX + DIGEST.toUpperCase(Locale.ROOT), BODY))
                .isEqualTo(Verdict.VALID);
    }

    @Test
    void verify_shouldRefuse_whenTheHeaderIsMissing() {
        assertThat(signature.verify(null, BODY)).isEqualTo(Verdict.MISSING_HEADER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", DIGEST, "sha1=" + DIGEST, PREFIX + "zz", PREFIX + "757"})
    void verify_shouldRefuse_whenTheHeaderHasAnotherForm(final String header) {
        assertThat(signature.verify(header, BODY)).isEqualTo(Verdict.MALFORMED_HEADER);
    }

    @Test
    void verify_shouldRefuse_whenTheBodyWasChanged() {
        final byte[] changed = "Hello, World?".getBytes(StandardCharsets.UTF_8);

        assertThat(signature.verify(PREFIX + DIGEST, changed)).isEqualTo(Verdict.NO_MATCH);
    }

    @ParameterizedTest
    @ValueSource(strings = {PREFIX, PREFIX + "757107"})
    void verify_shouldRefuse_whenTheDigestIsShorter(final String header) {
        assertThat(signature.verify(header, BODY)).isEqualTo(Verdict.NO_MATCH);
    }

    @Test
    void sign_shouldGiveTheHeader_whenTheBodyIsSigned() {
        assertThat(signature.sign(BODY)).isEqualTo(PREFIX + DIGEST);
    }

    @Test
    void of_shouldRefuse_whenTheSecretIsEmpty() {
        final Throwable thrown = catchThrowable(() -> HexSignature.of(PREFIX, new byte[0]));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("secret");
    }

    @Test
    void of_shouldRefuseNull_whenThePrefixIsNull() {
        final Throwable thrown = catchThrowable(() -> HexSignature.of(null, SECRET));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("prefix");
    }

    @Test
    void of_shouldRefuseNull_whenTheSecretIsNull() {
        final Throwable thrown = catchThrowable(() -> HexSignature.of(PREFIX, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("secret");
    }

    @Test
    void verify_shouldRefuseNull_whenTheBodyIsNull() {
        final Throwable thrown = catchThrowable(() -> signature.verify(PREFIX + DIGEST, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("body");
    }

    @Test
    void sign_shouldRefuseNull_whenTheBodyIsNull() {
        final Throwable thrown = catchThrowable(() -> signature.sign(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("body");
    }
}
