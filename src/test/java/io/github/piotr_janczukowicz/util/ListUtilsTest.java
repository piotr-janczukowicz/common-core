package io.github.piotr_janczukowicz.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ListUtilsTest {

    @Test
    void constructor_shouldThrow_whenInstantiatedViaReflection() throws ReflectiveOperationException {
        UtilityClassAssertions.assertNotInstantiable(ListUtils.class);
    }

    @Test
    void copyOf_shouldReturnAnUnmodifiableCopy_whenValuesIsGiven() {
        final List<String> values = new ArrayList<>(List.of("a", "b"));

        final List<String> copy = ListUtils.copyOf(values, "values");
        values.add("c");

        assertSoftly(softly -> {
            softly.assertThat(copy).containsExactly("a", "b");
            softly.assertThat(catchThrowable(() -> copy.add("d"))).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void copyOf_shouldThrowWithTheName_whenValuesIsNull() {
        final Throwable thrown = catchThrowable(() -> ListUtils.copyOf(null, "labels"));

        assertThat(thrown).isInstanceOf(NullPointerException.class).hasMessageContaining("labels");
    }

    @Test
    void copyOf_shouldThrow_whenValuesHasANullElement() {
        final List<String> values = Arrays.asList("a", null);

        final Throwable thrown = catchThrowable(() -> ListUtils.copyOf(values, "values"));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("values must not contain null elements");
    }

    @Test
    void copy_shouldReturnNull_whenValuesIsNull() {
        final List<String> copy = ListUtils.copy(null);

        assertThat(copy).isNull();
    }

    @Test
    void copy_shouldReturnAnEmptyList_whenValuesIsEmpty() {
        final List<String> copy = ListUtils.copy(List.of());

        assertThat(copy).isNotNull().isEmpty();
    }

    @Test
    void copy_shouldReturnAnUnmodifiableCopy_whenValuesIsGiven() {
        final List<String> values = new ArrayList<>(List.of("a", "b"));

        final List<String> copy = ListUtils.copy(values);
        values.add("c");

        assertSoftly(softly -> {
            softly.assertThat(copy).containsExactly("a", "b");
            softly.assertThat(catchThrowable(() -> copy.add("d"))).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void copy_shouldThrow_whenValuesHasANullElement() {
        final List<String> values = Arrays.asList("a", null);

        final Throwable thrown = catchThrowable(() -> ListUtils.copy(values));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @Test
    void deepCopy_shouldReturnNull_whenValuesIsNull() {
        final List<Object> copy = ListUtils.deepCopy(null);

        assertThat(copy).isNull();
    }

    @Test
    void deepCopy_shouldReturnAnEmptyUnmodifiableList_whenValuesIsEmpty() {
        final List<Object> copy = ListUtils.deepCopy(new ArrayList<>());

        assertSoftly(softly -> {
            softly.assertThat(copy).isNotNull().isEmpty();
            softly.assertThat(catchThrowable(() -> copy.add(1))).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void deepCopy_shouldKeepTheOrderAndTheNullElements_whenValuesHasThem() {
        final List<@Nullable Object> values = Arrays.asList(1, null, "a", Arrays.asList(null, 2));

        final List<@Nullable Object> copy = ListUtils.deepCopy(values);

        assertThat(copy).isEqualTo(values).isNotSameAs(values).containsExactly(1, null, "a", Arrays.asList(null, 2));
    }

    @Test
    void deepCopy_shouldReturnUnmodifiableCopiesAtEveryDepth_whenValuesNestsListsAndMaps() {
        final List<Object> innerList = new ArrayList<>(List.of("x"));
        final Map<String, Object> map = new LinkedHashMap<>(Map.of("inner", innerList));
        final List<Object> values = new ArrayList<>(List.of(map));

        final List<Object> copy = ListUtils.deepCopy(values);
        @SuppressWarnings("unchecked")
        final Map<String, Object> copiedMap = (Map<String, Object>) copy.getFirst();
        @SuppressWarnings("unchecked")
        final List<Object> copiedInner = (List<Object>) copiedMap.get("inner");

        assertSoftly(softly -> {
            softly.assertThat(copiedMap).isNotSameAs(map);
            softly.assertThat(copiedInner).isNotSameAs(innerList).containsExactly("x");
            softly.assertThat(catchThrowable(() -> copy.add(1))).isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(catchThrowable(() -> copiedMap.put("a", 1)))
                    .isInstanceOf(UnsupportedOperationException.class);
            softly.assertThat(catchThrowable(() -> copiedInner.add(1)))
                    .isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void deepCopy_shouldNotSeeLaterChanges_whenTheSourceOrItsNestedValuesChange() {
        final Map<String, Object> map = new HashMap<>(Map.of("k", "v"));
        final List<Object> values = new ArrayList<>(List.of(map));

        final List<Object> copy = ListUtils.deepCopy(values);
        values.add("late");
        map.put("lateNested", 2);

        assertSoftly(softly -> {
            softly.assertThat(copy).hasSize(1);
            softly.assertThat(copy.getFirst()).asInstanceOf(MAP).containsOnlyKeys("k");
        });
    }

    @Test
    void copyOrEmpty_shouldReturnAnEmptyList_whenValuesIsNull() {
        final List<String> copy = ListUtils.copyOrEmpty(null);

        assertThat(copy).isEmpty();
    }

    @Test
    void copyOrEmpty_shouldReturnAnUnmodifiableCopy_whenValuesIsGiven() {
        final List<String> values = new ArrayList<>(List.of("a", "b"));

        final List<String> copy = ListUtils.copyOrEmpty(values);
        values.add("c");

        assertSoftly(softly -> {
            softly.assertThat(copy).containsExactly("a", "b");
            softly.assertThat(catchThrowable(() -> copy.add("d"))).isInstanceOf(UnsupportedOperationException.class);
        });
    }

    @Test
    void copyOrEmpty_shouldThrow_whenValuesHasANullElement() {
        final List<String> values = Arrays.asList("a", null);

        final Throwable thrown = catchThrowable(() -> ListUtils.copyOrEmpty(values));

        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @Test
    void orEmpty_shouldReturnTheSameList_whenValuesIsGiven() {
        final List<String> values = new ArrayList<>(List.of("a"));

        final List<String> result = ListUtils.orEmpty(values);

        assertThat(result).isSameAs(values);
    }

    @Test
    void orEmpty_shouldReturnAnEmptyList_whenValuesIsNull() {
        final List<String> result = ListUtils.orEmpty(null);

        assertThat(result).isEmpty();
    }
}
