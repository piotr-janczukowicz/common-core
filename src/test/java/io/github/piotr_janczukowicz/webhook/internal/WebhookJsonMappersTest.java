package io.github.piotr_janczukowicz.webhook.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class WebhookJsonMappersTest {

    private static final List<DateTimeFormatter> FORMS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT)
                    .withZone(ZoneOffset.UTC),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss xx", Locale.ROOT));

    private final JsonMapper mapper = WebhookJsonMappers.create(FORMS);

    record Times(Instant at, OffsetDateTime timestamp) {}

    record Day(@JsonFormat(pattern = "yyyy/MM/dd HH:mm xxx") OffsetDateTime at) {}

    record Numbers(int count, Integer size, Double ratio) {}

    @ParameterizedTest
    @CsvSource({
        "2024-05-01T10:15:30Z, 2024-05-01T10:15:30Z",
        "2024-05-01T10:15:30.250+02:00, 2024-05-01T10:15:30.250+02:00",
        "2024-05-01 10:15:30 UTC, 2024-05-01T10:15:30Z",
        "2024-05-01 10:15:30 +0200, 2024-05-01T10:15:30+02:00"
    })
    void create_shouldReadAnInstantAndAnOffsetDateTime_whenTheTextIsIsoOrInOneOfTheForms(
            final String text, final OffsetDateTime expected) {
        final Times times = mapper.readValue("{\"at\":\"%1$s\",\"timestamp\":\"%1$s\"}".formatted(text), Times.class);

        assertSoftly(softly -> {
            softly.assertThat(times.at()).isEqualTo(expected.toInstant());
            softly.assertThat(times.timestamp().toString()).isEqualTo(expected.toString());
        });
    }

    @Test
    void create_shouldReadEpochSeconds_whenTheTimeIsANumber() {
        final Times times = mapper.readValue("{\"at\":1714558530}", Times.class);

        assertThat(times.at()).isEqualTo(Instant.ofEpochSecond(1_714_558_530L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"yesterday", "2024-13-01 10:15:30 UTC", "2024-05-01 10:15:30 UTC+1", "2024-05-01"})
    void create_shouldRefuse_whenATextIsNoTime(final String text) {
        final Throwable thrown =
                catchThrowable(() -> mapper.readValue("{\"timestamp\":\"" + text + "\"}", Times.class));

        assertThat(thrown).isInstanceOf(InvalidFormatException.class);
    }

    @Test
    void create_shouldReadThePatternOfAProperty_whenItHasOne() {
        final Day day = mapper.readValue("{\"at\":\"2024/05/01 10:15 +02:00\"}", Day.class);
        final Day form = mapper.readValue("{\"at\":\"2024-05-01 10:15:00 +0200\"}", Day.class);

        assertThat(day).isEqualTo(new Day(OffsetDateTime.parse("2024-05-01T10:15:00+02:00")));
        assertThat(form).isEqualTo(day);
    }

    @Test
    void create_shouldWriteIsoText_whenATimeIsWritten() {
        final Times times = new Times(Instant.ofEpochSecond(0), OffsetDateTime.parse("2024-05-01T10:15:30+02:00"));

        final String json = mapper.writeValueAsString(times);

        assertThat(json).isEqualTo("{\"at\":\"1970-01-01T00:00:00Z\",\"timestamp\":\"2024-05-01T10:15:30+02:00\"}");
    }

    @Test
    void create_shouldReadOnlyIso_whenThereAreNoForms() {
        final JsonMapper iso = WebhookJsonMappers.create(List.of());

        final Throwable thrown =
                catchThrowable(() -> iso.readValue("{\"at\":\"2024-05-01 10:15:30 UTC\"}", Times.class));

        assertThat(thrown).isInstanceOf(InvalidFormatException.class);
    }

    @Test
    void create_shouldRefuse_whenAPrimitiveComponentIsMissing() {
        final Throwable thrown = catchThrowable(() -> mapper.readValue("{\"size\":1}", Numbers.class));

        assertThat(thrown).isInstanceOf(MismatchedInputException.class).hasMessageContaining("count");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "\"1\""})
    void create_shouldRefuse_whenADecimalOrATextIsReadIntoAnInteger(final String value) {
        final Throwable thrown =
                catchThrowable(() -> mapper.readValue("{\"count\":1,\"size\":" + value + "}", Numbers.class));

        assertThat(thrown).isInstanceOf(MismatchedInputException.class);
    }

    @Test
    void create_shouldReadANumericText_whenThePropertyIsADecimal() {
        final Numbers numbers = mapper.readValue("{\"count\":1,\"ratio\":\"1.5\"}", Numbers.class);

        assertThat(numbers.ratio()).isEqualTo(1.5);
    }

    @Test
    void create_shouldGiveUnmodifiableNestedValues_whenATreeIsConvertedToAMap() {
        final Map<?, ?> payload = mapper.convertValue(mapper.readTree("{\"a\":{\"b\":[1]}}"), Map.class);

        final Map<?, ?> nested = (Map<?, ?>) payload.get("a");
        final List<?> numbers = (List<?>) nested.get("b");

        final Throwable thrown = catchThrowable(() -> nested.remove("b"));
        final Throwable items = catchThrowable(numbers::clear);

        assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
        assertThat(items).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void create_shouldRefuseNull_whenTheFormsAreNull() {
        final Throwable thrown = catchThrowable(() -> WebhookJsonMappers.create(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("dateTimeForms");
    }

    @Test
    void constructor_shouldRefuse_whenCalledByReflection() throws ReflectiveOperationException {
        final Constructor<WebhookJsonMappers> constructor = WebhookJsonMappers.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }
}
