package com.campus.scheduling.common.validation;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Validator for {@link StartBeforeEnd}.
 */
public class StartBeforeEndValidator implements ConstraintValidator<StartBeforeEnd, Object> {

    private String startName;
    private String endName;
    private String message;

    @Override
    public void initialize(StartBeforeEnd annotation) {
        this.startName = annotation.start();
        this.endName = annotation.end();
        this.message = annotation.message();
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        Comparable start = read(value, startName);
        Comparable end = read(value, endName);
        if (start == null || end == null) {
            return true;
        }
        if (start.compareTo(end) < 0) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(endName)
                .addConstraintViolation();
        return false;
    }

    @SuppressWarnings("rawtypes")
    private static Comparable read(Object target, String componentName) {
        Class<?> type = target.getClass();
        if (!type.isRecord()) {
            throw new IllegalArgumentException("@StartBeforeEnd can only be used on records: " + type.getName());
        }
        for (RecordComponent component : type.getRecordComponents()) {
            if (component.getName().equals(componentName)) {
                try {
                    Object result = component.getAccessor().invoke(target);
                    if (result == null) {
                        return null;
                    }
                    if (result instanceof Comparable comparable) {
                        return comparable;
                    }
                    throw new IllegalArgumentException(
                            "Record component " + componentName + " is not Comparable in " + type.getName());
                } catch (IllegalAccessException | InvocationTargetException ex) {
                    throw new IllegalStateException("Could not read record component " + componentName, ex);
                }
            }
        }
        throw new IllegalArgumentException("Record " + type.getName() + " has no component " + componentName);
    }
}