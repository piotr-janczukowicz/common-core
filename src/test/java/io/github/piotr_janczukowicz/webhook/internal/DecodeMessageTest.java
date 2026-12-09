package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import org.junit.jupiter.api.Test;

@UnitTest
class DecodeMessageTest {

    @Test
    void of_shouldNameTheEventAndTheReason_whenTheEventNameIsShort() {
        final String message = DecodeMessage.of("push", "the body is empty");

        assertThat(message).isEqualTo("Cannot decode webhook event 'push': the body is empty");
    }

    @Test
    void of_shouldRefuseNull_whenTheReasonIsNull() {
        final Throwable thrown = catchThrowable(() -> DecodeMessage.of("push", null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessage("reason must not be null");
    }

    @Test
    void of_shouldNameNull_whenThereIsNoEventName() {
        final String message = DecodeMessage.of(null, "the body is empty");

        assertThat(message).isEqualTo("Cannot decode webhook event 'null': the body is empty");
    }

    @Test
    void of_shouldReplaceControlCharacters_whenTheEventNameHasLineBreaks() {
        final String message = DecodeMessage.of("push\r\nWARN forged", "the body is empty");

        assertThat(message).isEqualTo("Cannot decode webhook event 'push  WARN forged': the body is empty");
    }

    @Test
    void of_shouldReplaceBidirectionalMarks_whenTheEventNameHasThem() {
        final String message = DecodeMessage.of("push\u202Eevil\u200B", "the body is empty");

        assertThat(message).isEqualTo("Cannot decode webhook event 'push evil ': the body is empty");
    }

    @Test
    void of_shouldCutTheEventName_whenItIsLongAndHasALineBreak() {
        final String header = "a".repeat(60) + "\n" + "b".repeat(70_000);

        final String message = DecodeMessage.of(header, "the body is empty");

        assertThat(message)
                .isEqualTo("Cannot decode webhook event '" + "a".repeat(60) + " " + "b".repeat(39)
                        + "... [truncated]': the body is empty");
    }

    @Test
    void of_shouldKeepAnEventNameOfTheLimit_whenItIsExactlyAsLong() {
        final String message = DecodeMessage.of("e".repeat(100), "r");

        assertThat(message).isEqualTo("Cannot decode webhook event '" + "e".repeat(100) + "': r");
    }

    @Test
    void eventName_shouldBePrintableAndLimited_whenTheHeaderIsHostile() {
        final String name = DecodeMessage.eventName("x\n" + "y".repeat(500));

        assertThat(name).isEqualTo("x " + "y".repeat(98) + "... [truncated]");
    }

    @Test
    void constructor_shouldThrow_whenCalledByReflection() throws ReflectiveOperationException {
        final Constructor<DecodeMessage> constructor = DecodeMessage.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }
}
