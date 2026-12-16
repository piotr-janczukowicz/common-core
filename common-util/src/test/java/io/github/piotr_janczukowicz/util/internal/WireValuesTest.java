package io.github.piotr_janczukowicz.util.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@UnitTest
class WireValuesTest {

    enum Level {
        PRIVATE
    }

    @ParameterizedTest
    @MethodSource("scalars")
    void text_shouldGiveTheText_whenTheValueIsAScalar(final Object value, final String expected) {
        final String text = WireValues.text("query parameter a", value);

        assertThat(text).isEqualTo(expected);
    }

    @Test
    void text_shouldRefuseAnEnum_whenTheValueIsOne() {
        final Throwable thrown = catchThrowable(() -> WireValues.text("query parameter level", Level.PRIVATE));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("query parameter level is an enum constant, which has no wire form of its own: pass its "
                        + "wire value, or a toValue function that gives it");
    }

    @Test
    void text_shouldRefuseTheValue_whenItIsNotAScalar() {
        final URI uri = URI.create("https://example.test");

        final Throwable thrown = catchThrowable(() -> WireValues.text("query parameter site", uri));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("query parameter site has unsupported type java.net.URI");
    }

    @Test
    void json_shouldGiveTheText_whenTheValueIsADateATimeOrABigInteger() {
        final List<Object> values = List.of(
                Instant.parse("2024-05-01T10:15:30Z"),
                LocalDate.of(2024, 5, 1),
                OffsetDateTime.parse("2024-05-01T10:15:30+02:00"),
                new BigInteger("12345678901234567890"));
        final List<String> expected =
                List.of("2024-05-01T10:15:30Z", "2024-05-01", "2024-05-01T10:15:30+02:00", "12345678901234567890");

        final Object json = WireValues.json("variable a", values);

        assertThat(json).isEqualTo(expected);
    }

    @Test
    void json_shouldKeepTheValue_whenItIsNoDateTimeOrBigInteger() {
        final Map<String, Object> input = Map.of("id", 1);

        final Object json = WireValues.json("variable input", input);

        assertThat(json).isSameAs(input);
    }

    @Test
    void json_shouldRefuseAnEnum_whenACollectionHoldsOne() {
        final Set<Level> levels = Set.of(Level.PRIVATE);

        final Throwable thrown = catchThrowable(() -> WireValues.json("variable levels", levels));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("variable levels is an enum constant");
    }

    @Test
    void json_shouldRefuseTheCollection_whenItHoldsNull() {
        final List<String> values = Arrays.asList("a", null);

        final Throwable thrown = catchThrowable(() -> WireValues.json("variable ids", values));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("variable ids");
    }

    @Test
    void mapped_shouldRefuseTheValue_whenToValueReturnsNull() {
        final Function<Level, Object> toValue = level -> null;

        final Throwable thrown = catchThrowable(() -> WireValues.mapped("argument level", Level.PRIVATE, toValue));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("argument level wire value");
    }

    @Test
    void mappedItems_shouldGiveTheWireValues_whenEveryItemIsMapped() {
        final List<Level> levels = List.of(Level.PRIVATE, Level.PRIVATE);

        final List<Object> wire = WireValues.mappedItems("argument levels", levels, Level::name);

        assertThat(wire).containsExactly("PRIVATE", "PRIVATE");
    }

    @Test
    void mappedItems_shouldRefuseTheItems_whenTheyHoldNull() {
        final List<Level> levels = Arrays.asList(Level.PRIVATE, null);

        final Throwable thrown = catchThrowable(() -> WireValues.mappedItems("argument levels", levels, Level::name));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("argument levels");
    }

    @Test
    void constructor_shouldRejectInstantiation_whenCalledViaReflection() throws Exception {
        final Constructor<WireValues> constructor = WireValues.class.getDeclaredConstructor();
        constructor.setAccessible(true);

        final Throwable thrown = catchThrowable(constructor::newInstance);

        assertThat(thrown).hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    private static Stream<Arguments> scalars() {
        return Stream.of(
                Arguments.of("x", "x"),
                Arguments.of(new StringBuilder("y"), "y"),
                Arguments.of(7, "7"),
                Arguments.of(new BigDecimal("1.50"), "1.50"),
                Arguments.of(true, "true"),
                Arguments.of(Instant.parse("2024-05-01T10:15:30Z"), "2024-05-01T10:15:30Z"),
                Arguments.of(LocalDate.of(2024, 5, 1), "2024-05-01"),
                Arguments.of(OffsetDateTime.parse("2024-05-01T10:15:30+02:00"), "2024-05-01T10:15:30+02:00"));
    }
}
