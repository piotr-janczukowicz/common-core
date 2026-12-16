package io.github.piotr_janczukowicz.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a type whose source a code generator writes. The marker is kept in the class files: JaCoCo leaves such a type
 * out of coverage, and NullAway, when pointed at it, treats its API as unannotated and does not check its body. It has
 * no effect at run time.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface Generated {}
