package io.github.piotr_janczukowicz.json.jackson.module.datetime;

import io.github.piotr_janczukowicz.util.ListUtils;
import java.io.Serial;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.ValueDeserializerModifier;

final class DateTimeFormsModifier extends ValueDeserializerModifier {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient List<DateTimeFormatter> forms;

    DateTimeFormsModifier(final List<DateTimeFormatter> forms) {
        super();
        this.forms = ListUtils.copyOf(forms, "forms");
    }

    @Override
    public ValueDeserializer<?> modifyDeserializer(
            final DeserializationConfig config,
            final BeanDescription.Supplier beanDescription,
            final ValueDeserializer<?> deserializer) {
        final Class<?> type = beanDescription.getBeanClass();
        if (type == Instant.class) {
            return new DateTimeFormsDeserializer(deserializer, forms, ZonedDateTime::toInstant);
        }
        if (type == OffsetDateTime.class) {
            return new DateTimeFormsDeserializer(deserializer, forms, ZonedDateTime::toOffsetDateTime);
        }
        return deserializer;
    }
}
