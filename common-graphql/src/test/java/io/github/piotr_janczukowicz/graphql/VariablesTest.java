package io.github.piotr_janczukowicz.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.entry;

import io.github.piotr_janczukowicz.json.OptionalNull;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

@UnitTest
class VariablesTest {

    enum State {
        OPEN("OPEN_STATE");

        private final String wire;

        State(final String wire) {
            this.wire = wire;
        }

        String value() {
            return wire;
        }
    }

    record Input(String id) {
        Map<String, Object> toVariable() {
            return Map.of("id", id);
        }
    }

    @Test
    void build_shouldKeepTheValue_whenItIsAValueUnion() {
        final Variables variables = Variables.builder();

        final Map<String, Object> built = variables
                .value("one", new Setting.Text("a"))
                .value("many", List.of(new Setting.IntegerValue(1)))
                .clearable("cleared", OptionalNull.<Setting>ofNull())
                .clearable("set", OptionalNull.<Setting>of(new Setting.Texts(List.of("b"))))
                .build();

        assertThat(built)
                .containsExactly(
                        entry("one", new Setting.Text("a")),
                        entry("many", List.of(new Setting.IntegerValue(1))),
                        entry("cleared", null),
                        entry("set", new Setting.Texts(List.of("b"))));
    }

    @Test
    void build_shouldKeepTheJsonTypesInTheOrderOfTheCalls_whenEveryKindIsAdded() {
        final Variables variables = Variables.builder();

        final Map<String, Object> built = variables
                .value("count", 3)
                .value("draft", true)
                .value("ids", List.of("a", "b"))
                .value("state", State.OPEN, State::value)
                .value("since", LocalDate.parse("2026-01-02"), Object::toString)
                .values("states", List.of(State.OPEN, State.OPEN), State::value)
                .value("input", new Input("x"), Input::toVariable)
                .values("inputs", List.of(new Input("y"), new Input("z")), Input::toVariable)
                .clearable("after", OptionalNull.of("c"))
                .clearable("mapped", OptionalNull.of(State.OPEN), State::value)
                .build();

        assertThat(built)
                .containsExactly(
                        entry("count", 3),
                        entry("draft", true),
                        entry("ids", List.of("a", "b")),
                        entry("state", "OPEN_STATE"),
                        entry("since", "2026-01-02"),
                        entry("states", List.of("OPEN_STATE", "OPEN_STATE")),
                        entry("input", Map.of("id", "x")),
                        entry("inputs", List.of(Map.of("id", "y"), Map.of("id", "z"))),
                        entry("after", "c"),
                        entry("mapped", "OPEN_STATE"));
    }

    @Test
    void build_shouldLeaveOutEveryNullValue_whenNothingIsSet() {
        final State noState = null;
        final List<State> noStates = null;
        final OptionalNull<String> noText = null;
        final OptionalNull<State> noWrappedState = null;

        final Map<String, Object> built = Variables.builder()
                .value("a", null)
                .value("b", noState, State::value)
                .values("c", noStates, State::value)
                .clearable("f", noText)
                .clearable("g", noWrappedState, State::value)
                .build();

        assertThat(built).isEmpty();
    }

    @Test
    void clearable_shouldWriteJsonNull_whenTheValueIsExplicitlyNull() {
        final Map<String, Object> built = Variables.builder()
                .clearable("after", OptionalNull.ofNull())
                .clearable("state", OptionalNull.ofNull(), State::value)
                .build();

        assertThat(built).containsExactly(entry("after", null), entry("state", null));
    }

    @Test
    void build_shouldKeepAnEmptyList_whenAListIsEmpty() {
        final Map<String, Object> built = Variables.builder()
                .value("ids", List.of())
                .values("states", List.of(), State::value)
                .build();

        assertThat(built).containsExactly(entry("ids", List.of()), entry("states", List.of()));
    }

    @Test
    void value_shouldRejectTheName_whenItWasAlreadyAdded() {
        final Variables variables = Variables.builder().value("a", 1);

        final Throwable thrown = catchThrowable(() -> variables.value("a", 2));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("'a'");
    }

    @Test
    void clearable_shouldRejectTheName_whenItWasAlreadyAdded() {
        final Variables variables = Variables.builder().value("a", 1);
        final OptionalNull<String> value = OptionalNull.ofNull();

        final Throwable thrown = catchThrowable(() -> variables.clearable("a", value));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("'a'");
    }

    @Test
    void value_shouldRefuseTheName_whenAnEarlierValueWasLeftOut() {
        final Variables variables = Variables.builder().value("a", null);

        final Throwable thrown = catchThrowable(() -> variables.value("a", 2));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("'a'");
    }

    @Test
    void value_shouldStoreACopy_whenTheListChangesAfterwards() {
        final List<String> ids = new ArrayList<>(List.of("a"));
        final Map<String, Object> built = Variables.builder().value("ids", ids).build();

        ids.add("b");

        assertThat(built).containsExactly(entry("ids", List.of("a")));
    }

    @Test
    void value_shouldStoreAnUnmodifiableList_whenTheValueIsAList() {
        final List<?> stored = (List<?>) Variables.builder()
                .value("ids", new ArrayList<>(List.of("a")))
                .build()
                .get("ids");

        final Throwable thrown = catchThrowable(stored::clear);

        assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void value_shouldRejectANullItem_whenTheListHoldsOne() {
        final Variables variables = Variables.builder();
        final List<String> ids = Arrays.asList("a", null);

        final Throwable thrown = catchThrowable(() -> variables.value("ids", ids));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ids");
    }

    @Test
    void value_shouldRefuseAnEnum_whenNoToValueIsGiven() {
        final Variables variables = Variables.builder();

        final Throwable thrown = catchThrowable(() -> variables.value("state", State.OPEN));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("variable state")
                .hasMessageContaining("toValue");
    }

    @Test
    void value_shouldRefuseAnEnum_whenASetHoldsOneAndNoToValueIsGiven() {
        final Variables variables = Variables.builder();
        final Set<State> states = Set.of(State.OPEN);

        final Throwable thrown = catchThrowable(() -> variables.value("states", states));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("variable states");
    }

    @Test
    void value_shouldStoreAnUnmodifiableList_whenTheValueIsASet() {
        final Map<String, Object> built =
                Variables.builder().value("ids", Set.of("a")).build();

        assertThat(built).containsExactly(entry("ids", List.of("a")));
    }

    @Test
    void value_shouldStoreDatesTimesAndBigIntegersAsText_whenTheValuesAreScalars() {
        final Map<String, Object> built = Variables.builder()
                .value("since", Instant.parse("2024-05-01T10:15:30Z"))
                .value("on", LocalDate.parse("2024-05-01"))
                .value("size", new BigInteger("12345678901234567890"))
                .value("days", List.of(LocalDate.parse("2024-05-02")))
                .clearable("at", OptionalNull.of(OffsetDateTime.parse("2024-05-01T10:15:30+02:00")))
                .build();

        assertThat(built)
                .containsExactly(
                        entry("since", "2024-05-01T10:15:30Z"),
                        entry("on", "2024-05-01"),
                        entry("size", "12345678901234567890"),
                        entry("days", List.of("2024-05-02")),
                        entry("at", "2024-05-01T10:15:30+02:00"));
    }

    @Test
    void value_shouldRefuseAnEnum_whenAListHoldsOneAndNoToValueIsGiven() {
        final Variables variables = Variables.builder();

        final Throwable thrown = catchThrowable(() -> variables.value("states", List.of(State.OPEN)));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("states");
    }

    @Test
    void clearable_shouldRefuseAnEnum_whenNoToValueIsGiven() {
        final Variables variables = Variables.builder();

        final Throwable thrown = catchThrowable(() -> variables.clearable("state", OptionalNull.of(State.OPEN)));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("state");
    }

    @Test
    void build_shouldReturnAnUnmodifiableMap_whenCalled() {
        final Map<String, Object> built = Variables.builder().value("a", 1).build();

        final Throwable thrown = catchThrowable(() -> built.put("b", 2));

        assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void build_shouldNotChange_whenTheBuilderIsUsedAfterwards() {
        final Variables variables = Variables.builder().value("a", 1);
        final Map<String, Object> built = variables.build();

        variables.value("b", 2);

        assertThat(built).containsExactly(entry("a", 1));
    }

    @Test
    void value_shouldRejectANullName_whenTheNameIsMissing() {
        final Variables variables = Variables.builder();

        final Throwable thrown = catchThrowable(() -> variables.value(null, 1));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("name");
    }

    @Test
    void value_shouldRejectANullToValue_whenTheValueIsNull() {
        final Variables variables = Variables.builder();

        final Throwable thrown = catchThrowable(() -> variables.value("a", null, null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("toValue");
    }

    @Test
    void value_shouldRejectANullResult_whenToValueReturnsNull() {
        final Variables variables = Variables.builder();

        final Throwable thrown = catchThrowable(() -> variables.value("state", State.OPEN, state -> null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("state");
    }

    @Test
    void values_shouldRejectANullItem_whenTheListHoldsOne() {
        final Variables variables = Variables.builder();
        final List<State> values = Arrays.asList(State.OPEN, null);

        final Throwable thrown = catchThrowable(() -> variables.values("states", values, State::value));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("states");
    }

    @Test
    void values_shouldRejectANullResult_whenToValueReturnsNull() {
        final Variables variables = Variables.builder();
        final List<State> values = List.of(State.OPEN);

        final Throwable thrown = catchThrowable(() -> variables.values("states", values, state -> null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("states");
    }

    @Test
    void clearable_shouldRejectANullResult_whenToValueReturnsNull() {
        final Variables variables = Variables.builder();
        final OptionalNull<State> value = OptionalNull.of(State.OPEN);

        final Throwable thrown = catchThrowable(() -> variables.clearable("state", value, state -> null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("state");
    }

    @Test
    void clearable_shouldRejectANullName_whenTheNameIsMissing() {
        final Variables variables = Variables.builder();
        final OptionalNull<String> value = OptionalNull.ofNull();

        final Throwable thrown = catchThrowable(() -> variables.clearable(null, value));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("name");
    }

    @Test
    void value_shouldKeepANullMapValue_whenTheMappedInputHoldsOne() {
        final Map<String, Object> nested = new HashMap<>();
        nested.put("afterId", null);

        final Map<String, Object> built =
                Variables.builder().value("input", nested, map -> map).build();

        assertThat(built).containsExactly(entry("input", nested));
    }
}
