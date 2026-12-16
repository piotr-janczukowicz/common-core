package io.github.piotr_janczukowicz.http.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.client.ServiceClientSettings.Defaults;
import io.github.piotr_janczukowicz.http.transport.ConditionalCacheConfiguration;
import io.github.piotr_janczukowicz.http.transport.HttpTransportConfiguration;
import io.github.piotr_janczukowicz.http.transport.RetryConfiguration;
import io.github.piotr_janczukowicz.pagination.PaginationConfiguration;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.net.URI;
import java.time.Duration;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

@UnitTest
class ServiceClientSettingsTest {

    private static final Defaults DEFAULTS = new Defaults(
            URI.create("https://api.example.test/"),
            transport -> transport.maxConcurrentRequests(1),
            Duration.ofSeconds(1));

    @Test
    void builder_shouldStartFromTheDefaults_whenNothingIsSet() {
        final ServiceClientSettings settings =
                ServiceClientSettings.builder(DEFAULTS).build();

        assertSoftly(softly -> {
            softly.assertThat(settings.baseUri()).isEqualTo(DEFAULTS.baseUri());
            softly.assertThat(settings.transport().maxConcurrentRequests()).isEqualTo(1);
            softly.assertThat(settings.mutationInterval()).isEqualTo(Duration.ofSeconds(1));
            softly.assertThat(settings.retry()).isEqualTo(RetryConfiguration.defaults());
            softly.assertThat(settings.conditionalCache()).isEqualTo(ConditionalCacheConfiguration.defaults());
            softly.assertThat(settings.pagination()).isEqualTo(PaginationConfiguration.defaults());
            softly.assertThat(settings.callObserver()).isNull();
            softly.assertThat(settings.allowInsecureHttp()).isFalse();
            softly.assertThat(settings.defaultHeaders()).isEqualTo(HttpHeaders.empty());
        });
    }

    @Test
    void build_shouldKeepEverySetting_whenEachIsSet() {
        final URI baseUri = URI.create("https://other.example.test/api/");
        final HttpHeaders headers = HttpHeaders.of("X-Custom", "v");
        final RetryConfiguration retry =
                RetryConfiguration.builder().maxIoAttempts(1).build();
        final ConditionalCacheConfiguration cache =
                ConditionalCacheConfiguration.builder().maxEntries(3).build();
        final HttpCallObserver observer = event -> {};
        final PaginationConfiguration pagination =
                PaginationConfiguration.builder().perPage(7).build();

        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .baseUri(baseUri)
                .defaultHeaders(headers)
                .retry(retry)
                .mutationInterval(Duration.ZERO)
                .conditionalCache(cache)
                .callObserver(observer)
                .allowInsecureHttp(true)
                .pagination(pagination)
                .build();

        assertSoftly(softly -> {
            softly.assertThat(settings.baseUri()).isEqualTo(baseUri);
            softly.assertThat(settings.defaultHeaders()).isEqualTo(headers);
            softly.assertThat(settings.retry()).isEqualTo(retry);
            softly.assertThat(settings.mutationInterval()).isEqualTo(Duration.ZERO);
            softly.assertThat(settings.conditionalCache()).isEqualTo(cache);
            softly.assertThat(settings.callObserver()).isSameAs(observer);
            softly.assertThat(settings.allowInsecureHttp()).isTrue();
            softly.assertThat(settings.pagination()).isEqualTo(pagination);
        });
    }

    @Test
    void transport_shouldCustomiseThePresetBuilder_whenACustomiserIsGiven() {
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .transport(transport -> transport.maxSlotWait(Duration.ofSeconds(5)))
                .build();

        assertSoftly(softly -> {
            softly.assertThat(settings.transport().maxConcurrentRequests()).isEqualTo(1);
            softly.assertThat(settings.transport().maxSlotWait()).isEqualTo(Duration.ofSeconds(5));
        });
    }

    @Test
    void transport_shouldDeriveIdleConnections_whenTheCustomiserRaisesConcurrency() {
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .transport(transport -> transport.maxConcurrentRequests(8))
                .build();

        assertThat(settings.transport().maxIdleConnections()).isEqualTo(8);
    }

    @Test
    void transport_shouldStartFromThePreset_whenCalledTwice() {
        final ServiceClientSettings settings = ServiceClientSettings.builder(DEFAULTS)
                .transport(transport -> transport.maxSlotWait(Duration.ofSeconds(5)))
                .transport(transport -> transport.connectTimeout(Duration.ofSeconds(2)))
                .build();

        assertSoftly(softly -> {
            softly.assertThat(settings.transport().maxSlotWait())
                    .isEqualTo(HttpTransportConfiguration.DEFAULT_MAX_SLOT_WAIT);
            softly.assertThat(settings.transport().connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        });
    }

    @Test
    void constructor_shouldRefuseUserAgent_whenDefaultHeadersSetIt() {
        final ServiceClientSettings.Builder builder =
                ServiceClientSettings.builder(DEFAULTS).defaultHeaders(HttpHeaders.of("User-Agent", "mine"));

        final Throwable thrown = catchThrowable(builder::build);

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("defaultHeaders must not set User-Agent: it is an argument of the client");
    }

    @Test
    void constructor_shouldRefuseRetry_whenRateLimitedResponsesAreNotRetried() {
        final ServiceClientSettings.Builder builder = ServiceClientSettings.builder(DEFAULTS)
                .retry(RetryConfiguration.builder()
                        .retryRateLimitedResponses(false)
                        .build());

        final Throwable thrown = catchThrowable(builder::build);

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("retry must retry rate-limited responses: rate limits are always waited out");
    }

    @Test
    void constructor_shouldRefuseUserAgentFirst_whenUserAgentAndRetryAreBothWrong() {
        final ServiceClientSettings.Builder builder = ServiceClientSettings.builder(DEFAULTS)
                .defaultHeaders(HttpHeaders.of("User-Agent", "mine"))
                .retry(RetryConfiguration.builder()
                        .retryRateLimitedResponses(false)
                        .build());

        final Throwable thrown = catchThrowable(builder::build);

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("defaultHeaders must not set User-Agent: it is an argument of the client");
    }

    @Test
    void constructor_shouldRefuseRetryFirst_whenRetryAndMutationIntervalAreBothWrong() {
        final ServiceClientSettings.Builder builder = ServiceClientSettings.builder(DEFAULTS)
                .retry(RetryConfiguration.builder()
                        .retryRateLimitedResponses(false)
                        .build())
                .mutationInterval(Duration.ofSeconds(-1));

        final Throwable thrown = catchThrowable(builder::build);

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("retry must retry rate-limited responses: rate limits are always waited out");
    }

    @Test
    void constructor_shouldRefuseMutationInterval_whenItIsNegative() {
        final ServiceClientSettings.Builder builder =
                ServiceClientSettings.builder(DEFAULTS).mutationInterval(Duration.ofSeconds(-1));

        final Throwable thrown = catchThrowable(builder::build);

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mutationInterval");
    }

    @Test
    void constructor_shouldRefuseNull_whenAComponentOtherThanCallObserverIsNull() {
        final ServiceClientSettings valid =
                ServiceClientSettings.builder(DEFAULTS).build();

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> new ServiceClientSettings(
                            null,
                            valid.defaultHeaders(),
                            valid.transport(),
                            valid.retry(),
                            valid.mutationInterval(),
                            valid.conditionalCache(),
                            null,
                            false,
                            valid.pagination())))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new ServiceClientSettings(
                            valid.baseUri(),
                            null,
                            valid.transport(),
                            valid.retry(),
                            valid.mutationInterval(),
                            valid.conditionalCache(),
                            null,
                            false,
                            valid.pagination())))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new ServiceClientSettings(
                            valid.baseUri(),
                            valid.defaultHeaders(),
                            null,
                            valid.retry(),
                            valid.mutationInterval(),
                            valid.conditionalCache(),
                            null,
                            false,
                            valid.pagination())))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new ServiceClientSettings(
                            valid.baseUri(),
                            valid.defaultHeaders(),
                            valid.transport(),
                            null,
                            valid.mutationInterval(),
                            valid.conditionalCache(),
                            null,
                            false,
                            valid.pagination())))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new ServiceClientSettings(
                            valid.baseUri(),
                            valid.defaultHeaders(),
                            valid.transport(),
                            valid.retry(),
                            null,
                            valid.conditionalCache(),
                            null,
                            false,
                            valid.pagination())))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new ServiceClientSettings(
                            valid.baseUri(),
                            valid.defaultHeaders(),
                            valid.transport(),
                            valid.retry(),
                            valid.mutationInterval(),
                            null,
                            null,
                            false,
                            valid.pagination())))
                    .isInstanceOf(NullPointerException.class);
            softly.assertThat(catchThrowable(() -> new ServiceClientSettings(
                            valid.baseUri(),
                            valid.defaultHeaders(),
                            valid.transport(),
                            valid.retry(),
                            valid.mutationInterval(),
                            valid.conditionalCache(),
                            null,
                            false,
                            null)))
                    .isInstanceOf(NullPointerException.class);
        });
    }

    @Test
    void constructor_shouldAcceptNullCallObserver_whenNoneIsSet() {
        final ServiceClientSettings valid =
                ServiceClientSettings.builder(DEFAULTS).build();

        final ServiceClientSettings settings = new ServiceClientSettings(
                valid.baseUri(),
                valid.defaultHeaders(),
                valid.transport(),
                valid.retry(),
                valid.mutationInterval(),
                valid.conditionalCache(),
                null,
                false,
                valid.pagination());

        assertThat(settings.callObserver()).isNull();
    }

    @Test
    void defaultsConstructor_shouldRefuseNull_whenAComponentIsNull() {
        final URI baseUri = DEFAULTS.baseUri();
        final Duration interval = DEFAULTS.mutationInterval();

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> new Defaults(null, UnaryOperator.identity(), interval)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("baseUri");
            softly.assertThat(catchThrowable(() -> new Defaults(baseUri, null, interval)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("transport");
            softly.assertThat(catchThrowable(() -> new Defaults(baseUri, UnaryOperator.identity(), null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("mutationInterval");
        });
    }

    @Test
    void defaultsConstructor_shouldRefuse_whenTheMutationIntervalIsNegative() {
        final URI baseUri = DEFAULTS.baseUri();
        final UnaryOperator<HttpTransportConfiguration.Builder> transport = UnaryOperator.identity();
        final Duration interval = Duration.ofSeconds(-1);

        final Throwable thrown = catchThrowable(() -> new Defaults(baseUri, transport, interval));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mutationInterval");
    }
}
