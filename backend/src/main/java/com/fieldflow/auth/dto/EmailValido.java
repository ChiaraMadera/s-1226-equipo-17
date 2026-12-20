package com.fieldflow.auth.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;

/**
 * Email con el mismo formato que {@link Email} y como máximo {@link #MAXIMO} caracteres.
 * Null o en blanco es válido: eso lo informa {@code @NotBlank}, así un email vacío recibe un solo mensaje.
 */
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = EmailValido.Validador.class)
public @interface EmailValido {

    int MAXIMO = 160;

    String message() default "El email no es válido.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<EmailValido, String> {

        /** Valida el formato con el {@code @Email} del proveedor por la API pública, sin clases internas. */
        private record Formato(@Email String email) {
        }

        private static final Validator FORMATO = Validation.buildDefaultValidatorFactory().getValidator();

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            return valor == null || valor.isBlank() || esValido(valor);
        }

        /** Mismas reglas que el login para un email no vacío: largo máximo y formato de {@code @Email}. */
        public static boolean esValido(String email) {
            return email != null && email.length() <= MAXIMO
                    && FORMATO.validateValue(Formato.class, "email", email).isEmpty();
        }
    }
}
