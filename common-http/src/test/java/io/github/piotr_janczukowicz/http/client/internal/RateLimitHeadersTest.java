package io.github.piotr_janczukowicz.http.client.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.http.HttpBody;
import io.github.piotr_janczukowicz.http.HttpHeaders;
import io.github.piotr_janczukowicz.http.HttpResponse;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class RateLimitHeadersTest {

    private static final String LIMIT = "X-Limit";
    private static final String REMAINING = "X-Remaining";
    private static final String RESET = "X-Reset";
    private static final String RESOURCE = "X-Resource";
    private static final String UNKNOWN = "unknown";

    @Test
    void read_shouldReturnTheQuota_whenLimitRemainingAndResetAreValid() {
        final HttpHeaders headers = HttpHeaders.of(LIMIT, "60", REMAINING, "7", RESET, "1767225600");

        final RateLimitHeaders read =
                RateLimitHeaders.read(headers, LIMIT, REMAINING, RESET).orElseThrow();

        assertSoftly(softly -> {
            softly.assertThat(read.limit()).isEqualTo(60);
            softly.assertThat(read.remaining()).isEqualTo(7);
            softly.assertThat(read.resetAt()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        });
    }

    @Test
    void read_shouldAcceptAZeroRemaining_whenTheQuotaIsSpent() {
        final HttpHeaders headers = HttpHeaders.of(LIMIT, "60", REMAINING, "0", RESET, "1767225600");

        assertThat(RateLimitHeaders.read(headers, LIMIT, REMAINING, RESET))
                .get()
                .extracting(RateLimitHeaders::remaining)
                .isEqualTo(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {LIMIT, REMAINING, RESET})
    void read_shouldReturnEmpty_whenOneHeaderIsMissing(final String missing) {
        final Map<String, String> all = new LinkedHashMap<>();
        all.put(LIMIT, "5");
        all.put(REMAINING, "5");
        all.put(RESET, "1767225600");
        all.remove(missing);

        assertThat(RateLimitHeaders.read(HttpHeaders.of(all), LIMIT, REMAINING, RESET))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "abc", "", "1.5", "+5"})
    void read_shouldReturnEmpty_whenALimitOrRemainingIsNotAUsableNumber(final String bad) {
        final HttpHeaders limit = HttpHeaders.of(LIMIT, bad, REMAINING, "5", RESET, "1767225600");
        final HttpHeaders remaining = HttpHeaders.of(LIMIT, "5", REMAINING, bad, RESET, "1767225600");

        assertSoftly(softly -> {
            softly.assertThat(RateLimitHeaders.read(limit, LIMIT, REMAINING, RESET))
                    .isEmpty();
            softly.assertThat(RateLimitHeaders.read(remaining, LIMIT, REMAINING, RESET))
                    .isEmpty();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "soon", "99999999999999"})
    void read_shouldReturnEmpty_whenTheResetIsNotAUsableEpochSecond(final String bad) {
        final HttpHeaders headers = HttpHeaders.of(LIMIT, "5", REMAINING, "5", RESET, bad);

        assertThat(RateLimitHeaders.read(headers, LIMIT, REMAINING, RESET)).isEmpty();
    }

    @Test
    void read_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        final HttpHeaders headers = HttpHeaders.empty();

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> RateLimitHeaders.read(null, LIMIT, REMAINING, RESET)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("headers");
            softly.assertThat(catchThrowable(() -> RateLimitHeaders.read(headers, null, REMAINING, RESET)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("limitName");
            softly.assertThat(catchThrowable(() -> RateLimitHeaders.read(headers, LIMIT, null, RESET)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("remainingName");
            softly.assertThat(catchThrowable(() -> RateLimitHeaders.read(headers, LIMIT, REMAINING, null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("resetName");
        });
    }

    @Test
    void name_shouldReturnTheStrippedValue_whenTheHeaderIsSet() {
        final HttpHeaders headers = HttpHeaders.ofLists(Map.of(RESOURCE, List.of(" core ")));

        final String name = RateLimitHeaders.name(headers, RESOURCE, UNKNOWN);

        assertThat(name).isEqualTo("core");
    }

    @Test
    void name_shouldReturnUnknown_whenTheHeaderIsBlank() {
        final HttpHeaders headers = HttpHeaders.ofLists(Map.of(RESOURCE, List.of(" ")));

        final String name = RateLimitHeaders.name(headers, RESOURCE, UNKNOWN);

        assertThat(name).isEqualTo(UNKNOWN);
    }

    @Test
    void name_shouldReturnUnknown_whenTheHeaderIsAbsent() {
        final String name = RateLimitHeaders.name(HttpHeaders.empty(), RESOURCE, UNKNOWN);

        assertThat(name).isEqualTo(UNKNOWN);
    }

    @Test
    void isSpent_shouldBeTrue_whenTheRemainingHeaderIsZero() {
        assertThat(RateLimitHeaders.isSpent(HttpHeaders.of(REMAINING, "0"), REMAINING))
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "-1", "abc", ""})
    void isSpent_shouldBeFalse_whenTheRemainingHeaderIsNotZero(final String value) {
        assertThat(RateLimitHeaders.isSpent(HttpHeaders.of(REMAINING, value), REMAINING))
                .isFalse();
    }

    @Test
    void isSpent_shouldBeFalse_whenTheRemainingHeaderIsAbsent() {
        assertThat(RateLimitHeaders.isSpent(HttpHeaders.empty(), REMAINING)).isFalse();
    }

    @Test
    void isSpent_shouldThrowNullPointerException_whenAnArgumentIsNull() {
        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> RateLimitHeaders.isSpent(null, REMAINING)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("headers");
            softly.assertThat(catchThrowable(() -> RateLimitHeaders.isSpent(HttpHeaders.empty(), null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("remainingName");
        });
    }

    @Test
    void constructor_shouldRefuse_whenALimitOrRemainingIsNegative() {
        final Instant reset = Instant.EPOCH;

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> new RateLimitHeaders(-1, 0, reset)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("limit");
            softly.assertThat(catchThrowable(() -> new RateLimitHeaders(0, -1, reset)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("remaining");
            softly.assertThat(catchThrowable(() -> new RateLimitHeaders(0, 0, null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("resetAt");
        });
    }

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static HttpResponse response(final int status, final String remaining, final long reset) {
        return new HttpResponse(
                status, HttpHeaders.of(REMAINING, remaining, RESET, Long.toString(reset)), HttpBody.absent());
    }

    @Test
    void resetAfter_shouldReturnTheReset_whenItIsAheadOfTheClock() {
        final HttpResponse response = response(200, "0", NOW.getEpochSecond() + 30);

        assertThat(RateLimitHeaders.resetAfter(response, CLOCK, RESET)).contains(NOW.plusSeconds(30));
    }

    @Test
    void resetAfter_shouldReturnEmpty_whenTheResetIsNotAhead() {
        final HttpResponse response = response(200, "0", NOW.getEpochSecond());

        assertThat(RateLimitHeaders.resetAfter(response, CLOCK, RESET)).isEmpty();
    }

    @Test
    void resetAfter_shouldMeasureAgainstTheServerDate_whenTheResponseCarriesOne() {
        final HttpResponse response = new HttpResponse(
                200,
                HttpHeaders.of(
                        RESET, Long.toString(NOW.getEpochSecond() + 30), "Date", "Thu, 01 Jan 2026 00:01:00 GMT"),
                HttpBody.absent());

        assertThat(RateLimitHeaders.resetAfter(response, CLOCK, RESET)).isEmpty();
    }

    @Test
    void spentReset_shouldReturnTheReset_whenASuccessHasNothingRemaining() {
        final HttpResponse response = response(200, "0", NOW.getEpochSecond() + 30);

        assertThat(RateLimitHeaders.spentReset(response, CLOCK, REMAINING, RESET))
                .contains(NOW.plusSeconds(30));
    }

    @Test
    void spentReset_shouldReturnEmpty_whenTheStatusIsAnErrorOrSomethingRemains() {
        assertSoftly(softly -> {
            softly.assertThat(RateLimitHeaders.spentReset(
                            response(429, "0", NOW.getEpochSecond() + 30), CLOCK, REMAINING, RESET))
                    .isEmpty();
            softly.assertThat(RateLimitHeaders.spentReset(
                            response(200, "3", NOW.getEpochSecond() + 30), CLOCK, REMAINING, RESET))
                    .isEmpty();
        });
    }
}
