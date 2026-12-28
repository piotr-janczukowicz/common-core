package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import io.github.piotr_janczukowicz.graphql.Setting;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

@UnitTest
class ArgumentTest {

    enum Level {
        PRIVATE
    }

    private static final Function<String, String> UPPER = text -> text.toUpperCase(Locale.ROOT);

    @Test
    void of_shouldKeepTheValue_whenItIsAValueUnion() {
        final Argument one = Argument.of("setting", "Setting", new Setting.Text("a"));
        final Argument many = Argument.of("settings", "[Setting!]", List.of(new Setting.Text("a")));

        assertThat(one.value()).isEqualTo(new Setting.Text("a"));
        assertThat(many.value()).isEqualTo(List.of(new Setting.Text("a")));
    }

    @Test
    void of_shouldSendTheWireForm_whenTheValueHasAToValue() {
        final Argument argument = Argument.of("state", "State", "open", UPPER);

        assertThat(argument.value()).isEqualTo("OPEN");
    }

    @Test
    void of_shouldSendTheWireFormOfEachElement_whenTheValueIsAList() {
        final Argument argument = Argument.of("states", "[State!]", List.of("open", "closed"), UPPER);

        assertThat(argument.value()).isEqualTo(List.of("OPEN", "CLOSED"));
    }

    @Test
    void of_shouldLeaveTheArgumentOut_whenTheValueWithAToValueIsNull() {
        final Argument argument = Argument.of("state", "State", null, UPPER);

        assertThat(argument.value()).isNull();
    }

    @Test
    void of_shouldReject_whenAListWithAToValueHasANullElement() {
        final List<String> states = Arrays.asList("open", null);

        final Throwable thrown = catchThrowable(() -> Argument.of("states", "[State!]", states, UPPER));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("states");
    }

    @Test
    void of_shouldRefuseAnEnum_whenNoToValueIsGiven() {
        final Throwable thrown = catchThrowable(() -> Argument.of("level", "Level", Level.PRIVATE));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("argument level")
                .hasMessageContaining("toValue");
    }

    @Test
    void of_shouldRefuseAnEnum_whenAListHoldsOneAndNoToValueIsGiven() {
        final List<Level> levels = List.of(Level.PRIVATE);

        final Throwable thrown = catchThrowable(() -> Argument.of("levels", "[Level!]", levels));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("levels");
    }

    @Test
    void of_shouldRefuseAnEnum_whenASetHoldsOneAndNoToValueIsGiven() {
        final Set<Level> levels = Set.of(Level.PRIVATE);

        final Throwable thrown = catchThrowable(() -> Argument.of("levels", "[Level!]", levels));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("argument levels");
    }

    @Test
    void of_shouldRefuse_whenToValueGivesNull() {
        final Throwable thrown = catchThrowable(() -> Argument.of("state", "State", "open", state -> null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("state");
    }

    @Test
    void of_shouldRefuse_whenToValueGivesNullForAnElement() {
        final Throwable thrown =
                catchThrowable(() -> Argument.of("states", "[State!]", List.of("open"), state -> null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("states");
    }

    @Test
    void of_shouldReject_whenToValueIsNull() {
        final Throwable thrown = catchThrowable(() -> Argument.of("state", "State", "open", null));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("toValue");
    }

    @Test
    void of_shouldReject_whenAListHasANullElement() {
        final List<String> labels = Arrays.asList("bug", null);

        final Throwable thrown = catchThrowable(() -> Argument.of("labels", "[String!]", labels));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("labels");
    }

    @Test
    void of_shouldKeepAnEmptyListAndNull_whenTheValuesAreEmptyOrAbsent() {
        final Argument empty = Argument.of("labels", "[String!]", List.of());
        final Argument absent = Argument.of("labels", "[String!]", null);

        assertSoftly(softly -> {
            softly.assertThat(empty.value()).isEqualTo(List.of());
            softly.assertThat(absent.value()).isNull();
        });
    }

    @Test
    void of_shouldWriteDatesAndBigIntegersAsText_whenTheValuesAreCustomScalars() {
        final Argument instant = Argument.of("since", "DateTime", Instant.parse("2024-05-01T10:15:30Z"));
        final Argument date = Argument.of("on", "Date", LocalDate.of(2024, 5, 1));
        final Argument time =
                Argument.of("at", "Timestamp", OffsetDateTime.of(2024, 5, 1, 10, 15, 30, 0, ZoneOffset.ofHours(2)));
        final Argument number = Argument.of("size", "BigInt", new BigInteger("12345678901234567890"));

        assertSoftly(softly -> {
            softly.assertThat(instant.value()).isEqualTo("2024-05-01T10:15:30Z");
            softly.assertThat(date.value()).isEqualTo("2024-05-01");
            softly.assertThat(time.value()).isEqualTo("2024-05-01T10:15:30+02:00");
            softly.assertThat(number.value()).isEqualTo("12345678901234567890");
        });
    }

    @Test
    void of_shouldKeepOtherValues_whenTheValueIsTextANumberOrAJsonValue() {
        final Argument text = Argument.of("name", "String", "x");
        final Argument number = Argument.of("first", "Int", 5);
        final Argument json = Argument.of("data", "JSON", Map.of("a", 1));

        assertSoftly(softly -> {
            softly.assertThat(text.value()).isEqualTo("x");
            softly.assertThat(number.value()).isEqualTo(5);
            softly.assertThat(json.value()).isEqualTo(Map.of("a", 1));
        });
    }

    @Test
    void constructor_shouldReject_whenTheNameIsNull() {
        final Throwable thrown = catchThrowable(() -> new Argument(null, "String", "x"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("name");
    }

    @Test
    void constructor_shouldReject_whenTheTypeIsNull() {
        final Throwable thrown = catchThrowable(() -> new Argument("name", null, "x"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("graphqlType");
    }
}
