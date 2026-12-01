package io.github.piotr_janczukowicz.annotation;

import io.soabase.recordbuilder.core.RecordBuilder.Options;
import io.soabase.recordbuilder.core.RecordBuilder.Template;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Generates a type-safe builder for an annotated record. Applied at compile time via record-builder; generated classes
 * are named {@code RecordNameBuilder} and annotated with {@code io.soabase.recordbuilder.core.RecordBuilderGenerated}
 * (CLASS retention) so JaCoCo and NullAway can skip them without explicit name-pattern excludes.
 *
 * <p>A builder offers {@code builder()}, {@code builder(record)}, one setter per component and {@code build()}, plus
 * the {@code stream(record)}, {@code toString()}, {@code hashCode()} and {@code equals(Object)} that record-builder
 * always writes. It has no getters and no static constructor, and its parameters carry none of the component
 * annotations.
 */
@Template(
        options =
                @Options(
                        enableWither = false,
                        addClassRetainedGenerated = true,
                        enableGetters = false,
                        addStaticBuilder = false,
                        inheritComponentAnnotations = false))
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface RecordBuilder {}
