package io.github.piotr_janczukowicz.json.jackson.module.datetime;

import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

@UnitTest
class DateTimeFormsDeserializerTest {

    private static final class Delegatee extends ValueDeserializer<Object> {

        @Override
        public Class<?> handledType() {
            return Instant.class;
        }

        @Override
        public Object deserialize(final JsonParser parser, final DeserializationContext context) {
            return "delegated";
        }
    }

    @Test
    void newDelegatingInstance_shouldWrapNewDelegatee_whenCalled() {
        final ValueDeserializer<?> first = new Delegatee();
        final ValueDeserializer<?> second = new Delegatee();
        final DateTimeFormsDeserializer deserializer = new DateTimeFormsDeserializer(
                first, List.of(DateTimeFormatter.ISO_LOCAL_DATE_TIME), ZonedDateTime::toInstant);

        final ValueDeserializer<?> renewed = deserializer.newDelegatingInstance(second);

        assertSoftly(softly -> {
            softly.assertThat(renewed).isInstanceOf(DateTimeFormsDeserializer.class);
            softly.assertThat(renewed.getDelegatee()).isSameAs(second);
        });
    }
}
