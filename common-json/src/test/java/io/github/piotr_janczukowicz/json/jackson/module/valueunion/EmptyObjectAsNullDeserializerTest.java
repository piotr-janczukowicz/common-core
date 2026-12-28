package io.github.piotr_janczukowicz.json.jackson.module.valueunion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;

@UnitTest
class EmptyObjectAsNullDeserializerTest {

    @Test
    void deserialize_shouldThrowIllegalStateException_whenNotMadeContextual() {
        final EmptyObjectAsNullDeserializer deserializer = new EmptyObjectAsNullDeserializer();
        final JsonParser parser = mock(JsonParser.class);
        final DeserializationContext context = mock(DeserializationContext.class);

        final Throwable thrown = catchThrowable(() -> deserializer.deserialize(parser, context));

        assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessageContaining("made contextual");
    }
}
