package io.github.piotr_janczukowicz.json.jackson.module.datetime;

import java.io.Serial;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import tools.jackson.databind.module.SimpleModule;

/**
 * Jackson module that reads an {@link Instant} and an {@link OffsetDateTime} from more text forms than the mapper's own
 * deserializers do. Any input in none of the forms goes to the mapper's own deserializer.
 */
public final class DateTimeFormsModule extends SimpleModule {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the module.
     *
     * @param forms the forms, tried in order; the text of a form without an offset is read in the zone of its formatter
     * @throws NullPointerException if {@code forms} or one of them is {@code null}
     */
    public DateTimeFormsModule(final List<DateTimeFormatter> forms) {
        super("DateTimeForms");
        setDeserializerModifier(new DateTimeFormsModifier(forms));
    }
}
