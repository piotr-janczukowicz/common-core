package io.github.piotr_janczukowicz.json.jackson.module.datetime;

import java.text.ParsePosition;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.std.DelegatingDeserializer;

/** Reads a text in one of the forms as a time; gives any other input to the wrapped deserializer. */
final class DateTimeFormsDeserializer extends DelegatingDeserializer {

    private final List<DateTimeFormatter> forms;
    private final Function<ZonedDateTime, Object> toValue;

    DateTimeFormsDeserializer(
            final ValueDeserializer<?> delegatee,
            final List<DateTimeFormatter> forms,
            final Function<ZonedDateTime, Object> toValue) {
        super(delegatee);
        this.forms = forms;
        this.toValue = toValue;
    }

    @Override
    public Object deserialize(final JsonParser parser, final DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_STRING)) {
            final ZonedDateTime time = parse(parser.getString());
            if (time != null) {
                return toValue.apply(time);
            }
        }
        return super.deserialize(parser, context);
    }

    @Override
    protected ValueDeserializer<?> newDelegatingInstance(final ValueDeserializer<?> newDelegatee) {
        return new DateTimeFormsDeserializer(newDelegatee, forms, toValue);
    }

    private @Nullable ZonedDateTime parse(final String text) {
        for (final DateTimeFormatter form : forms) {
            if (hasForm(text, form)) {
                try {
                    return form.parse(text, ZonedDateTime::from);
                } catch (DateTimeParseException outOfRange) {
                    return null;
                }
            }
        }
        return null;
    }

    // Unresolved parsing fails without an exception, which a text in another form would cost every time.
    private static boolean hasForm(final String text, final DateTimeFormatter form) {
        final ParsePosition position = new ParsePosition(0);
        return form.parseUnresolved(text, position) != null && position.getIndex() == text.length();
    }
}
