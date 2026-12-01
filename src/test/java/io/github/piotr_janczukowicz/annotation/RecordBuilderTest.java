package io.github.piotr_janczukowicz.annotation;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class RecordBuilderTest {

    @Test
    void build_shouldEqualCanonicalConstructor_whenAllFieldsSet() {
        final String name = "octocat";
        final int count = 42;
        final SampleRecord expected = new SampleRecord(name, count);

        final SampleRecord built =
                SampleRecordBuilder.builder().name(name).count(count).build();

        assertThat(built).isEqualTo(expected);
    }

    @Test
    void builder_shouldHaveOnlyTheAllowedPublicMembers() {
        final var members = Arrays.stream(SampleRecordBuilder.class.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()))
                .filter(method -> !method.isSynthetic())
                .map(RecordBuilderTest::signature)
                .collect(Collectors.toSet());

        assertThat(members)
                .containsExactlyInAnyOrder(
                        "static SampleRecordBuilder builder()",
                        "static SampleRecordBuilder builder(SampleRecord)",
                        "SampleRecord build()",
                        "SampleRecordBuilder name(String)",
                        "SampleRecordBuilder count(int)",
                        "static Stream stream(SampleRecord)",
                        "String toString()",
                        "int hashCode()",
                        "boolean equals(Object)");
        assertThat(SampleRecordBuilder.class.getDeclaredClasses()).isEmpty();
    }

    private static String signature(final Method method) {
        final String parameters = Arrays.stream(method.getParameterTypes())
                .map(Class::getSimpleName)
                .collect(Collectors.joining(", "));
        final String prefix = Modifier.isStatic(method.getModifiers()) ? "static " : "";
        return prefix + method.getReturnType().getSimpleName() + " " + method.getName() + "(" + parameters + ")";
    }
}
