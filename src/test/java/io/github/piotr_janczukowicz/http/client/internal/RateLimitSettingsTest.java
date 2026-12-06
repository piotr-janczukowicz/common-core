package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@UnitTest
class RateLimitSettingsTest {

    private static Stream<Arguments> refused() {
        return Stream.of(
                Arguments.of(RetryConfiguration.builder().retryRateLimitedResponses(false), "rate-limited"),
                Arguments.of(RetryConfiguration.builder().coordinateRateLimits(false), "coordinate"),
                Arguments.of(RetryConfiguration.builder().maxRateLimitAttempts(1), "maxRateLimitAttempts"));
    }

    @ParameterizedTest
    @MethodSource("refused")
    void requireHandling_shouldRefuse_whenTheSettingsSwitchRateLimitHandlingOff(
            final RetryConfiguration.Builder retry, final String problem) {
        final RetryConfiguration settings = retry.build();

        final Throwable thrown = catchThrowable(() -> RateLimitSettings.requireHandling(settings));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(problem);
    }

    @Test
    void requireHandling_shouldReturnTheSettings_whenTheyAreTheDefaults() {
        final RetryConfiguration settings = RetryConfiguration.defaults();

        assertThat(RateLimitSettings.requireHandling(settings)).isSameAs(settings);
    }

    @Test
    void constructor_shouldThrow_whenCalledReflectively() throws NoSuchMethodException {
        final Constructor<RateLimitSettings> constructor = RateLimitSettings.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }
}
