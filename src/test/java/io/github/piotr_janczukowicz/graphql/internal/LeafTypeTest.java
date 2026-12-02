package io.github.piotr_janczukowicz.graphql.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.github.piotr_janczukowicz.graphql.Setting;
import io.github.piotr_janczukowicz.json.ValueUnion;
import io.github.piotr_janczukowicz.testsupport.UnitTest;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@UnitTest
class LeafTypeTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final LeafType<Level> LEVEL = LeafType.ofEnum(Level::of, Level.UNRECOGNIZED);

    private static final LeafType<Setting> SETTING = LeafType.ofValueUnion(Setting.class, new Setting.Text(""));

    @ValueUnion(flag = Switch.On.class)
    sealed interface Switch {

        record On(@JsonValue boolean value) implements Switch {
            @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
            @SuppressWarnings("java:S1186")
            public On {}
        }
    }

    enum Level {
        LOW,
        HIGH,
        UNRECOGNIZED;

        static Level of(final String value) {
            return switch (value) {
                case "low" -> LOW;
                case "high" -> HIGH;
                default -> UNRECOGNIZED;
            };
        }
    }

    @Test
    void ofEnum_shouldReturnTheConstant_whenTheWireValueIsKnown() {
        final Level level = LEVEL.read(MAPPER.readTree("\"high\""));

        assertThat(level).isEqualTo(Level.HIGH);
    }

    @Test
    void ofEnum_shouldReturnTheFallback_whenTheValueIsUnknown() {
        final Level level = LEVEL.read(MAPPER.readTree("\"medium\""));

        assertThat(level).isEqualTo(Level.UNRECOGNIZED);
    }

    @Test
    void ofEnum_shouldUseThePlaceholder_whenRecording() {
        final Level placeholder = LEVEL.placeholder();

        assertThat(placeholder).isEqualTo(Level.UNRECOGNIZED);
    }

    @Test
    void instant_shouldParseAnIsoString_whenTheValueIsADateTime() {
        final Instant instant = LeafType.INSTANT.read(MAPPER.readTree("\"2024-05-01T10:15:30Z\""));

        assertThat(instant).isEqualTo(Instant.parse("2024-05-01T10:15:30Z"));
    }

    @Test
    void instant_shouldParseAnOffset_whenTheValueHasOne() {
        final Instant instant = LeafType.INSTANT.read(MAPPER.readTree("\"2024-05-01T12:15:30+02:00\""));

        assertThat(instant).isEqualTo(Instant.parse("2024-05-01T10:15:30Z"));
    }

    @Test
    void localDate_shouldParseAnIsoDate_whenTheValueIsADate() {
        final LocalDate date = LeafType.LOCAL_DATE.read(MAPPER.readTree("\"2024-05-01\""));

        assertThat(date).isEqualTo(LocalDate.of(2024, 5, 1));
    }

    @Test
    void bigInteger_shouldParseADecimalString_whenTheValueIsABigInt() {
        final BigInteger number = LeafType.BIG_INTEGER.read(MAPPER.readTree("\"12345678901234567890\""));

        assertThat(number).isEqualTo(new BigInteger("12345678901234567890"));
    }

    @Test
    void offsetDateTime_shouldKeepTheOffset_whenTheValueHasAnOffset() {
        final OffsetDateTime time = LeafType.OFFSET_DATE_TIME.read(MAPPER.readTree("\"2024-05-01T10:15:30+02:00\""));

        assertThat(time.getOffset()).isEqualTo(ZoneOffset.ofHours(2));
    }

    @Test
    void plainJson_shouldReadPlainJavaValues_whenTheValueIsAnObject() {
        final Object value = LeafType.PLAIN_JSON.read(MAPPER.readTree("{\"a\":[1,\"b\",true]}"));

        assertThat(value).isEqualTo(Map.of("a", List.of(1, "b", true)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void plainJson_shouldReturnDeeplyUnmodifiableValues_whenTheValueIsAnObject() {
        final Map<String, Object> value =
                (Map<String, Object>) LeafType.PLAIN_JSON.read(MAPPER.readTree("{\"a\":[{\"b\":1}]}"));
        final List<Object> list = (List<Object>) value.get("a");

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> value.put("x", 1)))
                    .isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(catchThrowable(() -> list.add(1))).isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(catchThrowable(() -> ((Map<String, Object>) list.get(0)).put("x", 1)))
                    .isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void plainJson_shouldReadText_whenTheValueIsAString() {
        final Object value = LeafType.PLAIN_JSON.read(MAPPER.readTree("\"x\""));

        assertThat(value).isEqualTo("x");
    }

    @Test
    void listOf_shouldReadEveryElement_whenTheValueIsAnArray() {
        final List<Integer> values = LeafType.listOf(LeafType.INT).read(MAPPER.readTree("[1,2]"));

        assertThat(values).containsExactly(1, 2);
    }

    @Test
    void listOf_shouldSkipNullElements_whenTheArrayHasNulls() {
        final List<Integer> values = LeafType.listOf(LeafType.INT).read(MAPPER.readTree("[1,null,2]"));

        assertThat(values).containsExactly(1, 2);
    }

    @Test
    void listOf_shouldFail_whenTheValueIsNotAnArray() {
        final LeafType<List<Integer>> list = LeafType.listOf(LeafType.INT);
        final JsonNode number = MAPPER.readTree("1");

        final Throwable thrown = catchThrowable(() -> list.read(number));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("List<Integer>");
    }

    @Test
    void of_shouldReadWithTheGivenReader_whenAProjectDefinesAScalar() {
        final LeafType<Integer> length =
                LeafType.of("Length", 0, node -> node.asString().length());

        final Integer value = length.read(MAPPER.readTree("\"abc\""));

        assertThat(value).isEqualTo(3);
    }

    @Test
    void of_shouldReject_whenTheLabelIsNull() {
        final Throwable thrown = catchThrowable(() -> LeafType.of(null, 0, JsonNode::asInt));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("label");
    }

    @Test
    void ofValueUnion_shouldReadTheBranchOfTheJsonKind_whenTheValueHasOne() {
        assertSoftly(softly -> {
            softly.assertThat(SETTING.read(MAPPER.readTree("\"1\""))).isEqualTo(new Setting.Text("1"));
            softly.assertThat(SETTING.read(MAPPER.readTree("1"))).isEqualTo(new Setting.IntegerValue(1));
            softly.assertThat(SETTING.read(MAPPER.readTree("1.10")))
                    .isEqualTo(new Setting.DecimalValue(new BigDecimal("1.1")));
            softly.assertThat(SETTING.read(MAPPER.readTree("12345678901234567890")))
                    .isEqualTo(new Setting.DecimalValue(new BigDecimal("12345678901234567890")));
            softly.assertThat(SETTING.read(MAPPER.readTree("[\"a\",\"b\"]")))
                    .isEqualTo(new Setting.Texts(List.of("a", "b")));
        });
    }

    @Test
    void ofValueUnion_shouldKeepTheValue_whenNoBranchTakesItsJsonKind() {
        assertSoftly(softly -> {
            softly.assertThat(SETTING.read(MAPPER.readTree("true"))).isEqualTo(new Setting.Unknown(true));
            softly.assertThat(SETTING.read(MAPPER.readTree("[1]"))).isEqualTo(new Setting.Unknown(List.of(1)));
            softly.assertThat(SETTING.read(MAPPER.readTree("{\"a\":null}")))
                    .isEqualTo(new Setting.Unknown(Collections.singletonMap("a", null)));
        });
    }

    @Test
    void ofValueUnion_shouldReadEveryElement_whenItIsTheItemOfAList() {
        final List<Setting> settings = LeafType.listOf(SETTING).read(MAPPER.readTree("[\"a\",null,1]"));

        assertThat(settings).containsExactly(new Setting.Text("a"), new Setting.IntegerValue(1));
    }

    @Test
    void ofValueUnion_shouldNameTheTypeAndTheValue_whenTheValueIsRefused() {
        final LeafType<Switch> type = LeafType.ofValueUnion(Switch.class, new Switch.On(true));
        final JsonNode text = MAPPER.readTree("\"x\"");

        final Throwable thrown = catchThrowable(() -> type.read(text));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("invalid Switch value: x");
    }

    @Test
    void ofValueUnion_shouldRefuseTheValue_whenTheNumberHasNoDecimalForm() {
        final JsonNode number = MAPPER.readTree("1e400");

        final Throwable thrown = catchThrowable(() -> SETTING.read(number));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("invalid Setting value: ");
    }

    @Test
    void ofValueUnion_shouldUseThePlaceholder_whenRecording() {
        final Setting placeholder = SETTING.placeholder();

        assertThat(placeholder).isEqualTo(new Setting.Text(""));
    }

    @Test
    void ofValueUnion_shouldReject_whenAnArgumentIsNull() {
        final Setting.Text placeholder = new Setting.Text("");

        assertSoftly(softly -> {
            softly.assertThat(catchThrowable(() -> LeafType.ofValueUnion(null, placeholder)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("type");
            softly.assertThat(catchThrowable(() -> LeafType.ofValueUnion(Setting.class, null)))
                    .isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("placeholder");
        });
    }

    @Test
    void placeholder_shouldBeANonNullValueOfTheType_whenRecording() {
        assertSoftly(softly -> {
            softly.assertThat(LeafType.INSTANT.placeholder()).isEqualTo(Instant.EPOCH);
            softly.assertThat(LeafType.LOCAL_DATE.placeholder()).isEqualTo(LocalDate.EPOCH);
            softly.assertThat(LeafType.BIG_INTEGER.placeholder()).isEqualTo(BigInteger.ZERO);
            softly.assertThat(LeafType.OFFSET_DATE_TIME.placeholder())
                    .isEqualTo(Instant.EPOCH.atOffset(ZoneOffset.UTC));
            softly.assertThat(LeafType.PLAIN_JSON.placeholder()).isEqualTo("");
            softly.assertThat(LeafType.listOf(LeafType.INT).placeholder()).isEqualTo(List.of());
        });
    }

    @Test
    void read_shouldReadTheNumberAndBoolean_whenTheValuesHaveTheRightJsonType() {
        final Integer count = LeafType.INT.read(MAPPER.readTree("42"));
        final Boolean flag = LeafType.BOOLEAN.read(MAPPER.readTree("true"));
        final Double ratio = LeafType.FLOAT.read(MAPPER.readTree("1.5"));
        final String text = LeafType.STRING.read(MAPPER.readTree("\"x\""));

        assertSoftly(softly -> {
            softly.assertThat(count).isEqualTo(42);
            softly.assertThat(flag).isTrue();
            softly.assertThat(ratio).isEqualTo(1.5);
            softly.assertThat(text).isEqualTo("x");
        });
    }

    @Test
    void read_shouldRefuseAValueOfAnotherJsonType_whenAnIntBooleanOrFloatIsExpected() {
        final JsonNode text = MAPPER.readTree("\"x\"");
        final JsonNode fraction = MAPPER.readTree("1.5");
        final JsonNode huge = MAPPER.readTree("99999999999");
        final JsonNode object = MAPPER.readTree("{\"a\":1}");

        final Throwable notInt = catchThrowable(() -> LeafType.INT.read(text));
        final Throwable fractionalInt = catchThrowable(() -> LeafType.INT.read(fraction));
        final Throwable hugeInt = catchThrowable(() -> LeafType.INT.read(huge));
        final Throwable notBoolean = catchThrowable(() -> LeafType.BOOLEAN.read(text));
        final Throwable notFloat = catchThrowable(() -> LeafType.FLOAT.read(text));
        final Throwable notDate = catchThrowable(() -> LeafType.LOCAL_DATE.read(object));

        assertSoftly(softly -> {
            softly.assertThat(notInt)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Integer");
            softly.assertThat(fractionalInt).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(hugeInt).isInstanceOf(IllegalArgumentException.class);
            softly.assertThat(notBoolean)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Boolean");
            softly.assertThat(notFloat)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Double");
            softly.assertThat(notDate)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("{\"a\":1}");
        });
    }
}
