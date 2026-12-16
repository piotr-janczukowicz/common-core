package io.github.piotr_janczukowicz.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an element of an API that the service itself declares experimental or in preview. The element may change or
 * disappear in any release, without a deprecation first, and may be switched off on an instance, so a call that uses it
 * can fail there even when it works elsewhere.
 *
 * <p>The marker is kept in the class files, so tools that read them (API checks, IDEs) see it; it has no effect at run
 * time.
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
public @interface Experimental {}
