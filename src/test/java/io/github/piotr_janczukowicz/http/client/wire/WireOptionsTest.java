package io.github.piotr_janczukowicz.http.client.wire;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import io.github.piotr_janczukowicz.testsupport.client.WireOptions;
import java.time.Duration;
import org.junit.jupiter.api.Test;

@UnitTest
class WireOptionsTest {

    @Test
    void defaults_shouldRetryWithoutWaiting_whenBuilt() {
        final RetryConfiguration retry = WireOptions.defaults().retry();

        assertSoftly(softly -> {
            softly.assertThat(retry.waits().minRateLimitWait()).isEqualTo(Duration.ZERO);
            softly.assertThat(retry.jitter().rateLimitJitter()).isEqualTo(Duration.ZERO);
            softly.assertThat(retry.waits().defaultBackoff()).isEqualTo(Duration.ZERO);
            softly.assertThat(retry.waits().maxBackoff()).isEqualTo(Duration.ofMillis(1));
            softly.assertThat(retry.waits().maxRateLimitWait()).isEqualTo(Duration.ofSeconds(2));
            softly.assertThat(retry.jitter().clockSkewMargin()).isEqualTo(Duration.ZERO);
            softly.assertThat(retry.attempts().maxRateLimitAttempts()).isEqualTo(2);
        });
    }

    @Test
    void defaults_shouldUseShortTimeoutsAndNoPacing_whenBuilt() {
        final WireOptions options = WireOptions.defaults();

        assertSoftly(softly -> {
            softly.assertThat(options.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
            softly.assertThat(options.responseTimeout()).isEqualTo(Duration.ofSeconds(2));
            softly.assertThat(options.mutationInterval()).isEqualTo(Duration.ZERO);
            softly.assertThat(options.token()).isNotBlank();
        });
    }

    @Test
    void withers_shouldChangeOnlyTheNamedSetting_whenCalled() {
        final WireOptions base = WireOptions.defaults();
        final PaginationConfiguration pagination =
                PaginationConfiguration.builder().perPage(7).build();

        final WireOptions changed = base.withToken("other")
                .withPagination(pagination)
                .withMaxResponseBytes(10)
                .withTimeouts(Duration.ofMillis(200), Duration.ofMillis(300))
                .withMaxConcurrentRequests(3)
                .withMutationInterval(Duration.ofMillis(50));

        assertSoftly(softly -> {
            softly.assertThat(changed.token()).isEqualTo("other");
            softly.assertThat(changed.pagination()).isEqualTo(pagination);
            softly.assertThat(changed.maxResponseBytes()).isEqualTo(10);
            softly.assertThat(changed.connectTimeout()).isEqualTo(Duration.ofMillis(200));
            softly.assertThat(changed.responseTimeout()).isEqualTo(Duration.ofMillis(300));
            softly.assertThat(changed.maxConcurrentRequests()).isEqualTo(3);
            softly.assertThat(changed.mutationInterval()).isEqualTo(Duration.ofMillis(50));
            softly.assertThat(changed.retry()).isEqualTo(base.retry());
            softly.assertThat(base.token()).isEqualTo("test-token");
        });
    }

    @Test
    void withRetry_shouldReplaceTheRetrySettings_whenCalled() {
        final RetryConfiguration retry =
                WireOptions.fastRetry().maxIoAttempts(1).build();

        final WireOptions changed = WireOptions.defaults().withRetry(retry);

        assertThat(changed.retry().attempts().maxIoAttempts()).isEqualTo(1);
    }

    @Test
    void constructor_shouldRejectNull_whenATokenIsMissing() {
        final WireOptions base = WireOptions.defaults();

        final Throwable thrown = catchThrowable(() -> base.withToken(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }
}
