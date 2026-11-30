package io.github.piotr_janczukowicz.testsupport.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.Duration;
import java.util.Map;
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
            softly.assertThat(options.maxSlotWait()).isEqualTo(Duration.ofSeconds(10));
            softly.assertThat(options.mutationInterval()).isEqualTo(Duration.ZERO);
            softly.assertThat(options.token()).isNotBlank();
        });
    }

    @Test
    void withToken_shouldChangeOnlyTheToken_whenCalled() {
        final WireOptions base = WireOptions.defaults();

        final WireOptions changed = base.withToken("other-token");

        assertSoftly(softly -> {
            softly.assertThat(changed.token()).isEqualTo("other-token");
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("token")
                    .isEqualTo(base);
        });
    }

    @Test
    void withPagination_shouldChangeOnlyThePagination_whenCalled() {
        final WireOptions base = WireOptions.defaults();
        final PaginationConfiguration pagination =
                PaginationConfiguration.builder().perPage(7).build();

        final WireOptions changed = base.withPagination(pagination);

        assertSoftly(softly -> {
            softly.assertThat(changed.pagination()).isEqualTo(pagination);
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("pagination")
                    .isEqualTo(base);
        });
    }

    @Test
    void withMaxResponseBytes_shouldChangeOnlyTheLimit_whenCalled() {
        final WireOptions base = WireOptions.defaults();

        final WireOptions changed = base.withMaxResponseBytes(10);

        assertSoftly(softly -> {
            softly.assertThat(changed.maxResponseBytes()).isEqualTo(10);
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("maxResponseBytes")
                    .isEqualTo(base);
        });
    }

    @Test
    void withTimeouts_shouldChangeOnlyTheTimeouts_whenCalled() {
        final WireOptions base = WireOptions.defaults();

        final WireOptions changed = base.withTimeouts(Duration.ofMillis(200), Duration.ofMillis(300));

        assertSoftly(softly -> {
            softly.assertThat(changed.connectTimeout()).isEqualTo(Duration.ofMillis(200));
            softly.assertThat(changed.responseTimeout()).isEqualTo(Duration.ofMillis(300));
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("connectTimeout", "responseTimeout")
                    .isEqualTo(base);
        });
    }

    @Test
    void withMaxConcurrentRequests_shouldChangeOnlyTheLimit_whenCalled() {
        final WireOptions base = WireOptions.defaults();

        final WireOptions changed = base.withMaxConcurrentRequests(3);

        assertSoftly(softly -> {
            softly.assertThat(changed.maxConcurrentRequests()).isEqualTo(3);
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("maxConcurrentRequests")
                    .isEqualTo(base);
        });
    }

    @Test
    void withMaxSlotWait_shouldChangeOnlyTheWait_whenCalled() {
        final WireOptions base = WireOptions.defaults();

        final WireOptions changed = base.withMaxSlotWait(Duration.ofSeconds(1));

        assertSoftly(softly -> {
            softly.assertThat(changed.maxSlotWait()).isEqualTo(Duration.ofSeconds(1));
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("maxSlotWait")
                    .isEqualTo(base);
        });
    }

    @Test
    void withMutationInterval_shouldChangeOnlyTheInterval_whenCalled() {
        final WireOptions base = WireOptions.defaults();

        final WireOptions changed = base.withMutationInterval(Duration.ofMillis(50));

        assertSoftly(softly -> {
            softly.assertThat(changed.mutationInterval()).isEqualTo(Duration.ofMillis(50));
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("mutationInterval")
                    .isEqualTo(base);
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
    void withDefaultHeaders_shouldChangeOnlyTheHeaders_whenCalled() {
        final WireOptions base = WireOptions.defaults();

        final WireOptions changed = base.withDefaultHeaders(Map.of("X-Custom", "v"));

        assertSoftly(softly -> {
            softly.assertThat(changed.defaultHeaders()).containsExactly(Map.entry("X-Custom", "v"));
            softly.assertThat(changed)
                    .usingRecursiveComparison()
                    .ignoringFields("defaultHeaders")
                    .isEqualTo(base);
        });
    }

    @Test
    void constructor_shouldRejectNull_whenATokenIsMissing() {
        final WireOptions base = WireOptions.defaults();

        final Throwable thrown = catchThrowable(() -> new WireOptions(
                null,
                base.pagination(),
                base.maxResponseBytes(),
                base.connectTimeout(),
                base.responseTimeout(),
                base.maxConcurrentRequests(),
                base.maxSlotWait(),
                base.mutationInterval(),
                base.retry(),
                base.defaultHeaders()));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }
}
