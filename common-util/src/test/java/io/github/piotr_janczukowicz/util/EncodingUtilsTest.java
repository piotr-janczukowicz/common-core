package io.github.piotr_janczukowicz.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EncodingUtilsTest {

    @Test
    void constructor_shouldThrow_whenInstantiatedViaReflection() throws ReflectiveOperationException {
        UtilityClassAssertions.assertNotInstantiable(EncodingUtils.class);
    }

    @Test
    void decodeBase64_shouldReturnDecodedBytes_whenValid() {
        final String value = "aGVsbG8=";
        final String message = "not valid base64";

        final byte[] result = EncodingUtils.decodeBase64(value, message);

        assertThat(result).isEqualTo("hello".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void decodeBase64_shouldThrowWithoutCause_whenInvalid() {
        final String value = "not*base64";
        final String message = "not valid base64";

        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeBase64(value, message));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(message)
                .hasNoCause();
    }

    @Test
    void decodeBase64_shouldThrow_whenNull() {
        final String value = null;
        final String message = "not valid base64";

        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeBase64(value, message));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("value must not be null");
    }

    @Test
    void decodeBase64_shouldThrow_whenMessageNull() {
        final String value = "aGVsbG8=";
        final String message = null;

        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeBase64(value, message));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("message must not be null");
    }

    @Test
    void decodeBase64_shouldThrow_whenMessageBlank() {
        final String value = "aGVsbG8=";
        final String message = " ";

        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeBase64(value, message));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("message must not be blank");
    }

    @ParameterizedTest
    @ValueSource(strings = {"_-8=", "aGVs\r\nbG8="})
    void decodeBase64_shouldThrow_whenUrlSafeOrMimeInput(final String value) {
        final String message = "not valid base64";

        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeBase64(value, message));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage(message);
    }

    @Test
    void encodeBase64_shouldReturnPaddedText_whenBytesAreGiven() {
        final byte[] bytes = "hello!?".getBytes(StandardCharsets.UTF_8);

        final String encoded = EncodingUtils.encodeBase64(bytes);

        assertThat(encoded).isEqualTo("aGVsbG8hPw==");
    }

    @Test
    void encodeBase64_shouldThrowNullPointerException_whenBytesIsNull() {
        final Throwable thrown = catchThrowable(() -> EncodingUtils.encodeBase64(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("bytes must not be null");
    }

    @Test
    void decodeWrappedBase64_shouldIgnoreLineBreaks_whenTextIsWrapped() {
        final byte[] decoded = EncodingUtils.decodeWrappedBase64("aGVs\nbG8h\r\nPw==\n", "bad content");

        assertThat(decoded).isEqualTo("hello!?".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void decodeWrappedBase64_shouldThrowTheMessage_whenTextIsNotBase64() {
        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeWrappedBase64("a b", "bad content"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("bad content");
    }

    @Test
    void decodeWrappedBase64_shouldThrowNullPointerException_whenValueIsNull() {
        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeWrappedBase64(null, "bad content"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("value must not be null");
    }

    @Test
    void decodeUtf8Strict_shouldReturnText_whenValid() {
        final byte[] bytes = "héllo €".getBytes(StandardCharsets.UTF_8);

        final var result = EncodingUtils.decodeUtf8Strict(bytes);

        assertThat(result).contains("héllo €");
    }

    @Test
    void decodeUtf8Strict_shouldReturnEmptyString_whenArrayEmpty() {
        final var result = EncodingUtils.decodeUtf8Strict(new byte[0]);

        assertThat(result).contains("");
    }

    @Test
    void decodeUtf8Strict_shouldReturnEmpty_whenMalformed() {
        final byte[] bytes = {(byte) 0xC3, (byte) 0x28};

        final var result = EncodingUtils.decodeUtf8Strict(bytes);

        assertThat(result).isEmpty();
    }

    @Test
    void decodeUtf8Strict_shouldReturnEmpty_whenTruncatedSequence() {
        final byte[] bytes = {'a', (byte) 0xE2, (byte) 0x82};

        final var result = EncodingUtils.decodeUtf8Strict(bytes);

        assertThat(result).isEmpty();
    }

    @Test
    void decodeUtf8Strict_shouldThrow_whenBytesNull() {
        final Throwable thrown = catchThrowable(() -> EncodingUtils.decodeUtf8Strict(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("bytes must not be null");
    }
}
