package io.github.piotr_janczukowicz.json;

import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import org.junit.jupiter.api.Test;

@UnitTest
class JsonDecodeExceptionTest {

    @Test
    void constructor_shouldKeepMessageWithoutCause_whenGivenMessageOnly() {
        final JsonDecodeException exception = new JsonDecodeException("refused");

        assertSoftly(softly -> {
            softly.assertThat(exception).hasMessage("refused");
            softly.assertThat(exception).hasNoCause();
        });
    }

    @Test
    void constructor_shouldKeepMessageAndCause_whenGivenBoth() {
        final IllegalStateException cause = new IllegalStateException("codec");

        final JsonDecodeException exception = new JsonDecodeException("undecodable", cause);

        assertSoftly(softly -> {
            softly.assertThat(exception).hasMessage("undecodable");
            softly.assertThat(exception).hasCause(cause);
        });
    }
}
