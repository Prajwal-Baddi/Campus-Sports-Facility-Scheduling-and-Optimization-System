package com.campus.scheduling.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The record component named by {@link #start()} must be strictly before the one named by
 * {@link #end()}. Both components must be {@link Comparable} of the same type (for example
 * {@code LocalTime}). The annotated type must be a record. Null components are not checked.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StartBeforeEndValidator.class)
public @interface StartBeforeEnd {

    String message() default "The start must be before the end.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** Name of the record component holding the start value. */
    String start();

    /** Name of the record component holding the end value; violations are reported on it. */
    String end();
}