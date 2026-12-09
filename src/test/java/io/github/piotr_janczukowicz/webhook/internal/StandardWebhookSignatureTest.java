package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@UnitTest
class StandardWebhookSignatureTest {

    private static final String TOKEN = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";
    private static final String ID = "msg_p5jXN8AQM9LWM0D4loKWxJek";
    private static final String TIMESTAMP = "1614265330";
    private static final byte[] BODY = "{\"test\": 2432232314}".getBytes(StandardCharsets.UTF_8);
    private static final String SIGNATURE = "v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=";
    private static final Instant SENT = Instant.ofEpochSecond(1_614_265_330L);

    private static StandardWebhookSignature at(final Instant now) {
        return StandardWebhookSignature.of(
                TOKEN, StandardWebhookSignature.DEFAULT_TOLERANCE, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void verify_shouldAccept_whenTheDeliveryIsTheSpecificationsExample() {
        final StandardWebhookSignature signature = at(SENT);

        final Verdict verdict = signature.verify(ID, TIMESTAMP, SIGNATURE, BODY);

        assertThat(verdict).isEqualTo(Verdict.VALID);
    }

    @Test
    void sign_shouldGiveTheSpecificationsSignature_whenTheExampleIsSigned() {
        final StandardWebhookSignature signature = at(SENT);

        final String header = signature.sign(ID, TIMESTAMP, BODY);

        assertThat(header).isEqualTo(SIGNATURE);
    }

    @Test
    void verify_shouldAccept_whenOneOfSeveralEntriesMatches() {
        final String header = "v2,ignored v1,AAAA v1,!!notbase64!! " + SIGNATURE;

        assertThat(at(SENT).verify(ID, TIMESTAMP, header, BODY)).isEqualTo(Verdict.VALID);
    }

    @Test
    void verify_shouldRefuse_whenOnlyAnEntryOfAnotherVersionHasTheSignature() {
        final String header = "v2," + SIGNATURE.substring("v1,".length());

        assertThat(at(SENT).verify(ID, TIMESTAMP, header, BODY)).isEqualTo(Verdict.NO_MATCH);
    }

    @Test
    void verify_shouldRefuse_whenTheBodyWasChanged() {
        final byte[] changed = "{\"test\": 2432232315}".getBytes(StandardCharsets.UTF_8);

        assertThat(at(SENT).verify(ID, TIMESTAMP, SIGNATURE, changed)).isEqualTo(Verdict.NO_MATCH);
    }

    @Test
    void verify_shouldRefuse_whenAHeaderIsMissing() {
        final StandardWebhookSignature signature = at(SENT);

        final Verdict noId = signature.verify(null, TIMESTAMP, SIGNATURE, BODY);
        final Verdict noTimestamp = signature.verify(ID, null, SIGNATURE, BODY);
        final Verdict noSignature = signature.verify(ID, TIMESTAMP, null, BODY);

        assertSoftly(softly -> {
            softly.assertThat(noId).isEqualTo(Verdict.MISSING_HEADER);
            softly.assertThat(noTimestamp).isEqualTo(Verdict.MISSING_HEADER);
            softly.assertThat(noSignature).isEqualTo(Verdict.MISSING_HEADER);
        });
    }

    @Test
    void verify_shouldRefuse_whenTheTimestampIsNotANumber() {
        assertThat(at(SENT).verify(ID, "yesterday", SIGNATURE, BODY)).isEqualTo(Verdict.MALFORMED_HEADER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"+1614265330", "١٦١٤٢٦٥٣٣٠"})
    void verify_shouldRefuse_whenTheTimestampIsNotAsciiDigits(final String timestamp) {
        final StandardWebhookSignature signature = at(SENT);

        final Verdict verdict = signature.verify(ID, timestamp, SIGNATURE, BODY);

        assertThat(verdict).isEqualTo(Verdict.MALFORMED_HEADER);
    }

    @Test
    void verify_shouldRefuse_whenTheTimestampIsOlderOrNewerThanTheTolerance() {
        final Duration past = StandardWebhookSignature.DEFAULT_TOLERANCE.plusSeconds(1);
        final StandardWebhookSignature later = at(SENT.plus(past));
        final StandardWebhookSignature earlier = at(SENT.minus(past));

        final Verdict old = later.verify(ID, TIMESTAMP, SIGNATURE, BODY);
        final Verdict future = earlier.verify(ID, TIMESTAMP, SIGNATURE, BODY);

        assertSoftly(softly -> {
            softly.assertThat(old).isEqualTo(Verdict.STALE_TIMESTAMP);
            softly.assertThat(future).isEqualTo(Verdict.STALE_TIMESTAMP);
        });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "9223372036854775807",
                "-9223372036854775808",
                "9000000000000000000",
                "-9000000000000000000",
                "31556889864403200",
                "-31557014167219201",
            })
    void verify_shouldRefuseAsStale_whenTheTimestampIsBeyondWhatAnInstantHolds(final String timestamp) {
        final StandardWebhookSignature signature = at(SENT);

        final Verdict verdict = signature.verify(ID, timestamp, SIGNATURE, BODY);

        assertThat(verdict).isEqualTo(Verdict.STALE_TIMESTAMP);
    }

    @Test
    void verify_shouldRefuseAsStale_whenTheClockIsAtTheEndOfTimeAndTheTimestampAtTheOtherEnd() {
        final StandardWebhookSignature signature = at(Instant.MAX);

        final Verdict verdict = signature.verify(ID, String.valueOf(Long.MIN_VALUE), SIGNATURE, BODY);

        assertThat(verdict).isEqualTo(Verdict.STALE_TIMESTAMP);
    }

    @Test
    void verify_shouldRefuseAsStale_whenTheTimestampIsASecondBeyondTheToleranceAtTheClocksFraction() {
        final Instant now =
                SENT.plus(StandardWebhookSignature.DEFAULT_TOLERANCE).plusNanos(1);
        final StandardWebhookSignature signature = at(now);

        final Verdict verdict = signature.verify(ID, TIMESTAMP, SIGNATURE, BODY);

        assertThat(verdict).isEqualTo(Verdict.STALE_TIMESTAMP);
    }

    @Test
    void verify_shouldAccept_whenTheTimestampIsAtTheTolerance() {
        final StandardWebhookSignature signature = at(SENT.plus(StandardWebhookSignature.DEFAULT_TOLERANCE));

        final Verdict verdict = signature.verify(ID, TIMESTAMP, SIGNATURE, BODY);

        assertThat(verdict).isEqualTo(Verdict.VALID);
    }

    @Test
    void verify_shouldRefuseNull_whenTheBodyIsNull() {
        final StandardWebhookSignature signature = at(SENT);

        final Throwable thrown = catchThrowable(() -> signature.verify(ID, TIMESTAMP, SIGNATURE, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("body");
    }

    @ParameterizedTest
    @ValueSource(strings = {"MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw", "whsec_!!!", "whsec_"})
    void of_shouldRefuse_whenTheTokenIsNotAWhsecKey(final String token) {
        final Throwable thrown = catchThrowable(() ->
                StandardWebhookSignature.of(token, StandardWebhookSignature.DEFAULT_TOLERANCE, Clock.systemUTC()));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void of_shouldNameNoPartOfTheSecret_whenTheKeyIsNotBase64() {
        final Throwable thrown = catchThrowable(() -> StandardWebhookSignature.of(
                "whsec_ab!d", StandardWebhookSignature.DEFAULT_TOLERANCE, Clock.systemUTC()));

        assertSoftly(softly -> {
            softly.assertThat(thrown).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(thrown).hasMessage("signingToken must hold a base64 key after whsec_");
            softly.assertThat(thrown).hasNoCause();
        });
    }

    @Test
    void of_shouldRefuseWithTheTokenName_whenNothingFollowsThePrefix() {
        final Throwable thrown = catchThrowable(() ->
                StandardWebhookSignature.of("whsec_", StandardWebhookSignature.DEFAULT_TOLERANCE, Clock.systemUTC()));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("signingToken must hold a key after whsec_");
    }

    @Test
    void of_shouldRefuse_whenTheToleranceIsNegative() {
        final Throwable thrown =
                catchThrowable(() -> StandardWebhookSignature.of(TOKEN, Duration.ofSeconds(-1), Clock.systemUTC()));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("tolerance");
    }

    @Test
    void of_shouldRefuseNull_whenTheTokenIsNull() {
        final Clock clock = Clock.systemUTC();

        final Throwable thrown = catchThrowable(
                () -> StandardWebhookSignature.of(null, StandardWebhookSignature.DEFAULT_TOLERANCE, clock));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("signingToken");
    }

    @Test
    void of_shouldRefuseNull_whenTheClockIsNull() {
        final Throwable thrown = catchThrowable(
                () -> StandardWebhookSignature.of(TOKEN, StandardWebhookSignature.DEFAULT_TOLERANCE, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("clock");
    }

    @Test
    void sign_shouldRefuseNull_whenTheIdIsNull() {
        final StandardWebhookSignature signature = at(SENT);

        final Throwable thrown = catchThrowable(() -> signature.sign(null, TIMESTAMP, BODY));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("id");
    }

    @Test
    void sign_shouldRefuseNull_whenTheTimestampIsNull() {
        final StandardWebhookSignature signature = at(SENT);

        final Throwable thrown = catchThrowable(() -> signature.sign(ID, null, BODY));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("timestamp");
    }

    @Test
    void sign_shouldRefuseNull_whenTheBodyIsNull() {
        final StandardWebhookSignature signature = at(SENT);

        final Throwable thrown = catchThrowable(() -> signature.sign(ID, TIMESTAMP, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("body");
    }
}
