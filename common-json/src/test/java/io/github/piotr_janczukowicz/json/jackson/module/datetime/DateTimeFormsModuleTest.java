package io.github.piotr_janczukowicz.json.jackson.module.datetime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class DateTimeFormsModuleTest {

    private static final DateTimeFormatter SPACED =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter SLASHED = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ssxxx");

    private static JsonMapper mapper() {
        return JsonMapper.builder()
                .disable(DateTimeFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS)
                .addModule(new DateTimeFormsModule(List.of(SPACED, SLASHED)))
                .build();
    }

    @Test
    void constructor_shouldThrowNullPointerException_whenFormsIsNull() {
        final Throwable thrown = catchThrowable(() -> new DateTimeFormsModule(null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("forms");
    }

    @ParameterizedTest
    @CsvSource({
        "2024-01-02 03:04:05, 2024-01-02T03:04:05Z",
        "02/01/2024 03:04:05+02:00, 2024-01-02T01:04:05Z",
        "2024-01-02T03:04:05Z, 2024-01-02T03:04:05Z"
    })
    void readValue_shouldReadInstant_whenTextIsInAFormOrTheStandardOne(final String text, final Instant expected) {
        final JsonMapper mapper = mapper();

        final Instant time = mapper.readValue('"' + text + '"', Instant.class);

        assertThat(time).isEqualTo(expected);
    }

    @Test
    void readValue_shouldReadOffsetDateTime_whenTextIsInForm() {
        final JsonMapper mapper = mapper();

        final OffsetDateTime time = mapper.readValue("\"02/01/2024 03:04:05+02:00\"", OffsetDateTime.class);

        assertThat(time).isEqualTo(OffsetDateTime.parse("2024-01-02T03:04:05+02:00"));
    }

    @Test
    void readValue_shouldUseOwnDeserializer_whenTokenIsNotText() {
        final JsonMapper mapper = mapper();

        final Instant time = mapper.readValue("1700000000123", Instant.class);

        assertThat(time).isEqualTo(Instant.ofEpochMilli(1_700_000_000_123L));
    }

    @Test
    void readValue_shouldFail_whenTextIsInFormButOutOfRange() {
        final JsonMapper mapper = mapper();

        final Throwable thrown = catchThrowable(() -> mapper.readValue("\"2024-01-32 03:04:05\"", Instant.class));

        assertThat(thrown).isInstanceOf(JacksonException.class);
    }

    @Test
    void readValue_shouldLeaveOtherTypesAlone_whenTypeIsNotATimeOfTheModule() {
        final JsonMapper mapper = mapper();

        final LocalDate date = mapper.readValue("\"2024-01-02\"", LocalDate.class);

        assertThat(date).isEqualTo(LocalDate.of(2024, 1, 2));
    }
}
