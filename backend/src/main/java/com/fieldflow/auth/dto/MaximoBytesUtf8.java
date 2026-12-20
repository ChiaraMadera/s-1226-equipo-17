package com.fieldflow.auth.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/** Largo máximo en bytes UTF-8 (BCrypt solo usa los primeros 72 bytes de la contraseña). Null es válido. */
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MaximoBytesUtf8.Validador.class)
public @interface MaximoBytesUtf8 {

    int value();

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<MaximoBytesUtf8, String> {

        private int maximo;

        @Override
        public void initialize(MaximoBytesUtf8 anotacion) {
            maximo = anotacion.value();
        }

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            return valor == null || cabe(valor, maximo);
        }

        /** True si el texto ocupa como máximo {@code maximo} bytes en UTF-8. */
        public static boolean cabe(String valor, int maximo) {
            return valor.getBytes(StandardCharsets.UTF_8).length <= maximo;
        }
    }
}
