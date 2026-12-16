package io.github.piotr_janczukowicz.graphql;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.github.piotr_janczukowicz.json.ValueUnion;
import java.math.BigDecimal;
import java.util.List;

@ValueUnion(
        string = Setting.Text.class,
        integer = Setting.IntegerValue.class,
        number = Setting.DecimalValue.class,
        array = Setting.Texts.class,
        unknown = Setting.Unknown.class)
public sealed interface Setting {

    record Text(@JsonValue String value) implements Setting {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        @SuppressWarnings("java:S1186")
        public Text {}
    }

    record IntegerValue(@JsonValue long value) implements Setting {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        @SuppressWarnings("java:S1186")
        public IntegerValue {}
    }

    record DecimalValue(@JsonValue BigDecimal value) implements Setting {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        @SuppressWarnings("java:S1186")
        public DecimalValue {}
    }

    record Texts(@JsonValue List<String> values) implements Setting {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public Texts {
            values = List.copyOf(values);
        }
    }

    record Unknown(@JsonValue Object value) implements Setting {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        @SuppressWarnings("java:S1186")
        public Unknown {}
    }
}
