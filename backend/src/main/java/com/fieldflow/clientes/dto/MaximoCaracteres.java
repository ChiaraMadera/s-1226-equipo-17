package com.fieldflow.clientes.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import jakarta.validation.constraints.NotBlank;

/**
 * Largo máximo en caracteres para un campo obligatorio. Null o en blanco es válido (mismo criterio que
 * {@link NotBlank}: vacío tras {@code trim()}): eso lo informa {@code @NotBlank}, así un valor en blanco
 * recibe un solo mensaje aunque sea muy largo.
 */
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MaximoCaracteres.Validador.class)
public @interface MaximoCaracteres {

    int value();

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<MaximoCaracteres, String> {

        private int maximo;

        @Override
        public void initialize(MaximoCaracteres anotacion) {
            maximo = anotacion.value();
        }

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            return valor == null || valor.trim().isEmpty() || valor.length() <= maximo;
        }
    }
}
