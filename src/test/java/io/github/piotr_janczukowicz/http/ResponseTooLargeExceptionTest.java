package io.github.piotr_janczukowicz.http;

import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import io.github.piotr_janczukowicz.util.BoundedReadLimitException;
import org.junit.jupiter.api.Test;

@UnitTest
class ResponseTooLargeExceptionTest {

    @Test
    void constructor_shouldExposeLimitAndMessage_whenCreatedFromLimit() {
        final ResponseTooLargeException exception = new ResponseTooLargeException(1024);

        assertSoftly(softly -> {
            softly.assertThat(exception).isInstanceOf(BoundedReadLimitException.class);
            softly.assertThat(exception.limit()).isEqualTo(1024);
            softly.assertThat(exception).hasMessage("Response body exceeds the limit of 1024 bytes");
            softly.assertThat(exception).hasNoCause();
        });
    }

    @Test
    void constructor_shouldKeepLimitAndCause_whenCreatedFromLimitException() {
        final BoundedReadLimitException cause = new BoundedReadLimitException(2048);

        final ResponseTooLargeException exception = new ResponseTooLargeException(cause);

        assertSoftly(softly -> {
            softly.assertThat(exception.limit()).isEqualTo(2048);
            softly.assertThat(exception).hasMessage("Response body exceeds the limit of 2048 bytes");
            softly.assertThat(exception).hasCause(cause);
        });
    }
}
