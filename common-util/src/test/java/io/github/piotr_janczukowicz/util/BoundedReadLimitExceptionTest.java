package io.github.piotr_janczukowicz.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import org.junit.jupiter.api.Test;

class BoundedReadLimitExceptionTest {

    @Test
    void limit_shouldReturnLimitPassedToConstructor_whenRead() {
        final BoundedReadLimitException exception = new BoundedReadLimitException(4096);

        final long limit = exception.limit();

        assertThat(limit).isEqualTo(4096);
    }

    @Test
    void getMessage_shouldNameLimit_whenRead() {
        final BoundedReadLimitException exception = new BoundedReadLimitException(4096);

        assertThat(exception).hasMessage("Stream exceeds the limit of 4096 bytes");
    }

    @Test
    void constructor_shouldKeepLimitAndMessage_whenGivenBoth() {
        final BoundedReadLimitException exception = new BoundedReadLimitException(10, "too long");

        assertSoftly(softly -> {
            softly.assertThat(exception.limit()).isEqualTo(10);
            softly.assertThat(exception).hasMessage("too long");
        });
    }
}
