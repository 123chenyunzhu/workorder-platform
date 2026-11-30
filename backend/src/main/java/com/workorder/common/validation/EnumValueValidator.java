package com.workorder.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Arrays;

public class EnumValueValidator implements ConstraintValidator<EnumValue, String> {

    private EnumValue annotation;

    @Override
    public void initialize(EnumValue annotation) {
        this.annotation = annotation;
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            // 空值交给 @NotNull / @NotBlank，避免同一个字段报两条错
            return true;
        }
        return Arrays.stream(annotation.value().getEnumConstants())
                .anyMatch(constant -> constant.name().equals(value));
    }
}
