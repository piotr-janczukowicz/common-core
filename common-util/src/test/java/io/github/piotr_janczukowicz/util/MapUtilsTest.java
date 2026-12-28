package io.github.piotr_janczukowicz.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.InstanceOfAssertFactories.LIST;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class MapUtilsTest {

    @Test
    void constructor_shouldThrow_whenInstantiatedViaReflection() throws ReflectiveOperationException {
        UtilityClassAssertions.assertNotInstantiable(MapUtils.class);
    }

    @Test
    void copyOf_shouldReturnAnUnmodifiableCopy_whenValuesIsGiven() {
        final Map<String, String> values = new HashMap<>(Map.of("a", "b"));

        final Map<String, String> copy = MapUtils.copyOf(values, "values");

        assertSoftly(softly -> {
            softly.assertThat(copy).isEqualTo(values).isNotSameAs(values);
            softly.assertThat(catchThrowable(copy::clear)).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void copyOf_shouldThrowWithTheName_whenValuesIsNull() {
        final Throwable thrown = catchThrowable(() -> MapUtils.copyOf(null, "labels"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("labels");
    }

    @Test
    void copyOf_shouldThrowWithTheName_whenValuesHasANullValue() {
        final Map<String, String> values = new HashMap<>();
        values.put("a", null);

        final Throwable thrown = catchThrowable(() -> MapUtils.copyOf(values, "labels"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("labels must not contain null values");
    }

    @Test
    void copyOf_shouldThrowWithTheName_whenValuesHasANullKey() {
        final Map<String, String> values = new HashMap<>();
        values.put(null, "a");

        final Throwable thrown = catchThrowable(() -> MapUtils.copyOf(values, "labels"));

        assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessage("labels must not contain null keys");
    }

    @Test
    void copyOfWithNullValues_shouldKeepTheOrderAndTheNulls_whenValuesHasThem() {
        final Map<String, @Nullable Object> values = new LinkedHashMap<>();
        values.put("z", 1);
        values.put("a", null);

        final Map<String, @Nullable Object> copy = MapUtils.copyOfWithNullValues(values, "values");

        assertSoftly(softly -> {
            softly.assertThat(copy).containsExactly(entry("z", 1), entry("a", null));
            softly.assertThat(catchThrowable(copy::clear)).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void copyOfWithNullValues_shouldThrowWithTheName_whenValuesIsNull() {
        final Throwable thrown = catchThrowable(() -> MapUtils.copyOfWithNullValues(null, "labels"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("labels");
    }

    @Test
    void deepCopyOf_shouldCopyNestedMaps_whenValuesHoldsOne() {
        final Map<String, @Nullable Object> nested = new LinkedHashMap<>();
        nested.put("b", null);
        final Map<String, Object> values = new LinkedHashMap<>();
        values.put("a", nested);

        final Map<String, Object> copy = MapUtils.deepCopyOf(values, "values");
        nested.put("c", 2);

        assertThat(copy).extractingByKey("a", MAP).containsExactly(entry("b", null));
    }

    @Test
    void deepCopyOf_shouldThrowWithTheName_whenValuesIsNull() {
        final Throwable thrown = catchThrowable(() -> MapUtils.deepCopyOf(null, "labels"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("labels");
    }

    @Test
    void copyWithNullValues_shouldKeepTheOrderAndTheNulls_whenValuesHasThem() {
        final Map<String, Object> values = new LinkedHashMap<>();
        values.put("z", 1);
        values.put("a", null);
        values.put("m", "x");

        final Map<String, Object> copy = MapUtils.copyWithNullValues(values);

        assertSoftly(softly -> {
            softly.assertThat(copy).isEqualTo(values).isNotSameAs(values);
            softly.assertThat(copy.keySet()).containsExactly("z", "a", "m");
            softly.assertThat(copy).containsEntry("a", null);
        });
    }

    @Test
    void copyWithNullValues_shouldReturnAnUnmodifiableCopy_whenValuesIsGiven() {
        final Map<String, Object> values = new HashMap<>(Map.of("a", "b"));

        final Map<String, Object> copy = MapUtils.copyWithNullValues(values);
        values.put("c", "d");

        assertSoftly(softly -> {
            softly.assertThat(copy).containsOnlyKeys("a");
            softly.assertThat(catchThrowable(() -> copy.put("e", "f")))
                    .isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void copyWithNullValues_shouldReturnNull_whenValuesIsNull() {
        final Map<String, Object> copy = MapUtils.copyWithNullValues(null);

        assertThat(copy).isNull();
    }

    @Test
    void deepCopy_shouldReturnNull_whenValuesIsNull() {
        final Map<String, Object> copy = MapUtils.deepCopy(null);

        assertThat(copy).isNull();
    }

    @Test
    void deepCopy_shouldReturnAnEmptyUnmodifiableMap_whenValuesIsEmpty() {
        final Map<String, Object> copy = MapUtils.deepCopy(new HashMap<>());

        assertSoftly(softly -> {
            softly.assertThat(copy).isNotNull().isEmpty();
            softly.assertThat(catchThrowable(() -> copy.put("a", 1))).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void deepCopy_shouldKeepTheOrderAndTheNulls_whenValuesHasThemAtEveryDepth() {
        final Map<String, @Nullable Object> nested = new LinkedHashMap<>();
        nested.put("y", null);
        nested.put("b", 2);
        final Map<@Nullable String, @Nullable Object> values = new LinkedHashMap<>();
        values.put("z", 1);
        values.put("a", null);
        values.put(null, "x");
        values.put("n", nested);
        values.put("l", Arrays.asList(3, null, "c"));

        final Map<@Nullable String, @Nullable Object> copy = MapUtils.deepCopy(values);

        assertSoftly(softly -> {
            softly.assertThat(copy).isEqualTo(values).isNotSameAs(values);
            softly.assertThat(copy.keySet()).containsExactly("z", "a", null, "n", "l");
            softly.assertThat(copy.get("n")).asInstanceOf(MAP).containsExactly(entry("y", null), entry("b", 2));
            softly.assertThat(copy.get("l")).asInstanceOf(LIST).containsExactly(3, null, "c");
        });
    }

    @Test
    void deepCopy_shouldReturnUnmodifiableCopiesAtEveryDepth_whenValuesNestsMapsAndLists() {
        final Map<String, Object> inner = new HashMap<>(Map.of("k", "v"));
        final List<Object> list = new ArrayList<>(List.of(inner));
        final Map<String, Object> values = new HashMap<>(Map.of("list", list));

        final Map<String, Object> copy = MapUtils.deepCopy(values);
        final List<?> copiedList = (List<?>) copy.get("list");
        @SuppressWarnings("unchecked")
        final Map<String, Object> copiedInner = (Map<String, Object>) copiedList.getFirst();

        assertSoftly(softly -> {
            softly.assertThat(copiedList).isNotSameAs(list);
            softly.assertThat(copiedInner).isNotSameAs(inner).containsExactly(Map.entry("k", "v"));
            softly.assertThat(catchThrowable(() -> copy.put("a", 1))).isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(catchThrowable(copiedList::removeFirst))
                    .isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(catchThrowable(() -> copiedInner.put("a", 1)))
                    .isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void deepCopy_shouldNotSeeLaterChanges_whenTheSourceOrItsNestedValuesChange() {
        final Map<String, Object> inner = new HashMap<>(Map.of("k", "v"));
        final List<Object> list = new ArrayList<>(List.of("e"));
        final Map<String, Object> values = new HashMap<>(Map.of("inner", inner, "list", list));

        final Map<String, Object> copy = MapUtils.deepCopy(values);
        values.put("late", 1);
        inner.put("lateNested", 2);
        list.add("lateElement");

        assertSoftly(softly -> {
            softly.assertThat(copy).containsOnlyKeys("inner", "list");
            softly.assertThat(copy.get("inner")).asInstanceOf(MAP).containsOnlyKeys("k");
            softly.assertThat(copy.get("list")).asInstanceOf(LIST).containsExactly("e");
        });
    }

    @Test
    void deepCopy_shouldKeepOtherValues_whenTheyAreNotMapsOrLists() {
        final Set<String> set = new HashSet<>(Set.of("s"));
        final Object scalar = new Object();
        final Map<String, Object> values = new LinkedHashMap<>();
        values.put("set", set);
        values.put("scalar", scalar);

        final Map<String, Object> copy = MapUtils.deepCopy(values);

        assertSoftly(softly -> {
            softly.assertThat(copy.get("set")).isSameAs(set);
            softly.assertThat(copy.get("scalar")).isSameAs(scalar);
        });
    }

    @Test
    void copy_shouldReturnNull_whenValuesIsNull() {
        final Map<String, String> copy = MapUtils.copy(null);

        assertThat(copy).isNull();
    }

    @Test
    void copy_shouldReturnAnUnmodifiableCopy_whenValuesIsGiven() {
        final Map<String, String> values = new HashMap<>(Map.of("a", "b"));

        final Map<String, String> copy = MapUtils.copy(values);

        assertThat(copy).isEqualTo(values).isNotSameAs(values);
    }

    @Test
    void copy_shouldThrow_whenValuesHasANullElement() {
        final Map<String, String> values = new HashMap<>();
        values.put("a", null);

        final Throwable thrown = catchThrowable(() -> MapUtils.copy(values));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @Test
    void copyOrEmpty_shouldReturnAnEmptyCollection_whenValuesIsNull() {
        final Map<String, String> copy = MapUtils.copyOrEmpty(null);

        assertThat(copy).isEmpty();
    }

    @Test
    void copyOrEmpty_shouldReturnACopy_whenValuesIsGiven() {
        final Map<String, String> values = new HashMap<>(Map.of("a", "b"));

        final Map<String, String> copy = MapUtils.copyOrEmpty(values);

        assertThat(copy).isEqualTo(values).isNotSameAs(values);
    }

    @Test
    void orEmpty_shouldReturnTheSameInstance_whenValuesIsGiven() {
        final Map<String, String> values = new HashMap<>(Map.of("a", "b"));

        final Map<String, String> result = MapUtils.orEmpty(values);

        assertThat(result).isSameAs(values);
    }

    @Test
    void orEmpty_shouldReturnAnEmptyCollection_whenValuesIsNull() {
        final Map<String, String> result = MapUtils.orEmpty(null);

        assertThat(result).isEmpty();
    }

    @Test
    void orEmpty_shouldReturnTheSameInstance_whenValuesHoldNull() {
        final Map<String, @Nullable String> values = new HashMap<>();
        values.put("a", null);

        final Map<String, @Nullable String> result = MapUtils.orEmpty(values);

        assertThat(result).isSameAs(values);
    }
}
